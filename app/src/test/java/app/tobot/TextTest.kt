package app.tobot

import org.junit.Assert.*
import org.junit.Test

class TextTest {
    private val words = object : Words {
        override fun part(number: Int, total: Int) = "$number/$total"
        override fun received(time: Long) = "получено $time"
    }

    @Test fun `коды и счётчики на других языках`() {
        for (s in listOf("Ihr Bestätigungscode lautet 482913", "Ihre TAN: 482913", "Tu código es 4829", "Il tuo codice è 482913", "Twój kod: 4829", "Hasło 482913", "【银行】验证码482913，请勿泄露", "[Web발신] 인증번호 [482913]"))
            assertTrue(s, Text.looksLikeCode(s))
        for (s in listOf("Treffen um 1900", "Nos vemos en 2027", "明天1900见", "내일 1900에 만나요", "Kodak 2024"))
            assertFalse(s, Text.looksLikeCode(s))
        for (s in listOf("3 neue Nachrichten", "2 mensajes nuevos", "4 nuovi messaggi", "5 nowych wiadomości", "3条新消息", "새 메시지 5개", "2 new messages", "3 новых письма", "5 писем", "2 new emails", "4 unread", "3封新邮件")) assertTrue(s, Text.isOnlyCount(s))
        assertEquals("家人", Text.cleanTitle("家人 (3条新消息)")); assertEquals("Familie", Text.cleanTitle("Familie (3 Nachrichten)"))
    }

    @Test fun `длинный текст режется без потерь и не ломает эмодзи`() {
        for (text in listOf("слово ".repeat(3000), "😀".repeat(5001), "a" + "😀".repeat(5000))) {
            val parts = Text.split(text, 3500)
            assertEquals(text, parts.joinToString(""))
            assertTrue(parts.all { it.length <= 3500 && !it.last().isHighSurrogate() })
        }
    }

    @Test fun `разметка экранируется, задержка подписывается`() {
        assertEquals(listOf("<b>📩 SMS · A&amp;B</b>\n1 &lt; 2"), Text.parts("📩 SMS · A&B", "1 < 2", 0, 1000, words))
        assertTrue(Text.parts("x", "y", 0, 200_000, words).single().contains("получено 0"))
    }

    @Test fun `коды подтверждения распознаются`() {
        for (s in listOf("Код: 1234", "Никому не сообщайте код 482913", "Ваш пароль 55-21-88 7788", "Your code is 123-456", "Telegram code 48213", "Пароль: 9081. Покупка 350.00 RUB", "123456 — код для входа", "482913 никому не сообщайте", "Код: 48 29 13", "Your code: AB12-CD34", "G-482913 is your verification code"))
            assertTrue(s, Text.looksLikeCode(s))
        for (s in listOf("Встречаемся в 1900", "Баланс 12500 р.", "Кодекс 2024 года", "Код домофона скажу позже", "Привет", "Созвонимся в 19:00, не подтверждай пока"))
            assertFalse(s, Text.looksLikeCode(s))
    }

    @Test fun `заголовки`() {
        assertEquals("💬 WhatsApp · Семья — Анна", Text.appHeader("WhatsApp", "Семья", "Анна"))
        assertEquals("💬 WhatsApp · Анна", Text.appHeader("WhatsApp", "", "Анна"))
        assertEquals("💬 MAX", Text.appHeader("MAX", "", "MAX"))
        assertEquals("Семья", Text.cleanTitle("Семья (3 новых сообщения)"))
        assertEquals("Семья", Text.cleanTitle("Семья (2 messages): "))
        assertEquals("Клуб (Москва)", Text.cleanTitle("Клуб (Москва)"))
        assertTrue(Text.isOnlyCount("5 новых сообщений"))
        assertTrue(Text.isOnlyCount("12 messages from 3 chats"))
        assertFalse(Text.isOnlyCount("5 сообщений я уже прочитал"))
    }

    @Test fun `свои пересылки узнаются`() {
        assertTrue(Text.isOwnForward("📩 SMS · +7900\nпривет"))
        assertTrue(Text.isOwnForward("Мой бот: 💬 WhatsApp · Анна\nпривет"))
        assertFalse(Text.isOwnForward("📩 письмо пришло"))
    }
}
