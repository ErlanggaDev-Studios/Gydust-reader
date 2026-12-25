package id.gydust.reader.data

import org.commonmark.parser.Parser
import org.commonmark.renderer.html.HtmlRenderer
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import java.io.File

data class Chapter(
    val title: String,
    val html: String,
)

/** Pembaca teks: DOCX, HTML, Markdown, TXT. EPUB punya parser sendiri. */
data class BookContent(
    val chapters: List<Chapter>,
    /** Isi pembuka/sampul di luar daftar bab (null bila tidak ada). */
    val cover: String?,
)

fun escapeHtml(text: String): String = text
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")
    .replace("\"", "&quot;")

object ChapterSplitter {
    private const val DROP_SELECTOR =
        "script,style,iframe,link,meta,object,embed,form,input,button,textarea,select"

    private fun clean(root: Element) {
        root.select(DROP_SELECTOR).remove()
        for (el in root.allElements) {
            val attrs = el.attributes().asList().toList()
            for (attr in attrs) {
                val key = attr.key.lowercase()
                if (key.startsWith("on")) el.removeAttr(attr.key)
                else if ((key == "href" || key == "src") && attr.value.trim().lowercase().startsWith("javascript:")) {
                    el.removeAttr(attr.key)
                }
            }
        }
    }

    private fun hasMeaningfulHtml(html: String): Boolean {
        val body = Jsoup.parseBodyFragment(html).body()
        return body.text().isNotBlank() || body.selectFirst("img,svg,table,hr") != null
    }

    /**
     * Aturan sama dengan versi web:
     * - H1 menjadi batas bab; bila tidak ada H1, H2 menjadi batas bab.
     * - Bila hanya ada satu H1 di awal diikuti H2 (ekspor Gydust), H1 jadi judul sampul
     *   dan H2 menjadi batas bab.
     * - Semua isi sebelum heading pertama menjadi layar sampul, bukan bab.
     */
    fun split(html: String): BookContent {
        val doc = Jsoup.parseBodyFragment(html)
        val body = doc.body()
        clean(body)
        val h1s = body.select("h1")
        val h2s = body.select("h2")
        if (h1s.isEmpty() && h2s.isEmpty()) {
            val fallback = body.html().trim().ifEmpty { "<p>Dokumen ini tidak berisi teks.</p>" }
            return BookContent(chapters = listOf(Chapter("Bacaan", fallback)), cover = null)
        }

        val headingTag = when {
            h1s.isEmpty() -> "h2"
            h1s.size == 1 && h2s.isNotEmpty() -> "h2"
            else -> "h1"
        }

        val cover = Element("div")
        var coverUsed = false
        if (headingTag == "h2" && h1s.size == 1) {
            val titleNode = h1s.first()!!
            cover.appendChild(titleNode.clone())
            coverUsed = true
            titleNode.remove()
        }

        val chapters = mutableListOf<Chapter>()
        var current: Element? = null
        var title = ""
        var sawHeading = false

        fun flush() {
            val el = current ?: return
            if (el.text().isNotBlank() || el.selectFirst("img,table,hr") != null) {
                chapters += Chapter(title.ifEmpty { "Pembuka" }, el.html())
            }
            current = null
        }

        fun append(node: Node) {
            if (!sawHeading) {
                cover.appendChild(node)
                coverUsed = true
                return
            }
            val target = current ?: Element("div").also { current = it }
            target.appendChild(node)
        }

        fun walk(parent: Element) {
            val children = parent.childNodes().toList()
            for (node in children) {
                if (node is Element) {
                    if (node.tagName().equals(headingTag, ignoreCase = true)) {
                        flush()
                        title = node.text().replace(Regex("\\s+"), " ").trim().ifEmpty { "Bab" }.take(120)
                        current = Element("div")
                        sawHeading = true
                        node.remove()
                        continue
                    }
                    if (node.selectFirst(headingTag) != null) {
                        walk(node)
                        node.remove()
                        continue
                    }
                }
                append(node)
            }
        }

        walk(body)
        flush()

        if (chapters.isEmpty()) {
            val fallback = body.html().trim().ifEmpty { "<p>Dokumen ini tidak berisi teks.</p>" }
            return BookContent(chapters = listOf(Chapter("Bacaan", fallback)), cover = null)
        }

        val coverHtml = if (coverUsed) cover.html().trim() else ""
        return BookContent(
            chapters = chapters,
            cover = coverHtml.takeIf { it.isNotEmpty() && hasMeaningfulHtml(it) },
        )
    }
}

