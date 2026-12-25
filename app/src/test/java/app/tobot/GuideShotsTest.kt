package app.tobot

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.drawable.BitmapDrawable
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.work.testing.WorkManagerTestInitHelper
import org.junit.Assume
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

/** Снимки экранов для инструкции. Запуск: GUIDE_SHOTS=1 ./gradlew testDebugUnitTest --tests '*GuideShotsTest*' */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Robo(sdk = [34])
class GuideShotsTest(private val lang: String, private val names: List<String>) {
    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun cases() = listOf(
            arrayOf("ru", listOf("Анна", "Михаил", "Семья", "Банк", "Дача")), arrayOf("en", listOf("Emma", "Daniel", "Family", "Bank", "Home")),
            arrayOf("de", listOf("Anna", "Lukas", "Familie", "Bank", "Büro")), arrayOf("es", listOf("Lucía", "Mateo", "Familia", "Banco", "Casa")),
            arrayOf("it", listOf("Giulia", "Marco", "Famiglia", "Banca", "Casa")), arrayOf("pl", listOf("Zofia", "Jakub", "Rodzina", "Bank", "Dom")),
            arrayOf("zh", listOf("小雨", "李明", "家人", "银行", "家里")), arrayOf("ko", listOf("지우", "민준", "가족", "은행", "집")),
        )
    }

    @get:Rule val compose = createEmptyComposeRule()

    private fun icon(letter: String, color: Long) = Bitmap.createBitmap(120, 120, Bitmap.Config.ARGB_8888).also { b ->
        Canvas(b).apply {
            drawColor(color.toInt())
            drawText(letter, 60f, 82f, Paint().apply { this.color = -1; textSize = 64f; textAlign = Paint.Align.CENTER; isFakeBoldText = true; isAntiAlias = true })
        }
    }

    @Test fun shots() {
        Assume.assumeTrue(System.getenv("GUIDE_SHOTS") != null)
        Security.addProvider(FakeKeystore())
        RuntimeEnvironment.setQualifiers((if (lang == "zh") "zh-rCN" else lang) + "-w380dp-h780dp-port-xhdpi")
        val app = ApplicationProvider.getApplicationContext<App>()
        WorkManagerTestInitHelper.initializeTestWorkManager(app)
        listOf(
            Triple("com.whatsapp", "WhatsApp", 0xFF1FAF5A), Triple("org.thoughtcrime.securesms", "Signal", 0xFF3A76F0), Triple("com.viber.voip", "Viber", 0xFF7360F2),
            Triple("com.google.android.gm", "Gmail", 0xFFD94C3D), Triple("ch.protonmail.android", "Proton Mail", 0xFF6D4AFF), Triple("com.example.bank.$lang", names[3], 0xFF44546A),
        ).forEach { (pkg, label, color) ->
            shadowOf(app.packageManager).apply {
                installPackage(android.content.pm.PackageInfo().apply { packageName = pkg; applicationInfo = android.content.pm.ApplicationInfo().apply { packageName = pkg; nonLocalizedLabel = label } })
                val c = android.content.ComponentName(pkg, "$pkg.Main")
                addActivityIfNotPresent(c)
                addIntentFilterForActivity(c, android.content.IntentFilter(android.content.Intent.ACTION_MAIN).apply { addCategory(android.content.Intent.CATEGORY_LAUNCHER) })
                setApplicationIcon(pkg, BitmapDrawable(app.resources, icon(label.take(1), color)))
            }
        }
        shadowOf(app).grantPermissions(
            android.Manifest.permission.RECEIVE_SMS, android.Manifest.permission.POST_NOTIFICATIONS, android.Manifest.permission.READ_CALL_LOG,
            android.Manifest.permission.READ_PHONE_STATE, android.Manifest.permission.READ_CONTACTS, android.Manifest.permission.SEND_SMS,
        )
        android.provider.Settings.Secure.putString(app.contentResolver, "enabled_notification_listeners", "${app.packageName}/${MessengerListener::class.java.name}")
        shadowOf(app.getSystemService(android.os.PowerManager::class.java)).setIgnoringBatteryOptimizations(app.packageName, true)
        ActivityScenario.launch(MainActivity::class.java).use { s ->
            tab(3); shot(s, "bot")
            app.config.update {
                it.copy(
                    enabled = true, enabledSince = 1, calls = true, phone = true, beat = true, replies = true, codes = Codes.PIN, phoneName = names[4], pin = Pin.make("4821"),
                    token = "1:x", botName = "SMS2bot", botUsername = "my_sms_bot", chatId = "5", chatTitle = names[1],
                    apps = mapOf("com.whatsapp" to 0L, "org.thoughtcrime.securesms" to 0L, "com.google.android.gm" to 0L),
                )
            }
            val now = System.currentTimeMillis()
            fun add(ago: Long, h: String, p: String) { app.store.add(null, now - ago * 60_000, h, "x", Status.QUEUED, p); app.store.sent(app.store.next()!!.id) }
            add(31, "📧 Gmail · ${names[1]}", "com.google.android.gm"); add(24, "📞 ${app.getString(R.string.call_missed)} · ${names[0]}", "")
            add(12, "📩 SMS · ${names[3]}", ""); add(5, "💬 Signal · ${names[0]}", "org.thoughtcrime.securesms"); add(1, "💬 WhatsApp · ${names[2]} — ${names[0]}", "com.whatsapp")
            s.recreate()
            tab(0); shot(s, "home")
            tab(1); compose.onNode(hasScrollToIndexAction()).performScrollToIndex(2); shot(s, "apps")
            app.config.update { it.copy(enabled = false) }
            tab(0); compose.onNodeWithText(app.getString(R.string.turn_on)).performScrollTo().performClick(); shot(s, "launch")
        }
    }

    private fun tab(i: Int) { compose.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))[i].performClick(); settle() }
    private fun settle() { shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(300); compose.waitForIdle() }
    private fun shot(s: ActivityScenario<MainActivity>, n: String) {
        settle()
        s.onActivity { a ->
            val v = a.window.decorView
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            v.draw(Canvas(b))
            File("build/guide/$lang").apply { mkdirs() }.resolve("$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
