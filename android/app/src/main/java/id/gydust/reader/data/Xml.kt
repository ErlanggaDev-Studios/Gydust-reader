package id.gydust.reader.data

import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser

/** Pembantu XML untuk DOCX/EPUB. Nama tag dicocokkan tanpa awalan namespace. */
fun parseXml(xml: String): Document = Jsoup.parse(xml, "", Parser.xmlParser())

fun Element.xmlLocalName(): String = tagName().substringAfterLast(':').lowercase()

fun xmlElements(root: Element, local: String): List<Element> {
    val want = local.substringAfterLast(':').lowercase()
    return root.allElements.filter { it !== root && it.xmlLocalName() == want }
}

fun Element.xmlChild(local: String): Element? {
    val want = local.substringAfterLast(':').lowercase()
    return children().firstOrNull { it.xmlLocalName() == want }
}

fun Element.xmlAttr(local: String): String? {
    val want = local.substringAfterLast(':').lowercase()
    return attributes().firstOrNull { it.key.substringAfterLast(':').lowercase() == want }?.value
}

fun xmlProperty(root: Element, local: String): String {
    val want = local.substringAfterLast(':').lowercase()
    return xmlElements(root, want).firstOrNull { it.text().trim().isNotEmpty() }?.text()?.trim().orEmpty()
}

fun readZipFiles(file: java.io.File, limits: Int = 400, maxBytes: Long = 80L * 1024 * 1024): Map<String, ByteArray> {
    val files = LinkedHashMap<String, ByteArray>()
    var total = 0L
    try {
        java.util.zip.ZipInputStream(file.inputStream().buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (entry.isDirectory) continue
                if (files.size >= limits) throw ImportException("Isi paket terlalu besar untuk dibaca.")
                val out = java.io.ByteArrayOutputStream()
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = zip.read(buffer)
                    if (read < 0) break
                    total += read
                    if (total > maxBytes) throw ImportException("Isi paket terlalu besar untuk dibaca.")
                    out.write(buffer, 0, read)
                }
                files[entry.name] = out.toByteArray()
            }
        }
    } catch (e: ImportException) {
        throw e
    } catch (_: Exception) {
        throw ImportException("Berkas paket rusak atau bukan ZIP yang sah.")
    }
    if (files.isEmpty()) throw ImportException("Berkas paket kosong.")
    return files
}

fun zipEntry(files: Map<String, ByteArray>, name: String): ByteArray? {
    return files[name] ?: files.entries.firstOrNull { it.key.equals(name, ignoreCase = true) }?.value
}
