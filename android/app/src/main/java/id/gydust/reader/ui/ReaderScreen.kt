package id.gydust.reader.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import id.gydust.reader.data.Book
import id.gydust.reader.data.BookContent
import id.gydust.reader.data.BookFormat
import id.gydust.reader.data.EpubDocument
import id.gydust.reader.data.Progress
import id.gydust.reader.data.ReaderStore
import id.gydust.reader.data.Settings
import id.gydust.reader.data.Theme
import id.gydust.reader.data.loadBookContent
import id.gydust.reader.data.parseEpub
import id.gydust.reader.export.exportChapterPng
import id.gydust.reader.ui.theme.LocalGydustColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.roundToInt

private class ProgressSaver(private val store: ReaderStore, private val bookId: String) {
    private val handler = Handler(Looper.getMainLooper())
    private var pending: Progress? = null
    private val runnable = Runnable {
        pending?.let { store.saveProgress(bookId, it) }
        pending = null
    }

    fun schedule(progress: Progress) {
        pending = progress
        handler.removeCallbacks(runnable)
        handler.postDelayed(runnable, 300)
    }

    fun flush() {
        handler.removeCallbacks(runnable)
        runnable.run()
    }

    fun clear() {
        handler.removeCallbacks(runnable)
        pending = null
    }
}

