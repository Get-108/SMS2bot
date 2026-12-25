package app.tobot.ui

import android.Manifest
import android.app.TimePickerDialog
import android.content.Context
import android.os.Build
import android.text.format.DateFormat
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.tobot.*
import app.tobot.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Calendar

/**
 * Карточки настроек. Одни и те же карточки стоят на экране включения и на вкладках:
 * выучив их один раз, владелец узнаёт их везде.
 */
@Composable
private fun rememberConfig(): Config {
    val config by LocalContext.current.app.config.flow.collectAsState()
    return config
}

@Composable
fun MessagesCard(onApps: (() -> Unit)? = null) {
    val context = LocalContext.current
    val app = context.app
    val config = rememberConfig()
    val (access, request) = rememberAccess()
    Card {
        SwitchRow(stringResource(R.string.sms), stringResource(R.string.sms_note), config.sms) { on -> app.config.update { it.copy(sms = on) } }
        if (config.enabled && config.sms && !access.sms) AccessRow(stringResource(R.string.sms_denied), stringResource(R.string.allow)) { request(arrayOf(Manifest.permission.RECEIVE_SMS)) }
        Line()
        SwitchRow(stringResource(R.string.calls), stringResource(R.string.calls_note), config.calls) { on ->
            app.config.update { it.copy(calls = on, callsSince = System.currentTimeMillis()) }
            if (on && !access.calls) request(CALL_PERMISSIONS)
        }
        if (config.enabled && config.calls && !access.calls) AccessRow(stringResource(R.string.calls_denied), stringResource(R.string.allow)) { request(CALL_PERMISSIONS) }
        if (config.calls) SwitchRow(stringResource(R.string.outgoing), null, config.outgoing) { on ->
            app.config.update { it.copy(outgoing = on, callsSince = System.currentTimeMillis()) }
        }
        if ((config.sms && access.sms || config.calls && access.calls) && !access.contacts) {
            Line()
            LinkRow(stringResource(R.string.contacts), stringResource(R.string.contacts_note)) { request(arrayOf(Manifest.permission.READ_CONTACTS)) }
        }
        if (onApps != null) {
            Line()
            LinkRow(
                stringResource(R.string.apps_title),
                if (config.apps.isEmpty()) stringResource(R.string.nothing_chosen)
                else remember(config.apps) { config.apps.keys.map { appLabel(context, it) }.sorted().joinToString() }, onApps,
            )
        }
    }
}

@Composable
fun CodesCard() {
    val app = LocalContext.current.app
    val config = rememberConfig()
    var asking by rememberSaveable { mutableStateOf(false) }
    fun set(codes: Codes) = app.config.update { it.copy(codes = codes) }
    Card {
        Text(stringResource(R.string.codes_title), Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
        Column(Modifier.selectableGroup().padding(bottom = 8.dp)) {
            RadioRow(stringResource(R.string.codes_send), stringResource(R.string.codes_send_note), config.codes == Codes.SEND) { set(Codes.SEND) }
            RadioRow(stringResource(R.string.codes_pin), stringResource(R.string.codes_pin_note), config.codes == Codes.PIN) {
                if (config.pin.isEmpty()) asking = true else set(Codes.PIN)
            }
            if (config.codes == Codes.PIN && config.chatId.isNotEmpty() && !config.privateChat) Text(
                stringResource(R.string.replies_private), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
            )
            RadioRow(stringResource(R.string.codes_skip), null, config.codes == Codes.SKIP) { set(Codes.SKIP) }
        }
    }
    if (asking) PinDialog({ asking = false }) { set(Codes.PIN) }
}

@Composable
private fun RadioRow(title: String, note: String?, selected: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton, onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp),
    Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
) {
    RadioButton(selected, null)
    RowText(title, note, Modifier.weight(1f))
}

@Composable
fun PhoneCard() {
    val context = LocalContext.current
    val app = context.app
    val config = rememberConfig()
    val (access, request) = rememberAccess()
    Card {
        SwitchRow(stringResource(R.string.phone), stringResource(R.string.phone_note), config.phone) { on ->
            PhoneWatch.reset(context)
            app.config.update { it.copy(phone = on) }
            LinkService.start(context)
            PhoneWatch.check(context)
        }
        if (config.phone && !access.phone) LinkRow(stringResource(R.string.sim_watch), stringResource(R.string.sim_watch_note)) {
            request(arrayOf(Manifest.permission.READ_PHONE_STATE))
        }
        Line()
        SwitchRow(stringResource(R.string.beat), stringResource(R.string.beat_note), config.beat) { on ->
            PhoneWatch.beatSet(context, config.beatAt)
            app.config.update { it.copy(beat = on) }
        }
        if (config.beat) LinkRow(stringResource(R.string.beat_time), stringResource(R.string.beat_time_note, clock(context, config.beatAt))) {
            TimePickerDialog(context, { _, h, m ->
                PhoneWatch.beatSet(context, h * 60 + m)
                app.config.update { it.copy(beatAt = h * 60 + m) }
            }, config.beatAt / 60, config.beatAt % 60, DateFormat.is24HourFormat(context)).show()
        }
    }
}

