package app.tobot

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.telephony.SmsManager
import android.telephony.SubscriptionManager
import androidx.annotation.StringRes
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger
import kotlin.random.Random

/** Что делать с сообщением, которое пришло боту. */
sealed interface Order {
    data object Ignore : Order
    data object Status : Order
    data class Hint(@StringRes val text: Int) : Order
    data class Send(val contact: Contact, val number: String, val text: String) : Order
}

/** Место телефона среди тех, что делят одного бота. */
data class Seat(val slot: Int = 0, val shared: Boolean = false, val first: Boolean = true)

data class Outcome(val mark: String, val text: String) {
    companion object {
        const val YES = "✅"
        const val NO = "❌"
        const val UNKNOWN = "❔"
    }
}

object Replies {
    private const val TOO_OLD = 3_600_000L

    /** Почему ответы сейчас не принимаются; пусто, если всё в порядке. */
    val problem = MutableStateFlow("")

    /** Телефоны, которые слушают этого бота. */
    val phones = MutableStateFlow<List<Phone>>(emptyList())
    /** До этого времени владелец, скорее всего, ответит: проверяем бота чаще. */
    @Volatile var busyUntil = 0L
        private set
    val wake = Channel<Unit>(Channel.CONFLATED)

    fun expectAnswer(ms: Long = 600_000) {
        busyUntil = maxOf(busyUntil, System.currentTimeMillis() + ms)
        wake.trySend(Unit)
    }

    /**
     * Слушаемся только владельца: личный чат, и автор сообщения — тот самый аккаунт.
     * Номер берём из собственных записей, а не из текста: отправить SMS можно лишь тому, кто сам написал или позвонил.
     */
    fun decide(message: JSONObject, owner: String, since: Long, now: Long, seat: Seat = Seat(), find: (Long) -> Contact?): Order {
        val chat = message.optJSONObject("chat") ?: return Order.Ignore
        val from = message.optJSONObject("from") ?: return Order.Ignore
        if (chat.optString("type") != "private" || chat.optString("id") != owner || from.optString("id") != owner) return Order.Ignore
        val sentAt = message.optLong("date") * 1000
        if (sentAt < since / 1000 * 1000) return Order.Ignore
        val text = message.optString("text").trim()
        if (text.startsWith("/start")) return Order.Ignore
        Regex("/phone(\\d+)(@\\w+)?").matchEntire(text)?.let { return if (it.groupValues[1].toInt() == seat.slot) Order.Status else Order.Ignore }
        val target = message.optJSONObject("reply_to_message") 
            // Служебные события (закреплённое сообщение и подобные) приходят без текста, на них не отвечаем
            ?: return if (seat.first && text.isNotEmpty()) Order.Hint(R.string.hint_how) else Order.Ignore
        // Незнакомое сообщение при нескольких телефонах скорее всего прислал другой телефон
        val contact = find(target.optLong("message_id")) ?: return if (seat.shared) Order.Ignore else Order.Hint(R.string.hint_not_sms)
        if (contact.address.isEmpty()) return Order.Hint(R.string.hint_not_sms)
        val number = Text.dialable(contact.address) ?: return Order.Hint(R.string.hint_no_number)
        if (text.isEmpty()) return Order.Hint(R.string.hint_text_only)
        if (now - sentAt > TOO_OLD) return Order.Hint(R.string.hint_old)
        return Order.Send(contact, number, text)
    }

    suspend fun handle(app: App, update: JSONObject, seat: Seat = Seat()) {
        Pairing.check(app, update)
        val c = app.config.value
        if (!c.listening) return
        update.optJSONObject("callback_query")?.let { return Desk.of(app).tap(it) }
        val message = update.optJSONObject("message") ?: return
        when (val order = decide(message, c.chatId, maxOf(c.repliesSince, c.enabledSince), System.currentTimeMillis(), seat) { app.store.contact(c.room, it) }) {
            Order.Ignore -> Unit
            Order.Status -> PhoneWatch.reportStatus(app)
            is Order.Hint -> if (c.replies) report(app, Outcome(Outcome.NO, app.getString(order.text)), app.getString(R.string.st_failed))
            is Order.Send -> if (c.replies) {
                expectAnswer()
                if (c.pin.isEmpty()) launchSend(app, order) else Desk.of(app).ask(order)
            }
        }
    }

