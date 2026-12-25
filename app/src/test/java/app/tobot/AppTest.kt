package app.tobot

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Telephony
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.json.JSONObject
import org.junit.*
import org.junit.Assert.*
import org.junit.rules.ExternalResource
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.Key
import java.security.KeyStoreSpi
import java.security.Provider
import java.security.SecureRandom
import java.security.Security
import java.security.cert.Certificate
import java.security.spec.AlgorithmParameterSpec
import java.util.Collections
import java.util.Date
import java.util.concurrent.CopyOnWriteArrayList
import javax.crypto.KeyGenerator
import javax.crypto.KeyGeneratorSpi
import javax.crypto.SecretKey
import org.robolectric.annotation.Config as Robo

/** Всё приложение целиком: экраны, приём SMS, очередь и отправка на учебный сервер. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Robo(sdk = [34], qualifiers = "ru-w400dp-h860dp-xhdpi")
class AppTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    private val setup = object : ExternalResource() {
        override fun before() {
            Security.addProvider(FakeKeystore())
            WorkManagerTestInitHelper.initializeTestWorkManager(ApplicationProvider.getApplicationContext())
        }
    }
    @get:Rule val rules: RuleChain = RuleChain.outerRule(setup).around(compose)

    private val server = MockWebServer()
    @Volatile private var down = false
    private val sent = CopyOnWriteArrayList<String>()
    private val requests = java.util.concurrent.atomic.AtomicInteger()
    private val edits = CopyOnWriteArrayList<String>()
    private val deleted = CopyOnWriteArrayList<Long>()
    @Volatile private var commands = "[]"
    @Volatile private var inbox: List<String>? = null
    @Volatile private var starts = "[]"
    @Volatile private var clash = false
    private val polls = CopyOnWriteArrayList<Long>()
    private val app get() = ApplicationProvider.getApplicationContext<App>()

    @Before fun start() {
        Pairing.reset(app); requests.set(0); Replies.phones.value = emptyList()
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                requests.incrementAndGet()
                val method = request.path!!.substringAfterLast('/')
                val ok = { r: String -> MockResponse().setBody("""{"ok":true,"result":$r}""") }
                return when (method) {
                    "getMe" -> ok("""{"id":1,"username":"my_sms_bot","first_name":"Мой бот"}""")
                    "getUpdates" -> if (inbox != null) {
                        val q = JSONObject(request.body.readUtf8()); val from = q.getLong("offset")
                        polls += from
                        if (clash) { clash = false; commands = """[{"command":"phone1","description":"Дача"},{"command":"phone2","description":"Офис"}]"""; MockResponse().setResponseCode(409).setBody("""{"ok":false,"description":"Conflict"}""") }
                        else {
                            val fresh = inbox!!.filter { from < 0 || JSONObject(it).getLong("update_id") >= from }
                            ok(fresh.toString()).setBodyDelay(if (fresh.isEmpty()) 300 else 0, java.util.concurrent.TimeUnit.MILLISECONDS)
                        }
                    } else ok(starts)
                    "getMyCommands" -> ok(commands)
                    "setMyCommands" -> { commands = JSONObject(request.body.readUtf8()).getJSONArray("commands").toString(); ok("true") }
                    "deleteMyCommands" -> { commands = "[]"; ok("true") }
                    "editMessageText" -> { edits += JSONObject(request.body.readUtf8()).getString("text"); ok("{\"message_id\":1}") }
                    "deleteMessage" -> { deleted += JSONObject(request.body.readUtf8()).getLong("message_id"); ok("true") }
                    "answerCallbackQuery" -> ok("true")
                    else -> if (down) MockResponse().setResponseCode(502).setBody("{\"ok\":false}") else {
                        sent += JSONObject(request.body.readUtf8()).getString("text"); ok("{\"message_id\":${100 + sent.size}}")
                    }
                }
            }
        }
        server.start()
    }
    @After fun stop() = server.shutdown()

    private fun shot(name: String) {
        compose.waitForIdle()
        val v = compose.activity.window.decorView
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        compose.runOnUiThread { v.draw(Canvas(b)) }
        File("build/shots/path").apply { mkdirs() }.resolve("$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
    private fun until(what: () -> Boolean) = compose.waitUntil(10_000) { shadowOf(android.os.Looper.getMainLooper()).idle(); what() }
    private fun tab(name: String) = compose.onNode(hasText(name) and hasClickAction()).performClick()
    private fun seeText(t: String) = try { waitText(t) } catch (e: Throwable) {
        throw AssertionError("нет «$t», на экране: " + compose.onAllNodes(hasText("", substring = true)).fetchSemanticsNodes().map { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text) }, e)
    }
    private fun waitText(t: String) = until { compose.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty() }

    /** SMS-DELIVER в формате PDU, номер +79001234567, UCS-2. */
    private fun sms(text: String) {
        val ud = text.toByteArray(Charsets.UTF_16BE)
        val hex = "00" + "04" + "0B91" + "9700214365F7" + "00" + "08" + "62215221000021" + "%02X".format(ud.size)
        val pdu = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray() + ud
        app.sendBroadcast(Intent(Telephony.Sms.Intents.SMS_RECEIVED_ACTION).putExtra("pdus", arrayOf<Any>(pdu)).putExtra("format", "3gpp"))
        shadowOf(android.os.Looper.getMainLooper()).idle()
    }

    @Test fun fullPath() {
        shadowOf(app).grantPermissions(android.Manifest.permission.RECEIVE_SMS, android.Manifest.permission.POST_NOTIFICATIONS)
        app.config.update { it.copy(apiBase = server.url("/").toString().trimEnd('/')) }
        shot("1-main-empty")

        compose.onNodeWithText("Подключить").performClick()
        compose.onNodeWithText("Токен бота").performTextInput("123456789:" + "A".repeat(35))
        shot("2-bot-token")
        compose.onNodeWithText("Проверить и сохранить").performClick()
        seeText("@my_sms_bot")
        shot("3-bot-chats")
        compose.onNodeWithText("Открыть бота").performScrollTo().performClick()
        val link = generateSequence { shadowOf(app).nextStartedActivity }.first { it.dataString?.contains("my_sms_bot") == true }.dataString!!
        val code = link.substringAfter("?start=")
        // Самозванец с тем же именем пишет боту раньше владельца, но кода не знает
        fun start(id: Int, text: String) = """{"update_id":$id,"message":{"text":"$text","chat":{"id":$id,"type":"private","first_name":"Михаил"}}}"""
        starts = "[" + start(666, "/start") + "," + start(667, "/start ${code.dropLast(1)}x") + "]"
        compose.onNodeWithText("Найти чат").performScrollTo().performClick()
        seeText("Запуск бота пока не виден"); assertEquals("", app.config.value.chatId)
        starts = "[" + start(666, "/start") + "," + start(555, "/start $code") + "]"
        compose.onNodeWithText("Найти чат").performScrollTo().performClick()
        seeText("Сюда приходят сообщения")
        assertEquals("555", app.config.value.chatId)
        // Код одноразовый
        Pairing.check(app, JSONObject(start(666, "/start $code"))); assertNull(Pairing.found.value)
        compose.onNodeWithText("Проверить связь").performScrollTo().performClick()
        until { sent.size == 1 }
        tab("Главная")

        sms("до включения")
        compose.onNodeWithText("Выбрать").performClick()
        seeText("Что включить на этом телефоне"); shot("4-launch")
        compose.onNodeWithText("Включить пересылку").performClick()
        seeText("Пересылка включена")
        shot("4-main-on")
        sms("Привет <мир> & 😀")
        until { sent.size == 2 }
        assertEquals("<b>📩 SMS · +79001234567</b>\nПривет &lt;мир&gt; &amp; 😀", sent[1])

        // Сервер недоступен: сообщения ждут и потом уходят по порядку
        down = true
        sms("первое"); until { app.store.queued() == 1 && app.config.value.problem.isNotEmpty() }
        sms("второе"); until { app.store.queued() == 2 }
        shot("5-main-problem")
        down = false
        app.forwarder.retryNow()
        until { sent.size == 4 }
        assertTrue(sent[2].endsWith("первое")); assertTrue(sent[3].endsWith("второе"))
        until { app.store.queued() == 0 }
        assertEquals("", app.config.value.problem)
        assertTrue(app.store.recent().all { it.body.isEmpty() })

        app.config.update { it.copy(codes = Codes.SKIP) }
        sms("Ваш код 482913"); until { app.store.recent().first().status == Status.SKIPPED }
        runBlocking { app.forwarder.send() }
        assertEquals(4, sent.size)

        tab("Журнал")
        seeText("Отправлено"); shot("6-log")
        tab("Источники")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2)
        seeText("Найти приложение"); shot("7-apps")

        // Токен и настройки переживают перезапуск, на диске токен зашифрован
        assertEquals("123456789:" + "A".repeat(35), ConfigStore(app).value.token)
        assertFalse(app.getSharedPreferences("config", 0).getString("token", "")!!.contains("AAAA"))
    }

    @Test @Robo(shadows = [WorkingSms::class]) fun callsAndReplies() {
        shadowOf(app).grantPermissions(
            android.Manifest.permission.RECEIVE_SMS, android.Manifest.permission.SEND_SMS, android.Manifest.permission.READ_CALL_LOG,
            android.Manifest.permission.READ_PHONE_STATE, android.Manifest.permission.READ_CONTACTS,
        )
        org.robolectric.Robolectric.setupContentProvider(FakeCallLog::class.java, "call_log")
        val now = System.currentTimeMillis()
        app.config.update {
            it.copy(
                enabled = true, enabledSince = now - 60_000, calls = true, callsSince = now - 60_000, replies = true, repliesSince = now - 60_000,
                token = "1:x", chatId = "555", chatTitle = "Г", apiBase = server.url("/").toString().trimEnd('/'),
            )
        }
        runBlocking { Calls.collect(app); app.forwarder.send() }
        assertEquals(2, sent.size)
        assertTrue(sent[0], sent[0].startsWith("<b>📞 Пропущенный звонок · Анна, +79001234567</b>"))
        assertTrue(sent[1], sent[1].contains("Входящий звонок · Скрытый номер") && sent[1].contains("Разговор: 01:05"))
        // Повторный просмотр журнала ничего не дублирует
        runBlocking { assertFalse(Calls.collect(app)); app.forwarder.send() }
        assertEquals(2, sent.size)

        // Ответ на пропущенный звонок превращается в SMS
        fun reply(target: Int, from: Long = 555) = JSONObject("""{"update_id":9,"message":{"date":${System.currentTimeMillis() / 1000},"text":"Перезвоню","chat":{"id":555,"type":"private"},"from":{"id":$from},"reply_to_message":{"message_id":$target}}}""")
        val sms = shadowOf(app.getSystemService(android.telephony.SmsManager::class.java))
        runBlocking { Replies.handle(app, reply(101, from = 666)) }
        assertNull(sms.lastSentMultipartTextMessageParams)
        runBlocking { Replies.handle(app, reply(102)) }
        until { sent.size == 3 }
        assertNull(sms.lastSentMultipartTextMessageParams); assertTrue(sent[2], sent[2].contains("❌"))

        val job = app.forwarder.scope.launch { Replies.handle(app, reply(101)) }
        until { sms.lastSentMultipartTextMessageParams != null }
        val p = sms.lastSentMultipartTextMessageParams
        assertEquals("+79001234567", p.destinationAddress); assertEquals(listOf("Перезвоню"), p.parts.toList())
        assertEquals(3, sent.size)
        p.sentIntents.forEach { it.send(app, android.app.Activity.RESULT_OK, null) }
        until { sent.size == 4 }
        assertTrue(sent[3], sent[3].contains("✅ Анна, +79001234567"))
        until { job.isCompleted }
    }

    private fun tapKey(message: Int, data: String, from: Long = 555) = runBlocking {
        Replies.handle(app, JSONObject("""{"update_id":9,"callback_query":{"id":"q","from":{"id":$from},"data":"$data","message":{"message_id":$message,"chat":{"id":555,"type":"private"}}}}"""))
    }
    private fun pin(message: Int, digits: String) = digits.forEach { tapKey(message, "pin:$it") }

    @Test @Robo(shadows = [WorkingSms::class]) fun pinProtection() {
        shadowOf(app).grantPermissions(android.Manifest.permission.RECEIVE_SMS, android.Manifest.permission.SEND_SMS)
        app.config.update {
            it.copy(
                enabled = true, enabledSince = 1, replies = true, repliesSince = 1, token = "1:x", chatId = "555", phoneName = "Дача 2",
                codes = Codes.PIN, pin = Pin.make("4821"), apiBase = server.url("/").toString().trimEnd('/'),
            )
        }
        val modem = shadowOf(app.getSystemService(android.telephony.SmsManager::class.java))
        // Код подтверждения приходит без текста и открывается только по ПИН-коду
        sms("Ваш код 482913"); until { sent.size == 1 && app.store.queued() == 0 }
        assertTrue(sent[0], sent[0].contains("#Дача_2") && sent[0].contains("Текст скрыт") && !sent[0].contains("482913"))
        tapKey(101, "show", from = 666); assertTrue(edits.isEmpty())
        tapKey(101, "show"); pin(101, "4822")
        assertTrue(edits.last(), edits.last().contains("Осталось попыток: 4"))
        assertFalse(edits.any { "482913" in it })
        pin(101, "4821"); assertTrue(edits.last(), edits.last().contains("482913")); assertEquals(0, app.config.value.pinFails)
        tapKey(101, "hide"); assertTrue(edits.last().contains("Текст скрыт"))

        // Обычное SMS видно сразу, но ответ на него требует ПИН-кода
        sms("Привет"); until { sent.size == 2 && app.store.queued() == 0 }; assertTrue(sent[1].contains("Привет"))
        fun reply(text: String) = runBlocking {
            Replies.handle(app, JSONObject("""{"update_id":9,"message":{"date":${System.currentTimeMillis() / 1000},"text":"$text","chat":{"id":555,"type":"private"},"from":{"id":555},"reply_to_message":{"message_id":102}}}"""))
        }
        reply("Еду"); assertTrue(sent[2], sent[2].contains("Введите ПИН-код") && sent[2].contains("+79001234567"))
        assertNull(modem.lastSentMultipartTextMessageParams)
        pin(103, "48"); tapKey(103, "pin:b"); assertTrue(edits.last().endsWith("●")); pin(103, "821")
        until { modem.lastSentMultipartTextMessageParams != null }
        assertEquals(listOf("Еду"), modem.lastSentMultipartTextMessageParams.parts.toList())
        modem.lastSentMultipartTextMessageParams.sentIntents.forEach { it.send(app, android.app.Activity.RESULT_OK, null) }
        until { sent.size == 4 }; assertTrue(sent[3], sent[3].contains("✅"))
        assertEquals(listOf(103L), deleted.toList())

        // Пять ошибок подряд блокируют всё до разблокировки на телефоне, и перезапуск этого не отменяет
        tapKey(101, "show"); repeat(5) { pin(101, "0000") }
        assertTrue(app.config.value.pinLocked); assertTrue(ConfigStore(app).value.pinLocked)
        val before = edits.size
        pin(101, "4821"); tapKey(101, "show"); assertEquals(before, edits.size); assertFalse(edits.last().contains("482913"))
        modem.clearLastSentMultipartTextMessageParams()
        reply("Ещё"); assertTrue(sent.last(), sent.last().contains("Заблокировано")); assertNull(modem.lastSentMultipartTextMessageParams)
    }

    @Test @Robo(shadows = [WorkingSms::class]) fun serviceListens() {
        shadowOf(app).grantPermissions(android.Manifest.permission.RECEIVE_SMS, android.Manifest.permission.SEND_SMS)
        inbox = emptyList()
        app.config.update { it.copy(enabled = true, enabledSince = 1, replies = true, repliesSince = 1, token = "1:x", chatId = "555", phoneName = "Дача", apiBase = server.url("/").toString().trimEnd('/')) }
        app.store.remember("1/555", 7, Contact("+79001234567", -1, "Анна"))
        val modem = shadowOf(app.getSystemService(android.telephony.SmsManager::class.java))
        fun command(id: Int, text: String) = """{"update_id":$id,"message":{"date":${System.currentTimeMillis() / 1000},"text":"$text","chat":{"id":555,"type":"private"},"from":{"id":555},"reply_to_message":{"message_id":7}}}"""
        fun delivered(text: String) {
            until { modem.lastSentMultipartTextMessageParams?.parts?.toList() == listOf(text) }
            modem.lastSentMultipartTextMessageParams.sentIntents.forEach { it.send(app, android.app.Activity.RESULT_OK, null) }
        }
        val service = org.robolectric.Robolectric.buildService(LinkService::class.java).create()
        try {
            until { polls.contains(0L) && commands.contains("Дача") }
            inbox = listOf(command(40, "Один")); delivered("Один")
            until { polls.contains(41L) }
            assertFalse(polls.contains(-100L))

            // Появился второй телефон: Telegram отвечает «конфликт», и служба переходит к общему режиму
            clash = true; until { polls.contains(-100L) }
            modem.clearLastSentMultipartTextMessageParams()
            Replies.expectAnswer()
            inbox = listOf(command(40, "Один"), command(41, "Два")); delivered("Два")
            until { sent.size == 2 }
            Thread.sleep(1500); assertEquals(2, sent.size)

            app.config.update { it.copy(enabled = false) }
            until { !commands.contains("Дача") && commands.contains("Офис") }
            until { shadowOf(service.get()).isStoppedBySelf }
        } finally {
            service.destroy()
        }
    }

    /** Что бы ни прислал посторонний, приложение не делает ни одного запроса к Telegram и ничего не отправляет. */
    @Test @Robo(shadows = [WorkingSms::class]) fun silentToStrangers() {
        shadowOf(app).grantPermissions(android.Manifest.permission.SEND_SMS)
        app.config.update {
            it.copy(enabled = true, enabledSince = 1, replies = true, repliesSince = 1, token = "1:x", chatId = "555", codes = Codes.PIN, pin = Pin.make("4821"), apiBase = server.url("/").toString().trimEnd('/'))
        }
        app.store.remember("1/555", 7, Contact("+79001234567", -1, "Анна"))
        app.store.hide("1/555", 7, Hidden("📩 SMS · Анна", "Код 482913", System.currentTimeMillis()))
        val now = System.currentTimeMillis() / 1000
        val texts = listOf("привет", "/start", "/start abc", "/phone1", "/help", "4821", "")
        for (seat in listOf(Seat(), Seat(1, true, true), Seat(2, true, false))) for (text in texts) for (target in listOf("", ""","reply_to_message":{"message_id":7}""")) for (kind in listOf("message", "edited_message", "channel_post", "business_message")) {
            for ((from, chat) in listOf(
                """{"id":666}""" to """{"id":666,"type":"private"}""", """{"id":666}""" to """{"id":555,"type":"private"}""",
                """{"id":555}""" to """{"id":-100,"type":"supergroup"}""", """{"id":666}""" to """{"id":-100,"type":"group"}""",
                """{"id":555}""" to """{"id":555,"type":"channel"}""", "{}" to """{"id":555,"type":"private"}""",
            )) runBlocking { Replies.handle(app, JSONObject("""{"update_id":1,"$kind":{"date":$now,"text":"$text","from":$from,"chat":$chat$target}}"""), seat) }
        }
        runBlocking {
            for (data in listOf("show", "hide", "pin:4")) for ((from, chat) in listOf(666 to 666, 666 to 555, 555 to -100))
                Replies.handle(app, JSONObject("""{"update_id":1,"callback_query":{"id":"q","from":{"id":$from},"data":"$data","message":{"message_id":7,"chat":{"id":$chat}}}}"""))
            Replies.handle(app, JSONObject("""{"update_id":1,"my_chat_member":{"date":$now,"from":{"id":666},"chat":{"id":-5,"type":"group"}}}"""))
            Replies.handle(app, JSONObject("""{"update_id":1,"inline_query":{"id":"1","from":{"id":666},"query":"x"}}"""))
        }
        Thread.sleep(500); shadowOf(android.os.Looper.getMainLooper()).idle()
        assertEquals(0, requests.get()); assertEquals(0, app.store.recent().size)
        assertNull(shadowOf(app.getSystemService(android.telephony.SmsManager::class.java)).lastSentMultipartTextMessageParams)
        assertEquals(0, app.config.value.pinFails)
    }

    /** Номера сообщений у разных ботов совпадают: запись прежнего бота не должна отправить SMS не тому человеку. */
    @Test @Robo(shadows = [WorkingSms::class]) fun otherBotRecordsAreNotUsed() {
        shadowOf(app).grantPermissions(android.Manifest.permission.SEND_SMS)
        app.config.update { it.copy(enabled = true, enabledSince = 1, replies = true, repliesSince = 1, token = "2:y", chatId = "555", apiBase = server.url("/").toString().trimEnd('/')) }
        app.store.remember("1/555", 7, Contact("+79001234567", -1, "Анна"))
        runBlocking { Replies.handle(app, JSONObject("""{"update_id":1,"message":{"date":${System.currentTimeMillis() / 1000},"text":"Да","chat":{"id":555,"type":"private"},"from":{"id":555},"reply_to_message":{"message_id":7}}}""")) }
        until { sent.size == 1 }; assertTrue(sent[0], sent[0].contains("❌"))
        assertNull(shadowOf(app.getSystemService(android.telephony.SmsManager::class.java)).lastSentMultipartTextMessageParams)
    }

    @Test fun codeInTitleIsHiddenToo() {
        app.config.update { it.copy(enabled = true, enabledSince = 1, token = "1:x", chatId = "555", codes = Codes.PIN, pin = Pin.make("4821"), apiBase = server.url("/").toString().trimEnd('/')) }
        app.forwarder.submit(listOf(Incoming(null, System.currentTimeMillis(), "💬 Банк · Код 482913", "Никому не говорите", pkg = "b")))
        until { sent.size == 1 }; assertFalse(sent[0], sent[0].contains("482913")); assertTrue(sent[0].contains("Банк"))
    }

    @Test fun phonesShareBot() {
        commands = """[{"command":"help","description":"?"},{"command":"phone1","description":"Офис"}]"""
        app.config.update { it.copy(enabled = true, replies = true, token = "1:x", chatId = "555", phoneName = "Дача", apiBase = server.url("/").toString().trimEnd('/')) }
        val c = app.config.value
        val seat = runBlocking { Roster.join(app, Telegram.of(c), c) }
        assertEquals(Seat(2, shared = true, first = false), seat)
        assertTrue(commands, commands.contains("phone2") && commands.contains("Дача") && commands.contains("help") && commands.contains("Офис"))
        val saved = commands
        assertEquals(seat, runBlocking { Roster.join(app, Telegram.of(c), c, seat) }); assertEquals(saved, commands)
        runBlocking { Roster.remove(app, 1) }
        assertEquals(Seat(2, shared = false, first = true), runBlocking { Roster.join(app, Telegram.of(c), c, seat) })
        runBlocking { Roster.leave(app) }; assertTrue(commands, commands.contains("help") && !commands.contains("phone"))
    }

    @Test fun phoneEvents() {
        fun battery(level: Int, plugged: Int) = app.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra("level", level).putExtra("scale", 100).putExtra("plugged", plugged))
        app.config.update { it.copy(enabled = true, phone = true, beat = true, beatAt = 0, token = "1:x", chatId = "555", apiBase = server.url("/").toString().trimEnd('/')) }
        battery(80, 1); PhoneWatch.check(app)
        battery(79, 0); PhoneWatch.check(app); PhoneWatch.check(app)
        until { sent.size == 1 }; assertTrue(sent[0], sent[0].contains("Зарядка отключена") && sent[0].contains("79"))
        battery(14, 0); PhoneWatch.check(app); battery(13, 0); PhoneWatch.check(app)
        until { sent.size == 2 }; assertTrue(sent[1], sent[1].contains("Батарея садится"))
        PhoneWatch.beat(app); PhoneWatch.beat(app)
        until { sent.size == 3 }; assertTrue(sent[2], sent[2].contains("На связи"))
        until { app.store.queued() == 0 }; assertEquals(3, sent.size)
    }

    @Test @Robo(qualifiers = "ru-w400dp-h860dp-night-xhdpi") fun dark() = shot("8-dark")
}

