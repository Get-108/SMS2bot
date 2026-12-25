package app.tobot.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.PowerManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.tobot.Calls
import app.tobot.MessengerListener
import app.tobot.StatusNotice
import app.tobot.has

/** Что уже разрешено. Перечитывается при каждом возвращении в приложение. */
data class Access(val sms: Boolean, val contacts: Boolean, val notifications: Boolean, val status: Boolean, val battery: Boolean, val calls: Boolean, val phone: Boolean, val send: Boolean) {
    companion object {
        fun of(c: Context) = Access(
            c.has(Manifest.permission.RECEIVE_SMS), c.has(Manifest.permission.READ_CONTACTS),
            MessengerListener.isAllowed(c), StatusNotice.allowed(c),
            c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName),
            Calls.allowed(c), c.has(Manifest.permission.READ_PHONE_STATE), c.has(Manifest.permission.SEND_SMS),
        )
    }
}

val LocalAccess = staticCompositionLocalOf<Pair<Access, (Array<String>) -> Unit>> { error("нет доступа") }

@Composable
fun rememberAccess() = LocalAccess.current

/** Живёт на верхнем уровне, чтобы ответ на запрос не потерялся при смене экрана. */
@Composable
fun watchAccess(): Pair<Access, (Array<String>) -> Unit> {
    val context = LocalContext.current
    val activity = LocalActivity.current
    var access by remember { mutableStateOf(Access.of(context)) }
    LifecycleResumeEffect(Unit) {
        access = Access.of(context)
        onPauseOrDispose { }
    }
        val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { answers ->
        access = Access.of(context)
        StatusNotice.refresh(context)
        // Система больше не показывает запрос: остаётся только экран настроек
        val refused = answers.filterValues { !it }.keys
        if (activity != null && refused.any { !ActivityCompat.shouldShowRequestPermissionRationale(activity, it) }) context.openAppInfo()
    }
    return access to { permissions -> ask.launch(permissions) }
}

fun Context.openAppInfo() =
    open(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))

fun Context.openListenerSettings() {
    val list = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    if (Build.VERSION.SDK_INT >= 30) open(
        Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(
            Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
            ComponentName(this, MessengerListener::class.java).flattenToString(),
        ), list,
    ) else open(list)
}

@SuppressLint("BatteryLife")
fun Context.openBatterySettings() = open(
    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.fromParts("package", packageName, null)),
    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
)

val CALL_PERMISSIONS = arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG)
