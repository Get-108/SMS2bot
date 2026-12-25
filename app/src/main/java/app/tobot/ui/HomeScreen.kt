package app.tobot.ui

import app.tobot.R
import androidx.compose.ui.res.stringResource
import android.Manifest
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.tobot.*

private class Step(val title: String, val note: String, val button: String, val done: Boolean, val restricted: Boolean = false, val act: () -> Unit)

@Composable
fun HomeScreen(go: (Page) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val config by app.config.flow.collectAsState()
    val revision by app.store.revision.collectAsState()
    val waiting = remember(revision) { app.store.queued() }
    val today = remember(revision) { app.store.sentSince(startOfDay()) }
    val recent = remember(revision) { app.store.recent(5) }
    val (access, request) = rememberAccess()

    // Разрешения просим только после того, как владелец выбрал, что включить
    val chosen = config.enabledSince > 0 && config.hasSource
    val steps = buildList {
        add(Step(stringResource(R.string.step_bot), stringResource(R.string.step_bot_note), stringResource(R.string.step_bot_button), config.botReady) { go(Page.BOT) })
        add(Step(stringResource(R.string.step_sources), stringResource(R.string.step_sources_note), stringResource(R.string.step_sources_button), chosen) { go(Page.LAUNCH) })
        if (chosen && config.sms) add(
            Step(stringResource(R.string.step_sms), stringResource(R.string.step_sms_note), stringResource(R.string.allow), access.sms, Build.VERSION.SDK_INT >= 35) { request(arrayOf(Manifest.permission.RECEIVE_SMS)) }
        )
        if (chosen && config.calls) add(
            Step(stringResource(R.string.step_calls), stringResource(R.string.step_calls_note), stringResource(R.string.allow), access.calls, Build.VERSION.SDK_INT >= 35) { request(CALL_PERMISSIONS) }
        )
        if (chosen && config.apps.isNotEmpty()) add(
            Step(
                stringResource(R.string.step_listener), stringResource(R.string.step_listener_note),
                stringResource(R.string.open_settings), access.notifications, Build.VERSION.SDK_INT >= 33,
            ) { context.openListenerSettings() }
        )
    }
    val ready = steps.all { it.done }
    val works = config.botReady && (config.sms && access.sms || config.calls && access.calls || config.phone || config.beat || config.apps.isNotEmpty() && access.notifications)

    // Включение всегда идёт через экран выбора, а пауза — одним нажатием
    fun turn(on: Boolean) {
        if (on) return go(Page.LAUNCH)
        app.config.update { it.copy(enabled = false) }
        StatusNotice.refresh(context)
    }

    val status = @Composable {
        if (config.enabled || chosen && config.botReady) StatusCard(config, works, waiting, today, ::turn, { app.forwarder.retryNow() }, go)
        if (config.pinLocked) Card { PinLocked() }
        if (!ready) Setup(if (chosen) steps.filter { !it.done } else steps, first = !chosen)
        if (works && !access.battery) Card {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                RowText(stringResource(R.string.battery_title), stringResource(R.string.battery_note))
                FilledTonalButton({ context.openBatterySettings() }) { Text(stringResource(R.string.battery_button)) }
            }
        }
    }
    val messages = @Composable {
        Card {
            Text(stringResource(R.string.recent), Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
            if (recent.isEmpty()) Hint(stringResource(R.string.recent_empty), Modifier.padding(16.dp, 4.dp, 16.dp, 20.dp))
            else {
                recent.forEach { LogRow(it, Modifier.padding(horizontal = 16.dp)) }
                TextButton({ go(Page.LOG) }, Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) { Text(stringResource(R.string.all_log)) }
            }
        }
    }

    ScrollPage(maxWidth = if (LocalFrame.current.wide) 1040.dp else ReadingWidth) {
        Row(
            Modifier.heightIn(min = 56.dp).padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            LogoMark(36.dp)
            Column {
                Text(stringResource(R.string.app_name), style = MaterialTheme.typography.headlineSmall)
                if (config.phoneName.isNotEmpty()) Hint(config.phoneName)
            }
        }
        val showMessages = works || recent.isNotEmpty()
        if (LocalFrame.current.wide && showMessages) Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1.1f), verticalArrangement = Arrangement.spacedBy(12.dp)) { status() }
            Column(Modifier.weight(1f)) { messages() }
        } else {
            status()
            if (showMessages) messages()
        }
    }
}

