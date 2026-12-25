package app.tobot

import android.Manifest
import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.provider.CallLog
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.text.format.DateFormat
import android.text.format.DateUtils
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date

fun Context.has(permission: String) =
    ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED

/** Узнаёт, что звонок закончился. Подробности берутся из журнала вызовов. */
class CallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != TelephonyManager.ACTION_PHONE_STATE_CHANGED) return
        if (intent.getStringExtra(TelephonyManager.EXTRA_STATE) != TelephonyManager.EXTRA_STATE_IDLE) return
        val app = context.app
        if (!app.config.value.run { enabled && calls }) return
        Jobs.checkSoon(context, 20)
        val pending = goAsync()
        app.forwarder.scope.launch {
            try {
                // Запись появляется в журнале через мгновение после звонка
                delay(1_500)
                if (Calls.collect(app)) withTimeoutOrNull(6_000) { app.forwarder.send() }
            } finally {
                pending.finish()
            }
        }
    }
}

object Calls {
    fun allowed(context: Context) = context.has(Manifest.permission.READ_CALL_LOG) && context.has(Manifest.permission.READ_PHONE_STATE)

    /** Ставит в очередь звонки, о которых ещё не сообщали. Повторный вызов безвреден. */
    suspend fun collect(app: App): Boolean {
        val c = app.config.value
        if (!c.enabled || !c.calls || !allowed(app)) return false
        // Отметки о повторах хранятся неделю, поэтому дальше двух суток назад не смотрим
        val since = maxOf(c.enabledSince, c.callsSince, System.currentTimeMillis() - 2 * DateUtils.DAY_IN_MILLIS)
        val found = runCatching { read(app, since, c.outgoing) }.getOrDefault(emptyList())
        return found.isNotEmpty() && app.forwarder.save(found)
    }

    private fun read(context: Context, since: Long, outgoing: Boolean): List<Incoming> {
        val sims = Sims.list(context)
        return context.contentResolver.query(
            CallLog.Calls.CONTENT_URI, null, "${CallLog.Calls.DATE} >= ?", arrayOf(since.toString()), "${CallLog.Calls.DATE} ASC",
        )?.use { cur ->
            fun text(name: String) = cur.getColumnIndex(name).let { if (it >= 0) cur.getString(it).orEmpty() else "" }
            fun long(name: String) = cur.getColumnIndex(name).let { if (it >= 0) cur.getLong(it) else 0 }
            buildList {
                while (cur.moveToNext()) {
                    val type = long(CallLog.Calls.TYPE).toInt()
                    val kind = when (type) {
                        CallLog.Calls.INCOMING_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> R.string.call_in
                        CallLog.Calls.MISSED_TYPE -> R.string.call_missed
                        CallLog.Calls.REJECTED_TYPE -> R.string.call_rejected
                        CallLog.Calls.BLOCKED_TYPE -> R.string.call_blocked
                        CallLog.Calls.OUTGOING_TYPE -> if (outgoing) R.string.call_out else continue
                        else -> continue
                    }
                    val start = long(CallLog.Calls.DATE)
                    val seconds = long(CallLog.Calls.DURATION)
                    val number = text(CallLog.Calls.NUMBER).takeIf { it.length > 2 && !it.startsWith("-") }.orEmpty()
                    val name = text(CallLog.Calls.CACHED_NAME).ifEmpty { if (number.isEmpty()) "" else contactName(context, number).orEmpty() }
                    val who = listOf(name, number).filter { it.isNotEmpty() }.distinct().joinToString()
                        .ifEmpty { context.getString(R.string.hidden_number) }
                    val sim = text(CallLog.Calls.PHONE_ACCOUNT_ID).let { id -> sims.find { it.subscriptionId.toString() == id || Sims.icc(it) == id } }
                    val body = buildString {
                        append(context.getString(R.string.call_at, DateFormat.getTimeFormat(context).format(Date(start))))
                        if (seconds > 0) append('\n').append(context.getString(R.string.call_talk, DateUtils.formatElapsedTime(seconds)))
                        else if (type == CallLog.Calls.OUTGOING_TYPE) append('\n').append(context.getString(R.string.call_no_answer))
                    }
                    add(
                        Incoming(
                            "call\u0000${long(CallLog.Calls._ID)}\u0000$start", start + seconds * 1000,
                            Text.callHeader(context.getString(kind), who, sim?.takeIf { sims.size > 1 }?.let { it.simSlotIndex + 1 }),
                            body, address = number, sub = sim?.subscriptionId ?: -1, own = true,
                        )
                    )
                }
            }
        }.orEmpty()
    }
}

object Sims {
    @SuppressLint("MissingPermission")
    fun list(context: Context): List<SubscriptionInfo> =
        if (!context.has(Manifest.permission.READ_PHONE_STATE)) emptyList()
        else runCatching { context.getSystemService(SubscriptionManager::class.java).activeSubscriptionInfoList }.getOrNull().orEmpty()

    /** До Android 10 журнал вызовов называл SIM-карту её серийным номером. */
    fun icc(info: SubscriptionInfo): String? = @Suppress("DEPRECATION") runCatching { info.iccId }.getOrNull()?.ifEmpty { null }
}
