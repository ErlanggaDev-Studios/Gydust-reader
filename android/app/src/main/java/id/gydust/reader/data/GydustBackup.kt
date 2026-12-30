package id.gydust.reader.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.jsoup.Jsoup
import java.io.File
import java.util.Locale

@Serializable
data class GydustSpanDto(
    val start: Int = 0,
    val end: Int = 0,
    val style: String = "",
)

@Serializable
data class GydustVolumeDto(
    val id: String = "",
    val bookId: String = "",
    val title: String = "",
    val order: Int = 0,
)

@Serializable
data class GydustBookDto(
    val id: String = "",
    val title: String = "",
    val author: String = "",
    val volumes: List<GydustVolumeDto> = emptyList(),
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
)

@Serializable
data class GydustChapterDto(
    val id: String = "",
    val bookId: String = "",
    val volumeId: String? = null,
    val title: String = "",
    val body: String = "",
    val spans: List<GydustSpanDto> = emptyList(),
    /** Cadangan web lama menandai isi Markdown dengan flag ini dan tanpa spans. */
    val markdown: Boolean = false,
    val order: Int = 0,
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deletedAt: Long? = null,
)

@Serializable
data class GydustProfileDto(val penName: String = "")

@Serializable
data class GydustSettingsDto(
    val lastDocId: String? = null,
    val profile: GydustProfileDto = GydustProfileDto(),
)

@Serializable
data class GydustBackupDto(
    val schema: Int = 1,
    val books: List<GydustBookDto> = emptyList(),
    val volumes: List<GydustVolumeDto> = emptyList(),
    val chapters: List<GydustChapterDto> = emptyList(),
<<<<<<< Updated upstream
    /** Cadangan web lama menyimpan bab di array "docs", bukan "chapters". */
=======
    // Cadangan web lama menyimpan bab di `docs`.
>>>>>>> Stashed changes
    val docs: List<GydustChapterDto> = emptyList(),
    val settings: GydustSettingsDto = GydustSettingsDto(),
    val readerLastDocId: String? = null,
)

data class GydustData(
    val books: List<GydustBookDto>,
    val chapters: List<GydustChapterDto>,
    val lastDocId: String?,
    val penName: String,
)

data class GydustApplyResult(
    val bookCount: Int,
    val chapterCount: Int,
    val importedProgressBook: String?,
    val importedProgressChapter: Int?,
    val removedCount: Int,
)

private val gydustJson = Json { ignoreUnknownKeys = true; isLenient = true; coerceInputValues = true }

fun parseGydustBackup(raw: String): GydustData {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) throw ImportException("Berkas backup Gydust kosong.")
    val element = try {
        gydustJson.parseToJsonElement(trimmed)
    } catch (_: Throwable) {
        throw ImportException("Berkas di Google Drive bukan backup Gydust yang valid.")
    }
    val root = element as? JsonObject
        ?: throw ImportException("Berkas di Google Drive bukan backup Gydust yang valid.")
    if (root["books"] !is JsonArray && root["chapters"] !is JsonArray && root["docs"] !is JsonArray) {
        throw ImportException("Berkas di Google Drive bukan backup Gydust yang valid.")
    }
    // Terima backup dari versi Gydust yang lebih baru: schema boleh berapa pun selama >= 1.
    // Field yang dikenal dibaca, field asing diabaikan. Hanya tolak kalau benar-benar rusak.
    val schema = root["schema"]
    if (schema != null && schema !is JsonNull) {
        val value = (schema as? JsonPrimitive)?.content?.toIntOrNull()
        if (value == null || value < 1) {
            throw ImportException("Berkas di Google Drive bukan backup Gydust yang valid.")
        }
    }
    val dto = try {
        gydustJson.decodeFromString<GydustBackupDto>(trimmed)
    } catch (_: Throwable) {
        throw ImportException("Berkas di Google Drive bukan backup Gydust yang valid.")
    }
    // Format web lama: buku di "books", bab di "docs", volume di array "volumes" terpisah.
    // Format baru (Android) memakai "chapters" dan volume di dalam buku. Pilih sesuai bentuk berkas.
    val legacyWeb = root["chapters"] !is JsonArray && root["docs"] is JsonArray
    val books = dto.books
        .filter { it.id.isNotBlank() && (it.deletedAt == null || it.deletedAt <= 0) }
        .map { book ->
            if (!legacyWeb || book.volumes.isNotEmpty()) book
            else {
                val legacyVolumes = dto.volumes
                    .filter { it.bookId == book.id && it.id.isNotBlank() }
                    .sortedBy { it.order }
                if (legacyVolumes.isEmpty()) book else book.copy(volumes = legacyVolumes)
            }
        }
    val bookIds = books.map { it.id }.toSet()
