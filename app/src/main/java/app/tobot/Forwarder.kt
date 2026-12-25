package app.tobot

import android.app.Application
import android.content.Context
import android.text.format.DateUtils
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.ForegroundInfo
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class App : Application() {
    lateinit var config: ConfigStore
    lateinit var store: Store
    lateinit var forwarder: Forwarder

    override fun onCreate() {
        super.onCreate()
        config = ConfigStore(this)
        store = Store(this)
        forwarder = Forwarder(this, config, store)
    }
}

val Context.app get() = applicationContext as App

data class Incoming(
    /** Строка, по которой узнаём повтор; null, если проверка не нужна. */
    val identity: String?,
    val time: Long,
    val header: String,
    val body: String,
    val pkg: String = "",
    val address: String = "",
    val sub: Int = -1,
    /** Сообщение самого приложения: в нём не бывает кодов подтверждения. */
    val own: Boolean = false,
)

/** Принимает сообщения от источников, держит их в очереди и отправляет боту по порядку. */
class Forwarder(private val context: Context, private val config: ConfigStore, private val store: Store) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @OptIn(ExperimentalCoroutinesApi::class)
    private val intake = Dispatchers.IO.limitedParallelism(1)
    private val sending = Mutex()
    @Volatile private var notBefore = 0L

    val words = object : Words {
        override fun part(number: Int, total: Int) = context.getString(R.string.msg_part, number, total)
        override fun received(time: Long): String = context.getString(
            R.string.msg_received,
            DateUtils.formatDateTime(context, time, DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR),
        )
    }

    /** Сохраняет сообщения в порядке поступления и сразу пробует отправить. */
    fun submit(messages: List<Incoming>) {
        scope.launch { if (save(messages)) send() }
    }

    /** Возвращает true, если появилось что отправлять. */
    suspend fun save(messages: List<Incoming>): Boolean = withContext(intake) {
        var added = false
        for (m in messages) {
            val c = config.value
            val code = !m.own && c.codes != Codes.SEND && Text.looksLikeCode(Text.headerParts(m.header).first + "\n" + m.body)
            // Показать код по ПИН-коду можно только в личном чате; иначе безопаснее не пересылать
            val hidden = code && c.codes == Codes.PIN && c.pin.isNotEmpty() && c.privateChat
            val skip = code && !hidden
            val fresh = store.add(m.identity?.let(::hash), m.time, m.header, m.body, if (skip) Status.SKIPPED else Status.QUEUED, m.pkg, m.address, m.sub, hidden)
            if (fresh && !skip) added = true
        }
        // Страховка: если система остановит приложение посреди отправки, задание доведёт её до конца
        if (added) Jobs.sendNow(context)
        added
    }

    /** Отправляет всё, что есть в очереди. При неудаче планирует повтор. */
    suspend fun send() = sending.withLock {
        withContext(Dispatchers.IO) {
            var client: Pair<Config, Telegram>? = null
            while (true) {
                val c = config.value
                if (!c.enabled || !c.botReady || System.currentTimeMillis() < notBefore) break
                val entry = store.next() ?: break
                // Клиент пересоздаём только при смене настроек соединения
                val api = client?.takeIf { (old, _) -> old.token == c.token && old.apiBase == c.apiBase && old.proxy == c.proxy }?.second
                    ?: Telegram.of(c).also { client = c to it }
                val reply = deliver(api, c, entry)
                if (reply is Reply.Ok) {
                    store.sent(entry.id)
                    problem("")
                    continue
                }
                if (reply is Reply.Moved) {
                    config.update { it.copy(chatId = reply.chatId) }
                    continue
                }
                if (reply is Reply.Rejected) {
                    store.failed(entry.id, reply.message)
                    continue
                }
                store.attempt(entry.id, entry.attempts + 1, reply.errorText!!)
                problem(reply.errorText!!)
                val pause = (reply as? Reply.Retry)?.afterMs
                    ?: (30_000L shl entry.attempts.coerceAtMost(5)).coerceAtMost(900_000)
                // Короткая пауза, чтобы отправка и страховочное задание не делали две попытки подряд
                notBefore = System.currentTimeMillis() + ((reply as? Reply.Retry)?.afterMs ?: 3_000)
                Jobs.retry(context, pause)
                break
            }
        }
        StatusNotice.refresh(context)
    }

    /** Вызывается, когда пользователь изменил настройки или попросил повторить. */
    fun retryNow() {
        notBefore = 0
        scope.launch { send() }
    }

    private fun deliver(api: Telegram, c: Config, e: Entry): Reply {
        val chatId = c.chatId
        if (e.hidden) {
            val reply = api.send(chatId, Desk.hiddenText(context, e.header, c.tag, e.address), Desk.showButton(context))
            val id = reply.messageId
            if (id > 0) {
                store.hide(c.room, id, Hidden(e.header, e.body, e.time))
                store.remember(c.room, id, Contact(e.address, e.sub, Text.headerParts(e.header).first))
                Replies.expectAnswer()
            }
            return reply
        }
        val parts = Text.parts(e.header, e.body, e.time, System.currentTimeMillis(), words, c.tag)
        for (i in e.partsSent until parts.size) {
            val reply = api.send(chatId, parts[i])
            if (reply !is Reply.Ok) return reply
            store.partSent(e.id, i + 1)
            val id = reply.messageId
            if (e.address.isNotEmpty()) Replies.expectAnswer()
            // Запоминаем все свои сообщения: по ним телефон узнаёт, что ответ адресован ему
            if (id > 0) store.remember(c.room, id, Contact(e.address, e.sub, Text.headerParts(e.header).first))
        }
        return Reply.Ok(true)
    }

    private fun problem(text: String) = config.update { if (it.problem == text) it else it.copy(problem = text) }

    private fun hash(s: String) =
        MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }
}

