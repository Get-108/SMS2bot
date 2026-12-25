package app.tobot

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONObject
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Привязка владельца. Приложение открывает бота по ссылке с одноразовым кодом, и получателем становится
 * только тот чат, из которого этот код вернулся. Всех остальных, кто пишет боту, приложение не показывает
 * и не выбирает: спутать себя с человеком, взявшим такое же имя, нельзя.
 */
object Pairing {
    private const val LIFE = 15 * 60_000L

    /** Чат, подтвердивший код. */
    val found = MutableStateFlow<Chat?>(null)

    private fun memory(context: Context) = context.getSharedPreferences("pairing", Context.MODE_PRIVATE)

    fun code(context: Context): String {
        val m = memory(context)
        m.getString("code", null)?.takeIf { alive(m.getLong("time", 0)) }?.let { return it }
        val letters = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz23456789"
        val random = SecureRandom()
        val code = String(CharArray(24) { letters[random.nextInt(letters.length)] })
        m.edit().putString("code", code).putLong("time", System.currentTimeMillis()).apply()
        return code
    }

    private fun alive(since: Long) = System.currentTimeMillis() - since in 0..LIFE

    fun check(context: Context, update: JSONObject) {
        val m = memory(context)
        val code = m.getString("code", null) ?: return
        if (!alive(m.getLong("time", 0))) return
        val message = update.optJSONObject("message") ?: return
        val said = Regex("/start(?:@\\w+)? (\\S+)").matchEntire(message.optString("text").trim())?.groupValues?.get(1) ?: return
        if (!MessageDigest.isEqual(said.toByteArray(), code.toByteArray())) return
        // Код срабатывает один раз
        m.edit().clear().apply()
        found.value = Telegram.parseChat(message.getJSONObject("chat"))
    }

    fun reset(context: Context) {
        found.value = null
        memory(context).edit().clear().apply()
    }
}
