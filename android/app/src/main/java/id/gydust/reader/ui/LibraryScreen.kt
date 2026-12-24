package id.gydust.reader.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.gydust.reader.data.Book
import id.gydust.reader.data.BookFormat
import id.gydust.reader.data.ImportException
import id.gydust.reader.data.ReaderStore
import id.gydust.reader.data.importUri
import id.gydust.reader.ui.theme.Literata
import id.gydust.reader.ui.theme.LocalGydustColors
import kotlinx.coroutines.launch
import kotlin.math.abs

private fun formatSize(bytes: Long): String = when {
    bytes < 1024 -> "$bytes B"
    bytes < 1024 * 1024 -> "${Math.round(bytes / 1024.0)} KB"
    else -> String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

private fun hueFor(seed: String): Float {
    var h = 0L
    for (ch in seed) h = (h * 31 + ch.code) % 360
    return h.toFloat()
}

@Composable
fun LibraryScreen(
    books: List<Book>,
    store: ReaderStore,
    onOpenBook: (Book) -> Unit,
) {
    val colors = LocalGydustColors.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var importing by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<Book?>(null) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            importing = true
            var added = 0
            val errors = mutableListOf<String>()
            for (uri in uris) {
                try {
                    val book = importUri(context, uri, store)
                    added++
                    Toast.makeText(context, "\"${book.title}\" ditambahkan ke pustaka.", Toast.LENGTH_SHORT).show()
                } catch (e: ImportException) {
                    errors += e.message ?: "Berkas tidak bisa diimpor."
                } catch (e: Throwable) {
                    errors += "Berkas tidak bisa diimpor: ${e.message ?: "terjadi kesalahan"}."
                }
            }
            importing = false
            if (errors.isNotEmpty()) {
                Toast.makeText(context, errors.joinToString("\n"), Toast.LENGTH_LONG).show()
            } else if (added > 1) {
                Toast.makeText(context, "$added buku ditambahkan ke pustaka.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        GydustTopBar(
            title = "Pustaka",
            subtitle = if (books.isEmpty()) "Belum ada buku" else "${books.size} buku · ${books.map { it.format }.distinct().size} format",
            actions = {
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(colors.accent)
                        .clickable(enabled = !importing) { picker.launch(arrayOf("*/*")) }
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(LucideIcons.Plus, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tambah buku", color = colors.onAccent, fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                }
            },
        )
        if (importing) {
            LinearProgressIndicator(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                color = colors.accent,
                trackColor = colors.border,
            )
            Text("Mengimpor buku…", color = colors.muted, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 18.dp, vertical = 6.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 10.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Rak buku", fontFamily = Literata, fontWeight = FontWeight.Bold, fontSize = 19.sp, color = colors.text)
            Text("${books.size} buku", color = colors.muted, fontSize = 12.sp)
        }
        if (books.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                GydustCard(modifier = Modifier.fillMaxWidth()) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(bottom = 12.dp)) {
                            Box(Modifier.width(30.dp).height(44.dp).clip(RoundedCornerShape(6.dp)).background(colors.accentSoft))
                            Box(Modifier.width(30.dp).height(56.dp).clip(RoundedCornerShape(6.dp)).background(colors.accent))
                            Box(Modifier.width(30.dp).height(40.dp).clip(RoundedCornerShape(6.dp)).background(colors.border))
                        }
                        Text("Mulai dari satu file", fontFamily = Literata, fontWeight = FontWeight.Bold, fontSize = 20.sp, color = colors.text)
                        Text(
                            "Tambahkan EPUB, PDF, DOCX, HTML, Markdown, atau TXT dari penyimpanan HP. Buku akan muncul di sini dan bisa langsung dibaca.",
                            color = colors.muted,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                            modifier = Modifier.padding(top = 8.dp, bottom = 14.dp),
                        )
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(colors.accent)
                                .clickable { picker.launch(arrayOf("*/*")) }
                                .padding(horizontal = 18.dp, vertical = 11.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(LucideIcons.Plus, contentDescription = null, tint = colors.onAccent, modifier = Modifier.size(17.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Pilih file buku", color = colors.onAccent, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                    }
                }
                Text(
                    "Tanpa akun. Tanpa server. Data hanya ada di perangkat ini.",
                    color = colors.muted,
                    fontSize = 11.5.sp,
                    modifier = Modifier.padding(top = 24.dp, bottom = 90.dp),
                )
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 142.dp),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 96.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(books, key = { it.id }) { book ->
                    BookCard(book = book, onOpen = { onOpenBook(book) }, onDelete = { deleteTarget = book })
                }
            }
        }
    }

    deleteTarget?.let { target ->
        ConfirmDialog(
            title = "Hapus buku?",
            text = "Hapus \"${target.title}\" dari pustaka? Progres bacanya juga ikut dihapus.",
            confirmLabel = "Hapus",
            onConfirm = {
                store.removeBook(target.id)
                deleteTarget = null
                Toast.makeText(context, "\"${target.title}\" dihapus.", Toast.LENGTH_SHORT).show()
            },
            onDismiss = { deleteTarget = null },
        )
    }
}

@Composable
private fun BookCard(book: Book, onOpen: () -> Unit, onDelete: () -> Unit) {
    val colors = LocalGydustColors.current
    val hue = hueFor(book.id + book.title)
    val start = Color.hsl(hue, 0.34f, 0.86f)
    val end = Color.hsl((hue + 28f) % 360f, 0.30f, 0.72f)
    val ink = Color.hsl(hue, 0.34f, 0.22f)
    Column(modifier = Modifier.clip(RoundedCornerShape(12.dp))) {
        Box(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(0.75f)
                    .clip(RoundedCornerShape(8.dp, 14.dp, 14.dp, 8.dp))
                    .background(Brush.linearGradient(listOf(start, end)))
                    .clickable(onClick = onOpen)
                    .padding(start = 20.dp, end = 12.dp, top = 14.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    book.title,
                    fontFamily = Literata,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    lineHeight = 19.sp,
                    color = ink,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(end = 26.dp),
                )
                Text(
                    book.author.ifBlank { "Penulis tidak diketahui" },
                    color = ink.copy(alpha = 0.75f),
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(4.dp)
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(colors.surface.copy(alpha = 0.92f)),
            ) {
                Icon(LucideIcons.Trash2, contentDescription = "Hapus ${book.title}", tint = colors.danger, modifier = Modifier.size(16.dp))
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(onClick = onOpen)
                .padding(top = 7.dp, start = 2.dp, end = 2.dp),
        ) {
            Text(
                book.title,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = colors.text,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                book.author.ifBlank { "Penulis tidak diketahui" },
                color = colors.muted,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 5.dp)) {
                TagChip(book.format.label)
                TagChip(formatSize(book.size), quiet = true)
            }
        }
    }
}
