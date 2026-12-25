package app.tobot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.ColorDrawable
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.security.Security
import org.robolectric.annotation.Config as Robo

/** Снимает все экраны на разных размерах, языках и шрифтах и ищет обрезанный текст. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Robo(sdk = [34])
class LayoutTest(private val name: String, private val qualifiers: String, private val font: Float) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases() = listOf(
            arrayOf("small-ru", "ru-w320dp-h533dp-port-xhdpi", 1f),
            arrayOf("small-big-font-ru", "ru-w320dp-h640dp-port-xhdpi", 1.6f),
            arrayOf("phone-ru", "ru-w411dp-h891dp-port-xhdpi", 1f),
            arrayOf("phone-night-ru", "ru-w411dp-h891dp-port-night-xhdpi", 1f),
            arrayOf("land-ru", "ru-w800dp-h360dp-land-xhdpi", 1f),
            arrayOf("fold-ru", "ru-w673dp-h841dp-port-xhdpi", 1f),
            arrayOf("tablet-ru", "ru-w1000dp-h720dp-land-xhdpi", 1f),
            arrayOf("phone-en", "en-w360dp-h740dp-port-xhdpi", 1f), arrayOf("small-de", "de-w320dp-h640dp-port-xhdpi", 1f),
            arrayOf("small-es", "es-w320dp-h640dp-port-xhdpi", 1f), arrayOf("small-it", "it-w320dp-h640dp-port-xhdpi", 1f),
            arrayOf("small-pl", "pl-w320dp-h640dp-port-xhdpi", 1f), arrayOf("phone-zh", "zh-rCN-w360dp-h740dp-port-xhdpi", 1f),
            arrayOf("phone-ko", "ko-w360dp-h740dp-port-xhdpi", 1f),
        )
    }

    @get:Rule val compose = createEmptyComposeRule()

    @Test fun screens() {
        Security.addProvider(FakeKeystore())
        RuntimeEnvironment.setQualifiers(qualifiers)
        RuntimeEnvironment.setFontScale(font)
        val app = ApplicationProvider.getApplicationContext<App>()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        val apps = listOf("com.whatsapp" to "WhatsApp", "ru.oneme.app" to "MAX", "com.vkontakte.android" to "ВКонтакте", "com.google.android.gm" to "Gmail", "com.example.mail" to "Почта", "com.example.bank" to "Банк")
        val colors = listOf(0xFF1FAF5A, 0xFF5B4BE0, 0xFF2787F5, 0xFFD94C3D, 0xFFE8833A, 0xFF44546A)
        apps.forEachIndexed { i, (pkg, label) ->
            shadowOf(app.packageManager).apply {
                installPackage(android.content.pm.PackageInfo().apply { packageName = pkg; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label } })
                val c = android.content.ComponentName(pkg, "$pkg.Main")
                addActivityIfNotPresent(c)
                addIntentFilterForActivity(c, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) })
                setApplicationIcon(pkg, ColorDrawable(colors[i].toInt()))
            }
        }
        // Неизвестная почтовая программа узнаётся по умению писать письма
        shadowOf(app.packageManager).addIntentFilterForActivity(android.content.ComponentName("com.example.mail", "com.example.mail.Main"),
            android.content.IntentFilter(android.content.Intent.ACTION_SENDTO).apply { addDataScheme("mailto"); addCategory(android.content.Intent.CATEGORY_DEFAULT) })
        assertEquals(AppKind.MAIL, AppKinds.of(app, "com.example.mail")); assertEquals(AppKind.OTHER, AppKinds.of(app, "com.example.bank"))
        var bad = listOf<String>()
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            s.onActivity { a ->
                assertEquals(qualifiers.take(2), a.resources.configuration.locales[0].language)
            }
            shot(s, "1-start")
            shadowOf(app).grantPermissions(android.Manifest.permission.RECEIVE_SMS, android.Manifest.permission.POST_NOTIFICATIONS)
            android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "${app.packageName}/${MessengerListener::class.java.name}")
            shadowOf(app.getSystemService(android.os.PowerManager::class.java)).setIgnoringBatteryOptimizations(app.packageName, true)
            app.config.update { it.copy(enabled = true, enabledSince = 1, calls = true, phone = true, beat = true, replies = true, codes = Codes.PIN, phoneName = "Дача", pin = Pin.make("4821"), token = "1:x", botName = "SMS2bot", botUsername = "my_sms_bot", chatId = "5", chatTitle = "Михаил", apps = mapOf("com.whatsapp" to 0L, "ru.oneme.app" to 0L, "com.vkontakte.android" to 0L)) }
            val now = System.currentTimeMillis()
            fun add(ago: Long, h: String, p: String, st: Status = Status.SENT) { app.store.add(null, now - ago * 60_000, h, "x", if (st == Status.SENT) Status.QUEUED else st, p); if (st == Status.SENT) app.store.sent(app.store.next()!!.id) }
            add(1600, "📩 SMS · +7 900 123-45-67", ""); add(1500, "💬 WhatsApp · Соседи — Константин Константинопольский", "com.whatsapp")
            add(12, "📤 SMS · ✅ Анна, +7 900 123-45-67", ""); add(11, "📱 Pixel 9 · Зарядка отключена", ""); add(10, "📞 Пропущенный звонок · Анна, +7 900 123-45-67", ""); add(9, "💬 ВКонтакте · Марина", "com.vkontakte.android"); add(6, "📩 SMS · Bank", "", Status.SKIPPED)
            add(4, "💬 MAX · Андрей", "ru.oneme.app"); add(1, "💬 WhatsApp · Семья — Анна", "com.whatsapp")
            s.recreate()
            shot(s, "2-home"); bad = bad + clipped("home")
            tab(1); shot(s, "3-sources"); bad = bad + clipped("sources")
            compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2); shot(s, "3-sources-more"); bad = bad + clipped("sources")
            tab(2); shot(s, "4-log"); bad = bad + clipped("log")
            Replies.phones.value = listOf(Phone(1, "Дача", true), Phone(2, "Офис", false))
            tab(3); shot(s, "5-bot"); bad = bad + clipped("bot")
            compose.onNodeWithText(app.getString(R.string.phones_note)).performScrollTo(); shot(s, "5-bot-more"); bad = bad + clipped("bot")
            app.config.update { it.copy(problem = Fault.OFFLINE.code()) }
            app.store.add(null, now, "📩 SMS · +7 900 123-45-67", "x", Status.QUEUED)
            tab(0); shot(s, "6-problem"); bad = bad + clipped("problem")
            app.config.update { it.copy(enabled = false, problem = "") }
            shot(s, "7-off"); bad = bad + clipped("off")
            compose.onNodeWithText(app.getString(R.string.turn_on)).performScrollTo().performClick()
            shot(s, "8-launch"); bad = bad + clipped("launch")
            compose.onNodeWithText(app.getString(R.string.pin_title)).performScrollTo()
            shot(s, "9-launch-more")
        }
        assertEquals("обрезанный текст", emptyList<String>(), bad.distinct())
    }

    private fun tab(i: Int) { compose.onAllNodes(SemanticsMatcher.expectValue(androidx.compose.ui.semantics.SemanticsProperties.Role, androidx.compose.ui.semantics.Role.Tab))[i].performClick(); shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(300); compose.waitForIdle() }

    /** Имена людей могут сокращаться многоточием, всё остальное обязано помещаться целиком. */
    private fun clipped(where: String) = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes().mapNotNull { n ->
            val out = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(out)
            out.firstOrNull()?.takeIf { broken(it) }?.layoutInput?.text?.text?.takeIf { "Константин" !in it }?.let { "$where: $it" }
        }

    private fun broken(r: TextLayoutResult): Boolean {
        val p = r.multiParagraph
        val text = r.layoutInput.text.text
        val splitWord = (0 until r.lineCount - 1).any { val e = r.getLineEnd(it); text[e - 1].isLetter() && text[e].isLetter() && text[e].code < 0x1100 }
        return p.didExceedMaxLines || (0 until r.lineCount).any { r.isLineEllipsized(it) || r.getLineRight(it) - r.getLineLeft(it) > r.size.width + 2 } || p.height > r.size.height + 2 || splitWord
    }

    private fun shot(s: ActivityScenario<MainActivity>, n: String) {
        shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(300); compose.waitForIdle()
        s.onActivity { a ->
            val v = a.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File("build/shots/$name").apply { mkdirs() }.resolve("$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
