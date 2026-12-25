package app.tobot.ui

import androidx.compose.ui.res.stringResource
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.annotation.DrawableRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import app.tobot.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Calendar
import java.util.concurrent.ConcurrentHashMap

/** Размеры окна, от которых зависит раскладка. */
data class Frame(val wide: Boolean, val side: Dp, val insets: PaddingValues)

val LocalFrame = staticCompositionLocalOf { Frame(false, 16.dp, PaddingValues()) }

/** Строки длиннее этого неудобно читать, поэтому на широких экранах содержимое не растягивается. */
val ReadingWidth = 640.dp

@Composable
fun PageTitle(text: String, action: @Composable () -> Unit = {}) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
    action()
}

@Composable
fun BackTitle(text: String, onBack: () -> Unit) = Row(
    Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
) {
    IconButton(onBack, Modifier.offset(x = (-12).dp)) { Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back)) }
    Text(text, Modifier.weight(1f).semantics { heading() }, style = MaterialTheme.typography.headlineSmall)
}

@Composable
fun ScrollPage(maxWidth: Dp = ReadingWidth, content: @Composable ColumnScope.() -> Unit) {
    val frame = LocalFrame.current
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(frame.insets), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(
            Modifier.widthIn(max = maxWidth).fillMaxWidth().padding(horizontal = frame.side).padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp), content = content,
        )
    }
}

@Composable
fun Card(content: @Composable ColumnScope.() -> Unit) = Surface(
    color = MaterialTheme.colorScheme.surfaceContainerLowest, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth(),
) { Column(content = content) }

@Composable
fun Caption(text: String, modifier: Modifier = Modifier) = Text(
    text, modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp).semantics { heading() }, style = MaterialTheme.typography.titleMedium,
)

@Composable
fun Hint(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
fun RowText(title: String, note: String?, modifier: Modifier = Modifier) = Column(modifier) {
    Text(title, style = MaterialTheme.typography.bodyLarge)
    if (!note.isNullOrEmpty()) Hint(note)
}

@Composable
fun SwitchRow(title: String, note: String?, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(checked, role = Role.Switch, onValueChange = onChange).padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    RowText(title, note, Modifier.weight(1f).padding(end = 16.dp))
    Switch(checked, null)
}

@Composable
fun LinkRow(title: String, note: String?, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(16.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    RowText(title, note, Modifier.weight(1f).padding(end = 12.dp))
    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
fun Line(start: Dp = 16.dp) = HorizontalDivider(Modifier.padding(start = start), color = MaterialTheme.colorScheme.outlineVariant)

/** Кнопки в ряд, а если не помещаются — друг под другом. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Buttons(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content() }

private val icons = ConcurrentHashMap<String, ImageBitmap>()

/** Значок источника: приложения или SMS (когда пакет не указан). */
@Composable
fun SourceIcon(pkg: String, label: String, size: Dp, @DrawableRes glyph: Int? = null) {
    val context = LocalContext.current
    var image by remember(pkg) { mutableStateOf(icons[pkg]) }
    LaunchedEffect(pkg) {
        if (image == null && pkg.isNotEmpty()) image = withContext(Dispatchers.IO) {
            runCatching { context.packageManager.getApplicationIcon(pkg).toBitmap(120, 120).asImageBitmap() }.getOrNull()?.also { icons[pkg] = it }
        }
    }
    val ready = image
    if (ready != null) Image(ready, null, Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)))
    else Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Pine), Alignment.Center) {
        if (glyph != null) Icon(painterResource(glyph), null, Modifier.size(size * 0.58f), tint = Lime)
        else Text(label.take(1).uppercase(), color = Lime, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun LogoMark(size: Dp) = Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.28f)).background(Pine), Alignment.Center) {
    Icon(painterResource(R.drawable.ic_logo), null, Modifier.size(size * 0.72f), tint = Lime)
}

/** Кружок с первой буквой получателя. */
@Composable
fun Initial(name: String, size: Dp) = Box(Modifier.size(size).clip(CircleShape).background(Pine), Alignment.Center) {
    val letter = name.trim().trimStart('@').firstOrNull { it.isLetterOrDigit() }
    if (letter != null) Text(letter.uppercase(), color = Lime, style = MaterialTheme.typography.titleMedium)
    else Icon(painterResource(R.drawable.ic_bot), null, Modifier.size(size * 0.55f), tint = Lime)
}

@Composable
fun PersonName(text: String, modifier: Modifier = Modifier) =
    Text(text, modifier, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)

@Composable
fun Confirm(title: String, text: String, button: String, onDismiss: () -> Unit, onConfirm: () -> Unit) = AlertDialog(
    onDismiss, title = { Text(title, style = MaterialTheme.typography.titleLarge) }, text = { Text(text) },
    confirmButton = { TextButton({ onDismiss(); onConfirm() }) { Text(button) } },
    dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
)

/** Полночь сегодня или столько-то дней назад. */
fun startOfDay(daysAgo: Int = 0): Long = Calendar.getInstance().apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    add(Calendar.DAY_OF_MONTH, -daysAgo)
}.timeInMillis

/** На некоторых прошивках нужного экрана настроек нет, поэтому запускаем бережно. */
fun Context.open(vararg intents: Intent) {
    if (intents.none { runCatching { startActivity(it) }.isSuccess }) {
        Toast.makeText(this, R.string.no_such_screen, Toast.LENGTH_LONG).show()
    }
}