private fun clock(context: Context, minutes: Int): String = DateFormat.getTimeFormat(context).format(
    Calendar.getInstance().apply { set(Calendar.HOUR_OF_DAY, minutes / 60); set(Calendar.MINUTE, minutes % 60) }.time
)

/** Имя телефона и, если телефонов несколько, их список. */
@Composable
fun IdentityCard() {
    val app = LocalContext.current.app
    val config = rememberConfig()
    val scope = rememberCoroutineScope()
    val phones by Replies.phones.collectAsState()
    var naming by rememberSaveable { mutableStateOf(false) }
    Card {
        LinkRow(
            stringResource(R.string.name_title),
            if (config.phoneName.isEmpty()) stringResource(R.string.name_none) else "${config.phoneName} · ${config.tag}",
        ) { naming = true }
        if (config.listening && phones.size > 1) {
            Line()
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.phones_title), style = MaterialTheme.typography.titleMedium)
                if (phones.map { it.name.lowercase() }.distinct().size < phones.size) Text(
                    stringResource(R.string.phones_same), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium,
                )
                phones.forEach { p ->
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        RowText(p.name, "/phone${p.slot}" + if (p.mine) " · " + stringResource(R.string.phone_this) else "", Modifier.weight(1f))
                        if (!p.mine) TextButton({ scope.launch { Roster.remove(app, p.slot) } }) { Text(stringResource(R.string.remove)) }
                    }
                }
                Hint(stringResource(R.string.phones_note))
            }
        }
    }
    if (naming) NameDialog(config.phoneName, { naming = false }) { name -> app.config.update { it.copy(phoneName = name) } }
}

@Composable
private fun NameDialog(now: String, onDismiss: () -> Unit, save: (String) -> Unit) {
    var name by rememberSaveable { mutableStateOf(now) }
    AlertDialog(
        onDismiss, title = { Text(stringResource(R.string.name_title), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.name_note))
                OutlinedTextField(
                    name, { name = it.replace("\n", "").take(30) }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.medium,
                    supportingText = { Text(app.tobot.Text.tag(name)) },
                )
            }
        },
        confirmButton = { TextButton({ onDismiss(); save(name.trim()) }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Всё, чем бот управляет в телефоне, и защита этого управления. */
@Composable
fun CommandsCard() {
    val context = LocalContext.current
    val app = context.app
    val config = rememberConfig()
    val (access, request) = rememberAccess()
    val problem by Replies.problem.collectAsState()
    var asking by rememberSaveable { mutableStateOf(false) }
    var newPin by rememberSaveable { mutableStateOf(false) }
    var dropPin by rememberSaveable { mutableStateOf(false) }
    fun turn(on: Boolean) {
        app.config.update { it.copy(replies = on, repliesSince = System.currentTimeMillis()) }
        LinkService.start(context)
        if (on && !access.send) request(arrayOf(Manifest.permission.SEND_SMS))
    }
    Card {
        SwitchRow(stringResource(R.string.replies), stringResource(R.string.replies_note), config.replies) { on -> if (on) asking = true else turn(false) }
        val warning = when {
            !config.replies -> null
            config.chatId.isNotEmpty() && !config.privateChat -> stringResource(R.string.replies_private)
            !access.send -> stringResource(R.string.replies_denied)
            config.listening && problem.isNotEmpty() -> Fault.text(context, problem)
            else -> null
        }
        if (warning != null) Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(warning, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
            if (config.privateChat && !access.send) FilledTonalButton({ request(arrayOf(Manifest.permission.SEND_SMS)) }) { Text(stringResource(R.string.allow)) }
        }
        Line()
        SwitchRow(stringResource(R.string.pin_title), stringResource(R.string.pin_note), config.pin.isNotEmpty()) { on -> if (on) newPin = true else dropPin = true }
        if (config.pinLocked) PinLocked()
        else if (config.pin.isNotEmpty()) TextButton({ newPin = true }, Modifier.padding(start = 4.dp, bottom = 8.dp)) { Text(stringResource(R.string.pin_change)) }
    }
    if (asking) Confirm(stringResource(R.string.replies_ask), stringResource(R.string.replies_risk), stringResource(R.string.allow), { asking = false }) { turn(true) }
    if (newPin) PinDialog({ newPin = false }) {}
    if (dropPin) Confirm(stringResource(R.string.pin_off_ask), stringResource(R.string.pin_off_text), stringResource(R.string.turn_off), { dropPin = false }) {
        app.config.update { it.copy(pin = "", pinFails = 0, codes = if (it.codes == Codes.PIN) Codes.SKIP else it.codes) }
    }
}

@Composable
fun PinLocked() {
    val app = LocalContext.current.app
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.pin_locked), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
        FilledTonalButton({ app.config.update { it.copy(pinFails = 0) }; StatusNotice.refresh(app) }) { Text(stringResource(R.string.pin_unlock)) }
    }
}

