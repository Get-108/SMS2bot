package app.tobot.ui

import app.tobot.R
import androidx.compose.ui.res.stringResource
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.tobot.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val tokenShape = Regex("\\d{5,}:[A-Za-z0-9_-]{30,}")

/** Проверяет адрес сервера: токен можно отправлять только по HTTPS. */
fun cleanApiBase(input: String): String? {
    val s = input.trim().trimEnd('/').ifEmpty { return DEFAULT_API }
    val full = if ("://" in s) s else "https://$s"
    val allowed = full.startsWith("https://") || BuildConfig.DEBUG && full.startsWith("http://")
    return full.takeIf { allowed && Uri.parse(it).host?.contains('.') == true && '?' !in it && '#' !in it }
}

@Composable
fun BotScreen() {
    val context = LocalContext.current
    val app = context.app
    val config by app.config.flow.collectAsState()
    val scope = rememberCoroutineScope()

    // Токен намеренно не сохраняем в состоянии экрана: оно пишется на диск без шифрования
    var token by remember { mutableStateOf("") }
    var changing by rememberSaveable { mutableStateOf(config.token.isEmpty()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var chatInput by rememberSaveable { mutableStateOf("") }
    var typed by remember { mutableStateOf<Chat?>(null) }
    // Владелец ушёл в Telegram нажимать «Запустить»: проверим сами, когда вернётся
    var waitingStart by rememberSaveable { mutableStateOf(false) }
    val paired by Pairing.found.collectAsState()
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var done by remember { mutableStateOf("") }

    fun run(block: suspend () -> Unit) {
        busy = true; error = ""; done = ""
        scope.launch { try { block() } finally { busy = false } }
    }
    suspend fun <T> net(block: Telegram.() -> T): T = withContext(Dispatchers.IO) { Telegram.of(app.config.value).block() }
    fun choose(chat: Chat) {
        app.config.update { it.copy(chatId = chat.id, chatTitle = chat.title, problem = "") }
        chatInput = ""; picking = false; waitingStart = false
        Pairing.reset(context)
        app.forwarder.retryNow()
    }

    fun check() = run {
        when (val r = net { send(config.chatId, context.getString(R.string.test_message)) }) {
            is Reply.Ok -> {
                done = context.getString(R.string.test_sent)
                app.config.update { it.copy(problem = "") }
                app.forwarder.retryNow()
            }
            else -> error = Fault.text(context, r.errorText!!)
        }
    }

    fun find() = run {
        val (reply, updates) = net { recentUpdates() }
        updates.forEach { Pairing.check(context, it) }
        // Пока работает служба ответов, запуск бота замечает она, и конфликт с ней — не ошибка
        if (Pairing.found.value == null) error = if (reply is Reply.Ok || config.listening) context.getString(R.string.no_chats) else Fault.text(context, reply.errorText!!)
    }
    fun openBot(kind: String) {
        waitingStart = true
        context.open(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/${config.botUsername}?$kind=${Pairing.code(context)}")))
    }
    LaunchedEffect(paired) { paired?.let { choose(it) } }
    LifecycleResumeEffect(Unit) {
        if (waitingStart && !busy) find()
        onPauseOrDispose { }
    }

    ScrollPage {
            PageTitle(stringResource(R.string.tab_bot))
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (error.isNotEmpty()) Notice(error, MaterialTheme.colorScheme.errorContainer, MaterialTheme.colorScheme.onErrorContainer)
            if (done.isNotEmpty()) Notice(done, MaterialTheme.colorScheme.secondaryContainer, MaterialTheme.colorScheme.onSecondaryContainer)

            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (!changing) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            LogoMark(48.dp)
                            RowText(config.botName, "@${config.botUsername}", Modifier.weight(1f))
                        }
                        TextButton({ changing = true }, contentPadding = PaddingValues(0.dp)) { Text(stringResource(R.string.change_token)) }
                    } else {
                        Text(if (config.token.isEmpty()) stringResource(R.string.step_bot) else stringResource(R.string.new_token), style = MaterialTheme.typography.titleLarge)
                        Hint(stringResource(R.string.token_help))
                        OutlinedButton({ context.open(Intent(Intent.ACTION_VIEW, Uri.parse("https://t.me/BotFather"))) }) { Text(stringResource(R.string.open_botfather)) }
                        OutlinedTextField(
                            token, { token = it.trim() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.token_label)) }, singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            visualTransformation = if (token.length > 12) MaskedToken else VisualTransformation.None,
                            shape = MaterialTheme.shapes.medium,
                            trailingIcon = {
                                if (token.isEmpty()) TextButton({
                                    val clip = context.getSystemService(android.content.ClipboardManager::class.java).primaryClip
                                    token = clip?.getItemAt(0)?.coerceToText(context)?.trim()?.toString().orEmpty()
                                }) { Text(stringResource(R.string.paste)) }
                                else IconButton({ token = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) }
                            },
                            supportingText = { Text(stringResource(R.string.token_warning)) },
                        )
                        Buttons {
                            Button(enabled = !busy && token.isNotEmpty(), onClick = {
                                if (!tokenShape.matches(token)) {
                                    error = context.getString(R.string.token_bad)
                                } else run {
                                    val c = app.config.value
                                    when (val r = withContext(Dispatchers.IO) { Telegram(token, c.apiBase, c.proxy).me() }) {
                                        is Reply.Ok -> {
                                            val me = r.result as JSONObject
                                            val same = c.token.substringBefore(':') == token.substringBefore(':')
                                            app.config.update {
                                                it.copy(
                                                    token = token, botUsername = me.optString("username"), botName = me.optString("first_name"),
                                                    chatId = if (same) it.chatId else "", chatTitle = if (same) it.chatTitle else "", problem = "",
                                                )
                                            }
                                            if (!same) {
                                                Pairing.reset(context)
                                                Replies.phones.value = emptyList()
                                            }
                                            token = ""; changing = false
                                            app.forwarder.retryNow()
                                        }
                                        else -> error = Fault.text(context, r.errorText!!)
                                    }
                                }
                            }) { Text(stringResource(R.string.check_save)) }
                            if (config.token.isNotEmpty()) TextButton({ token = ""; changing = false }) { Text(stringResource(R.string.cancel)) }
                        }
                    }
                }
            }

            if (config.token.isNotEmpty() && !changing) Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (config.chatId.isNotEmpty() && !picking) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Initial(config.chatTitle, 48.dp)
                            RowText(config.chatTitle, stringResource(R.string.chat_now), Modifier.weight(1f))
                        }
                        Buttons {
                            FilledTonalButton(::check, enabled = !busy) { Text(stringResource(R.string.check_link)) }
                            TextButton({ picking = true }) { Text(stringResource(R.string.change_chat)) }
                        }
                        return@Column
                    }
                    Text(stringResource(R.string.where_to), style = MaterialTheme.typography.titleLarge)
                    Hint(stringResource(R.string.where_help))
                    Buttons {
                        Button({ openBot("start") }) { Text(stringResource(R.string.open_bot)) }
                        OutlinedButton({ openBot("startgroup") }) { Text(stringResource(R.string.to_group)) }
                        if (waitingStart) TextButton(::find, enabled = !busy) { Text(stringResource(R.string.find_chat)) }
                    }
                    OutlinedTextField(
                        chatInput, { chatInput = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                        label = { Text(stringResource(R.string.chat_id)) }, placeholder = { Text(stringResource(R.string.chat_id_hint)) },
                    )
                    if (chatInput.isNotEmpty()) Button(enabled = !busy, onClick = {
                        run {
                            when (val r = net { chat(chatInput) }) {
                                is Reply.Ok -> typed = Telegram.parseChat(r.result as JSONObject)
                                else -> error = Fault.text(context, r.errorText!!)
                            }
                        }
                    }) { Text(stringResource(R.string.save_chat)) }
                }
            }

            if (config.botReady && !changing) {
                IdentityCard()
                CommandsCard()
            }

            typed?.let { chat ->
                Confirm(
                    stringResource(R.string.chat_ask), stringResource(R.string.chat_ask_text, "${chat.title} · ${stringResource(chat.kind)}"),
                    stringResource(R.string.yes_here), { typed = null },
                ) { choose(chat) }
            }

            Connection(config) { base, proxy ->
                app.config.update { it.copy(apiBase = base, proxy = proxy, problem = "") }
                app.forwarder.retryNow()
            }
    }
}