    /** Сеть может отвечать до минуты, и бот в это время не должен замирать. */
    fun launchSend(app: App, order: Order.Send) {
        app.forwarder.scope.launch { report(app, send(app, order.number, order.contact.sub, order.text), order.contact.who) }
    }

    private fun report(app: App, outcome: Outcome, who: String) =
        app.forwarder.submit(listOf(Incoming(null, System.currentTimeMillis(), Text.replyHeader(outcome.mark, who), outcome.text, own = true)))

    /** Отправляет SMS и ждёт, что скажет сеть. */
    suspend fun send(context: Context, number: String, sub: Int, text: String): Outcome {
        if (!context.has(Manifest.permission.SEND_SMS)) return Outcome(Outcome.NO, context.getString(R.string.sms_no_right))
        val card = if (sub >= 0) sub else SubscriptionManager.getDefaultSmsSubscriptionId()
        val manager = if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java).let { if (card >= 0) it.createForSubscriptionId(card) else it }
        else @Suppress("DEPRECATION") if (card >= 0) SmsManager.getSmsManagerForSubscriptionId(card) else SmsManager.getDefault()
        // На планшетах без модема Android бросает исключение уже здесь
        val parts = runCatching { manager.divideMessage(text) }.getOrNull()
            ?: return Outcome(Outcome.NO, context.getString(R.string.sms_failed, -1))
        if (parts.size > 10) return Outcome(Outcome.NO, context.getString(R.string.sms_long))

        val action = "app.tobot.SMS_SENT.${UUID.randomUUID()}"
        val left = AtomicInteger(parts.size)
        val result = CompletableDeferred<Int>()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, i: Intent) {
                if (resultCode != Activity.RESULT_OK) result.complete(resultCode)
                else if (left.decrementAndGet() == 0) result.complete(Activity.RESULT_OK)
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(action), ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            val sent = ArrayList(parts.indices.map {
                PendingIntent.getBroadcast(context, it, Intent(action).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_ONE_SHOT)
            })
            try {
                manager.sendMultipartTextMessage(number, null, parts, sent, null)
            } catch (e: RuntimeException) {
                return Outcome(Outcome.NO, context.getString(R.string.sms_failed, -1))
            }
            return when (val code = withTimeoutOrNull(60_000) { result.await() }) {
                null -> Outcome(Outcome.UNKNOWN, context.getString(R.string.sms_unknown))
                Activity.RESULT_OK -> Outcome(Outcome.YES, context.getString(R.string.sms_done))
                else -> Outcome(Outcome.NO, context.getString(R.string.sms_failed, code))
            }
        } finally {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }
}

/**
 * Работает, пока включены ответы на SMS или наблюдение за телефоном: ждёт сообщений боту
 * и сразу замечает изменения батареи и SIM-карт. Без них не запускается.
 */