@Composable
private fun PinDialog(onDismiss: () -> Unit, onDone: () -> Unit) {
    val app = LocalContext.current.app
    val scope = rememberCoroutineScope()
    // ПИН-код намеренно не сохраняем в состоянии экрана: оно пишется на диск без шифрования
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val differs = again.length >= pin.length && again != pin
    @Composable
    fun field(value: String, label: Int, change: (String) -> Unit) = OutlinedTextField(
        value, { change(it.filter { c -> c in '0'..'9' }.take(8)) }, Modifier.fillMaxWidth(), singleLine = true, shape = MaterialTheme.shapes.medium,
        label = { Text(stringResource(label)) }, visualTransformation = PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
        isError = label == R.string.pin_repeat && differs,
        supportingText = if (label == R.string.pin_repeat && differs) { { Text(stringResource(R.string.pin_mismatch)) } } else null,
    )
    AlertDialog(
        onDismiss, title = { Text(stringResource(R.string.pin_new), style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.pin_hint))
                field(pin, R.string.pin_title) { pin = it }
                field(again, R.string.pin_repeat) { again = it }
            }
        },
        confirmButton = {
            TextButton({
                val chosen = pin
                scope.launch {
                    val record = withContext(Dispatchers.Default) { Pin.make(chosen) }
                    app.config.update { it.copy(pin = record, pinFails = 0) }
                    onDone()
                    onDismiss()
                }
            }, enabled = pin.length in 4..8 && pin == again) { Text(stringResource(R.string.save)) }
        },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Открывается при каждом включении: владелец видит весь список и решает, что нужно на этом телефоне. */
@Composable
fun LaunchScreen(onBack: () -> Unit, go: (Page) -> Unit) {
    val context = LocalContext.current
    val app = context.app
    val config = rememberConfig()
    val (access, request) = rememberAccess()
    val frame = LocalFrame.current

    fun start() {
        app.config.update { it.copy(enabled = true, enabledSince = System.currentTimeMillis()) }
        app.forwarder.retryNow()
        PhoneWatch.reset(context)
        PhoneWatch.beatSet(context, config.beatAt)
        PhoneWatch.check(context)
        LinkService.start(context)
        StatusNotice.refresh(context)
        val missing = buildList {
            if (config.sms && !access.sms) add(Manifest.permission.RECEIVE_SMS)
            if (config.calls && !access.calls) addAll(CALL_PERMISSIONS)
            if (config.replies && !access.send) add(Manifest.permission.SEND_SMS)
            if (!access.status && Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }
        if (missing.isNotEmpty()) request(missing.toTypedArray())
        go(Page.HOME)
    }

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            val bottomless = PaddingValues(
                start = frame.insets.calculateStartPadding(androidx.compose.ui.unit.LayoutDirection.Ltr),
                end = frame.insets.calculateEndPadding(androidx.compose.ui.unit.LayoutDirection.Ltr), top = frame.insets.calculateTopPadding(),
            )
            CompositionLocalProvider(LocalFrame provides frame.copy(insets = bottomless)) {
                ScrollPage {
                    BackTitle(stringResource(R.string.launch_title), onBack)
                    Hint(stringResource(R.string.launch_note))
                    Caption(stringResource(R.string.launch_forward))
                    MessagesCard { go(Page.APPS) }
                    CodesCard()
                    Caption(stringResource(R.string.launch_extra))
                    PhoneCard()
                    CommandsCard()
                    IdentityCard()
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(
                Modifier.fillMaxWidth().padding(bottom = frame.insets.calculateBottomPadding()).padding(horizontal = frame.side, vertical = 12.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterHorizontally,
            ) {
                if (!config.hasSource) Hint(stringResource(R.string.launch_none))
                Button(::start, Modifier.widthIn(max = ReadingWidth).fillMaxWidth().heightIn(min = 52.dp), enabled = config.hasSource) { Text(stringResource(R.string.turn_on), textAlign = TextAlign.Center) }
            }
        }
    }
}
