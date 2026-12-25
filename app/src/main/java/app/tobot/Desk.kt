package app.tobot

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap

/**
 * Действия, которые подтверждаются ПИН-кодом. Цифры набираются кнопками под сообщением бота:
 * нажатия не попадают в переписку, поэтому тот, кто получит доступ к Telegram, кода там не найдёт.
 */
class Desk private constructor(private val app: App) {
    private sealed interface Job
    private data class Sms(val order: Order.Send) : Job
    private data object Reveal : Job
    private class Pending(val job: Job, val since: Long = System.currentTimeMillis(), var digits: String = "")

    private val pending = ConcurrentHashMap<Long, Pending>()
    /** Получатель, для которого ПИН-код только что ввели, и до какого времени его можно не спрашивать. */
    @Volatile private var trusted = Triple("", "", 0L)

    private val config get() = app.config.value
    private suspend fun <T> net(block: Telegram.() -> T): T = withContext(Dispatchers.IO) { Telegram.of(config).block() }

    suspend fun ask(order: Order.Send) {
        val (number, pin, until) = trusted
        if (!config.pinLocked && number == order.number && pin == config.pin && System.currentTimeMillis() < until) return Replies.launchSend(app, order)
        val chat = config.chatId
        val id = net { if (config.pinLocked) send(chat, text(R.string.bot_pin_locked)) else send(chat, prompt(Sms(order), "", null), keypad()) }.messageId
        if (id == 0L) return
        app.store.remember(config.room, id, Contact("", -1, ""))
        if (!config.pinLocked) pending[id] = Pending(Sms(order))
    }

    suspend fun tap(query: JSONObject) {
        val c = config
        val message = query.optJSONObject("message") ?: return
        val chat = message.optJSONObject("chat")?.optString("id")
        if (query.optJSONObject("from")?.optString("id") != c.chatId || chat != c.chatId) return
        val id = message.optLong("message_id")
        // Кнопку под сообщением другого телефона обработает тот телефон
        app.store.contact(c.room, id) ?: return
        Replies.expectAnswer()
        val data = query.optString("data")
        val hidden = app.store.hidden(config.room, id)
        var note = ""
        when {
            data == "hide" -> hide(chat, id)
            c.pinLocked -> note = app.getString(R.string.bot_pin_locked)
            data == "show" && (hidden == null || c.pin.isEmpty()) -> net { edit(chat, id, text(R.string.bot_expired)) }
            data == "show" -> {
                pending[id] = Pending(Reveal)
                net { edit(chat, id, prompt(Reveal, "", null), keypad()) }
            }
            data.startsWith("pin:") -> {
                val p = pending[id]?.takeIf { System.currentTimeMillis() - it.since < 300_000 }
                if (p == null) {
                    pending.remove(id)
                    if (hidden != null) hide(chat, id) else net { edit(chat, id, text(R.string.bot_expired)) }
                    note = app.getString(R.string.bot_expired)
                } else key(chat, id, p, data.removePrefix("pin:"))
            }
        }
        net { answer(query.optString("id"), note) }
    }

