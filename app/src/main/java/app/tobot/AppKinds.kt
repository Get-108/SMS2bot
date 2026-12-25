package app.tobot

import android.content.Context
import android.content.Intent
import android.net.Uri

enum class AppKind { CHAT, MAIL, OTHER }

object AppKinds {
    private val chats = setOf(
        "com.whatsapp", "com.whatsapp.w4b",
        "org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram",
        "ru.oneme.app", "com.vkontakte.android", "com.vk.im", "com.perm.kate_new_6", "ru.ok.android",
        "com.facebook.katana", "com.facebook.lite", "com.facebook.orca", "com.facebook.mlite",
        "com.instagram.android", "com.instagram.barcelona", "com.twitter.android", "com.linkedin.android",
        "com.viber.voip", "org.thoughtcrime.securesms", "com.discord", "com.skype.raider", "com.imo.android.imoim",
        "jp.naver.line.android", "com.tencent.mm", "com.kakao.talk", "com.snapchat.android", "ch.threema.app",
        "com.wire", "im.vector.app", "io.element.android.x", "com.Slack", "com.microsoft.teams",
        "com.google.android.apps.dynamite", "com.icq.mobile.client", "ru.mail.biz.messenger",
        "com.yandex.yamb", "com.beint.zangi", "com.briarproject.briar.android",
    )
    private val mails = setOf(
        "com.google.android.gm", "com.google.android.gm.lite", "ru.mail.mailapp", "com.my.mail", "com.vk.mail",
        "ch.protonmail.android", "ru.yandex.mail", "com.microsoft.office.outlook", "com.yahoo.mobile.client.android.mail",
        "com.samsung.android.email.provider", "com.android.email", "com.readdle.spark", "me.bluemail.mail",
        "com.fsck.k9", "net.thunderbird.android", "eu.faircode.email", "de.tutao.tutanota", "com.zoho.mail",
        "de.gmx.mobile.android.mail", "de.web.mobile.android.mail", "com.nhn.android.mail",
    )

    /** Почту узнаём и по списку, и по умению открывать ссылки mailto: так находятся любые почтовые приложения. */
    fun of(context: Context, pkg: String): AppKind = when {
        pkg in chats -> AppKind.CHAT
        pkg in mails || pkg in writers(context) -> AppKind.MAIL
        else -> AppKind.OTHER
    }

    private fun writers(context: Context): Set<String> = runCatching {
        context.packageManager.queryIntentActivities(Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:a@example.org")), 0)
            .map { it.activityInfo.packageName }.toSet()
    }.getOrDefault(emptySet())
}
