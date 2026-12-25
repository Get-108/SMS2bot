package app.tobot.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.tobot.R
import app.tobot.app

enum class Page(@StringRes val title: Int, @DrawableRes val icon: Int, val inMenu: Boolean = true) {
    HOME(R.string.tab_home, R.drawable.ic_home),
    SOURCES(R.string.tab_sources, R.drawable.ic_sources),
    LOG(R.string.tab_log, R.drawable.ic_log),
    BOT(R.string.tab_bot, R.drawable.ic_bot),
    LAUNCH(R.string.launch_title, R.drawable.ic_home, inMenu = false),
    APPS(R.string.apps_title, R.drawable.ic_sources, inMenu = false),
}

/**
 * Телефон вертикально — меню внизу, под большим пальцем.
 * Телефон боком, раскладной телефон или планшет — меню сбоку, чтобы не отнимать высоту.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Root() {
    var page by rememberSaveable { mutableStateOf(Page.HOME) }
    val back = { page = if (page == Page.APPS) Page.LAUNCH else Page.HOME }
    BackHandler(page != Page.HOME, back)
    val access = watchAccess()
    val menu = Page.entries.filter { it.inMenu }
    val saved = rememberSaveableStateHolder()
    val waiting = LocalContext.current.app.let { app ->
        val revision by app.store.revision.collectAsState()
        remember(revision) { app.store.queued() }
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints {
            val rail = maxWidth >= 600.dp || maxWidth > maxHeight && maxHeight < 480.dp
            val wide = maxWidth >= 720.dp
            val side = if (maxWidth < 340.dp) 12.dp else if (maxWidth < 600.dp) 16.dp else 24.dp
            val content = @Composable { insets: PaddingValues ->
                CompositionLocalProvider(LocalFrame provides Frame(wide, side, insets), LocalAccess provides access) {
                    saved.SaveableStateProvider(page) {
                        when (page) {
                            Page.HOME -> HomeScreen { page = it }
                            Page.SOURCES -> SourcesScreen()
                            Page.LOG -> LogScreen()
                            Page.BOT -> BotScreen()
                            Page.LAUNCH -> LaunchScreen(back) { page = it }
                            Page.APPS -> SourcesScreen(onlyApps = true, back)
                        }
                    }
                }
            }
            val bars = WindowInsets.safeDrawing
            if (rail) Row(Modifier.fillMaxSize()) {
                MenuDensity {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainer,
                        windowInsets = bars.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start),
                    ) {
                        Column(
                            Modifier.fillMaxHeight().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                        ) {
                            menu.forEach { p ->
                                NavigationRailItem(page == p || p == Page.HOME && !page.inMenu, { page = p }, { MenuIcon(p, waiting) }, label = { Text(stringResource(p.title), maxLines = 1) })
                            }
                        }
                    }
                }
                Box(Modifier.weight(1f)) { content(bars.only(WindowInsetsSides.Vertical + WindowInsetsSides.End).asPaddingValues()) }
            } else Column(Modifier.fillMaxSize()) {
                // Пока открыта клавиатура, меню прячем: на маленьком экране важна каждая строка
                val typing = WindowInsets.isImeVisible || !page.inMenu
                Box(Modifier.weight(1f)) {
                    content(bars.only(if (typing) WindowInsetsSides.Vertical + WindowInsetsSides.Horizontal else WindowInsetsSides.Top + WindowInsetsSides.Horizontal).asPaddingValues())
                }
                if (!typing) MenuDensity {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        menu.forEach { p ->
                            NavigationBarItem(page == p || p == Page.HOME && !page.inMenu, { page = p }, { MenuIcon(p, waiting) }, label = { Text(stringResource(p.title), maxLines = 1, softWrap = false) })
                        }
                    }
                }
            }
        }
    }
}

/** Крупный системный шрифт увеличивает и меню, но не настолько, чтобы подписи обрезались. */
@Composable
private fun MenuDensity(content: @Composable () -> Unit) {
    val d = LocalDensity.current
    CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(if (LocalConfiguration.current.screenWidthDp < 360) 1f else 1.2f)), content = content)
}

@Composable
private fun MenuIcon(p: Page, waiting: Int) {
    val icon = @Composable { Icon(painterResource(p.icon), null) }
    if (p == Page.LOG && waiting > 0) BadgedBox({ Badge { Text(if (waiting > 99) "99+" else "$waiting") } }) { icon() } else icon()
}
