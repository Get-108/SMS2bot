package app.tobot

import android.Manifest
import android.app.Notification
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract
import android.provider.Telephony
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telecom.TelecomManager
import android.telephony.TelephonyManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

class SmsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val app = context.app
        if (!app.config.value.run { enabled && sms }) return
        val parts = Telephony.Sms.Intents.getMessagesFromIntent(intent)?.filterNotNull().orEmpty()
        if (parts.isEmpty()) return
        // Длинное SMS приходит несколькими частями в одном событии
        val from = parts.first().displayOriginatingAddress ?: context.getString(R.string.unknown_number)
        val body = parts.joinToString("") { it.displayMessageBody ?: "" }
        val sim = simNumber(context, intent)
        val pending = goAsync()
        app.forwarder.scope.launch {
            try {
                val header = Text.smsHeader(contactName(context, from)?.let { "$it, $from" } ?: from, sim)
                // Время берём своё: часы оператора бывают неточными
                val sub = intent.getIntExtra("android.telephony.extra.SUBSCRIPTION_INDEX", intent.getIntExtra("subscription", -1))
                val added = app.forwarder.save(listOf(Incoming(null, System.currentTimeMillis(), header, body, address = from, sub = sub)))
                // На весь приём система даёт около 10 секунд; не успеем — отправит задание
                if (added) withTimeoutOrNull(8_000) { app.forwarder.send() }
            } finally {
                pending.finish()
            }
        }
    }

    private fun simNumber(context: Context, intent: Intent): Int? {
        val phone = context.getSystemService(TelephonyManager::class.java) ?: return null
        @Suppress("DEPRECATION")
        if (phone.phoneCount < 2) return null
        val slot = intent.getIntExtra("android.telephony.extra.SLOT_INDEX", intent.getIntExtra("slot", -1))
        return if (slot >= 0) slot + 1 else null
    }

}

/** Имя из контактов, если к ним есть доступ. */
fun contactName(context: Context, number: String): String? {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return null
        if (number.none { it.isDigit() } || number.any { it.isLetter() }) return null
        val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
        return runCatching {
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.app
        if (!app.config.value.enabled) return
        StatusNotice.refresh(context)
        MessengerListener.ensureRunning(context)
        LinkService.start(context)
        Jobs.keepAlive(context)
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) PhoneWatch.booted(context)
        Jobs.sendNow(context)
        // SIM-карты определяются не сразу после включения
        Jobs.checkSoon(context, 180)
    }
}

/** Читает уведомления выбранных приложений. Уведомления остальных приложений не разбираются вовсе. */
class MessengerListener : NotificationListenerService() {
    override fun onListenerConnected() {
        // Подбираем то, что пришло, пока служба не работала. Повторы отсеет очередь.
        runCatching { activeNotifications }.getOrNull()?.sortedBy { it.postTime }?.forEach(::handle)
        StatusNotice.refresh(this)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn?.let(::handle)
    }

    private fun handle(sbn: StatusBarNotification) {
        val config = app.config.value
        if (!config.enabled || sbn.packageName !in config.apps || sbn.packageName == packageName) return
        // О звонках уже сообщает отдельный источник
        if (config.calls && sbn.packageName == getSystemService(TelecomManager::class.java)?.defaultDialerPackage) return
        val mail = sbn.notification.category == Notification.CATEGORY_EMAIL || AppKinds.of(this, sbn.packageName) == AppKind.MAIL
        if (mail && sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) app.forwarder.scope.launch {
            // Обычно сводка повторяет отдельные письма. Но часть почтовых приложений показывает только её
            delay(2_000)
            val alone = runCatching { activeNotifications }.getOrNull().orEmpty()
                .none { it.groupKey == sbn.groupKey && it.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0 }
            if (alone) read(sbn, config, mail = true, summary = true)
        } else read(sbn, config, mail)
    }

    private fun read(sbn: StatusBarNotification, config: Config, mail: Boolean, summary: Boolean = false) {
        val label = appLabel(this, sbn.packageName)
        val found = runCatching { NotificationParser.parse(this, sbn, label, config, mail, summary) }.getOrDefault(emptyList())
        if (found.isNotEmpty()) app.forwarder.submit(found)
    }

    companion object {
        fun isAllowed(context: Context) =
            context.packageName in NotificationManagerCompat.getEnabledListenerPackages(context)

        /** Просит систему снова запустить службу, если она её остановила. */
        fun ensureRunning(context: Context) {
            if (isAllowed(context)) runCatching { requestRebind(ComponentName(context, MessengerListener::class.java)) }
        }
    }
}

fun appLabel(context: Context, pkg: String): String = runCatching {
    val pm = context.packageManager
    pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
}.getOrDefault(pkg)

