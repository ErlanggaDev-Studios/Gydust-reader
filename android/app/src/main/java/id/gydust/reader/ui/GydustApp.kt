package id.gydust.reader.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.gydust.reader.BuildConfig
import id.gydust.reader.data.AppState
import id.gydust.reader.data.ReaderStore
import id.gydust.reader.sync.DriveSync
import id.gydust.reader.ui.theme.LocalGydustColors
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private tailrec fun Context.findActivityOrNull(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivityOrNull()
    else -> null
}

private data class NavItem(val key: String, val label: String, val icon: ImageVector)

private val NAV_ITEMS = listOf(
    NavItem("library", "Pustaka", LucideIcons.LibraryBig),
    NavItem("connect", "Sambungkan", LucideIcons.Link2),
    NavItem("settings", "Pengaturan", LucideIcons.Settings),
)

@Composable
fun GydustApp(store: ReaderStore, state: AppState, driveSync: DriveSync) {
    val colors = LocalGydustColors.current
    val compact = LocalConfiguration.current.screenWidthDp < 840
    var route by rememberSaveable { mutableStateOf("library") }
    var readerBookId by rememberSaveable { mutableStateOf("") }
    val context = LocalContext.current
    val activity = context.findActivityOrNull()
    val lifecycleOwner = LocalLifecycleOwner.current

    LaunchedEffect(Unit) { driveSync.silentPull(activity) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) driveSync.silentPull(activity)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    BackHandler(enabled = route != "library") { route = "library" }

    Surface(modifier = Modifier.fillMaxSize(), color = colors.bg) {
        if (route == "reader") {
            val book = state.books.firstOrNull { it.id == readerBookId }
            if (book != null) {
                ReaderScreen(
                    book = book,
                    settings = state.settings,
                    store = store,
                    onBack = { route = "library" },
                )
            } else {
                LibraryScreen(
                    books = state.books,
                    store = store,
                    onOpenBook = { selected ->
                        readerBookId = selected.id
                    },
                )
            }
        } else {
            Box(modifier = Modifier.fillMaxSize()) {
                Row(modifier = Modifier.fillMaxSize()) {
                    if (!compact) {
                        Sidebar(route = route, onNavigate = { route = it })
                    }
                    Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                        when (route) {
                            "connect" -> ConnectScreen(driveSync = driveSync, bookCount = state.books.size)
                            "settings" -> SettingsScreen(
                                settings = state.settings,
                                onSettings = { store.updateSettings(it) },
                            )
                            else -> LibraryScreen(
                                books = state.books,
                                store = store,
                                onOpenBook = { book ->
                                    readerBookId = book.id
                                    route = "reader"
                                },
                            )
                        }
                    }
                }
                if (compact) {
                    BottomNav(
                        current = route,
                        onNavigate = { route = it },
                        modifier = Modifier.align(Alignment.BottomCenter),
                    )
                }
            }
        }
    }
}

@Composable
private fun Sidebar(route: String, onNavigate: (String) -> Unit) {
    val colors = LocalGydustColors.current
    Column(
        modifier = Modifier
            .width(252.dp)
            .fillMaxHeight()
            .background(colors.surface)
            .border(width = 0.dp, color = colors.border)
            .statusBarsPadding()
            .padding(horizontal = 14.dp, vertical = 18.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable { onNavigate("library") }
                .padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .background(colors.accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(LucideIcons.BookOpenText, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(19.dp))
            }
            Column(modifier = Modifier.padding(start = 10.dp)) {
                Text("Gydust", fontFamily = id.gydust.reader.ui.theme.Literata, fontWeight = FontWeight.Bold, fontSize = 21.sp, color = colors.text)
                Text("Pembaca pendamping", color = colors.muted, fontSize = 10.5.sp)
            }
        }
        Column(modifier = Modifier.padding(top = 14.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            NAV_ITEMS.forEach { item ->
                val active = route == item.key
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (active) colors.accentSoft else colors.surface)
                        .clickable { onNavigate(item.key) }
                        .padding(horizontal = 12.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        item.icon,
                        contentDescription = item.label,
                        tint = if (active) colors.accent else colors.muted,
                        modifier = Modifier.size(19.dp),
                    )
                    Text(
                        item.label,
                        color = if (active) colors.accent else colors.muted,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = 14.5.sp,
                        modifier = Modifier.padding(start = 12.dp),
                    )
                }
            }
        }
        Box(modifier = Modifier.weight(1f))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surface2)
                .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                .padding(14.dp),
        ) {
            Text("Semua terbuka", color = colors.accent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
            Text(
                "Buku dan posisi baca tinggal di perangkat ini. Sambungkan Google Drive untuk menarik backup Gydust.",
                color = colors.muted,
                fontSize = 12.sp,
                lineHeight = 18.sp,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Text(
            "Gydust Reader ${BuildConfig.VERSION_NAME} · lokal-first",
            color = colors.muted.copy(alpha = 0.8f),
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
        )
    }
}

@Composable
private fun BottomNav(current: String, onNavigate: (String) -> Unit, modifier: Modifier = Modifier) {
    val colors = LocalGydustColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(colors.surface)
            .navigationBarsPadding()
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NAV_ITEMS.forEach { item ->
            val active = current == item.key
            Column(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .clickable { onNavigate(item.key) }
                    .padding(vertical = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    item.icon,
                    contentDescription = item.label,
                    tint = if (active) colors.accent else colors.muted,
                    modifier = Modifier.size(21.dp),
                )
                Text(
                    item.label,
                    color = if (active) colors.accent else colors.muted,
                    fontSize = 10.5.sp,
                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                    maxLines = 1,
                    modifier = Modifier.padding(top = 3.dp),
                )
            }
        }
    }
}