/** В тестах на компьютере нет Android Keystore, поэтому ключ держим в памяти. */
class FakeKeystore : Provider("AndroidKeyStore", 1.0, "") {
    init { put("KeyStore.AndroidKeyStore", Store::class.java.name); put("KeyGenerator.AES", Gen::class.java.name) }
    companion object { val keys = HashMap<String, SecretKey>() }

    class Gen : KeyGeneratorSpi() {
        private var alias = ""
        override fun engineInit(r: SecureRandom?) = Unit
        override fun engineInit(s: Int, r: SecureRandom?) = Unit
        override fun engineInit(p: AlgorithmParameterSpec?, r: SecureRandom?) { alias = (p as android.security.keystore.KeyGenParameterSpec).keystoreAlias }
        override fun engineGenerateKey(): SecretKey =
            KeyGenerator.getInstance("AES", Security.getProviders("KeyGenerator.AES").first { it.name != "AndroidKeyStore" }).generateKey().also { keys[alias] = it }
    }
    class Store : KeyStoreSpi() {
        override fun engineGetKey(a: String, p: CharArray?): Key? = keys[a]
        override fun engineGetCertificateChain(a: String): Array<Certificate>? = null
        override fun engineGetCertificate(a: String): Certificate? = null
        override fun engineGetCreationDate(a: String) = Date()
        override fun engineSetKeyEntry(a: String, k: Key, p: CharArray?, c: Array<Certificate>?) = Unit
        override fun engineSetKeyEntry(a: String, k: ByteArray, c: Array<Certificate>?) = Unit
        override fun engineSetCertificateEntry(a: String, c: Certificate) = Unit
        override fun engineDeleteEntry(a: String) = Unit
        override fun engineAliases() = Collections.enumeration(keys.keys)
        override fun engineContainsAlias(a: String) = a in keys
        override fun engineSize() = keys.size
        override fun engineIsKeyEntry(a: String) = a in keys
        override fun engineIsCertificateEntry(a: String) = false
        override fun engineGetCertificateAlias(c: Certificate): String? = null
        override fun engineStore(s: OutputStream?, p: CharArray?) = Unit
        override fun engineLoad(s: InputStream?, p: CharArray?) = Unit
    }
}

class FakeCallLog : android.content.ContentProvider() {
    override fun onCreate() = true
    override fun query(u: android.net.Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): android.database.Cursor {
        return android.database.MatrixCursor(arrayOf("_id", "type", "date", "duration", "number", "name", "subscription_id")).apply {
            addRow(arrayOf<Any?>(1, 3, START, 0, "+79001234567", "Анна", ""))
            addRow(arrayOf<Any?>(2, 1, START + 1, 65, "-2", null, ""))
            addRow(arrayOf<Any?>(3, 2, START + 2, 10, "+79007654321", null, ""))
        }
    }
    override fun getType(u: android.net.Uri) = null
    override fun insert(u: android.net.Uri, v: android.content.ContentValues?) = null
    override fun delete(u: android.net.Uri, s: String?, a: Array<String>?) = 0
    override fun update(u: android.net.Uri, v: android.content.ContentValues?, s: String?, a: Array<String>?) = 0
    companion object { val START = System.currentTimeMillis() }
}

@org.robolectric.annotation.Implements(android.telephony.SmsManager::class)
class WorkingSms : org.robolectric.shadows.ShadowSmsManager() {
    @org.robolectric.annotation.Implementation
    fun divideMessage(text: String) = arrayListOf(text)
}