object NotificationParser {
    private val technical = setOf(
        Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_PROGRESS,
        Notification.CATEGORY_SERVICE, Notification.CATEGORY_SYSTEM,
    )

    fun parse(context: Context, sbn: StatusBarNotification, app: String, config: Config, mail: Boolean = false, summary: Boolean = false): List<Incoming> {
        val n = sbn.notification
        val service = Notification.FLAG_ONGOING_EVENT or Notification.FLAG_FOREGROUND_SERVICE or
            if (summary) 0 else Notification.FLAG_GROUP_SUMMARY
        if (n.flags and service != 0 || n.category in technical) return emptyList()

        val since = maxOf(config.enabledSince, config.apps[sbn.packageName] ?: 0)
        val title = Text.cleanTitle(n.extras.text(Notification.EXTRA_TITLE))
        val style = NotificationCompat.MessagingStyle.extractMessagingStyleFromNotification(n)

        val found = if (style != null && style.messages.isNotEmpty()) {
            val chat = Text.cleanTitle(style.conversationTitle?.toString() ?: "")
            // Без отправителя записаны собственные ответы из шторки. Но если отправителя нет
            // ни у одного сообщения, приложение просто его не указывает.
            val sendersKnown = style.messages.any { it.person != null }
            val last = style.messages.last()
            style.messages.mapNotNull { m ->
                if (m.person == null && sendersKnown) return@mapNotNull null
                val isNew = m.timestamp >= since || (m === last && sbn.postTime >= since)
                val body = m.text?.toString()?.trim().orEmpty()
                if (!isNew || body.isEmpty()) return@mapNotNull null
                val sender = m.person?.name?.toString()?.trim().orEmpty().ifEmpty { title }
                Incoming(
                    listOf(sbn.packageName, sbn.user.hashCode(), chat.ifEmpty { title }, sender, m.timestamp, body).joinToString("\u0000"),
                    if (m.timestamp in since..System.currentTimeMillis()) m.timestamp else sbn.postTime,
                    Text.appHeader(app, chat, sender, mail), body, sbn.packageName,
                )
            }
        } else {
            if (sbn.postTime < since) return emptyList()
            val header = Text.appHeader(app, "", if (Text.isOnlyCount(title)) "" else title, mail)
            val short = n.extras.text(Notification.EXTRA_TEXT).takeUnless(Text::isOnlyCount).orEmpty()
            val long = n.extras.text(Notification.EXTRA_BIG_TEXT).takeUnless(Text::isOnlyCount).orEmpty()
            val box = if (!mail) "" else listOf(Notification.EXTRA_SUB_TEXT, Notification.EXTRA_SUMMARY_TEXT)
                .map { n.extras.text(it) }.firstOrNull { Regex("\\S+@\\S+\\.\\S+").matches(it) }.orEmpty()
            fun signed(body: String) = if (box.isEmpty()) body else body + "\n" + context.getString(R.string.mailbox, box)
            // Тема письма бывает только в короткой строке, а начало текста — только в длинной
            val body = if (mail && short.isNotEmpty() && short !in long) listOf(short, long).filter { it.isNotEmpty() }.joinToString("\n") else long.ifEmpty { short }
            if (body.isNotEmpty()) {
                // Обновление того же уведомления с тем же текстом и временем считаем повтором
                val identity = listOf(sbn.key, title, body, if (n.`when` > 0) n.`when` else sbn.postTime).joinToString("\u0000")
                listOf(Incoming(identity, sbn.postTime, header, signed(body), sbn.packageName))
            } else {
                // Список строк приложение дополняет с каждым новым сообщением, поэтому каждую строку учитываем отдельно
                n.extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES).orEmpty().map { it.toString().trim() }
                    .filter { it.isNotEmpty() && !Text.isOnlyCount(it) }.map { line ->
                        Incoming(listOf(sbn.packageName, sbn.user.hashCode(), "line", line).joinToString("\u0000"), sbn.postTime, header, signed(line), sbn.packageName)
                    }
            }
        }
        return found.filterNot { isLoop(it, title, style?.conversationTitle?.toString(), config, sbn.packageName, context) }
    }

    /** Уведомления Telegram о сообщениях нашего бота пересылать нельзя: получится бесконечный круг. */
    private fun isLoop(m: Incoming, title: String, chat: String?, c: Config, pkg: String, context: Context): Boolean {
        if (Text.isOwnForward(m.body)) return true
        if (pkg !in telegramApps && !appLabel(context, pkg).contains("gram", true)) return false
        val names = listOfNotNull(title, chat)
        return c.botName.isNotEmpty() && names.any { it == c.botName } ||
            m.header.endsWith(" — ${c.botName}") && c.botName.isNotEmpty()
    }

    private fun android.os.Bundle.text(key: String) = getCharSequence(key)?.toString()?.trim().orEmpty()

    private val telegramApps = setOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")
}
