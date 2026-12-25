package app.tobot.ui

import app.tobot.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.tobot.*
import app.tobot.Text as Words
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date

private fun day(context: Context, time: Long): String = when {
    time >= startOfDay() -> context.getString(R.string.today)
    time >= startOfDay(daysAgo = 1) -> context.getString(R.string.yesterday)
    else -> context.resources.configuration.locales[0].let { SimpleDateFormat(DateFormat.getBestDateTimePattern(it, "dMMMM"), it).format(Date(time)) }
}

@Composable
fun LogScreen() {
    val context = LocalContext.current
    val app = context.app
    val frame = LocalFrame.current
    val revision by app.store.revision.collectAsState()
    var entries by remember { mutableStateOf<List<Entry>?>(null) }
    LaunchedEffect(revision) { entries = withContext(Dispatchers.IO) { app.store.recent() } }
    var clearing by remember { mutableStateOf(false) }
    var dropping by remember { mutableStateOf(false) }
    val list = entries ?: return
    val waiting = list.count { it.status == Status.QUEUED }

    Box(Modifier.fillMaxSize(), Alignment.TopCenter) {
        LazyColumn(
            Modifier.widthIn(max = ReadingWidth).fillMaxSize(),
            contentPadding = PaddingValues(
                start = frame.side, end = frame.side, top = frame.insets.calculateTopPadding(), bottom = frame.insets.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item {
                PageTitle(stringResource(R.string.tab_log)) { if (list.size > waiting) TextButton({ clearing = true }) { Text(stringResource(R.string.clear)) } }
                Hint(
                    if (list.isEmpty()) stringResource(R.string.log_empty)
                    else stringResource(R.string.log_note), Modifier.padding(bottom = 8.dp),
                )
                if (waiting > 0) Card {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.queue_count, waiting), style = MaterialTheme.typography.titleMedium)
                        list.firstOrNull { it.status == Status.QUEUED && it.error.isNotEmpty() }?.let { Hint(Fault.text(context, it.error)) }
                        Buttons {
                            Button({ app.forwarder.retryNow() }) { Text(stringResource(R.string.send_now)) }
                            TextButton({ dropping = true }) { Text(stringResource(R.string.drop_queue)) }
                        }
                    }
                }
            }
            list.groupBy { day(context, it.time) }.forEach { (name, group) ->
                item(name) { Caption(name) }
                items(group, { it.id }) { LogRow(it) }
            }
        }
    }
    if (clearing) Confirm(stringResource(R.string.clear_title), stringResource(R.string.clear_text), stringResource(R.string.clear), { clearing = false }) { app.store.clearLog() }
    if (dropping) Confirm(stringResource(R.string.drop_title), stringResource(R.string.drop_text), stringResource(R.string.delete), { dropping = false }) {
        app.store.dropQueue(); StatusNotice.refresh(context)
    }
}

private fun glyph(header: String) = when (header.substringBefore(' ')) {
    "📩" -> R.drawable.ic_sms
    "📤" -> R.drawable.ic_reply
    "📞" -> R.drawable.ic_call
    "📱" -> R.drawable.ic_phone
    else -> null
}

@Composable
fun LogRow(e: Entry, modifier: Modifier = Modifier) {
    val (who, via) = Words.headerParts(e.header)
    val scheme = MaterialTheme.colorScheme
    Row(modifier.fillMaxWidth().padding(vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        SourceIcon(e.pkg, via, 40.dp, glyph = glyph(e.header))
        Column(Modifier.weight(1f)) {
            PersonName(who)
            val (text, color) = when (e.status) {
                Status.SENT -> stringResource(R.string.st_sent) to scheme.onSurfaceVariant
                Status.QUEUED -> stringResource(R.string.st_queued) to scheme.onSurface
                Status.FAILED -> stringResource(R.string.st_failed) to scheme.error
                Status.SKIPPED -> stringResource(R.string.st_skipped) to scheme.onSurfaceVariant
            }
            Text(if (e.header.startsWith("📤") && e.status == Status.SENT) stringResource(R.string.reply_log) else if (who == via) text else "${if (via == "SMS") stringResource(R.string.sms) else via} · $text", style = MaterialTheme.typography.bodySmall, color = color)
            if (e.status == Status.FAILED && e.error.isNotEmpty()) Text(Fault.text(LocalContext.current, e.error), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        Text(DateFormat.getTimeFormat(LocalContext.current).format(Date(e.time)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
    }
}