@Composable
private fun StatusCard(c: Config, works: Boolean, waiting: Int, today: Int, turn: (Boolean) -> Unit, retry: () -> Unit, go: (Page) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val problem = c.enabled && (!works || c.problem.isNotEmpty() && waiting > 0)
    val back by animateColorAsState(
        when { problem -> scheme.errorContainer; c.enabled -> scheme.primaryContainer; else -> scheme.surfaceContainerLowest }, label = "back",
    )
    val ink = when { problem -> scheme.onErrorContainer; c.enabled -> scheme.onPrimaryContainer; else -> scheme.onSurface }
    Surface(color = back, contentColor = ink, shape = RoundedCornerShape(28.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    when { problem -> stringResource(R.string.status_problem); c.enabled -> stringResource(R.string.status_on); else -> stringResource(R.string.status_off) },
                    style = MaterialTheme.typography.headlineSmall,
                )
                Text(
                    when {
                        c.enabled && !works -> stringResource(R.string.status_no_access)
                        problem -> "${Fault.text(LocalContext.current, c.problem)} ${waitingText(waiting)}"
                        c.enabled && today > 0 -> stringResource(R.string.status_today, today)
                        c.enabled -> stringResource(R.string.status_waiting_new)
                        waiting > 0 -> "${waitingText(waiting)} ${stringResource(R.string.status_after_on)}"
                        else -> stringResource(R.string.status_ready)
                    },
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
            Route(c, moving = c.enabled && !problem, ink, go)
            val wideButton = Modifier.fillMaxWidth().heightIn(min = 52.dp)
            val ghost = ButtonDefaults.outlinedButtonColors(contentColor = ink)
            if (!c.enabled) Button({ turn(true) }, wideButton) { Text(stringResource(R.string.turn_on), textAlign = TextAlign.Center) }
            else {
                if (problem && works) Buttons {
                    Button(retry, colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = back)) { Text(stringResource(R.string.retry)) }
                    TextButton({ go(Page.BOT) }, colors = ButtonDefaults.textButtonColors(contentColor = ink)) { Text(stringResource(R.string.connection_settings)) }
                }
                OutlinedButton({ turn(false) }, wideButton, colors = ghost, border = androidx.compose.foundation.BorderStroke(1.dp, ink.copy(alpha = 0.35f))) { Text(stringResource(R.string.pause)) }
            }
        }
    }
}

@Composable
private fun waitingText(n: Int) = pluralStringResource(R.plurals.queue, n, n)

/** Маршрут сообщений: откуда и куда. Обе стороны нажимаются и ведут к своим настройкам. */
@Composable
private fun Route(c: Config, moving: Boolean, ink: Color, go: (Page) -> Unit) {
    val context = LocalContext.current
    val apps = remember(c.apps) { c.apps.keys.map { Triple(it, appLabel(context, it), null as Int?) }.sortedBy { it.second } }
    val all = buildList {
        if (c.sms) add(Triple("", stringResource(R.string.sms), R.drawable.ic_sms))
        if (c.calls) add(Triple("", stringResource(R.string.calls), R.drawable.ic_call))
        addAll(apps)
        if (c.phone || c.beat) add(Triple("", stringResource(R.string.phone), R.drawable.ic_phone))
    }
    val shown = if (all.size > 3) all.take(2) else all
    val names = buildList {
        if (c.sms) add(stringResource(R.string.sms))
        if (c.calls) add(stringResource(R.string.calls_lower))
        if (apps.isNotEmpty()) add(pluralStringResource(R.plurals.apps, apps.size, apps.size))
    }
    val from = when {
        all.isEmpty() -> stringResource(R.string.nothing_chosen)
        all.size == 1 || names.isEmpty() -> all[0].second
        names.size == 1 -> if (apps.isEmpty()) all[0].second else names[0]
        else -> stringResource(R.string.list_and, names.dropLast(1).joinToString(), names.last())
    }
    val fromLabel = stringResource(R.string.from_a11y, from)
    val to = c.chatTitle.ifEmpty { "@${c.botUsername}" }
    val toLabel = stringResource(R.string.to_a11y, to)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.clip(RoundedCornerShape(12.dp)).clickable(role = Role.Button) { go(Page.SOURCES) }.heightIn(min = 48.dp)
                    .clearAndSetSemantics { contentDescription = fromLabel },
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                shown.forEach { (pkg, label, glyph) -> SourceIcon(pkg, label, 40.dp, glyph) }
                if (all.size > shown.size) Box(Modifier.size(40.dp).border(1.5.dp, ink.copy(alpha = 0.4f), RoundedCornerShape(11.dp)), Alignment.Center) {
                    Text("+${all.size - shown.size}", style = MaterialTheme.typography.labelMedium, maxLines = 1)
                }
            }
            Track(moving, ink, Modifier.weight(1f).padding(horizontal = 10.dp).height(40.dp))
            Box(
                Modifier.clip(CircleShape).clickable(role = Role.Button) { go(Page.BOT) }.size(48.dp)
                    .clearAndSetSemantics { contentDescription = toLabel }, Alignment.Center,
            ) { Initial(to, 44.dp) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(from, Modifier.weight(1.5f), style = MaterialTheme.typography.bodySmall)
            Text(to, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
        }
    }
}

