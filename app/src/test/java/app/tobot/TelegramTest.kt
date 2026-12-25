package app.tobot

import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as Robo

@RunWith(RobolectricTestRunner::class)
@Robo(application = android.app.Application::class, sdk = [34])
class TelegramTest {
    private val server = MockWebServer()
    private fun api(proxy: ProxyConfig = ProxyConfig()) = Telegram("1:T", server.url("/").toString().trimEnd('/'), proxy)
    private fun answer(code: Int, body: String) = server.enqueue(MockResponse().setResponseCode(code).setBody(body))

    @After fun stop() = server.shutdown()

    @Test fun `отправка`() {
        answer(200, """{"ok":true,"result":{"message_id":1}}""")
        assertTrue(api().send("42", "<b>x</b>") is Reply.Ok)
        val r = server.takeRequest()
        assertEquals("/bot1:T/sendMessage", r.path)
        val sent = JSONObject(r.body.readUtf8())
        assertEquals("42", sent.getString("chat_id")); assertEquals("<b>x</b>", sent.getString("text"))
    }

    @Test fun `ошибки различаются`() {
        fun err(code: Int, d: String, extra: String = "") = answer(code, """{"ok":false,"error_code":$code,"description":"$d"$extra}""").let { api().send("1", "x") }
        assertEquals(7000L, (err(429, "Too Many Requests", ""","parameters":{"retry_after":7}""") as Reply.Retry).afterMs)
        assertTrue(err(401, "Unauthorized") is Reply.BadSetup)
        assertTrue(err(403, "Forbidden: bot was blocked by the user") is Reply.BadSetup)
        assertTrue(err(400, "Bad Request: chat not found") is Reply.BadSetup)
        assertTrue(err(400, "Bad Request: message is too long") is Reply.Rejected)
        assertTrue(err(502, "Bad Gateway") is Reply.Retry)
        assertEquals(Reply.Moved("-1005"), err(400, "upgraded", ""","parameters":{"migrate_to_chat_id":-1005}"""))
        answer(502, "<html>"); assertTrue(api().send("1", "x") is Reply.Retry)
        answer(200, "<html>"); assertTrue(api().send("1", "x") is Reply.BadSetup)
    }

    @Test fun `обрыв связи не выдаёт токен`() {
        val a = api(); server.shutdown()
        val r = a.send("1", "x") as Reply.Retry
        assertFalse(r.message.contains("1:T"))
    }

    @Test fun `HTTP-прокси с паролем`() {
        answer(407, ""); answer(200, """{"ok":true,"result":{}}""")
        val p = ProxyConfig(ProxyKind.HTTP, server.hostName, server.port, "u", "p")
        assertTrue(Telegram("1:T", "http://api.example.org", p).me() is Reply.Ok)
        assertNull(server.takeRequest().getHeader("Proxy-Authorization"))
        assertEquals("Basic dTpw", server.takeRequest().getHeader("Proxy-Authorization"))
    }
}
