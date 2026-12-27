package id.gydust.reader.data

import org.jsoup.Jsoup
import java.io.File
import java.net.URLDecoder

data class EpubChapter(
    val title: String,
    val html: String,
)

data class EpubDocument(
    val title: String,
    val author: String,
    val chapters: List<EpubChapter>,
)

private data class EpubItem(val id: String, val href: String, val mediaType: String, val properties: String)

private fun normalizeHref(href: String): String = href.substringBefore('#').replace(Regex("^\\.?/"), "")

private fun resolveEpubPath(baseDir: String, href: String): String {
    val decoded = try {
        URLDecoder.decode(href.replace("+", "%2B"), "UTF-8")
    } catch (_: Exception) {
        href
    }
    val combined = if (baseDir.isEmpty()) decoded else "$baseDir/$decoded"
    val out = mutableListOf<String>()
    for (part in combined.split('/')) {
        when {
            part.isEmpty() || part == "." -> continue
            part == ".." -> if (out.isNotEmpty()) out.removeAt(out.lastIndex)
            else -> out += part
        }
    }
    return out.joinToString("/")
}

/** Baca EPUB (EPUB 2/3) menjadi bab-bab berurutan sesuai spine. */
fun parseEpub(file: File, fallbackTitle: String = ""): EpubDocument {
    val files = try {
        readZipFiles(file)
    } catch (e: ImportException) {
        throw ImportException("EPUB tidak bisa dibaca. File mungkin rusak atau tidak lengkap.")
    }
    val encryption = zipEntry(files, "META-INF/encryption.xml")
    if (encryption != null) {
        val xml = String(encryption, Charsets.UTF_8)
        if (xml.contains("EncryptedData", ignoreCase = true) && xml.contains("CipherReference", ignoreCase = true)) {
            throw ImportException("EPUB ber-DRM atau terenkripsi tidak didukung.")
        }
    }
    val containerBytes = zipEntry(files, "META-INF/container.xml")
        ?: throw ImportException("EPUB tidak bisa dibaca. File mungkin rusak atau tidak lengkap.")
    val container = parseXml(String(containerBytes, Charsets.UTF_8))
    if (container.select("parsererror").isNotEmpty()) {
        throw ImportException("EPUB tidak bisa dibaca. File mungkin rusak atau tidak lengkap.")
    }
    val opfPath = xmlElements(container, "rootfile").firstOrNull()?.xmlAttr("full-path")
        ?: throw ImportException("EPUB tidak bisa dibaca. File mungkin rusak atau tidak lengkap.")
    val opfBytes = zipEntry(files, opfPath)
        ?: throw ImportException("EPUB tidak bisa dibaca. File mungkin rusak atau tidak lengkap.")
    val opf = parseXml(String(opfBytes, Charsets.UTF_8))
    if (opf.select("parsererror").isNotEmpty()) {
        throw ImportException("EPUB tidak bisa dibaca. File mungkin rusak atau tidak lengkap.")
    }
    val baseDir = opfPath.substringBeforeLast('/', "")

    val title = xmlProperty(opf, "title").ifEmpty { fallbackTitle }
    val author = xmlProperty(opf, "creator")

    val manifest = LinkedHashMap<String, EpubItem>()
    for (item in xmlElements(opf, "item")) {
        val id = item.xmlAttr("id") ?: continue
        val href = item.xmlAttr("href") ?: continue
        manifest[id] = EpubItem(
            id = id,
            href = resolveEpubPath(baseDir, href),
            mediaType = item.xmlAttr("media-type").orEmpty(),
            properties = item.xmlAttr("properties").orEmpty(),
        )
    }

    val spineIds = xmlElements(opf, "itemref").mapNotNull { element ->
        val idref = element.xmlAttr("idref") ?: return@mapNotNull null
        if (element.xmlAttr("linear").equals("no", ignoreCase = true)) return@mapNotNull null
        idref
    }
    if (spineIds.isEmpty()) throw ImportException("EPUB tidak memuat daftar isi (spine).")

    // Daftar isi dari nav.xhtml (EPUB3) atau toc.ncx (EPUB2).
    val navMap = HashMap<String, String>()
    val navItem = manifest.values.firstOrNull { it.properties.split(Regex("\\s+")).contains("nav") }
    val navBytes = navItem?.let { zipEntry(files, it.href) }
    if (navBytes != null) {
        val navDoc = Jsoup.parse(String(navBytes, Charsets.UTF_8))
        val navDir = navItem.href.substringBeforeLast('/', "")
        for (a in navDoc.select("nav a, a[href]")) {
            val href = a.attr("href")
            val label = a.text().replace(Regex("\\s+"), " ").trim()
            if (href.isBlank() || label.isBlank()) continue
            val resolved = resolveEpubPath(navDir, href).substringBefore('#')
            navMap[resolved] = label
            navMap[resolved.substringAfterLast('/')] = label
        }
    } else {
        val ncxItem = manifest.values.firstOrNull { it.mediaType.contains("dtbncx", true) || it.href.endsWith(".ncx", true) }
        val ncxBytes = ncxItem?.let { zipEntry(files, it.href) }
        if (ncxBytes != null) {
            val ncxDoc = parseXml(String(ncxBytes, Charsets.UTF_8))
            val ncxDir = ncxItem.href.substringBeforeLast('/', "")
            for (nav in xmlElements(ncxDoc, "navPoint")) {
                val label = xmlElements(nav, "navLabel").firstOrNull()?.text()?.trim().orEmpty()
                val src = xmlElements(nav, "content").firstOrNull()?.xmlAttr("src").orEmpty()
                if (label.isEmpty() || src.isEmpty()) continue
                val resolved = resolveEpubPath(ncxDir, src).substringBefore('#')
                navMap[resolved] = label
                navMap[resolved.substringAfterLast('/')] = label
            }
        }
    }

    val chapters = mutableListOf<EpubChapter>()
    for (id in spineIds) {
        val item = manifest[id] ?: continue
        if (!Regex("xhtml|html", RegexOption.IGNORE_CASE).containsMatchIn(item.mediaType + item.href)) continue
        val bytes = zipEntry(files, item.href) ?: continue
        val doc = Jsoup.parse(String(bytes, Charsets.UTF_8))
        val body = doc.body()
        body.select("script,style,iframe,object,embed,form,input,button,textarea,select").remove()
        ChapterSplitter.clean(body)
        val heading = body.selectFirst("h1,h2,h3")?.text()?.replace(Regex("\\s+"), " ")?.trim().orEmpty()
        val label = navMap[item.href.substringBefore('#')]
            ?: navMap[item.href.substringAfterLast('/')]
            ?: heading
            ?: "Bab ${chapters.size + 1}"
        chapters += EpubChapter(title = label.take(120), html = body.html())
    }
    if (chapters.isEmpty()) throw ImportException("EPUB tidak memuat teks yang bisa dibaca.")
    return EpubDocument(title = title, author = author, chapters = chapters)
}
