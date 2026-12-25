package app.tobot

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class Phone(val slot: Int, val name: String, val mine: Boolean)

/**
 * Список телефонов, которые слушают одного бота. Сервера у приложения нет, поэтому список хранится
 * в меню команд бота: /phone1, /phone2 и так далее. Его видят все телефоны, а владельцу команда
 * заодно показывает состояние нужного телефона.
 */
object Roster {
    private val command = Regex("phone(\\d+)")

    private fun memory(context: Context) = context.getSharedPreferences("inbox", Context.MODE_PRIVATE)
    private fun key(c: Config) = "seat" + c.token.substringBefore(':')
    private fun name(context: Context, c: Config) = c.phoneName.ifBlank { PhoneWatch.device(context) }.trim().take(60)

    /** Отмечает этот телефон в списке и возвращает его место. Без связи место остаётся прежним. */
    suspend fun join(app: App, api: Telegram, c: Config, before: Seat = Seat()): Seat = withContext(Dispatchers.IO) {
        val list = read(api, c) ?: return@withContext before
        val name = name(app, c)
        val saved = memory(app).getString(key(c), "")!!.split('|', limit = 2)
        val (slot, changed) = place(list, saved[0].toIntOrNull() ?: 0, saved.getOrElse(1) { "" }, name)
        if (changed) {
            val next = JSONArray(list.filterNot { it.first == "phone$slot" }.plus("phone$slot" to name).map { JSONObject().put("command", it.first).put("description", it.second) })
            if (api.setCommands(c.chatId, next) !is Reply.Ok) return@withContext before
        }
        memory(app).edit().putString(key(c), "$slot|$name").apply()
        val phones = (list.filterNot { it.first == "phone$slot" } + ("phone$slot" to name)).mapNotNull { (cmd, title) ->
            command.matchEntire(cmd)?.groupValues?.get(1)?.toInt()?.let { Phone(it, title, it == slot) }
        }.sortedBy { it.slot }
        Replies.phones.value = phones
        Seat(slot, phones.size > 1, phones.first().mine)
    }

    /** Выбирает место: своё прежнее, если его никто не занял, иначе первое свободное. */
    fun place(list: List<Pair<String, String>>, mySlot: Int, myOldName: String, name: String): Pair<Int, Boolean> {
        val taken = list.mapNotNull { (cmd, title) -> command.matchEntire(cmd)?.groupValues?.get(1)?.toInt()?.let { it to title } }.toMap()
        if (mySlot > 0 && taken[mySlot] == myOldName) return mySlot to (name != myOldName)
        return generateSequence(1) { it + 1 }.first { it !in taken } to true
    }

    suspend fun leave(app: App) {
        val c = app.config.value
        val slot = memory(app).getString(key(c), "")!!.substringBefore('|').toIntOrNull() ?: return
        if (c.botReady && c.privateChat) remove(app, slot)
        memory(app).edit().remove(key(c)).apply()
    }

    /** Убирает из списка телефон, которым больше не пользуются. */
    suspend fun remove(app: App, slot: Int) = withContext(Dispatchers.IO) {
        val c = app.config.value
        val api = Telegram.of(c)
        val list = read(api, c) ?: return@withContext
        val next = JSONArray(list.filterNot { it.first == "phone$slot" }.map { JSONObject().put("command", it.first).put("description", it.second) })
        if (api.setCommands(c.chatId, next) is Reply.Ok) Replies.phones.value = Replies.phones.value.filterNot { it.slot == slot }
    }

    private fun read(api: Telegram, c: Config): List<Pair<String, String>>? {
        val list = (api.commands(c.chatId) as? Reply.Ok)?.result as? JSONArray ?: return null
        return (0 until list.length()).map { list.getJSONObject(it).run { getString("command") to getString("description") } }
    }
}
