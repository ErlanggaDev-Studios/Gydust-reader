package id.gydust.reader.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

/** Penyimpanan lokal sederhana berbasis JSON + berkas buku di filesDir. Tanpa akun dan tanpa server. */
class ReaderStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val root = File(context.filesDir, "gydust-reader").apply { mkdirs() }
    private val booksDir = File(root, "books").apply { mkdirs() }
    private val booksFile = File(root, "books.json")
    private val settingsFile = File(root, "settings.json")
    private val progressFile = File(root, "progress.json")

    private val _state = MutableStateFlow(AppState())
    val state: StateFlow<AppState> = _state.asStateFlow()

    private var progressMap: Map<String, Progress> = emptyMap()

    init {
        val books = runCatching { json.decodeFromString<List<Book>>(booksFile.readText()) }.getOrDefault(emptyList())
            .filter { bookFile(it).isFile }
            .sortedByDescending { it.addedAt }
        val settings = runCatching { json.decodeFromString<Settings>(settingsFile.readText()) }.getOrDefault(Settings())
            .let {
                it.copy(
                    fontSize = it.fontSize.coerceIn(FONT_MIN, FONT_MAX),
                    fontFamily = FontCatalog.byKey(it.fontFamily).key,
                )
            }
        progressMap = runCatching { json.decodeFromString<Map<String, Progress>>(progressFile.readText()) }.getOrDefault(emptyMap())
        _state.value = AppState(books = books, settings = settings)
    }

    fun booksDir(): File = booksDir

    fun bookFile(book: Book): File = File(booksDir, book.fileName)

    @Synchronized
    fun addBook(book: Book) {
        val next = (listOf(book) + _state.value.books).sortedByDescending { it.addedAt }
        _state.value = _state.value.copy(books = next)
        writeAtomic(booksFile, json.encodeToString(next))
    }

    /** Tambah atau ganti buku dengan id yang sama (dipakai sync Gydust). */
    @Synchronized
    fun upsertBook(book: Book) {
        val next = (_state.value.books.filterNot { it.id == book.id } + book).sortedByDescending { it.addedAt }
        _state.value = _state.value.copy(books = next)
        writeAtomic(booksFile, json.encodeToString(next))
    }

    @Synchronized
    fun removeBook(id: String) {
        val current = _state.value.books
        val target = current.firstOrNull { it.id == id }
        if (target != null) runCatching { bookFile(target).delete() }
        val next = current.filterNot { it.id == id }
        _state.value = _state.value.copy(books = next)
        writeAtomic(booksFile, json.encodeToString(next))
        if (progressMap.containsKey(id)) {
            progressMap = progressMap - id
            writeAtomic(progressFile, json.encodeToString(progressMap))
        }
    }

    @Synchronized
    fun updateSettings(next: Settings) {
        val safe = next.copy(
            fontSize = next.fontSize.coerceIn(FONT_MIN, FONT_MAX),
            fontFamily = FontCatalog.byKey(next.fontFamily).key,
        )
        _state.value = _state.value.copy(settings = safe)
        writeAtomic(settingsFile, json.encodeToString(safe))
    }

    @Synchronized
    fun getProgress(bookId: String): Progress? = progressMap[bookId]

    @Synchronized
    fun saveProgress(bookId: String, progress: Progress) {
        val next = progressMap + (bookId to progress.copy(updatedAt = System.currentTimeMillis()))
        progressMap = next
        writeAtomic(progressFile, json.encodeToString(next))
    }

    private fun writeAtomic(target: File, content: String) {
        runCatching {
            val temp = File(target.parentFile, "${target.name}.tmp")
            temp.writeText(content, Charsets.UTF_8)
            if (!temp.renameTo(target)) {
                target.writeText(content, Charsets.UTF_8)
                temp.delete()
            }
        }
    }

    companion object {
        const val FONT_MIN = 80
        const val FONT_MAX = 200
        const val FONT_STEP = 10
    }
}
