package app.tobot

import android.content.Context
import androidx.annotation.StringRes
import kotlinx.coroutines.suspendCancellableCoroutine
import okhttp3.Authenticator
import okhttp3.Call
import okhttp3.Callback
import okhttp3.Credentials
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

/**
 * Причина неудачи. Хранится кодом, а не готовой фразой: если язык телефона сменится,
 * записи в журнале покажутся на новом языке.
 */
enum class Fault(@StringRes private val text: Int) {
    OFFLINE(R.string.fault_offline), SERVER(R.string.fault_server), NOT_TELEGRAM(R.string.fault_not_telegram),
    FLOOD(R.string.fault_flood), TOKEN(R.string.fault_token), BUSY(R.string.fault_busy), BLOCKED(R.string.fault_blocked),
    NO_CHAT(R.string.fault_no_chat), RIGHTS(R.string.fault_rights), REJECTED(R.string.fault_rejected), MOVED(R.string.fault_moved),
    POLL_BUSY(R.string.fault_poll_busy);

    fun code(detail: Any = "") = "$name|$detail"

    companion object {
        /** Записи версии 1.0 содержат готовый текст, их показываем как есть. */
        fun text(context: Context, code: String): String {
            val fault = entries.find { it.name == code.substringBefore('|') } ?: return code
            return context.getString(fault.text, code.substringAfter('|', ""))
        }
    }
}

sealed interface Reply {
    data class Ok(val result: Any) : Reply
    /** Временная неудача: повторить позже. */
    data class Retry(val message: String, val afterMs: Long? = null) : Reply
    /** Неверные настройки: сообщения ждут, пока пользователь их не исправит. */
    data class BadSetup(val message: String) : Reply
    /** Telegram отверг именно это сообщение, повторять бессмысленно. */
    data class Rejected(val message: String) : Reply
    /** Группа стала супергруппой, и её номер изменился. */
    data class Moved(val chatId: String) : Reply
}

val Reply.messageId: Long
    get() = ((this as? Reply.Ok)?.result as? JSONObject)?.optLong("message_id") ?: 0

val Reply.errorText: String?
    get() = when (this) {
        is Reply.Ok -> null
        is Reply.Retry -> message
        is Reply.BadSetup -> message
        is Reply.Rejected -> message
        is Reply.Moved -> Fault.MOVED.code()
    }

data class Chat(val id: String, val title: String, @StringRes val kind: Int)

/** Минимальный клиент Bot API. Токен не попадает ни в журнал, ни в тексты ошибок. */
class Telegram(private val token: String, private val base: String, proxy: ProxyConfig) {
    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(40, TimeUnit.SECONDS)
        .apply {
            if (proxy.kind == ProxyKind.NONE) return@apply
            val type = if (proxy.kind == ProxyKind.SOCKS5) Proxy.Type.SOCKS else Proxy.Type.HTTP
            proxy(Proxy(type, InetSocketAddress.createUnresolved(proxy.host, proxy.port)))
            if (type == Proxy.Type.HTTP && proxy.user.isNotEmpty()) proxyAuthenticator(Authenticator { _, response ->
                if (response.request.header("Proxy-Authorization") != null) null
                else response.request.newBuilder()
                    .header("Proxy-Authorization", Credentials.basic(proxy.user, proxy.password)).build()
            })
            SocksLogin.set(proxy)
        }
        .build()

    fun me(): Reply = call("getMe", JSONObject())
    fun chat(id: String): Reply = call("getChat", JSONObject().put("chat_id", id))
    fun send(chatId: String, html: String, buttons: JSONArray? = null): Reply = call(
        "sendMessage",
        JSONObject().put("reply_markup", buttons?.let(::keyboard)).put("chat_id", chatId).put("text", html).put("parse_mode", "HTML")
            .put("link_preview_options", JSONObject().put("is_disabled", true)),
    )

    fun edit(chatId: String, message: Long, html: String, buttons: JSONArray? = null): Reply = call(
        "editMessageText",
        JSONObject().put("chat_id", chatId).put("message_id", message).put("text", html).put("parse_mode", "HTML")
            .put("link_preview_options", JSONObject().put("is_disabled", true)).put("reply_markup", keyboard(buttons ?: JSONArray())),
    )

    fun delete(chatId: String, message: Long): Reply = call("deleteMessage", JSONObject().put("chat_id", chatId).put("message_id", message))

    /** Подтверждает нажатие кнопки, чтобы она перестала мигать. */
    fun answer(callback: String, text: String = ""): Reply =
        call("answerCallbackQuery", JSONObject().put("callback_query_id", callback).put("text", text))

    private fun keyboard(rows: JSONArray) = JSONObject().put("inline_keyboard", rows)