/** Сообщение о результате: экран прокручивается к нему, чтобы его не пропустили. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Notice(text: String, back: Color, ink: Color) {
    val place = remember { BringIntoViewRequester() }
    LaunchedEffect(text) { place.bringIntoView() }
    Surface(
        Modifier.fillMaxWidth().bringIntoViewRequester(place).semantics { liveRegion = LiveRegionMode.Polite },
        MaterialTheme.shapes.medium, back, ink,
    ) { Text(text, Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium) }
}

@Composable
private fun Connection(config: Config, save: (String, ProxyConfig) -> Unit) {
    var base by remember { mutableStateOf(if (config.apiBase == DEFAULT_API) "" else config.apiBase) }
    var kind by remember { mutableStateOf(config.proxy.kind) }
    var host by remember { mutableStateOf(config.proxy.host) }
    var port by remember { mutableStateOf(config.proxy.port.takeIf { it > 0 }?.toString().orEmpty()) }
    var user by remember { mutableStateOf(config.proxy.user) }
    var password by remember { mutableStateOf(config.proxy.password) }
    val context = LocalContext.current
    var note by remember { mutableStateOf("") }
    var bad by remember { mutableStateOf(false) }

    var open by rememberSaveable { mutableStateOf(config.apiBase != DEFAULT_API || config.proxy.kind != ProxyKind.NONE) }
    Card {
        if (!open) {
            LinkRow(stringResource(R.string.no_telegram), stringResource(R.string.no_telegram_note)) { open = true }
            return@Card
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.connection), style = MaterialTheme.typography.titleLarge)
            Text(
                stringResource(R.string.connection_help),
                style = MaterialTheme.typography.bodyMedium,
            )
            Buttons {
                listOf(ProxyKind.NONE to stringResource(R.string.no_proxy), ProxyKind.SOCKS5 to "SOCKS5", ProxyKind.HTTP to "HTTP").forEach { (k, name) ->
                    FilterChip(kind == k, { kind = k; note = "" }, { Text(name) })
                }
            }
            if (kind != ProxyKind.NONE) {
                OutlinedTextField(host, { host = it.trim() }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.proxy_host)) }, singleLine = true)
                OutlinedTextField(
                    port, { port = it.filter(Char::isDigit).take(5) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.port)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(user, { user = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.login)) }, singleLine = true)
                OutlinedTextField(
                    password, { password = it }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.password)) }, singleLine = true,
                    visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                )
            }
            OutlinedTextField(
                base, { base = it.trim() }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(stringResource(R.string.server)) }, placeholder = { Text(DEFAULT_API) },
                supportingText = { Text(stringResource(R.string.server_warning)) },
            )
            OutlinedButton({
                val cleanBase = cleanApiBase(base)
                val p = port.toIntOrNull() ?: 0
                val proxyOk = kind == ProxyKind.NONE || host.isNotEmpty() && p in 1..65535
                bad = cleanBase == null || !proxyOk
                note = when {
                    cleanBase == null -> context.getString(R.string.bad_server)
                    !proxyOk -> context.getString(R.string.bad_proxy)
                    else -> {
                        save(cleanBase, if (kind == ProxyKind.NONE) ProxyConfig() else ProxyConfig(kind, host, p, user, password))
                        context.getString(R.string.saved)
                    }
                }
            }) { Text(stringResource(R.string.save_connection)) }
            if (note.isNotEmpty()) Text(note, color = if (bad) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
        }
    }
}

/** Показывает номер бота и начало токена, остальное скрывает. */
private val MaskedToken = VisualTransformation { text ->
    val shown = 12.coerceAtMost(text.length)
    androidx.compose.ui.text.input.TransformedText(
        androidx.compose.ui.text.AnnotatedString(text.text.take(shown) + "•".repeat(text.length - shown)),
        androidx.compose.ui.text.input.OffsetMapping.Identity,
    )
}