<<<<<<< Updated upstream
    val sourceChapters = if (legacyWeb) dto.docs else dto.chapters
    val allChapters = sourceChapters
        .filter { it.id.isNotBlank() && it.bookId in bookIds && (it.deletedAt == null || it.deletedAt <= 0) }
=======
    // Cadangan web lama menyimpan bab di `docs`; pakai sebagai cadangan bila `chapters` kosong.
    val rawChapters = dto.chapters.ifEmpty { dto.docs }
    val allChapters = rawChapters
        .filter { it.id.isNotBlank() && it.bookId in bookIds && it.deletedAt == null }
>>>>>>> Stashed changes
    val byOrder = compareBy<GydustChapterDto> { it.order }.thenBy { it.createdAt }
    val chapters = buildList {
        for (book in books) {
            val bookChapters = allChapters.filter { it.bookId == book.id }
            val ownVolumes = book.volumes.filter { it.id.isNotBlank() }
            val volumes = ownVolumes.ifEmpty {
                dto.volumes
                    .filter { it.bookId == book.id && it.id.isNotBlank() }
                    .sortedBy { it.order }
            }
            val knownVolumeIds = volumes.map { it.id }.toSet()
            for (volume in volumes) {
                addAll(bookChapters.filter { it.volumeId == volume.id }.sortedWith(byOrder))
            }
            // Bab tanpa volume, atau dengan volumeId tidak dikenal, tetap ditampilkan di belakang.
            addAll(
                bookChapters
                    .filter { it.volumeId.isNullOrBlank() || it.volumeId !in knownVolumeIds }
                    .sortedWith(byOrder),
            )
        }
    }
    return GydustData(
        books = books,
        chapters = chapters,
        lastDocId = dto.readerLastDocId?.takeIf { it.isNotBlank() }
            ?: dto.settings.lastDocId?.takeIf { it.isNotBlank() },
        penName = dto.settings.profile.penName.trim(),
    )
}

private fun renderInline(text: String, startOffset: Int, bold: BooleanArray, italic: BooleanArray, code: BooleanArray): String {
    if (text.isEmpty()) return ""
    val out = StringBuilder()
    var i = 0
    while (i < text.length) {
        val b = bold.getOrElse(startOffset + i) { false }
        val it = italic.getOrElse(startOffset + i) { false }
        val c = code.getOrElse(startOffset + i) { false }
        var j = i + 1
        while (j < text.length &&
            bold.getOrElse(startOffset + j) { false } == b &&
            italic.getOrElse(startOffset + j) { false } == it &&
            code.getOrElse(startOffset + j) { false } == c
        ) j++
        var segment = escapeHtml(text.substring(i, j))
        if (c) segment = "<code>$segment</code>"
        if (it) segment = "<em>$segment</em>"
        if (b) segment = "<strong>$segment</strong>"
        out.append(segment)
        i = j
    }
    return out.toString()
}

/** Ubah bab Gydust (teks polos + spans) menjadi HTML; heading memakai h3 agar tidak memicu pemecah bab. */
fun gydustChapterHtml(chapter: GydustChapterDto): String {
    if (chapter.markdown && chapter.spans.isEmpty() && chapter.body.isNotBlank()) {
        // Bab Markdown dari web lama: ubah ke HTML, lalu turunkan heading agar tidak memecah bab.
        val doc = Jsoup.parseBodyFragment(markdownToHtml(chapter.body))
        doc.select("h1, h2").tagName("h3")
        return doc.body().html().ifBlank { "<p>Bab ini belum berisi teks.</p>" }
    }
    val body = chapter.body
    val n = body.length
    val bold = BooleanArray(n)
    val italic = BooleanArray(n)
    val code = BooleanArray(n)
    val blockStyles = arrayOfNulls<String>(n)
    for (span in chapter.spans) {
        val from = span.start.coerceIn(0, n)
        val to = span.end.coerceIn(0, n)
        if (to <= from) continue
        when (span.style.uppercase(Locale.US)) {
            "BOLD" -> for (k in from until to) bold[k] = true
            "ITALIC" -> for (k in from until to) italic[k] = true
            "CODE" -> for (k in from until to) code[k] = true
            "HEADING", "BULLET", "QUOTE" -> for (k in from until to) blockStyles[k] = span.style.uppercase(Locale.US)
        }
    }
    val html = StringBuilder()
    var offset = 0
    var openList = false
    fun closeList() {
        if (openList) {
            html.append("</ul>")
            openList = false
        }
    }
    for (line in body.split('\n')) {
        val lineStart = offset
        offset += line.length + 1
        val trimmed = line.trim()
        if (trimmed.isEmpty()) {
            closeList()
            continue
        }
        val firstNonSpace = line.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val block = blockStyles.getOrElse(lineStart + firstNonSpace) { null }
        val inline = renderInline(line, lineStart, bold, italic, code)
        when (block) {
            "HEADING" -> {
                closeList()
                html.append("<h3>").append(inline).append("</h3>")
            }
            "QUOTE" -> {
                closeList()
                html.append("<blockquote><p>").append(inline).append("</p></blockquote>")
            }
            "BULLET" -> {
                if (!openList) {
                    html.append("<ul>")
                    openList = true
                }
                html.append("<li>").append(inline.trimStart()).append("</li>")
            }
            else -> {
                closeList()
                html.append("<p>").append(inline).append("</p>")
            }
        }
    }
    closeList()
    if (html.isBlank()) html.append("<p>Bab ini belum berisi teks.</p>")
    return html.toString()
}