class LinkService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val online = Channel<Unit>(Channel.CONFLATED)
    private val awake by lazy {
        getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "tobot:replies").apply { setReferenceCounted(false) }
    }
    private val changes = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            scope.launch { PhoneWatch.check(applicationContext) }
        }
    }
    private val network = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            online.trySend(Unit)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val type = if (Build.VERSION.SDK_INT >= 34) ServiceInfo.FOREGROUND_SERVICE_TYPE_REMOTE_MESSAGING else 0
        val started = runCatching { ServiceCompat.startForeground(this, StatusNotice.STATUS_ID, StatusNotice.status(this), type) }.isSuccess
        ContextCompat.registerReceiver(this, changes, IntentFilter(Intent.ACTION_BATTERY_CHANGED).apply {
            addAction("android.intent.action.SIM_STATE_CHANGED")
        }, ContextCompat.RECEIVER_EXPORTED)
        getSystemService(ConnectivityManager::class.java).registerDefaultNetworkCallback(network)
        if (!started) return stopSelf()
        scope.launch {
            app.config.flow.map { it.needsService }.distinctUntilChanged().collectLatest { needed ->
                if (needed) return@collectLatest
                withContext(NonCancellable) { withTimeoutOrNull(5_000) { Roster.leave(app) } }
                ServiceCompat.stopForeground(this@LinkService, if (app.config.value.enabled) ServiceCompat.STOP_FOREGROUND_DETACH else ServiceCompat.STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        scope.launch {
            app.config.flow.map { listOf(it.listening, it.token, it.apiBase, it.proxy, it.chatId, it.phoneName) }.distinctUntilChanged().collectLatest {
                Replies.problem.value = ""
                val c = app.config.value
                if (c.listening) listen(c)
            }
        }
    }

    private suspend fun listen(c: Config) {
        val api = Telegram.of(c)
        val memory = getSharedPreferences("inbox", MODE_PRIVATE)
        val bot = c.token.substringBefore(':')
        // Номера обновлений Telegram меняет, если неделю ничего не приходило
        if (System.currentTimeMillis() - memory.getLong("time$bot", 0) > 6 * 86_400_000L) memory.edit().remove("offset$bot").apply()
        var seat = Roster.join(app, api, c)
        var joinedAt = System.currentTimeMillis()
        var failures = 0
        while (true) {
            if (System.currentTimeMillis() - joinedAt > 1_800_000) {
                seat = Roster.join(app, api, c, seat)
                joinedAt = System.currentTimeMillis()
            }
            // Один телефон ждёт ответа на открытом соединении. Несколько телефонов так не могут: Telegram обслуживает
            // только одного. Поэтому они заглядывают ненадолго и берут последние 100 событий, ничего не удаляя для остальных.
            val reply = if (seat.shared) api.updates(-100, 0) else api.updates(memory.getLong("offset$bot", 0), 50)
            // Пока телефон спит, процессор может остановиться между ответом и новым запросом
            awake.acquire(90_000)
            if (reply is Reply.Ok) {
                failures = 0
                Replies.problem.value = ""
                val updates = reply.result as? JSONArray ?: JSONArray()
                for (i in 0 until updates.length()) {
                    val update = updates.getJSONObject(i)
                    val id = update.getLong("update_id")
                    if (id < memory.getLong("offset$bot", 0)) continue
                    // Сначала запоминаем, потом выполняем: при сбое SMS лучше не уйдёт, чем уйдёт дважды
                    memory.edit().putLong("offset$bot", id + 1).putLong("time$bot", System.currentTimeMillis()).commit()
                    runCatching { Replies.handle(app, update, seat) }.onFailure { if (it is CancellationException) throw it }
                }
                if (!seat.shared) {
                    awake.acquire(5_000)
                    continue
                }
                val busy = System.currentTimeMillis() < Replies.busyUntil
                val charging = PhoneWatch.charging(this)
                if (busy || charging) awake.acquire(30_000) else awake.release()
                pause(if (busy) 1_000L else if (charging) 5_000L else 30_000L, Replies.wake)
                continue
            }
            failures++
            if (reply.errorText == Fault.BUSY.code()) {
                // Рядом появился ещё один телефон или бота занимает другая программа
                if (!seat.shared) {
                    seat = Roster.join(app, api, c, seat)
                    joinedAt = System.currentTimeMillis()
                }
                if (failures >= if (seat.shared) 15 else 3) Replies.problem.value = Fault.POLL_BUSY.code()
                // Случайная пауза, чтобы телефоны не сталкивались раз за разом
                pause(Random.nextLong(400, 2_500) + if (failures > 15) 60_000 else 0, null)
                continue
            }
            if (failures >= 3) Replies.problem.value = reply.errorText.orEmpty()
            awake.release()
            while (online.tryReceive().isSuccess) Unit
            // Ждём, но появление сети прерывает ожидание
            pause((reply as? Reply.Retry)?.afterMs ?: (5_000L shl (failures - 1).coerceAtMost(6)).coerceAtMost(300_000), online)
        }
    }

    private suspend fun pause(ms: Long, signal: Channel<Unit>?) {
        if (signal == null) delay(ms) else withTimeoutOrNull(ms) { signal.receive() }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_STICKY

    override fun onDestroy() {
        scope.cancel()
        runCatching { unregisterReceiver(changes) }
        runCatching { getSystemService(ConnectivityManager::class.java).unregisterNetworkCallback(network) }
        if (awake.isHeld) awake.release()
        super.onDestroy()
    }

    companion object {
        /** Запускает службу, если она нужна. Останавливается она сама, когда становится не нужна. */
        fun start(context: Context) {
            if (!context.app.config.value.needsService) return
            // Из фона Android разрешает запуск не всегда; тогда попробует следующая проверка
            runCatching { ContextCompat.startForegroundService(context, Intent(context, LinkService::class.java)) }
        }
    }
}
