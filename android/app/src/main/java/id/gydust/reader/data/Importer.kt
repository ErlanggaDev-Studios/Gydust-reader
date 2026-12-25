package id.gydust.reader.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.tom_roush.pdfbox.pdmodel.PDDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import java.io.File
import java.util.UUID

private const val MAX_IMPORT_BYTES = 120L * 1024 * 1024

private val EXT_TO_FORMAT = mapOf(
    "epub" to BookFormat.EPUB,
    "pdf" to BookFormat.PDF,
    "docx" to BookFormat.DOCX,
    "html" to BookFormat.HTML,
    "htm" to BookFormat.HTML,
    "md" to BookFormat.MD,
    "markdown" to BookFormat.MD,
    "txt" to BookFormat.TXT,
)

data class FileMeta(val displayName: String, val size: Long?)

private fun queryFileMeta(context: Context, uri: Uri): FileMeta {
    var name: String? = null
    var size: Long? = null
    runCatching {
        context.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
            null,
            null,
            null,
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
            }
        }
    }
    return FileMeta(name ?: uri.lastPathSegment?.substringAfterLast('/') ?: "buku", size)
}

private fun titleFromName(name: String): String {
    return name.substringBeforeLast('.').replace('_', ' ').replace(Regex("\\s+"), " ").trim().ifEmpty { "Tanpa judul" }
}

private fun extensionOf(name: String): String = if (name.contains('.')) name.substringAfterLast('.').lowercase() else ""

private fun validatePdf(file: File): Pair<String, String> {
    val head = ByteArray(5)
    val read = file.inputStream().use { it.read(head) }
    if (read < 5 || String(head, 0, 5, Charsets.ISO_8859_1) != "%PDF-") {
        throw ImportException("PDF tidak bisa dibaca. File mungkin rusak atau terkunci kata sandi.")
    }
    var doc: PDDocument? = null
    try {
        doc = PDDocument.load(file)
        if (doc.numberOfPages <= 0) throw ImportException("PDF tidak bisa dibaca. File mungkin rusak atau terkunci kata sandi.")
        val info = doc.documentInformation
        val title = info?.title?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val author = info?.author?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        return title to author
    } catch (e: ImportException) {
        throw e
    } catch (_: Exception) {
        throw ImportException("PDF tidak bisa dibaca. File mungkin rusak atau terkunci kata sandi.")
    } finally {
        runCatching { doc?.close() }
    }
}

private fun validateDocx(file: File): Pair<String, String> {
    val files = try {
        readZipFiles(file)
    } catch (_: ImportException) {
        throw ImportException("DOCX tidak bisa dibaca. File mungkin rusak atau bukan dokumen Word yang valid.")
    }
    val document = zipEntry(files, "word/document.xml")
        ?: throw ImportException("DOCX tidak bisa dibaca. File mungkin rusak atau bukan dokumen Word yang valid.")
    val content = parseDocxContent(file)
    if (content.chapters.isEmpty()) throw ImportException("Dokumen Word tidak berisi teks yang bisa dibaca.")
    var title = ""
    var author = ""
    zipEntry(files, "docProps/core.xml")?.let { coreBytes ->
        val core = parseXml(String(coreBytes, Charsets.UTF_8))
        title = xmlProperty(core, "title")
        author = xmlProperty(core, "creator")
    }
    if (document.isEmpty()) throw ImportException("Dokumen Word tidak berisi teks yang bisa dibaca.")
    return title to author
}

private fun validateHtml(file: File): Pair<String, String> {
    val text = file.readText(Charsets.UTF_8)
    if (text.isBlank()) throw ImportException("File HTML kosong.")
    val doc = Jsoup.parse(text)
    val title = doc.title().replace(Regex("\\s+"), " ").trim()
    val author = doc.selectFirst("meta[name=author]")?.attr("content")?.trim().orEmpty()
    return title to author
}

/** Impor satu berkas dari pemilih dokumen Android. Semua berkas disalin ke penyimpanan aplikasi. */
suspend fun importUri(context: Context, uri: Uri, store: ReaderStore): Book = withContext(Dispatchers.IO) {
    val meta = queryFileMeta(context, uri)
    val ext = extensionOf(meta.displayName)
    val format = EXT_TO_FORMAT[ext]
        ?: throw ImportException(
            "Format \"${if (ext.isEmpty()) "tanpa ekstensi" else ".$ext"}\" tidak didukung. " +
                "Gunakan EPUB, PDF, DOCX, HTML, MD, atau TXT."
        )
    if (meta.size != null && meta.size == 0L) throw ImportException("File kosong.")

    val temp = File(store.booksDir(), "import-${UUID.randomUUID()}.tmp")
    try {
        context.contentResolver.openInputStream(uri)?.use { input ->
            temp.outputStream().buffered().use { output -> input.copyTo(output) }
        } ?: throw ImportException("File tidak bisa dibaca dari perangkat.")

        val size = temp.length()
        if (size == 0L) throw ImportException("File kosong.")
        if (size > MAX_IMPORT_BYTES) throw ImportException("File terlalu besar untuk diimpor (batas 120 MB).")

        val fallbackTitle = titleFromName(meta.displayName)
        val (metaTitle, metaAuthor) = when (format) {
            BookFormat.EPUB -> {
                val epub = parseEpub(temp, fallbackTitle)
                epub.title to epub.author
            }
            BookFormat.PDF -> validatePdf(temp)
            BookFormat.DOCX -> validateDocx(temp)
            BookFormat.HTML -> validateHtml(temp)
            BookFormat.MD -> {
                val text = temp.readText(Charsets.UTF_8)
                if (text.isBlank()) throw ImportException("File Markdown kosong.")
                "" to ""
            }
            BookFormat.TXT -> {
                val text = temp.readText(Charsets.UTF_8)
                if (text.isBlank()) throw ImportException("File teks kosong.")
                "" to ""
            }
            BookFormat.GYDUST -> throw ImportException("Format Gydust hanya berasal dari sinkron Google Drive.")
        }

        val id = UUID.randomUUID().toString()
        val fileName = "$id.${format.ext}"
        val target = File(store.booksDir(), fileName)
        if (!temp.renameTo(target)) {
            temp.copyTo(target, overwrite = true)
            temp.delete()
        }
        val book = Book(
            id = id,
            title = metaTitle.replace(Regex("\\s+"), " ").trim().take(200).ifEmpty { fallbackTitle },
            author = metaAuthor.replace(Regex("\\s+"), " ").trim().take(200),
            format = format,
            size = size,
            addedAt = System.currentTimeMillis(),
            fileName = fileName,
        )
        store.addBook(book)
        book
    } finally {
        if (temp.exists()) temp.delete()
    }
}
