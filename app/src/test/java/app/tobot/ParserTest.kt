package app.tobot

import android.app.Notification
import android.content.Context
import android.os.Process
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationCompat
import androidx.core.app.Person
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as Robo

@RunWith(RobolectricTestRunner::class)
@Robo(application = android.app.Application::class, sdk = [28, 34])
class ParserTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val now = System.currentTimeMillis()
    private val config = Config(enabled = true, enabledSince = now - 1000, apps = mapOf("m" to 0L), botName = "Мой бот")
    private val me = Person.Builder().setName("Я").build()
    private fun person(n: String) = Person.Builder().setName(n).build()

    private fun parse(n: Notification, pkg: String = "m", at: Long = now) = NotificationParser.parse(
        context, StatusBarNotification(pkg, pkg, 1, null, 1, 0, 0, n, Process.myUserHandle(), at), "WhatsApp", config,
    )
    private fun builder() = NotificationCompat.Builder(context, "c").setSmallIcon(android.R.drawable.ic_delete)

    @Test fun `берутся только новые чужие сообщения`() {
        val style = NotificationCompat.MessagingStyle(me).setConversationTitle("Семья (3 сообщения)").setGroupConversation(true)
            .addMessage("старое", now - 99_000, person("Анна"))
            .addMessage("мой ответ", now - 500, null as Person?)
            .addMessage("первое", now - 400, person("Анна"))
            .addMessage("второе", now - 300, person("Пётр"))
        val r = parse(builder().setStyle(style).build())
        assertEquals(listOf("первое", "второе"), r.map { it.body })
        assertEquals(listOf("💬 WhatsApp · Семья — Анна", "💬 WhatsApp · Семья — Пётр"), r.map { it.header })
    }

    @Test fun `обновление уведомления даёт те же отметки`() {
        fun n(vararg t: Pair<String, Long>) = builder().setStyle(NotificationCompat.MessagingStyle(me).also { s -> t.forEach { s.addMessage(it.first, it.second, person("Анна")) } }).build()
        val a = parse(n("раз" to now - 400))
        val b = parse(n("раз" to now - 400, "два" to now - 100), at = now + 50)
        assertEquals(a.single().identity, b[0].identity)
        assertEquals("💬 WhatsApp · Анна", b[1].header)
    }

    @Test fun `обычное уведомление`() {
        val n = builder().setContentTitle("Анна").setContentText("Коротко").setStyle(NotificationCompat.BigTextStyle().bigText("Полный текст")).build()
        assertEquals("Полный текст", parse(n).single().body)
        assertTrue(parse(n, at = now - 5000).isEmpty())
    }

    private fun mail(n: Notification, summary: Boolean = false) = NotificationParser.parse(
        context, StatusBarNotification("m", "m", 1, null, 1, 0, 0, n, Process.myUserHandle(), now), "Почта", config, mail = true, summary = summary,
    )

    @Test fun `письмо приходит с темой, началом и ящиком`() {
        // Тема внутри длинного текста, как у Gmail
        val a = mail(builder().setContentTitle("Анна").setContentText("Встреча").setSubText("me@example.org")
            .setStyle(NotificationCompat.BigTextStyle().bigText("Встреча\nДавайте в пять")).build()).single()
        assertEquals("📧 Почта · Анна", a.header)
        assertTrue(a.body, a.body.startsWith("Встреча\nДавайте в пять\n") && a.body.endsWith("me@example.org"))
        // Тема только в короткой строке
        val b = mail(builder().setContentTitle("Анна").setContentText("Встреча").setStyle(NotificationCompat.BigTextStyle().bigText("Давайте в пять")).build()).single()
        assertEquals("Встреча\nДавайте в пять", b.body)
        assertTrue(Text.isOwnForward(a.header + "\nтекст"))
    }

    @Test fun `сводка писем разбирается построчно и без повторов`() {
        fun n(vararg lines: String) = builder().setContentTitle("${lines.size} новых письма").setContentText("${lines.size} новых письма").setGroup("g").setGroupSummary(true)
            .setStyle(NotificationCompat.InboxStyle().also { s -> lines.forEach(s::addLine) }).build()
        assertTrue(mail(n("Анна Встреча")).isEmpty())
        val one = mail(n("Анна Встреча"), summary = true).single()
        val two = mail(n("Пётр Счёт", "Анна Встреча"), summary = true)
        assertEquals("📧 Почта", one.header); assertEquals(listOf("Пётр Счёт", "Анна Встреча"), two.map { it.body })
        assertEquals(one.identity, two[1].identity)
        assertTrue(mail(builder().setContentTitle("Почта").setContentText("5 непрочитанных писем").build()).isEmpty())
    }

    @Test fun `служебное пропускается`() {
        assertTrue(parse(builder().setContentTitle("a").setContentText("b").setOngoing(true).build()).isEmpty())
        assertTrue(parse(builder().setContentTitle("a").setContentText("b").setGroup("g").setGroupSummary(true).build()).isEmpty())
        assertTrue(parse(builder().setContentTitle("WhatsApp").setContentText("7 новых сообщений").build()).isEmpty())
        assertTrue(parse(builder().setContentTitle("a").setContentText("b").setCategory("progress").build()).isEmpty())
    }

    @Test fun `сообщения своего бота не ходят по кругу`() {
        fun n(from: String, text: String, chat: String? = null) = builder().setStyle(
            NotificationCompat.MessagingStyle(me).setConversationTitle(chat).setGroupConversation(chat != null).addMessage(text, now, person(from))).build()
        val tg = "org.telegram.messenger"
        assertTrue(parse(n("Мой бот", "✅ Связь есть."), tg).isEmpty())
        assertTrue(parse(n("Мой бот", "что угодно", "Дом"), tg).isEmpty())
        assertTrue(parse(n("Другой", "📩 SMS · +7900\nпривет"), tg).isEmpty())
        assertEquals(1, parse(n("Анна", "привет"), tg).size)
    }
}