object Jobs {
    fun sendNow(context: Context) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "send", ExistingWorkPolicy.APPEND_OR_REPLACE,
            OneTimeWorkRequestBuilder<SendWorker>().setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST).build(),
        )
    }

    /**
     * Повтор по времени и повтор при появлении сети. Первый не требует «проверенной» сети:
     * там, где серверы проверки Google недоступны, Android считает рабочую сеть неисправной.
     */
    fun retry(context: Context, delayMs: Long) {
        val wm = WorkManager.getInstance(context)
        wm.enqueueUniqueWork(
            "retry", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SendWorker>().setInitialDelay(delayMs, TimeUnit.MILLISECONDS).build(),
        )
        wm.enqueueUniqueWork(
            "online", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SendWorker>()
                .setInitialDelay(minOf(delayMs, 30_000), TimeUnit.MILLISECONDS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()).build(),
        )
    }

    /** Журнал вызовов иногда пополняется с опозданием, поэтому проверяем его ещё раз. */
    fun checkSoon(context: Context, delaySeconds: Long) {
        WorkManager.getInstance(context).enqueueUniqueWork(
            "check", ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<SendWorker>().setInitialDelay(delaySeconds, TimeUnit.SECONDS).addTag("check").build(),
        )
    }

    fun keepAlive(context: Context) {
        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            "periodic", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<SendWorker>(15, TimeUnit.MINUTES).addTag("periodic").build(),
        )
    }
}

class SendWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext.app
        if ("periodic" in tags) {
            app.store.prune()
            MessengerListener.ensureRunning(app)
            LinkService.start(app)
        }
        if ("periodic" in tags || "check" in tags) {
            Desk.of(app).hideOld()
            Replies.expectAnswer(0)
            Calls.collect(app)
            PhoneWatch.check(app)
            PhoneWatch.beat(app)
        }
        // В общей области: планируя повтор, отправка заменяет это задание и не должна прервать сама себя
        app.forwarder.scope.launch { app.forwarder.send() }.join()
        return Result.success()
    }

    // Нужно только на Android 11 и старше
    override suspend fun getForegroundInfo() =
        ForegroundInfo(StatusNotice.WORK_ID, StatusNotice.sending(applicationContext))
}
