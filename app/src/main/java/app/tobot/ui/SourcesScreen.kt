package app.tobot.ui

import app.tobot.R
import androidx.compose.ui.res.stringResource
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import app.tobot.AppKind
import app.tobot.AppKinds
import app.tobot.app
import app.tobot.appLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class Installed(val pkg: String, val label: String, val kind: AppKind)

private fun loadApps(context: Context, chosen: Set<String>): List<Installed> {
    val pm = context.packageManager
    // Приложение для SMS не показываем: SMS и так приходят напрямую, получились бы повторы
    val hidden = setOf(context.packageName, Telephony.Sms.getDefaultSmsPackage(context))
    val launchers = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
        .map { it.activityInfo.packageName }
    return (launchers + chosen).distinct().filter { it !in hidden }
        .map { Installed(it, appLabel(context, it), AppKinds.of(context, it)) }.sortedBy { it.label.lowercase() }
}

@Composable
fun SourcesScreen(onlyApps: Boolean = false, onBack: (() -> Unit)? = null) {
    val context = LocalContext.current
    val app = context.app
    val frame = LocalFrame.current
    val config by app.config.flow.collectAsState()
    val (access, _) = rememberAccess()
    var search by rememberSaveable { mutableStateOf("") }
    var all by remember { mutableStateOf<List<Installed>?>(null) }
    LaunchedEffect(Unit) { all = withContext(Dispatchers.IO) { loadApps(context, app.config.value.apps.keys) } }
    fun toggle(pkg: String, on: Boolean) = app.config.update {
        it.copy(apps = if (on) it.apps + (pkg to System.currentTimeMillis()) else it.apps - pkg)
    }

    val shown = all.orEmpty().filter { it.label.contains(search.trim(), true) }
    val sections = listOf(AppKind.CHAT to R.string.sec_chat, AppKind.MAIL to R.string.sec_mail, AppKind.OTHER to R.string.other_apps)
    val full: LazyGridItemSpanScope.() -> GridItemSpan = { GridItemSpan(maxLineSpan) }

    // Число колонок зависит от ширины и размера шрифта, поэтому названия не обрезаются
    LazyVerticalGrid(
        GridCells.Adaptive(280.dp), Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = frame.side, end = frame.side, top = frame.insets.calculateTopPadding(), bottom = frame.insets.calculateBottomPadding() + 24.dp,
        ),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item(span = full) { if (onlyApps) BackTitle(stringResource(R.string.apps_title), onBack!!) else PageTitle(stringResource(R.string.tab_sources)) }
        if (!onlyApps) item(span = full) {
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MessagesCard()
                CodesCard()
                PhoneCard()
            }
        }
        item(span = full) {
            Column {
                if (!onlyApps) Caption(stringResource(R.string.apps_title))
                Hint(stringResource(R.string.apps_note), Modifier.padding(horizontal = 4.dp))
                if (config.apps.isNotEmpty() && !access.notifications) {
                    Spacer(Modifier.height(8.dp))
                    Card { AccessRow(stringResource(R.string.listener_denied), stringResource(R.string.open_settings)) { context.openListenerSettings() } }
                }
                OutlinedTextField(
                    search, { search = it }, Modifier.fillMaxWidth().padding(vertical = 12.dp), singleLine = true, shape = RoundedCornerShape(16.dp),
                    placeholder = { Text(stringResource(R.string.find_app)) }, leadingIcon = { Icon(Icons.Filled.Search, null) },
                    trailingIcon = { if (search.isNotEmpty()) IconButton({ search = "" }) { Icon(Icons.Filled.Close, stringResource(R.string.clear)) } },
                )
            }
        }
        if (all == null) item(span = full) { Box(Modifier.fillMaxWidth().padding(24.dp), Alignment.Center) { CircularProgressIndicator() } }
        sections.forEach { (kind, title) ->
            val list = shown.filter { it.kind == kind }
            if (list.isEmpty()) return@forEach
            item(span = full) { Caption(stringResource(title)) }
            items(list, { it.pkg }) { AppRow(it, it.pkg in config.apps) { on -> toggle(it.pkg, on) } }
        }
        if (all != null && shown.isEmpty()) item(span = full) { Hint(stringResource(R.string.app_not_found), Modifier.padding(16.dp)) }
    }
}

@Composable
fun AccessRow(text: String, button: String, onClick: () -> Unit) = Column(Modifier.padding(16.dp, 12.dp)) {
    Text(text, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    FilledTonalButton(onClick) { Text(button) }
}

@Composable
private fun AppRow(item: Installed, checked: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
        .heightIn(min = 60.dp).padding(horizontal = 8.dp, vertical = 8.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    SourceIcon(item.pkg, item.label, 40.dp)
    Text(item.label, Modifier.weight(1f).padding(horizontal = 14.dp), style = MaterialTheme.typography.bodyLarge)
    Checkbox(checked, null, Modifier.padding(8.dp))
}
