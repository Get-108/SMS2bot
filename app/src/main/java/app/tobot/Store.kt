package app.tobot

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.coroutines.flow.MutableStateFlow

enum class Status { QUEUED, SENT, FAILED, SKIPPED }

data class Entry(
    val id: Long,
    val time: Long,
    val header: String,
    /** Текст хранится только до отправки. */
    val body: String,
    val partsSent: Int,
    val attempts: Int,
    val status: Status,
    val error: String,
    /** Пакет приложения-источника; пусто у SMS и у записей версии 1.0. */
    val pkg: String,
    /** Номер, на который можно ответить SMS; пусто, если ответить некому. */
    val address: String,
    /** SIM-карта, через которую пришло сообщение, или -1. */
    val sub: Int,
    /** Текст показывать только после ввода ПИН-кода. */
    val hidden: Boolean,
)

/** Скрытый текст, который ждёт ПИН-кода. */
data class Hidden(val header: String, val body: String, val time: Long)

/** Кому отправить SMS, если владелец ответит на это сообщение в Telegram. */
data class Contact(val address: String, val sub: Int, val who: String)

/** Очередь на отправку, журнал и отметки об уже обработанных сообщениях. */
class Store(context: Context) : SQLiteOpenHelper(context, "messages.db", null, 5) {
    /** Меняется при каждом изменении журнала, чтобы экран обновлялся. */
    val revision = MutableStateFlow(0)

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE messages(id INTEGER PRIMARY KEY AUTOINCREMENT, time INTEGER NOT NULL, header TEXT NOT NULL, " +
                "body TEXT NOT NULL, parts_sent INTEGER NOT NULL DEFAULT 0, attempts INTEGER NOT NULL DEFAULT 0, " +
                "status INTEGER NOT NULL, error TEXT NOT NULL DEFAULT '', pkg TEXT NOT NULL DEFAULT '', address TEXT NOT NULL DEFAULT '', sub INTEGER NOT NULL DEFAULT -1, hidden INTEGER NOT NULL DEFAULT 0)"
        )
        db.execSQL("CREATE INDEX by_status ON messages(status, id)")
        createContacts(db)
        createHidden(db)
        db.execSQL("CREATE TABLE seen(hash TEXT PRIMARY KEY, time INTEGER NOT NULL)")
    }

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) db.execSQL("ALTER TABLE messages ADD COLUMN pkg TEXT NOT NULL DEFAULT ''")
        if (old < 3) {
            db.execSQL("ALTER TABLE messages ADD COLUMN address TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE messages ADD COLUMN sub INTEGER NOT NULL DEFAULT -1")
            createContacts(db)
        }
        // В сборке 4 записи не различали ботов: доверять им нельзя
        if (old == 4) {
            db.execSQL("DELETE FROM contacts")
            db.execSQL("DELETE FROM hidden")
        }
        if (old < 4) {
            db.execSQL("ALTER TABLE messages ADD COLUMN hidden INTEGER NOT NULL DEFAULT 0")
            createHidden(db)
        }
    }

    private fun createContacts(db: SQLiteDatabase) = db.execSQL(
        "CREATE TABLE contacts(chat TEXT NOT NULL, message INTEGER NOT NULL, address TEXT NOT NULL, sub INTEGER NOT NULL, " +
            "who TEXT NOT NULL, time INTEGER NOT NULL, PRIMARY KEY(chat, message))"
    )

    private fun createHidden(db: SQLiteDatabase) = db.execSQL(
        "CREATE TABLE hidden(chat TEXT NOT NULL, message INTEGER NOT NULL, header TEXT NOT NULL, body TEXT NOT NULL, " +
            "time INTEGER NOT NULL, shown INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(chat, message))"
    )

    /** Скрытые тексты лежат на телефоне сутки, в зашифрованном виде. */
    fun hide(chat: String, message: Long, h: Hidden) {
        writableDatabase.insertWithOnConflict("hidden", null, ContentValues().apply {
            put("chat", chat); put("message", message); put("header", h.header); put("body", Secret.seal(h.body)); put("time", h.time)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun hidden(chat: String, message: Long): Hidden? =
        readableDatabase.rawQuery(
            "SELECT header, body, time FROM hidden WHERE chat = ? AND message = ? AND time > ?",
            arrayOf(chat, message.toString(), (System.currentTimeMillis() - 86_400_000).toString()),
        ).use { if (it.moveToFirst()) Hidden(it.getString(0), Secret.open(it.getString(1)), it.getLong(2)) else null }

    fun markShown(chat: String, message: Long, at: Long) {
        writableDatabase.update("hidden", ContentValues().apply { put("shown", at) }, "chat = ? AND message = ?", arrayOf(chat, message.toString()))
    }

    /** Тексты, открытые раньше указанного времени: их пора снова скрыть. */
    fun shownBefore(time: Long): List<Pair<String, Long>> =
        readableDatabase.rawQuery("SELECT chat, message FROM hidden WHERE shown > 0 AND shown <= ?", arrayOf(time.toString()))
            .use { c -> buildList { while (c.moveToNext()) add(c.getString(0) to c.getLong(1)) } }

    /** Запоминает, о ком сообщение, отправленное в Telegram. */
    fun remember(chat: String, message: Long, contact: Contact) {
        writableDatabase.insertWithOnConflict("contacts", null, ContentValues().apply {
            put("chat", chat); put("message", message); put("address", contact.address)
            put("sub", contact.sub); put("who", contact.who); put("time", System.currentTimeMillis())
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun contact(chat: String, message: Long): Contact? =
        readableDatabase.rawQuery("SELECT address, sub, who FROM contacts WHERE chat = ? AND message = ?", arrayOf(chat, message.toString()))
            .use { if (it.moveToFirst()) Contact(it.getString(0), it.getInt(1), it.getString(2)) else null }

    /** Добавляет сообщение, если такое ещё не встречалось. Возвращает true, если добавлено. */
    fun add(hash: String?, time: Long, header: String, body: String, status: Status, pkg: String = "", address: String = "", sub: Int = -1, hidden: Boolean = false): Boolean {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (hash != null) {
                val row = db.insertWithOnConflict(
                    "seen", null,
                    ContentValues().apply { put("hash", hash); put("time", System.currentTimeMillis()) },
                    SQLiteDatabase.CONFLICT_IGNORE,
                )
                if (row == -1L) return false
            }
            db.insertOrThrow("messages", null, ContentValues().apply {
                put("time", time)
                put("header", header)
                put("pkg", pkg)
                put("address", address)
                put("sub", sub)
                put("hidden", if (hidden) 1 else 0)
                put("body", if (status == Status.QUEUED) body else "")
                put("status", status.ordinal)
            })
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        revision.value++
        return true
    }

    fun next(): Entry? = query("status = 0", "id ASC", 1).firstOrNull()

    fun queued(): Int = readableDatabase.rawQuery("SELECT COUNT(*) FROM messages WHERE status = 0", null)
        .use { it.moveToFirst(); it.getInt(0) }

    /** Сколько отправлено с указанного времени. */
    fun sentSince(time: Long): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM messages WHERE status = 1 AND time >= ?", arrayOf(time.toString()))
            .use { it.moveToFirst(); it.getInt(0) }

    fun recent(limit: Int = 300): List<Entry> = query(null, "id DESC", limit)

    fun partSent(id: Long, parts: Int) = change(id) { put("parts_sent", parts) }
    fun sent(id: Long) = change(id) { put("status", Status.SENT.ordinal); put("body", ""); put("error", "") }
    fun failed(id: Long, error: String) = change(id) { put("status", Status.FAILED.ordinal); put("body", ""); put("error", error) }
    fun attempt(id: Long, attempts: Int, error: String) = change(id) { put("attempts", attempts); put("error", error) }

    /** Очищает журнал; сообщения, ждущие отправки, остаются. */
    fun clearLog() {
        writableDatabase.delete("messages", "status != 0", null)
        revision.value++
    }

    fun dropQueue() {
        writableDatabase.delete("messages", "status = 0", null)
        revision.value++
    }

    fun prune() {
        val weekAgo = (System.currentTimeMillis() - 7 * 86_400_000L).toString()
        writableDatabase.delete("messages", "status != 0 AND time < ?", arrayOf(weekAgo))
        writableDatabase.delete("hidden", "time < ?", arrayOf((System.currentTimeMillis() - 2 * 86_400_000L).toString()))
        writableDatabase.delete("contacts", "time < ?", arrayOf((System.currentTimeMillis() - 30 * 86_400_000L).toString()))
        writableDatabase.delete("seen", "time < ?", arrayOf(weekAgo))
        revision.value++
    }

    private fun change(id: Long, fill: ContentValues.() -> Unit) {
        writableDatabase.update("messages", ContentValues().apply(fill), "id = ?", arrayOf(id.toString()))
        revision.value++
    }

    private fun query(where: String?, order: String, limit: Int): List<Entry> =
        readableDatabase.query("messages", null, where, null, null, null, order, limit.toString()).use { c ->
            buildList { while (c.moveToNext()) add(c.entry()) }
        }

    private fun Cursor.entry(): Entry {
        fun col(n: String) = getColumnIndexOrThrow(n)
        return Entry(
            getLong(col("id")), getLong(col("time")), getString(col("header")), getString(col("body")),
            getInt(col("parts_sent")), getInt(col("attempts")), Status.entries[getInt(col("status"))], getString(col("error")),
            getString(col("pkg")), getString(col("address")), getInt(col("sub")), getInt(col("hidden")) != 0,
        )
    }
}