/** Пунктир со стрелкой: бежит, пока пересылка работает. */
@Composable
private fun Track(moving: Boolean, ink: Color, modifier: Modifier) {
    val phase = if (moving) rememberInfiniteTransition(label = "route").animateFloat(
        0f, 1f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "step",
    ) else null
    Canvas(modifier) {
        val y = size.height / 2
        val w = 2.5.dp.toPx()
        val gap = 8.dp.toPx()
        val head = 6.dp.toPx()
        val color = if (moving) ink else ink.copy(alpha = 0.35f)
        drawLine(
            color, Offset(0f, y), Offset(size.width - head * 1.6f, y), w, StrokeCap.Round,
            PathEffect.dashPathEffect(floatArrayOf(0.1f, gap), -(phase?.value ?: 0f) * gap),
        )
        val tip = Offset(size.width - w / 2, y)
        drawLine(color, Offset(tip.x - head, y - head), tip, w, StrokeCap.Round)
        drawLine(color, Offset(tip.x - head, y + head), tip, w, StrokeCap.Round)
    }
}

/** Подготовка: раскрыт только ближайший шаг, остальные видны, но не отвлекают. */
@Composable
private fun Setup(steps: List<Step>, first: Boolean) {
    val context = LocalContext.current
    val current = steps.indexOfFirst { !it.done }
    Card {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                if (first) stringResource(R.string.setup_title) else stringResource(R.string.setup_left),
                style = if (first) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
            )
            steps.forEachIndexed { i, step ->
                val active = i == current
                val scheme = MaterialTheme.colorScheme
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(
                        Modifier.size(28.dp).clip(CircleShape)
                            .background(if (step.done) scheme.secondaryContainer else if (active) scheme.primary else Color.Transparent)
                            .border(1.dp, if (step.done || active) Color.Transparent else scheme.outline, CircleShape),
                        Alignment.Center,
                    ) {
                        if (step.done) Icon(Icons.Filled.Check, stringResource(R.string.done), Modifier.size(18.dp), tint = scheme.onSecondaryContainer)
                        else CompositionLocalProvider(androidx.compose.ui.platform.LocalDensity provides androidx.compose.ui.unit.Density(androidx.compose.ui.platform.LocalDensity.current.density, 1f)) {
                            Text("${i + 1}", style = MaterialTheme.typography.labelMedium, color = if (active) scheme.onPrimary else scheme.onSurfaceVariant)
                        }
                    }
                    Column(Modifier.weight(1f).padding(top = 3.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            step.title, style = if (active) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
                            color = if (active) scheme.onSurface else scheme.onSurfaceVariant,
                        )
                        if (active) {
                            Hint(step.note)
                            Button(step.act, Modifier.heightIn(min = 48.dp)) { Text(step.button) }
                            if (step.restricted) {
                                Hint(stringResource(R.string.restricted_note))
                                TextButton({ context.openAppInfo() }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.app_info)) }
                            }
                        }
                    }
                }
            }
        }
    }
}
