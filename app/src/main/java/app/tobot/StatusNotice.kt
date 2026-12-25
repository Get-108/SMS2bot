package app.tobot

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat

/** Постоянное уведомление: владелец телефона всегда видит, что пересылка включена. */
object StatusNotice {
    private const val STATUS = "status"
    private const val PROBLEM = "problem"
    const val STATUS_ID = 1
    const val WORK_ID = 2
    private const val PROBLEM_ID = 3
    private const val LOCKED_ID = 4

    fun allowed(context: Context) = Build.VERSION.SDK_INT < 33 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun refresh(context: Context) {
        val nm = manager(context)
        val c = context.app.config.value
        if (!c.enabled) {
            nm.cancel(STATUS_ID)
            nm.cancel(PROBLEM_ID)
            return
        }
        if (!allowed(context)) return
        val waiting = context.app.store.queued()
        nm.notify(STATUS_ID, status(context))
        if (c.pinLocked) nm.notify(
            LOCKED_ID,
            base(context, PROBLEM).setOnlyAlertOnce(true).setContentTitle(context.getString(R.string.notice_locked))
                .setContentText(context.getString(R.string.pin_locked))
                .setStyle(NotificationCompat.BigTextStyle().bigText(context.getString(R.string.pin_locked))).build(),
        ) else nm.cancel(LOCKED_ID)
        if (c.problem.isEmpty() || waiting == 0) nm.cancel(PROBLEM_ID)
        else nm.notify(
            PROBLEM_ID,
            base(context, PROBLEM).setOnlyAlertOnce(true)
                .setContentTitle(context.getString(R.string.status_problem))
                .setContentText(Fault.text(context, c.problem))
                .setStyle(NotificationCompat.BigTextStyle().bigText(Fault.text(context, c.problem)))
                .build(),
        )
    }

    fun status(context: Context): Notification {
        manager(context)
        val waiting = context.app.store.queued()
        return base(context, STATUS).setOngoing(true).setShowWhen(false)
            .setContentTitle(context.getString(R.string.status_on))
            .setContentText(
                if (waiting > 0) context.getString(R.string.queue_count, waiting)
                else context.getString(R.string.notice_to, context.app.config.value.destination())
            ).build()
    }

    fun sending(context: Context): Notification {
        manager(context)
        return base(context, STATUS).setContentTitle(context.getString(R.string.notice_sending)).build()
    }

    private fun base(context: Context, channel: String) = NotificationCompat.Builder(context, channel)
        .setSmallIcon(R.drawable.ic_stat)
        .setColor(0xFF0B3B2E.toInt())
        .setContentIntent(
            PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        )

    private fun manager(context: Context): NotificationManager {
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(STATUS, context.getString(R.string.channel_status), NotificationManager.IMPORTANCE_LOW))
        nm.createNotificationChannel(NotificationChannel(PROBLEM, context.getString(R.string.channel_problem), NotificationManager.IMPORTANCE_DEFAULT))
        return nm
    }
}

fun Config.destination() = if (chatTitle.isNotEmpty()) chatTitle else "@$botUsername"
