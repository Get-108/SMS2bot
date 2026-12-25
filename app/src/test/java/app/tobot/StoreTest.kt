package app.tobot

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config as Robo

@RunWith(RobolectricTestRunner::class)
@Robo(application = android.app.Application::class, sdk = [34])
class StoreTest {
    @Test fun `очередь, повторы и стирание текста`() {
        val s = Store(ApplicationProvider.getApplicationContext())
        assertTrue(s.add("h", 1, "A", "раз", Status.QUEUED))
        assertFalse(s.add("h", 1, "A", "раз", Status.QUEUED))
        assertTrue(s.add(null, 2, "B", "два", Status.QUEUED))
        assertTrue(s.add(null, 3, "C", "секрет", Status.SKIPPED))
        assertEquals("раз", s.next()!!.body)
        s.sent(s.next()!!.id)
        assertEquals("два", s.next()!!.body)
        assertEquals(1, s.queued())
        assertEquals(listOf("", "два", ""), s.recent().map { it.body })
        s.clearLog()
        assertEquals(listOf("B"), s.recent().map { it.header })
    }

    @Test fun `очередь версии 1_0 сохраняется при обновлении`() {
        val c = ApplicationProvider.getApplicationContext<android.content.Context>()
        c.openOrCreateDatabase("messages.db", 0, null).use { db ->
            db.execSQL("CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, header TEXT NOT NULL, body TEXT NOT NULL, parts_sent INTEGER NOT NULL DEFAULT 0, attempts INTEGER NOT NULL DEFAULT 0, status INTEGER NOT NULL, error TEXT NOT NULL DEFAULT '')")
            db.execSQL("CREATE TABLE seen(hash TEXT PRIMARY KEY, time INTEGER NOT NULL)")
            db.execSQL("INSERT INTO messages(time, header, body, status) VALUES(1, 'A', 'ждёт', 0)")
            db.version = 1
        }
        val e = Store(c).next()!!
        assertEquals("ждёт", e.body); assertEquals("", e.pkg); assertEquals("", e.address); assertEquals(-1, e.sub)
        val s = Store(c); s.remember("5", 7, Contact("+7", 1, "Анна")); assertEquals(Contact("+7", 1, "Анна"), s.contact("5", 7)); assertNull(s.contact("6", 7))
    }
}