private fun WebView.configureReader(isDark: Boolean) {
    layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    setBackgroundColor(if (isDark) AndroidColor.parseColor("#111615") else AndroidColor.parseColor("#f4efe4"))
    settings.javaScriptEnabled = true
    settings.domStorageEnabled = true
    settings.allowFileAccess = false
    @Suppress("DEPRECATION")
    settings.allowFileAccessFromFileURLs = false
    @Suppress("DEPRECATION")
    settings.allowUniversalAccessFromFileURLs = false
    settings.builtInZoomControls = false
    settings.displayZoomControls = false
    settings.textZoom = 100
    webViewClient = object : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView?, url: String?): Boolean {
            val target = url ?: return false
            if (target.startsWith("http://") || target.startsWith("https://")) {
                runCatching {
                    view?.context?.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(target)))
                }
                return true
            }
            return false
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
fun ReaderScreen(
    book: Book,
    settings: Settings,
    store: ReaderStore,
    onBack: () -> Unit,
) {
    val colors = LocalGydustColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val isPdf = book.format == BookFormat.PDF
    val isEpub = book.format == BookFormat.EPUB

    var error by remember(book.id) { mutableStateOf<String?>(null) }
    var loading by remember(book.id) { mutableStateOf(true) }
    var tocOpen by remember(book.id) { mutableStateOf(false) }
    var settingsOpen by remember(book.id) { mutableStateOf(false) }
    var exportNote by remember(book.id) { mutableStateOf<String?>(null) }
    var exporting by remember(book.id) { mutableStateOf(false) }

    // Konten teks/EPUB
    var flowContent by remember(book.id) { mutableStateOf<BookContent?>(null) }
    var epubDoc by remember(book.id) { mutableStateOf<EpubDocument?>(null) }
    var current by remember(book.id) { mutableIntStateOf(0) } // -1 = sampul (khusus flow)
    var pct by remember(book.id) { mutableIntStateOf(0) }
    var scrollForReload by remember(book.id) { mutableStateOf(0.0) }
    var contentRevision by remember(book.id) { mutableIntStateOf(0) }

    var epubWebView by remember(book.id) { mutableStateOf<WebView?>(null) }

    // PDF
    var pdfPageCount by remember(book.id) { mutableIntStateOf(0) }
    var pdfPage by remember(book.id) { mutableIntStateOf(0) }
    var pdfBitmap by remember(book.id) { mutableStateOf<ImageBitmap?>(null) }
    var pdfWidthPx by remember(book.id) { mutableIntStateOf(0) }
    var pdfRendering by remember(book.id) { mutableStateOf(false) }

    val saver = remember(book.id) { ProgressSaver(store, book.id) }
    val initialProgress = remember(book.id) { store.getProgress(book.id) }

    DisposableEffect(book.id) {
        onDispose {
            saver.flush()
            saver.clear()
        }
    }

<<<<<<< Updated upstream
    LaunchedEffect(book.id, book.revision) {
        val hasLoadedContent = flowContent != null || epubDoc != null || pdfPageCount > 0
        val refresh = hasLoadedContent
        // Saat isi buku diperbarui sync, simpan posisi baca yang sedang terbuka.
        val keepChapter = current
        val keepScroll = scrollForReload
        val keepPdfPage = pdfPage
        if (!refresh) {
            loading = true
            error = null
            flowContent = null
            epubDoc = null
            pdfPageCount = 0
            pdfBitmap = null
        } else {
            saver.flush()
            error = null
        }
=======
    LaunchedEffect(book.id, book.fileName, book.size, book.addedAt, book.format) {
        loading = true
        error = null
        flowContent = null
        epubDoc = null
        pdfPageCount = 0
        pdfBitmap = null
>>>>>>> Stashed changes
        try {
            when {
                isEpub -> {
                    val doc = withContext(Dispatchers.IO) { parseEpub(store.bookFile(book), book.title) }
                    val saved = initialProgress
                    val startChapter = if (refresh) {
                        keepChapter.coerceIn(0, doc.chapters.size - 1)
                    } else {
                        (saved?.chapter ?: 0).coerceIn(0, doc.chapters.size - 1)
                    }
                    val startScroll = if (refresh) keepScroll else (saved?.scroll ?: 0.0)
                    epubDoc = doc
                    current = startChapter
                    scrollForReload = startScroll.coerceIn(0.0, 1.0)
                    pct = (scrollForReload * 100).roundToInt()
                }
                isPdf -> {
                    val file = store.bookFile(book)
                    if (!file.isFile) throw IllegalStateException("Berkas PDF tidak ditemukan di perangkat.")
                    val count = withContext(Dispatchers.IO) {
                        val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                        try {
                            val renderer = PdfRenderer(pfd)
                            try {
                                renderer.pageCount
                            } finally {
                                renderer.close()
                            }
                        } finally {
                            pfd.close()
                        }
                    }
                    if (count <= 0) throw IllegalStateException("PDF tidak punya halaman yang bisa dibaca.")
                    pdfPageCount = count
                    val startPage = if (refresh) {
                        keepPdfPage.coerceIn(0, count - 1)
                    } else {
                        (initialProgress?.page ?: 0).coerceIn(0, count - 1)
                    }
                    pdfPage = startPage
                    pct = (((startPage + 1).toFloat() / count) * 100).roundToInt()
                    if (refresh) saver.schedule(Progress(page = startPage))
                }
                else -> {
                    val content = withContext(Dispatchers.IO) { loadBookContent(store.bookFile(book), book.format) }
                    val saved = initialProgress
                    val hasSaved = saved?.chapter != null && saved.chapter!! >= 0
                    val start = when {
                        refresh -> when {
                            keepChapter < 0 && content.cover != null -> -1
                            content.chapters.isEmpty() -> 0
                            else -> keepChapter.coerceIn(0, content.chapters.size - 1)
                        }
                        hasSaved && content.chapters.isNotEmpty() ->
                            saved!!.chapter!!.coerceIn(0, content.chapters.size - 1)
                        else -> if (content.cover != null) -1 else 0
                    }
                    flowContent = content
                    current = start
                    scrollForReload = if (start >= 0) {
                        (if (refresh) keepScroll else (saved?.scroll ?: 0.0)).coerceIn(0.0, 1.0)
                    } else 0.0
                    pct = if (start < 0 || content.chapters.isEmpty()) 0 else ((start + scrollForReload) / content.chapters.size * 100).roundToInt()
                    if (start >= 0) {
                        saver.schedule(Progress(chapter = start, scroll = scrollForReload))
                        if (refresh) saver.flush()
                    }
                }
            }
            contentRevision++
            loading = false
        } catch (e: Throwable) {
            error = when {
                isEpub -> "EPUB tidak bisa dibuka. File mungkin rusak atau tidak lengkap."
                isPdf -> "PDF tidak bisa dibuka. File mungkin rusak atau terkunci kata sandi."
                else -> e.message?.takeIf { it.isNotBlank() }
                    ?: "Buku tidak bisa dibuka. File mungkin rusak."
            }
            loading = false
        }
    }

    // Render halaman PDF saat halaman atau lebar berubah.
    LaunchedEffect(isPdf, pdfPage, pdfPageCount, pdfWidthPx, settings.fontSize, contentRevision) {
        if (!isPdf || pdfPageCount <= 0 || pdfWidthPx <= 0) return@LaunchedEffect
        pdfRendering = true
        val file = store.bookFile(book)
        val targetWidth = (pdfWidthPx * (settings.fontSize / 100f)).roundToInt().coerceIn(320, 1600)
        val bitmap = withContext(Dispatchers.IO) {
            runCatching {
                val pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
                try {
                    val renderer = PdfRenderer(pfd)
                    try {
                        val page = renderer.openPage(pdfPage)
                        try {
                            val height = (targetWidth * page.height.toFloat() / page.width.toFloat()).roundToInt().coerceAtLeast(1)
                            val bmp = Bitmap.createBitmap(targetWidth, height, Bitmap.Config.ARGB_8888)
                            Canvas(bmp).drawColor(AndroidColor.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            bmp
                        } finally {
                            page.close()
                        }
                    } finally {
                        renderer.close()
                    }
                } finally {
                    pfd.close()
                }
            }.getOrNull()
        }
        pdfRendering = false
        if (bitmap != null) {
            pdfBitmap = bitmap.asImageBitmap()
            saver.schedule(Progress(page = pdfPage))
        } else if (error == null) {
            error = "Halaman PDF tidak bisa ditampilkan."
        }
    }

    LaunchedEffect(pdfPage, pdfPageCount, isPdf) {
        if (!isPdf || pdfPageCount <= 0) return@LaunchedEffect
        pct = (((pdfPage + 1).toFloat() / pdfPageCount) * 100).roundToInt()
        saver.schedule(Progress(page = pdfPage))
    }

    val flowChapters = flowContent?.chapters ?: emptyList()
    val epubChapters = epubDoc?.chapters ?: emptyList()
    val tocCount = if (isEpub) epubChapters.size else if (!isPdf && !isEpub) flowChapters.size else 0
    val hasToc = tocCount > 1
    val onCover = !isEpub && !isPdf && current < 0
    val activeChapterTitle: String? = when {
        isEpub && current in epubChapters.indices -> epubChapters[current].title
        !isEpub && !isPdf && !onCover && current in flowChapters.indices -> flowChapters[current].title
        else -> null
    }
    val activeChapterHtml: String? = when {
        isEpub && current in epubChapters.indices -> epubChapters[current].html
        !isEpub && !isPdf && !onCover && current in flowChapters.indices -> flowChapters[current].html
        else -> null
    }

    fun goFlow(target: Int) {
        if (flowContent == null || flowChapters.isEmpty()) return
        val next = target.coerceIn(0, flowChapters.size - 1)
        current = next
        scrollForReload = 0.0
        pct = ((next.toFloat() / flowChapters.size) * 100).roundToInt()
        saver.schedule(Progress(chapter = next, scroll = 0.0))
        saver.flush()
    }

    fun jumpEpub(target: Int) {
        if (epubChapters.isEmpty()) return
        val next = target.coerceIn(0, epubChapters.size - 1)
        current = next
        scrollForReload = 0.0
        pct = 0
        saver.schedule(Progress(chapter = next, scroll = 0.0))
        saver.flush()
        epubWebView?.evaluateJavascript("window.gdGoTo($next)", null)
    }

    fun goPdfPage(target: Int) {
        if (pdfPageCount <= 0) return
        pdfPage = target.coerceIn(0, pdfPageCount - 1)
    }

    fun exportCurrent() {
        val html = activeChapterHtml ?: return
        val title = activeChapterTitle ?: "Bab"
        if (exporting) return
        exporting = true
        exportNote = null
        scope.launch {
            try {
                val result = exportChapterPng(
                    context = context,
                    bookTitle = book.title,
                    chapterTitle = title,
                    html = html,
                    theme = settings.theme,
                    author = book.author,
                )
                exportNote = if (result.imageCount > 1) {
                    "${result.imageCount} halaman disimpan sebagai ${result.filename} (${result.location})"
                } else {
                    "${result.filename} tersimpan di ${result.location}"
                }
            } catch (e: Throwable) {
                exportNote = e.message ?: "Gagal mengekspor gambar PNG."
            } finally {
                exporting = false
            }
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(colors.bg)) {
        Column(modifier = Modifier.fillMaxSize()) {
            GydustTopBar(
                title = book.title,
                subtitle = if (isPdf) {
                    if (pdfPageCount > 0) "PDF · Hal. ${pdfPage + 1}/${pdfPageCount}" else "PDF"
                } else if (onCover) "Sampul" else if (tocCount > 0) "Bab ${current + 1} dari $tocCount" else book.format.label,
                onBack = onBack,
                actions = {
                    if (hasToc && !loading && error == null) {
                        IconAction(icon = LucideIcons.List, label = "Daftar isi") { tocOpen = true }
                    }
                    IconButton(onClick = { exportNote = null; settingsOpen = true }, modifier = Modifier.size(44.dp)) {
                        Text("Aa", color = colors.text, fontWeight = FontWeight.Bold, fontSize = 17.sp, fontFamily = id.gydust.reader.ui.theme.Literata)
                    }
                },
            )

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                when {
                    loading -> ReaderStateView(loading = true, message = if (isPdf) "Menyiapkan halaman…" else "Membuka buku…")
                    error != null -> ReaderStateView(loading = false, message = error ?: "", onBack = onBack)
                    isEpub && epubDoc != null -> {
                        val doc = epubDoc!!
                        val webKey = "epub-${book.id}-$contentRevision-${settings.theme.name}-${settings.fontSize}-${settings.fontFamily}"
                        val html = remember(webKey) {
                            epubBookHtml(doc, settings, scrollForReload, current)
                        }
                        val bridge = remember(webKey) {
                            object {
                                @JavascriptInterface
                                fun onScroll(chapter: Int, ratio: Double) {
                                    Handler(Looper.getMainLooper()).post {
                                        val safeRatio = ratio.coerceIn(0.0, 1.0)
                                        val safeChapter = chapter.coerceIn(0, doc.chapters.size - 1)
                                        current = safeChapter
                                        scrollForReload = safeRatio
                                        pct = (safeRatio * 100).roundToInt()
                                        saver.schedule(Progress(chapter = safeChapter, scroll = safeRatio))
                                    }
                                }
                            }
                        }
                        key(webKey) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        configureReader(settings.theme == Theme.DARK)
                                        addJavascriptInterface(bridge, "Android")
                                        epubWebView = this
                                        loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
                                    }
                                },
                            )
                        }
                    }
                    !isEpub && !isPdf && flowContent != null -> {
                        val chapter = if (onCover) -1 else current.coerceIn(0, (flowChapters.size - 1).coerceAtLeast(0))
                        val webKey = "flow-${book.id}-$contentRevision-$chapter-${settings.theme.name}-${settings.fontSize}-${settings.fontFamily}"
                        val html = remember(webKey) {
                            if (chapter < 0) {
                                flowCoverHtml(book, flowContent?.cover, settings)
                            } else {
                                flowChapterHtml(
                                    book = book,
                                    chapter = flowChapters[chapter],
                                    index = chapter,
                                    total = flowChapters.size,
                                    settings = settings,
                                    startScroll = scrollForReload,
                                )
                            }
                        }
                        val bridge = remember(webKey) {
                            object {
                                @JavascriptInterface
                                fun onScroll(index: Int, ratio: Double) {
                                    Handler(Looper.getMainLooper()).post {
                                        if (index < 0 || chapter < 0) return@post
                                        val safeRatio = ratio.coerceIn(0.0, 1.0)
                                        val total = flowChapters.size.coerceAtLeast(1)
                                        scrollForReload = safeRatio
                                        pct = (((chapter + safeRatio) / total) * 100).roundToInt().coerceIn(0, 100)
                                        saver.schedule(Progress(chapter = chapter, scroll = safeRatio))
                                    }
                                }

                                @JavascriptInterface
                                fun onStartChapter() {
                                    Handler(Looper.getMainLooper()).post { goFlow(0) }
                                }
                            }
                        }
                        key(webKey) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        configureReader(settings.theme == Theme.DARK)
                                        addJavascriptInterface(bridge, "Android")
                                        loadDataWithBaseURL("file:///android_asset/", html, "text/html", "utf-8", null)
                                    }
                                },
                            )
                        }
                    }
                    isPdf && pdfPageCount > 0 -> {
                        BoxWithConstraints(
                            modifier = Modifier
                                .fillMaxSize()
                                .onSizeChanged { pdfWidthPx = it.width },
                        ) {
                            val density = LocalDensity.current
                            val pageWidthDp = with(density) {
                                (maxWidth.toPx() * (settings.fontSize / 100f)).coerceAtMost(900.dp.toPx()).toDp()
                            }
                            Box(
                                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()),
                                contentAlignment = Alignment.TopCenter,
                            ) {
                                val bitmap = pdfBitmap
                                if (bitmap != null) {
                                    Image(
                                        bitmap = bitmap,
                                        contentDescription = "Halaman ${pdfPage + 1} dari $pdfPageCount",
                                        modifier = Modifier
                                            .padding(vertical = 10.dp)
                                            .width(pageWidthDp)
                                            .clip(RoundedCornerShape(6.dp))
                                            .border(1.dp, colors.border, RoundedCornerShape(6.dp)),
                                    )
                                } else {
                                    ReaderStateView(loading = true, message = if (pdfRendering) "Merender halaman…" else "Menyiapkan halaman…")
                                }
                            }
                        }
                    }
                }
            }

            if (!loading && error == null) {
                when {
                    isPdf && pdfPageCount > 0 -> GydustBottomBar(
                        onPrev = if (pdfPage > 0) ({ goPdfPage(pdfPage - 1) }) else null,
                        onNext = if (pdfPage < pdfPageCount - 1) ({ goPdfPage(pdfPage + 1) }) else null,
                        progress = pct,
                        center = "Hal. ${pdfPage + 1}/$pdfPageCount",
                        prevLabel = "Halaman",
                        nextLabel = "Halaman",
                    )
                    isEpub && epubChapters.isNotEmpty() -> GydustBottomBar(
                        onPrev = if (current > 0) ({ jumpEpub(current - 1) }) else null,
                        onNext = if (current < epubChapters.size - 1) ({ jumpEpub(current + 1) }) else null,
                        progress = pct,
                        center = "Bab ${current + 1}/${epubChapters.size}",
                    )
                    !isEpub && !isPdf && flowContent != null -> GydustBottomBar(
                        onPrev = if (!onCover && current > 0) ({ goFlow(current - 1) }) else null,
                        onNext = when {
                            onCover -> ({ goFlow(0) })
                            current < flowChapters.size - 1 -> ({ goFlow(current + 1) })
                            else -> null
                        },
                        progress = pct,
                        center = if (onCover) "Sampul" else "Bab ${current + 1}/${flowChapters.size}",
                    )
                }
            }
        }

        if (tocOpen && hasToc) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f))
                    .clickable { tocOpen = false },
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .navigationBarsPadding(),
                color = colors.surface,
                shape = RoundedCornerShape(22.dp, 22.dp, 0.dp, 0.dp),
                shadowElevation = 12.dp,
            ) {
                Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Daftar isi",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.text,
                            modifier = Modifier.weight(1f),
                        )
                        IconAction(icon = LucideIcons.X, label = "Tutup daftar isi") { tocOpen = false }
                    }
                    val titles = if (isEpub) epubChapters.map { it.title } else flowChapters.map { it.title }
                    LazyColumn(modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                        items(titles.size) { index ->
                            val active = index == current
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (active) colors.accentSoft else colors.surface)
                                    .clickable {
                                        tocOpen = false
                                        if (isEpub) jumpEpub(index) else goFlow(index)
                                    }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    "${index + 1}.",
                                    color = if (active) colors.accent else colors.muted,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(28.dp),
                                )
                                Text(
                                    titles[index],
                                    color = if (active) colors.accent else colors.text,
                                    fontSize = 14.sp,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Normal,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Spacer(Modifier.height(2.dp))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }

        if (settingsOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.38f))
                    .clickable { settingsOpen = false },
            )
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .navigationBarsPadding(),
                color = colors.surface,
                shape = RoundedCornerShape(22.dp, 22.dp, 0.dp, 0.dp),
                shadowElevation = 12.dp,
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 18.dp),
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text(
                            "Tampilan baca",
                            style = MaterialTheme.typography.titleLarge,
                            color = colors.text,
                            modifier = Modifier.weight(1f),
                        )
                        IconAction(icon = LucideIcons.X, label = "Tutup pengaturan tampilan") { settingsOpen = false }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(if (isPdf) "Ukuran halaman" else "Ukuran huruf", color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                            Text(if (isPdf) "Perbesar atau perkecil tampilan halaman." else "Berlaku untuk teks dan EPUB.", color = colors.muted, fontSize = 11.5.sp)
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.surface2)
                                .border(1.dp, colors.border, CircleShape)
                                .padding(horizontal = 4.dp, vertical = 3.dp),
                        ) {
                            Text(
                                "A−",
                                color = if (settings.fontSize > ReaderStore.FONT_MIN) colors.text else colors.muted.copy(alpha = 0.4f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = settings.fontSize > ReaderStore.FONT_MIN) {
                                        store.updateSettings(settings.copy(fontSize = (settings.fontSize - ReaderStore.FONT_STEP).coerceAtLeast(ReaderStore.FONT_MIN)))
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                            Text(
                                "${settings.fontSize}%",
                                color = colors.text,
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 6.dp),
                            )
                            Text(
                                "A+",
                                color = if (settings.fontSize < ReaderStore.FONT_MAX) colors.text else colors.muted.copy(alpha = 0.4f),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable(enabled = settings.fontSize < ReaderStore.FONT_MAX) {
                                        store.updateSettings(settings.copy(fontSize = (settings.fontSize + ReaderStore.FONT_STEP).coerceAtMost(ReaderStore.FONT_MAX)))
                                    }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                    }
                    if (!isPdf) {
                        Spacer(Modifier.height(14.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(1.dp)
                                .background(colors.border),
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("Huruf bacaan", color = colors.text, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "Berlaku untuk teks dan EPUB.",
                            color = colors.muted,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp),
                        )
                        ReaderFontPicker(
                            selectedKey = settings.fontFamily,
                            onSelect = { key -> store.updateSettings(settings.copy(fontFamily = key)) },
                            modifier = Modifier.fillMaxWidth(),
                            compact = true,
                        )
                    }
                    Text(
                        "Tema terang, sepia, dan gelap diatur di menu Pengaturan.",
                        color = colors.muted,
                        fontSize = 11.5.sp,
                        modifier = Modifier.padding(top = 10.dp),
                    )
                    if (!isPdf && activeChapterHtml != null) {
                        Spacer(Modifier.height(16.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .background(colors.surface2)
                                .border(1.dp, colors.border, RoundedCornerShape(14.dp))
                                .clickable(enabled = !exporting) { exportCurrent() }
                                .padding(horizontal = 14.dp, vertical = 13.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(LucideIcons.ImageDown, contentDescription = null, tint = colors.text, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(
                                if (exporting) "Menyiapkan PNG…" else "Ekspor bab ini ke PNG",
                                color = colors.text,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 14.sp,
                            )
                        }
                        exportNote?.let { note ->
                            Text(
                                note,
                                color = colors.muted,
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    } else if (isPdf) {
                        Text(
                            "Ekspor PNG tersedia untuk buku teks dan EPUB, bukan PDF.",
                            color = colors.muted,
                            fontSize = 11.5.sp,
                            modifier = Modifier.padding(top = 14.dp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CircleShape)
                            .background(colors.accent)
                            .clickable { settingsOpen = false }
                            .padding(vertical = 13.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text("Selesai", color = colors.onAccent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ReaderStateView(loading: Boolean, message: String, onBack: (() -> Unit)? = null) {
    val colors = LocalGydustColors.current
    Column(
        modifier = Modifier.fillMaxSize().padding(28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (loading) {
            CircularProgressIndicator(color = colors.accent, strokeWidth = 2.5.dp, modifier = Modifier.size(28.dp))
            Spacer(Modifier.height(14.dp))
            Text(message, color = colors.muted, fontSize = 13.sp, textAlign = TextAlign.Center)
        } else {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(colors.accentSoft),
                contentAlignment = Alignment.Center,
            ) {
                Text("!", color = colors.danger, fontWeight = FontWeight.Bold, fontSize = 20.sp)
            }
            Spacer(Modifier.height(14.dp))
            Text("Buku tidak bisa dibuka", style = MaterialTheme.typography.titleLarge, color = colors.text)
            Text(
                message,
                color = colors.muted,
                fontSize = 13.sp,
                lineHeight = 20.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 8.dp),
            )
            if (onBack != null) {
                Spacer(Modifier.height(18.dp))
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent)
                        .clickable { onBack() }
                        .padding(horizontal = 18.dp, vertical = 11.dp),
                ) {
                    Text("Kembali ke pustaka", color = colors.onAccent, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                }
            }
        }
    }
}
