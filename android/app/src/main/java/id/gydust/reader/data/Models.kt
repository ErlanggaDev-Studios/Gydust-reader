package id.gydust.reader.data

import kotlinx.serialization.Serializable

@Serializable
enum class BookFormat(val label: String, val ext: String, val mime: String) {
    EPUB("EPUB", "epub", "application/epub+zip"),
    PDF("PDF", "pdf", "application/pdf"),
    DOCX("DOCX", "docx", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    HTML("HTML", "html", "text/html"),
    MD("Markdown", "md", "text/markdown"),
    TXT("TXT", "txt", "text/plain"),
    GYDUST("Gydust", "html", "text/html"),
}

@Serializable
data class Book(
    val id: String,
    val title: String,
    val author: String = "",
    val format: BookFormat,
    val size: Long,
    val addedAt: Long,
    val fileName: String,
    /** Naik saat isi buku dari sync berubah, supaya pembaca yang terbuka tahu harus memuat ulang. */
    val revision: Long = 0L,
)

@Serializable
enum class Theme(val label: String) {
    LIGHT("Terang"),
    SEPIA("Sepia"),
    DARK("Gelap"),
}

@Serializable
data class Settings(
    val theme: Theme = Theme.LIGHT,
    val fontSize: Int = 100,
    val fontFamily: String = FontCatalog.DEFAULT_KEY,
)

@Serializable
data class Progress(
    val chapter: Int? = null,
    val scroll: Double? = null,
    val page: Int? = null,
    val updatedAt: Long = 0L,
)

data class AppState(
    val books: List<Book> = emptyList(),
    val settings: Settings = Settings(),
)

class ImportException(message: String) : Exception(message)
