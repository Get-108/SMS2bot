package app.tobot

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as Robo

/** SMS уходит только по команде владельца и только тому, кто сам написал или позвонил. */
@RunWith(RobolectricTestRunner::class)
@Robo(application = android.app.Application::class, sdk = [34])
class RepliesTest {
    private val now = 1_800_000_000_000L
    private val anna = Contact("+7 (900) 123-45-67", 2, "Анна")
    private val bank = Contact("Bank", 1, "Bank")

    private fun decide(from: Any = 555, chat: Any = 555, type: String = "private", text: String? = "Привет", target: Int? = 1, ago: Long = 0, owner: String = "555", since: Long = now - 86_400_000, seat: Seat = Seat()): Order {
        val m = JSONObject().put("date", (now - ago) / 1000).put("chat", JSONObject().put("id", chat).put("type", type)).put("from", JSONObject().put("id", from))
        if (text != null) m.put("text", text)
        if (target != null) m.put("reply_to_message", JSONObject().put("message_id", target))
        return Replies.decide(m, owner, since, now, seat) { mapOf(1L to anna, 2L to bank, 4L to Contact("", -1, "Чат"))[it] }
    }

    @Test fun `ответ владельца`() = assertEquals(Order.Send(anna, "+79001234567", "Привет"), decide())

    @Test fun `чужие команды молча отбрасываются`() {
        assertEquals(Order.Ignore, decide(from = 666, chat = 666))
        assertEquals(Order.Ignore, decide(from = 666))
        assertEquals(Order.Ignore, decide(chat = -100, type = "supergroup"))
        assertEquals(Order.Ignore, decide(chat = -100, type = "group", owner = "-100"))
        assertEquals(Order.Ignore, Replies.decide(JSONObject(), "555", 0, now) { anna })
        assertEquals(Order.Ignore, decide(text = "/start", target = null))
        assertEquals(Order.Ignore, decide(text = null, target = null))
    }

    @Test fun `старое не отправляется`() {
        assertEquals(Order.Hint(R.string.hint_old), decide(ago = 2 * 3_600_000))
        assertEquals(Order.Ignore, decide(ago = 5000, since = now - 1000))
    }

    @Test fun `подсказки`() {
        assertEquals(Order.Hint(R.string.hint_how), decide(target = null))
        assertEquals(Order.Hint(R.string.hint_how), decide(text = "+79990000000 привет", target = null))
        assertEquals(Order.Hint(R.string.hint_not_sms), decide(target = 3))
        assertEquals(Order.Hint(R.string.hint_not_sms), decide(target = 4))
        assertEquals(Order.Hint(R.string.hint_no_number), decide(target = 2))
        assertEquals(Order.Hint(R.string.hint_text_only), decide(text = null))
    }

    @Test fun `ответы работают только в личном чате`() {
        val c = Config(enabled = true, replies = true, token = "1:x")
        assertTrue(c.copy(chatId = "555").listening)
        assertFalse(c.copy(chatId = "-100555").listening); assertFalse(c.copy(chatId = "@channel").listening)
        assertFalse(c.copy(chatId = "555", enabled = false).listening)
    }

    @Test fun `несколько телефонов не мешают друг другу`() {
        val second = Seat(slot = 2, shared = true, first = false)
        assertEquals(Order.Send(anna, "+79001234567", "Привет"), decide(seat = second))
        // Чужое сообщение и общие подсказки — дело другого телефона
        assertEquals(Order.Ignore, decide(target = 3, seat = second))
        assertEquals(Order.Ignore, decide(target = null, seat = second))
        assertEquals(Order.Status, decide(text = "/phone2", target = null, seat = second))
        assertEquals(Order.Status, decide(text = "/phone2@my_bot", target = null, seat = second))
        assertEquals(Order.Ignore, decide(text = "/phone1", target = null, seat = second))
        assertEquals(Order.Ignore, decide(text = "/phone2", target = null, seat = second, from = 666, chat = 666))
    }

    @Test fun `место в списке телефонов`() {
        val list = listOf("phone1" to "Дача", "help" to "Помощь", "phone3" to "Офис")
        assertEquals(2 to true, Roster.place(list, 0, "", "Дом"))
        assertEquals(1 to false, Roster.place(list, 1, "Дача", "Дача"))
        assertEquals(1 to true, Roster.place(list, 1, "Дача", "Дача 2"))
        // Прежнее место занял другой телефон
        assertEquals(2 to true, Roster.place(list, 1, "Дом", "Дом"))
        assertEquals(1 to true, Roster.place(emptyList(), 1, "Дача", "Дача"))
    }

    @Test fun `ПИН-код`() {
        val p = Pin.make("4821")
        assertFalse(p.contains("4821")); assertEquals(4, Pin.length(p)); assertNotEquals(p, Pin.make("4821"))
        assertTrue(Pin.matches("4821", p)); assertFalse(Pin.matches("4822", p)); assertFalse(Pin.matches("", "")); assertFalse(Pin.matches("1", ""))
    }

    @Test fun `метка телефона`() {
        assertEquals("#Дача_2", Text.tag("Дача 2")); assertEquals("#phone_7", Text.tag("7")); assertEquals("", Text.tag(" -! ")); assertEquals("#家里", Text.tag("家里"))
    }
}