/** Ubah teks polos menjadi HTML; baris yang mirip judul bab dijadikan H1/H2. */
fun textToHtml(text: String): String {
    val blocks = text.replace(Regex("\\r\\n?"), "\n").split(Regex("\\n\\s*\\n+")).map { it.trim() }.filter { it.isNotEmpty() }
    val total = blocks.size
    val chapterLine = Regex("^(bab|chapter|bagian|prolog|epilog|pendahuluan|penutup)\\b", RegexOption.IGNORE_CASE)
    return blocks.mapIndexed { index, block ->
        val lines = block.split('\n')
        val single = if (lines.size == 1) lines[0].trim() else ""
        val md = Regex("^(#{1,6})\\s+(.+)$").find(single)
        when {
            md != null -> {
                val level = md.groupValues[1].length.coerceIn(1, 3)
                "<h$level>${escapeHtml(md.groupValues[2].trim())}</h$level>"
            }
            single.isNotEmpty() && single.length <= 120 && chapterLine.containsMatchIn(single) ->
                "<h1>${escapeHtml(single)}</h1>"
            index == 0 && total > 1 && single.isNotEmpty() && single.length <= 70 &&
                !Regex("[.!?,;:]$").containsMatchIn(single) ->
                "<h1>${escapeHtml(single)}</h1>"
            single.length in 3..80 && single == single.uppercase() && single.any { it.isLetter() } ->
                "<h2>${escapeHtml(single)}</h2>"
            else -> "<p>${escapeHtml(block).replace("\n", "<br />")}</p>"
        }
    }.joinToString("\n")
}

fun markdownToHtml(text: String): String {
    val parser = Parser.builder().build()
    val renderer = HtmlRenderer.builder().escapeHtml(true).build()
    return renderer.render(parser.parse(text))
}

fun parseDocxContent(file: File): BookContent {
    val files = try {
        readZipFiles(file)
    } catch (e: ImportException) {
        throw ImportException("Dokumen Word tidak bisa dibaca. File mungkin rusak atau bukan file .docx yang valid.")
    }
    val documentBytes = zipEntry(files, "word/document.xml")
        ?: throw ImportException("Dokumen Word tidak bisa dibaca. File mungkin rusak atau bukan file .docx yang valid.")
    val doc = parseXml(String(documentBytes, Charsets.UTF_8))
    if (doc.select("parsererror").isNotEmpty()) {
        throw ImportException("Dokumen Word tidak bisa dibaca. File mungkin rusak atau bukan file .docx yang valid.")
    }
    val body = xmlElements(doc, "body").firstOrNull() ?: doc
    val html = StringBuilder()
    for (p in xmlElements(body, "p")) {
        val props = p.xmlChild("pPr")
        val styleId = props?.xmlChild("pStyle")?.xmlAttr("val").orEmpty()
        val runs = xmlElements(p, "r")
        val textParts = mutableListOf<String>()
        var hasText = false
        var allBold = true
        var maxSize = 0
        for (run in runs) {
            val text = xmlElements(run, "t").joinToString("") { it.text() }
            if (text.isBlank()) continue
            hasText = true
            textParts += text
            val rPr = run.xmlChild("rPr")
            if (rPr == null) {
                allBold = false
                continue
            }
            val boldEl = rPr.xmlChild("b")
            val boldVal = boldEl?.xmlAttr("val")
            if (boldEl == null || boldVal == "0" || boldVal.equals("false", ignoreCase = true)) allBold = false
            val szEl = rPr.xmlChild("sz")
            val szVal = szEl?.xmlAttr("val")?.toIntOrNull() ?: 0
            if (szVal > maxSize) maxSize = szVal
        }
        if (!hasText) continue
        val text = textParts.joinToString("").trim()
        if (text.isEmpty()) continue
        val styleLower = styleId.lowercase().replace(" ", "")
        val tag = when {
            styleLower.contains("heading1") || styleLower == "1" -> "h1"
            styleLower.contains("heading2") || styleLower == "2" -> "h2"
            styleLower.contains("heading3") || styleLower == "3" -> "h3"
            styleLower.contains("title") -> "p"
            styleId.isBlank() && allBold && maxSize in 36..51 -> "h1"
            styleId.isBlank() && allBold && maxSize in 28..35 -> "h2"
            else -> "p"
        }
        val escaped = escapeHtml(text)
        if (styleLower.contains("title")) html.append("<p><strong>$escaped</strong></p>")
        else html.append("<$tag>$escaped</$tag>")
    }
    if (html.isBlank()) throw ImportException("Dokumen Word tidak berisi teks yang bisa dibaca.")
    return ChapterSplitter.split(html.toString())
}

fun parseHtmlContent(text: String): BookContent {
    if (text.isBlank()) throw ImportException("File HTML kosong.")
    val body = Jsoup.parse(text).body().html()
    return ChapterSplitter.split(body)
}

fun parseMarkdownContent(text: String): BookContent {
    if (text.isBlank()) throw ImportException("File Markdown kosong.")
    return ChapterSplitter.split(markdownToHtml(text))
}

fun parseTxtContent(text: String): BookContent {
    if (text.isBlank()) throw ImportException("File teks kosong.")
    return ChapterSplitter.split(textToHtml(text))
}

fun loadBookContent(file: File, format: BookFormat): BookContent = when (format) {
    BookFormat.DOCX -> parseDocxContent(file)
    BookFormat.HTML, BookFormat.GYDUST -> parseHtmlContent(file.readText(Charsets.UTF_8))
    BookFormat.MD -> parseMarkdownContent(file.readText(Charsets.UTF_8))
    BookFormat.TXT -> parseTxtContent(file.readText(Charsets.UTF_8))
    else -> throw ImportException("Format ini bukan pembaca teks.")
}
