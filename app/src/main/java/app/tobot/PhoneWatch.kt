package app.tobot

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.SystemClock
import android.provider.Settings
import java.time.LocalDate
import java.time.LocalTime

/** Состояние телефона: батарея, зарядка, перезагрузка, SIM-карты и ежедневный сигнал. */
object PhoneWatch {
    private const val LOW = 15
    private const val LOW_RESET = 25

    private fun memory(context: Context) = context.getSharedPreferences("watch", Context.MODE_PRIVATE)

    data class Battery(val level: Int, val plugged: Boolean)

    private fun battery(context: Context): Battery? {
        val i = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        return if (level < 0) null else Battery(level * 100 / scale, i.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0)
    }

    fun charging(context: Context) = battery(context)?.plugged == true

    /** Имя, которое дал пользователь, а если его нет — название модели. */
    fun device(context: Context) =
        Settings.Global.getString(context.contentResolver, Settings.Global.DEVICE_NAME)?.takeIf { it.isNotBlank() } ?: Build.MODEL

    private fun report(context: Context, event: Int, body: String) = context.app.forwarder.submit(
        listOf(Incoming(null, System.currentTimeMillis(), Text.phoneHeader(if (context.app.config.value.tag.isEmpty()) device(context) else context.getString(R.string.phone), context.getString(event)), body, own = true))
    )

    /** Забывает прежнее состояние: после включения сообщаем только о новых изменениях. */
    fun reset(context: Context) =
        memory(context).edit().remove("plugged").remove("low").remove("sims").remove("newSims").apply()

    /** Сравнивает состояние с прошлым разом. Вызывать можно сколько угодно часто. */
    @Synchronized
    fun check(context: Context) {
        val c = context.app.config.value
        val m = memory(context)
        if (!c.enabled || !c.phone) {
            if (m.contains("plugged") || m.contains("sims")) reset(context)
            return
        }
        battery(context)?.let { b ->
            val charge = context.getString(R.string.charge, b.level)
            if (m.contains("plugged")) {
                if (m.getBoolean("plugged", false) != b.plugged) report(context, if (b.plugged) R.string.ev_plugged else R.string.ev_unplugged, charge)
                if (!b.plugged && b.level <= LOW && !m.getBoolean("low", false)) report(context, R.string.ev_low, charge)
            }
            val low = if (b.plugged || b.level >= LOW_RESET) false else b.level <= LOW || m.getBoolean("low", false)
            if (m.getBoolean("low", false) != low || !m.contains("plugged") || m.getBoolean("plugged", false) != b.plugged) {
                m.edit().putBoolean("plugged", b.plugged).putBoolean("low", low).apply()
            }
        }
        checkSims(context)
    }

    private fun checkSims(context: Context) {
        val m = memory(context)
        val airplane = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) != 0
        // В авиарежиме и сразу после включения список SIM-карт ненадёжен
        if (!context.has(android.Manifest.permission.READ_PHONE_STATE) || airplane || SystemClock.elapsedRealtime() < 120_000) return
        val sims = Sims.list(context).sortedBy { it.simSlotIndex }
        val now = sims.joinToString(";") { "${it.simSlotIndex}:${it.subscriptionId}" }
        val before = m.getString("sims", null)
        when {
            before == null -> m.edit().putString("sims", now).apply()
            before == now -> if (m.contains("newSims")) m.edit().remove("newSims").apply()
            // Карта может пропасть на мгновение, поэтому ждём второй проверки
            m.getString("newSims", null) != now -> {
                m.edit().putString("newSims", now).putLong("newSimsAt", System.currentTimeMillis()).apply()
                Jobs.checkSoon(context, 60)
            }
            System.currentTimeMillis() - m.getLong("newSimsAt", 0) >= 30_000 -> {
                m.edit().putString("sims", now).remove("newSims").apply()
                report(
                    context, R.string.ev_sim,
                    if (sims.isEmpty()) context.getString(R.string.ev_sim_none)
                    else sims.joinToString("\n") { "SIM ${it.simSlotIndex + 1}: ${it.carrierName ?: it.displayName}" },
                )
            }
        }
    }

    fun booted(context: Context) {
        if (!context.app.config.value.run { enabled && phone }) return
        report(context, R.string.ev_boot, battery(context)?.let { context.getString(R.string.charge, it.level) }.orEmpty())
    }

    /** Время уже прошло — первый сигнал придёт завтра. */
    fun beatSet(context: Context, at: Int) = memory(context).edit()
        .putString("beat", if (LocalTime.now().toSecondOfDay() / 60 >= at) LocalDate.now().toString() else "").apply()

    @Synchronized
    fun beat(context: Context) {
        val app = context.app
        val c = app.config.value
        val today = LocalDate.now().toString()
        if (!c.enabled || !c.beat || LocalTime.now().toSecondOfDay() / 60 < c.beatAt || memory(context).getString("beat", "") == today) return
        memory(context).edit().putString("beat", today).apply()
        reportStatus(context)
    }

    /** Полный отчёт о телефоне: раз в сутки или по команде из меню бота. */
    fun reportStatus(context: Context) {
        val app = context.app
        val c = app.config.value
        report(context, R.string.ev_beat, buildList {
            battery(context)?.let { add(context.getString(R.string.charge, it.level) + if (it.plugged) ", " + context.getString(R.string.charging) else "") }
            add(context.getString(R.string.day_sent, app.store.sentSince(System.currentTimeMillis() - 86_400_000)))
            app.store.queued().takeIf { it > 0 }?.let { add(context.getString(R.string.queue_count, it)) }
            if (c.sms && !context.has(android.Manifest.permission.RECEIVE_SMS)) add("⚠️ " + context.getString(R.string.sms_denied))
            if (c.calls && !Calls.allowed(context)) add("⚠️ " + context.getString(R.string.calls_denied))
            if (c.apps.isNotEmpty() && !MessengerListener.isAllowed(context)) add("⚠️ " + context.getString(R.string.listener_denied))
        }.joinToString("\n"))
    }
}