    private suspend fun key(chat: String, id: Long, p: Pending, key: String) {
        when {
            key == "x" -> {
                pending.remove(id)
                return if (p.job is Reveal) hide(chat, id) else net { delete(chat, id) }.let { }
            }
            key == "b" -> p.digits = p.digits.dropLast(1)
            key.length == 1 && key[0].isDigit() -> p.digits += key
            else -> return
        }
        if (p.digits.length < Pin.length(config.pin)) {
            net { edit(chat, id, prompt(p.job, p.digits, null), keypad()) }
            return
        }
        if (!Pin.matches(p.digits, config.pin)) {
            p.digits = ""
            app.config.update { it.copy(pinFails = it.pinFails + 1) }
            if (config.pinLocked) {
                pending.clear()
                StatusNotice.refresh(app)
                net { edit(chat, id, text(R.string.bot_pin_locked)) }
            } else net { edit(chat, id, prompt(p.job, "", app.getString(R.string.bot_pin_wrong, Pin.ATTEMPTS - config.pinFails)), keypad()) }
            return
        }
        pending.remove(id)
        app.config.update { it.copy(pinFails = 0) }
        when (val job = p.job) {
            is Sms -> {
                trusted = Triple(job.order.number, config.pin, System.currentTimeMillis() + 300_000)
                net { delete(chat, id) }
                // Отправка может занять минуту; кнопка тем временем не должна ждать
                Replies.launchSend(app, job.order)
            }
            Reveal -> {
                val h = app.store.hidden(config.room, id) ?: return
                app.store.markShown(config.room, id, System.currentTimeMillis())
                val full = Text.parts(h.header, h.body, h.time, System.currentTimeMillis(), app.forwarder.words, config.tag).first()
                net { edit(chat, id, full, JSONArray().put(row(R.string.bot_hide to "hide"))) }
                app.forwarder.scope.launch {
                    delay(SHOW_MS)
                    hideOld()
                }
            }
        }
    }

    /** Скрывает тексты, открытые больше двух минут назад. Вызывается и по таймеру, и при плановой проверке. */
    suspend fun hideOld() {
        if (!config.botReady) return
        app.store.shownBefore(System.currentTimeMillis() - SHOW_MS).forEach { (room, id) -> if (room == config.room) hide(config.chatId, id) }
    }

    private suspend fun hide(chat: String, id: Long) {
        val h = app.store.hidden(config.room, id)
        val reply = net {
            if (h != null) edit(chat, id, hiddenText(app, h.header, config.tag, app.store.contact(config.room, id)?.address.orEmpty()), showButton(app)) else edit(chat, id, text(R.string.bot_expired))
        }
        // Без связи отметка остаётся, и плановая проверка попробует снова
        if (reply !is Reply.Retry) app.store.markShown(config.room, id, 0)
    }

    private fun text(id: Int) = Text.escape(app.getString(id))

    private fun prompt(job: Job, digits: String, error: String?): String {
        val title = when (job) {
            is Sms -> Text.escape(app.getString(R.string.bot_pin_sms, job.order.contact.who))
            Reveal -> text(R.string.bot_pin_show)
        }
        // Сколько всего цифр, не показываем
        val dots = if (digits.isEmpty()) "" else "\n" + "● ".repeat(digits.length).trim()
        return title + (if (error != null) "\n<b>${Text.escape(error)}</b>" else "") + dots
    }

    private fun keypad() = JSONArray().apply {
        listOf("123", "456", "789").forEach { r -> put(JSONArray(r.map { button("$it", "pin:$it") })) }
        put(JSONArray(listOf(button("✖️", "pin:x"), button("0", "pin:0"), button("⌫", "pin:b"))))
    }

    private fun row(vararg b: Pair<Int, String>) = JSONArray(b.map { button(app.getString(it.first), it.second) })

    companion object {
        private const val SHOW_MS = 120_000L
        @Volatile private var instance: Desk? = null

        fun of(app: App): Desk = instance?.takeIf { it.app === app } ?: synchronized(this) { Desk(app).also { instance = it } }

        private fun button(text: String, data: String) = JSONObject().put("text", text).put("callback_data", data)

        /** Код бывает и в заголовке уведомления; тогда оставляем только название приложения. */
        fun hiddenText(context: Context, header: String, tag: String, address: String) =
            "<b>${Text.escape((if (address.isEmpty() && Text.headerParts(header).first.any { it.isDigit() }) header.substringBefore(" · ") else header).take(300))}</b>" + (if (tag.isEmpty()) "" else " · $tag") + "\n" + Text.escape(context.getString(R.string.bot_hidden))

        fun showButton(context: Context): JSONArray = JSONArray().put(JSONArray(listOf(button(context.getString(R.string.bot_show), "show"))))
    }
}
