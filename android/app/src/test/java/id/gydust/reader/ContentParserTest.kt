package id.gydust.reader

import id.gydust.reader.data.BookFormat
import id.gydust.reader.data.ChapterSplitter
import id.gydust.reader.data.ImportException
import id.gydust.reader.data.loadBookContent
import id.gydust.reader.data.parseEpub
import id.gydust.reader.data.parseGydustBackup
import id.gydust.reader.data.gydustBookHtml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class ContentParserTest {
    private fun sample(name: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, "samples/$name")
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        throw IllegalStateException("Sampel tidak ditemukan: $name")
    }

    @Test
    fun docxSampleHasCoverAndThreeChapters() {
        val content = loadBookContent(sample("contoh-surat-lama.docx"), BookFormat.DOCX)
        assertNotNull("Sampul dari judul buku harus ada", content.cover)
        assertEquals(3, content.chapters.size)
        assertEquals("Bab Satu: Surat Lama", content.chapters[0].title)
        assertEquals("Bab Dua: Balasan", content.chapters[1].title)
        assertEquals("Bab Tiga: Kabar", content.chapters[2].title)
        assertTrue(content.cover!!.contains("Surat Lama"))
    }

    @Test
    fun markdownSampleSplitsTwoChapters() {
        val content = loadBookContent(sample("contoh-catatan-markdown.md"), BookFormat.MD)
        assertEquals(2, content.chapters.size)
        assertEquals("Bab 1: Kopi di Pagi Hari", content.chapters[0].title)
        assertEquals("Bab 2: Sore yang Tenang", content.chapters[1].title)
        assertTrue(content.chapters[0].html.contains("<blockquote>"))
    }

    @Test
    fun htmlSampleSplitsAndRemovesScript() {
        val content = loadBookContent(sample("contoh-catatan-html.html"), BookFormat.HTML)
        assertEquals(2, content.chapters.size)
        assertEquals("Bab 1: Hujan Pertama", content.chapters[0].title)
        assertFalse("Script berbahaya harus dibuang", content.chapters.joinToString { it.html }.contains("DISERANG"))
        assertFalse(content.chapters.joinToString { it.html }.contains("<script"))
    }

    @Test
    fun txtSampleParses() {
        val content = loadBookContent(sample("contoh-teks-polos.txt"), BookFormat.TXT)
        assertTrue(content.chapters.isNotEmpty())
        assertTrue(content.chapters.joinToString { it.html }.isNotBlank())
    }

    @Test
    fun h2BecomesChapterWhenNoH1() {
        val content = ChapterSplitter.split("<div>Pembuka</div><h2>Bab A</h2><p>Isi A</p><h2>Bab B</h2><p>Isi B</p>")
        assertNotNull(content.cover)
        assertEquals(listOf("Bab A", "Bab B"), content.chapters.map { it.title })
    }

    @Test
    fun singleH1WithH2UsesH2AsChaptersAndH1AsCover() {
        val content = ChapterSplitter.split("<h1>Judul Buku</h1><p>oleh Putra</p><h2>Bab A</h2><p>Isi</p><h2>Bab B</h2><p>Isi</p>")
        assertEquals(listOf("Bab A", "Bab B"), content.chapters.map { it.title })
        assertNotNull(content.cover)
        assertTrue(content.cover!!.contains("Judul Buku"))
    }

    @Test
    fun epubSampleReadsMetadataAndChapters() {
        val doc = parseEpub(sample("contoh-jejak-pagi.epub"), "fallback")
        assertEquals("Jejak Pagi", doc.title)
        assertEquals(2, doc.chapters.size)
        assertTrue(doc.chapters[0].title.contains("Jendela Pagi"))
        assertTrue(doc.chapters[1].title.contains("Jalan Pulang"))
    }

    @Test
    fun gydustBackupParsesAndRendersHtml() {
        val raw = """
            {
              "schema": 2,
              "books": [
                {"id":"b1","title":"Buku Satu","author":"Penulis","createdAt":10,"updatedAt":20,"deletedAt":null},
                {"id":"b2","title":"Dihapus","author":"","createdAt":10,"updatedAt":20,"deletedAt":99}
              ],
              "chapters": [
                {"id":"c1","bookId":"b1","title":"Bab Satu","body":"Halo dunia\nBaris dua","spans":[{"start":0,"end":4,"style":"BOLD"}],"order":2,"createdAt":1,"updatedAt":2,"deletedAt":null},
                {"id":"c2","bookId":"b1","title":"Bab Dua","body":"Isi bab dua","spans":[],"order":1,"createdAt":1,"updatedAt":2,"deletedAt":null},
                {"id":"c3","bookId":"b1","title":"Dihapus","body":"x","spans":[],"order":3,"createdAt":1,"updatedAt":2,"deletedAt":5}
              ],
              "settings": {"lastDocId":"c2","profile":{"penName":"Nama Pena"}}
            }
        """.trimIndent()
        val data = parseGydustBackup(raw)
        assertEquals(1, data.books.size)
        assertEquals(listOf("c2", "c1"), data.chapters.map { it.id })
        assertEquals("c2", data.lastDocId)
        val html = gydustBookHtml(data.books[0], data.chapters, data.penName)
        assertTrue(html.contains("cover-doc"))
        assertTrue(html.contains("<h1>Bab Satu</h1>"))
        assertTrue(html.contains("<strong>Halo</strong>"))
        assertFalse("Heading bab tidak boleh h2 agar tidak memecah bab", html.contains("<h2>"))
        val split = ChapterSplitter.split(html)
        assertNotNull(split.cover)
        assertEquals(listOf("Bab Dua", "Bab Satu"), split.chapters.map { it.title })
    }

    @Test
    fun gydustBackupReadsNewerSchemaAndIgnoresUnknownFields() {
        // Gydust 1.7.0/25 menulis schema 3 dengan field baru (volumes, snapshots, tombstones).
        val raw = """
            {
              "schema": 3,
              "exportedAt": 1766000000000,
              "snapshots": [{"id":"s1","chapterId":"c1","body":"lama","kind":"auto","createdAt":1}],
              "tombstones": [{"id":"t1","kind":"book","targetId":"b9","deletedAt":5}],
              "books": [
                {"id":"b1","title":"Buku Baru","author":"Penulis","tags":["fiksi"],"cover":2,"volumes":[{"id":"v1","title":"Jilid 1"}],"createdAt":10,"updatedAt":20,"deletedAt":null}
              ],
              "chapters": [
                {"id":"c1","bookId":"b1","volumeId":"v1","title":"Bab Baru","body":"Isi bab dari versi baru","markdown":false,"spans":[],"order":1,"createdAt":1,"updatedAt":2,"deletedAt":null}
              ],
              "settings": {"lastDocId":"c1","profile":{"penName":"Nama Pena"},"futureField":{"x":1}}
            }
        """.trimIndent()
        val data = parseGydustBackup(raw)
        assertEquals(1, data.books.size)
        assertEquals("Buku Baru", data.books[0].title)
        assertEquals(1, data.chapters.size)
        assertEquals("Bab Baru", data.chapters[0].title)
        assertTrue(data.chapters[0].body.contains("versi baru"))
    }

    @Test
    fun gydustBackupReadsLegacyWebDocsFormat() {
        // Format web Gydust lama: bab ada di "docs", volume di array "volumes" terpisah,
        // dan dokumen bertanda markdown=true masih berisi Markdown.
        val raw = """
            {
              "schema": 1,
              "books": [
                {"id":"b1","title":"Buku Web Lama","author":"Penulis Web","color":"moss","tags":["fiksi"],"createdAt":10,"updatedAt":20},
                {"id":"b2","title":"Buku Dihapus","createdAt":10,"updatedAt":20,"deletedAt":5}
              ],
              "volumes": [
                {"id":"v2","bookId":"b1","title":"Bagian Dua","order":1},
                {"id":"v1","bookId":"b1","title":"Bagian Satu","order":0}
              ],
              "docs": [
                {"id":"d2","bookId":"b1","volumeId":"v2","title":"Bab Volume Dua","body":"# Judul Markdown\n\nIsi **tebal**","markdown":true,"order":1,"createdAt":1,"updatedAt":2},
                {"id":"d1","bookId":"b1","volumeId":"v1","title":"Bab Volume Satu","body":"Isi volume satu","markdown":false,"order":1,"createdAt":1,"updatedAt":2},
                {"id":"d0","bookId":"b1","title":"Bab Tanpa Volume","body":"Isi tanpa volume","order":0,"createdAt":1,"updatedAt":2},
                {"id":"dx","bookId":"b1","title":"Bab Dihapus","body":"x","deletedAt":50,"order":0,"createdAt":1,"updatedAt":2},
                {"id":"dz","bookId":"b2","title":"Bab Buku Dihapus","body":"x","order":0,"createdAt":1,"updatedAt":2}
              ],
              "settings": {"lastDocId":"d2","profile":{"penName":"Nama Pena"}}
            }
        """.trimIndent()
        val data = parseGydustBackup(raw)
        assertEquals(1, data.books.size)
        assertEquals("Buku Web Lama", data.books[0].title)
        assertEquals("Nama Pena", data.penName)
        assertEquals("d2", data.lastDocId)
        // Urutan volume mengikuti field order, lalu bab tanpa volume; bab dihapus dibuang.
        assertEquals(listOf("d1", "d2", "d0"), data.chapters.map { it.id })
        val html = gydustBookHtml(data.books[0], data.chapters, data.penName)
        assertTrue(html.contains("cover-doc"))
        assertTrue(html.contains("Penulis Web"))
        assertTrue(html.contains("<strong>tebal</strong>"))
        assertFalse("Heading markdown tidak boleh h1 agar tidak memecah bab", html.contains("<h1>Judul Markdown</h1>"))
        val split = ChapterSplitter.split(html)
        assertNotNull(split.cover)
        assertEquals(
            listOf("Bab Volume Satu", "Bab Volume Dua", "Bab Tanpa Volume"),
            split.chapters.map { it.title },
        )
    }

    @Test
    fun gydustBackupReadsVeryNewSchemaNumber() {
        val data = parseGydustBackup("""{"schema":99,"books":[],"chapters":[],"settings":{}}""")
        assertEquals(0, data.books.size)
    }

    @Test
    fun gydustBackupRejectsGarbage() {
        try {
            parseGydustBackup("bukan json")
            throw AssertionError("Seharusnya ditolak")
        } catch (e: ImportException) {
            assertTrue(e.message!!.contains("bukan backup Gydust"))
        }
        try {
            parseGydustBackup("[]")
            throw AssertionError("Seharusnya ditolak")
        } catch (e: ImportException) {
            assertTrue(e.message!!.contains("bukan backup Gydust"))
        }
        try {
            parseGydustBackup("""{"schema":3,"catatan":"bukan backup"}""")
            throw AssertionError("Seharusnya ditolak")
        } catch (e: ImportException) {
            assertTrue(e.message!!.contains("bukan backup Gydust"))
        }
        try {
            parseGydustBackup("""{"schema":0,"books":[],"chapters":[]}""")
            throw AssertionError("Seharusnya ditolak")
        } catch (e: ImportException) {
            assertTrue(e.message!!.contains("bukan backup Gydust"))
        }
    }

    @Test
    fun gydustEmptyBackupIsValid() {
        val data = parseGydustBackup("""{"schema":2,"books":[],"chapters":[],"settings":{}}""")
        assertEquals(0, data.books.size)
        assertNull(data.lastDocId)
    }
}