    /** Команды бота в меню этого чата: в них телефоны отмечаются друг для друга. */
    fun commands(chatId: String): Reply = call("getMyCommands", JSONObject().put("scope", chatScope(chatId)))
    fun setCommands(chatId: String, list: JSONArray): Reply =
        call(if (list.length() == 0) "deleteMyCommands" else "setMyCommands", JSONObject().put("scope", chatScope(chatId)).put("commands", list))

    private fun chatScope(chatId: String) = JSONObject().put("type", "chat").put("chat_id", chatId)

    /** Последние события бота, без удаления их для других получателей. */
    fun recentUpdates(): Pair<Reply, List<JSONObject>> {
        val reply = call("getUpdates", JSONObject().put("timeout", 0).put("limit", 100))
        val updates = (reply as? Reply.Ok)?.result as? JSONArray ?: return reply to emptyList()
        return reply to (0 until updates.length()).map { updates.getJSONObject(it) }
    }

    /** Ждёт новых сообщений боту столько секунд, сколько указано. Отмена корутины сразу рвёт соединение. */
    suspend fun updates(offset: Long, wait: Int): Reply = suspendCancellableCoroutine { next ->
        val body = JSONObject().put("timeout", wait).put("offset", offset)
            .put("allowed_updates", JSONArray(listOf("message", "channel_post", "my_chat_member", "callback_query")))
        val call = client.newBuilder().readTimeout(70, TimeUnit.SECONDS).callTimeout(85, TimeUnit.SECONDS).build().newCall(request("getUpdates", body))
        next.invokeOnCancellation { call.cancel() }
        call.enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = next.resume(Reply.Retry(Fault.OFFLINE.code()))
            override fun onResponse(call: Call, response: Response) = next.resume(
                try {
                    response.use { parse(it.code, it.body!!.string()) }
                } catch (e: IOException) {
                    Reply.Retry(Fault.OFFLINE.code())
                }
            )
        })
    }

    private fun request(method: String, body: JSONObject) = Request.Builder().url("$base/bot$token/$method")
        .post(body.toString().toRequestBody("application/json; charset=utf-8".toMediaType())).build()

    private fun call(method: String, body: JSONObject): Reply {
        val (code, text) = try {
            client.newCall(request(method, body)).execute().use { it.code to it.body!!.string() }
        } catch (e: IOException) {
            return Reply.Retry(Fault.OFFLINE.code())
        }
        return parse(code, text)
    }

    private fun parse(code: Int, text: String): Reply {
        val json = try {
            JSONObject(text)
        } catch (e: JSONException) {
            return if (code >= 500 || code == 429) Reply.Retry(Fault.SERVER.code(code))
            else Reply.BadSetup(Fault.NOT_TELEGRAM.code(code))
        }
        if (json.optBoolean("ok")) return Reply.Ok(json.get("result"))
        val why = json.optString("description")
        val params = json.optJSONObject("parameters")
        params?.optString("migrate_to_chat_id")?.takeIf { it.isNotEmpty() }?.let { return Reply.Moved(it) }
        return when {
            code == 429 -> Reply.Retry(Fault.FLOOD.code(), (params?.optLong("retry_after") ?: 5) * 1000)
            code >= 500 -> Reply.Retry(Fault.SERVER.code(code))
            code == 401 || code == 404 -> Reply.BadSetup(Fault.TOKEN.code())
            code == 409 -> Reply.BadSetup(Fault.BUSY.code())
            code == 403 -> Reply.BadSetup(Fault.BLOCKED.code())
            why.contains("chat not found", true) -> Reply.BadSetup(Fault.NO_CHAT.code())
            why.contains("rights", true) || why.contains("WRITE_FORBIDDEN") -> Reply.BadSetup(Fault.RIGHTS.code())
            else -> Reply.Rejected(Fault.REJECTED.code(why))
        }
    }

    companion object {
        fun of(c: Config) = Telegram(c.token, c.apiBase, c.proxy)

        fun parseChat(c: JSONObject): Chat {
            val type = c.optString("type")
            val name = c.optString("title").ifEmpty {
                listOf(c.optString("first_name"), c.optString("last_name")).filter { it.isNotEmpty() }.joinToString(" ")
            }
            val kind = when (type) { "private" -> R.string.chat_private; "channel" -> R.string.chat_channel; else -> R.string.chat_group }
            return Chat(c.get("id").toString(), name.ifEmpty { c.get("id").toString() }, kind)
        }
    }
}

/** Логин и пароль для SOCKS5 Java принимает только через общий Authenticator. */
private object SocksLogin : java.net.Authenticator() {
    @Volatile private var proxy = ProxyConfig()

    fun set(p: ProxyConfig) {
        proxy = p
        java.net.Authenticator.setDefault(this)
    }

    override fun getPasswordAuthentication(): PasswordAuthentication? =
        proxy.takeIf { it.kind == ProxyKind.SOCKS5 && it.user.isNotEmpty() && requestingHost == it.host }
            ?.let { PasswordAuthentication(it.user, it.password.toCharArray()) }
}