fun gydustBookHtml(book: GydustBookDto, chapters: List<GydustChapterDto>, fallbackAuthor: String): String {
    val author = book.author.trim().ifEmpty { fallbackAuthor.trim() }
    val html = StringBuilder()
    html.append("<div class=\"cover-doc\">")
    html.append("<p><strong>").append(escapeHtml(book.title.ifBlank { "Tanpa judul" })).append("</strong></p>")
    if (author.isNotEmpty()) html.append("<p class=\"cover-author\">").append(escapeHtml(author)).append("</p>")
    html.append("</div>\n")
    if (chapters.isEmpty()) {
        html.append("<h1>Belum ada bab</h1><p>Buku ini belum berisi bab.</p>")
    } else {
        for (chapter in chapters) {
            html.append("<h1>").append(escapeHtml(chapter.title.ifBlank { "Bab" })).append("</h1>")
            html.append(gydustChapterHtml(chapter))
            html.append("\n")
        }
    }
    return html.toString()
}

/**
 * Terapkan backup Gydust ke Pustaka Reader. Hanya membaca: buku Gydust disimpan
 * sebagai berkas HTML dengan format GYDUST dan id "gydust-<id>".
 */
fun applyGydustBackup(
    store: ReaderStore,
    data: GydustData,
    lastAppliedDocId: String?,
    now: Long = System.currentTimeMillis(),
): GydustApplyResult {
    val existing = store.state.value.books
    val existingManaged = existing.filter { it.id.startsWith("gydust-") }.associateBy { it.id }
    val byBook = data.chapters.groupBy { it.bookId }
    val remoteIds = mutableSetOf<String>()

    for (dto in data.books) {
        val id = "gydust-${dto.id}"
        val chapters = byBook[dto.id].orEmpty()
        val html = gydustBookHtml(dto, chapters, data.penName)
        val fileName = "$id.html"
        val file: File = File(store.booksDir(), fileName)
        val bytes = html.toByteArray(Charsets.UTF_8)
        val changed = !file.isFile || file.length() != bytes.size.toLong() ||
            runCatching { file.readText(Charsets.UTF_8) != html }.getOrDefault(true)
        if (changed) file.writeBytes(bytes)
        val author = dto.author.trim().ifEmpty { data.penName }
        val previous = existing.firstOrNull { it.id == id }
        val revision = when {
            previous == null -> 1L
            changed -> previous.revision + 1L
            else -> previous.revision
        }
        val book = Book(
            id = id,
            title = dto.title.trim().ifEmpty { "Tanpa judul" },
            author = author,
            format = BookFormat.GYDUST,
            size = bytes.size.toLong(),
            addedAt = (dto.updatedAt.takeIf { it > 0 } ?: dto.createdAt.takeIf { it > 0 } ?: now),
            fileName = fileName,
            revision = revision,
        )
        remoteIds += id
        store.upsertBook(book)
    }

    var removed = 0
    // Cegah backup kosong menghapus seluruh buku gydust-* lokal dan progres bacanya.
    val skipPruning = data.books.isEmpty() && existingManaged.isNotEmpty()
    if (!skipPruning) {
        for (old in existingManaged.keys) {
            if (old !in remoteIds) {
                store.removeBook(old)
                removed++
            }
        }
    }

    var progressBook: String? = null
    var progressChapter: Int? = null
    val lastDocId = data.lastDocId
    if (lastDocId != null && lastDocId != lastAppliedDocId) {
        val chapter = data.chapters.firstOrNull { it.id == lastDocId }
        if (chapter != null) {
            val bookChapters = byBook[chapter.bookId].orEmpty()
            val index = bookChapters.indexOfFirst { it.id == lastDocId }
            if (index >= 0) {
                val bookId = "gydust-${chapter.bookId}"
                val local = store.getProgress(bookId)
                if (local == null || local.chapter == null) {
                    store.saveProgress(bookId, Progress(chapter = index, scroll = 0.0, updatedAt = now))
                    progressBook = bookId
                    progressChapter = index
                }
            }
        }
    }

    return GydustApplyResult(
        bookCount = data.books.size,
        chapterCount = data.chapters.size,
        importedProgressBook = progressBook,
        importedProgressChapter = progressChapter,
        removedCount = removed,
    )
}
