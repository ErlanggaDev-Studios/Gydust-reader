package id.gydust.reader.export

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.text.LineBreaker
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import id.gydust.reader.R
import id.gydust.reader.data.Theme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class ExportResult(
    val filename: String,
    val imageCount: Int,
    val location: String,
)

private data class Palette(
    val bg: Int,
    val ink: Int,
    val muted: Int,
    val accent: Int,
    val border: Int,
)

private fun palette(theme: Theme): Palette = when (theme) {
    Theme.LIGHT -> Palette(Color.parseColor("#f4efe4"), Color.parseColor("#241f18"), Color.parseColor("#6b5f4f"), Color.parseColor("#1f6b5a"), Color.parseColor("#ded3c0"))
    Theme.SEPIA -> Palette(Color.parseColor("#ebdfc9"), Color.parseColor("#2a2117"), Color.parseColor("#665741"), Color.parseColor("#1f6b5a"), Color.parseColor("#d9c8ac"))
    Theme.DARK -> Palette(Color.parseColor("#111615"), Color.parseColor("#ece7db"), Color.parseColor("#a6b3ac"), Color.parseColor("#7fc1ae"), Color.parseColor("#2a3834"))
}

private data class Block(val kind: String, val text: String)

private fun collectBlocks(element: Element, out: MutableList<Block>) {
    for (node in element.childNodes()) {
        if (node is org.jsoup.nodes.TextNode) {
            val text = node.text().replace(Regex("\\s+"), " ").trim()
            if (text.isNotEmpty()) out += Block("p", text)
            continue
        }
        if (node !is Element) continue
        val tag = node.tagName().lowercase()
        val text = node.text().replace(Regex("\\s+"), " ").trim()
        when (tag) {
            "h1" -> if (text.isNotEmpty()) out += Block("h1", text)
            "h2" -> if (text.isNotEmpty()) out += Block("h2", text)
            "h3", "h4" -> if (text.isNotEmpty()) out += Block("h3", text)
            "p" -> if (text.isNotEmpty()) out += Block("p", text)
            "blockquote" -> if (text.isNotEmpty()) out += Block("quote", text)
            "ul", "ol" -> for (li in node.children()) {
                if (li.tagName().equals("li", true)) {
                    val item = li.text().replace(Regex("\\s+"), " ").trim()
                    if (item.isNotEmpty()) out += Block("li", item)
                }
            }
            "pre" -> {
                val raw = node.wholeText().trimEnd()
                if (raw.isNotEmpty()) out += Block("code", raw)
            }
            "hr" -> out += Block("hr", "")
            "img" -> {
                val alt = node.attr("alt").trim()
                if (alt.isNotEmpty()) out += Block("p", "[Gambar: $alt]")
            }
            "div", "section", "article", "main", "figure", "table", "tbody", "tr" -> collectBlocks(node, out)
            else -> if (text.isNotEmpty()) out += Block("p", text)
        }
    }
}

private fun blocksFromHtml(html: String): List<Block> {
    val body = Jsoup.parseBodyFragment(html).body()
    val out = mutableListOf<Block>()
    collectBlocks(body, out)
    return out
}

private data class Spec(
    val size: Float,
    val lineMult: Float,
    val before: Float,
    val after: Float,
    val bold: Boolean,
    val italic: Boolean,
    val indent: Float,
    val color: Int,
    val bullet: Boolean,
    val mono: Boolean,
)

private fun specFor(kind: String, p: Palette): Spec = when (kind) {
    "h1" -> Spec(40f, 1.28f, 30f, 14f, true, false, 0f, p.ink, false, false)
    "h2" -> Spec(32f, 1.3f, 26f, 12f, true, false, 0f, p.ink, false, false)
    "h3" -> Spec(26f, 1.35f, 22f, 10f, true, false, 0f, p.ink, false, false)
    "quote" -> Spec(23f, 1.7f, 8f, 16f, false, true, 26f, p.muted, false, false)
    "li" -> Spec(23f, 1.7f, 0f, 8f, false, false, 26f, p.ink, true, false)
    "code" -> Spec(19f, 1.55f, 8f, 16f, false, false, 16f, p.ink, false, true)
    else -> Spec(23f, 1.72f, 0f, 18f, false, false, 0f, p.ink, false, false)
}

private class Fonts(regular: Typeface?, bold: Typeface?, italic: Typeface?) {
    val regular: Typeface = regular ?: Typeface.SERIF
    val bold: Typeface = bold ?: Typeface.create(this.regular, Typeface.BOLD)
    val italic: Typeface = italic ?: Typeface.create(this.regular, Typeface.ITALIC)
    val mono: Typeface = Typeface.MONOSPACE
}

private fun paintFor(spec: Spec, fonts: Fonts): TextPaint {
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    paint.textSize = spec.size
    paint.color = spec.color
    paint.typeface = when {
        spec.mono -> fonts.mono
        spec.bold -> fonts.bold
        spec.italic -> fonts.italic
        else -> fonts.regular
    }
    return paint
}

private fun makeLayout(text: String, spec: Spec, width: Int, fonts: Fonts): StaticLayout {
    return StaticLayout.Builder.obtain(text, 0, text.length, paintFor(spec, fonts), width.coerceAtLeast(40))
        .setAlignment(Layout.Alignment.ALIGN_NORMAL)
        .setLineSpacing(0f, spec.lineMult)
        .setIncludePad(false)
        .setBreakStrategy(LineBreaker.BREAK_STRATEGY_HIGH_QUALITY)
        .setHyphenationFrequency(Layout.HYPHENATION_FREQUENCY_NONE)
        .build()
}

private data class Part(
    val text: String,
    val spec: Spec,
    val before: Float,
    val after: Float,
    val layout: StaticLayout?,
    val hr: Boolean,
)

private const val IMG_WIDTH = 900
private const val PAD = 64
private const val FOOTER = 56
private const val MAX_PAGE = 9000

private fun contentWidth(spec: Spec): Int {
    val extra = spec.indent + if (spec.bullet) 18f else 0f
    return (IMG_WIDTH - PAD * 2 - extra).toInt()
}

private fun paginate(blocks: List<Block>, palette: Palette, fonts: Fonts): List<List<Part>> {
    val maxContent = (MAX_PAGE - PAD * 2 - FOOTER).toFloat()
    val pages = mutableListOf<MutableList<Part>>()
    var page = mutableListOf<Part>()
    var used = 0f

    fun newPage() {
        if (page.isNotEmpty()) {
            pages += page
            page = mutableListOf()
            used = 0f
        }
    }

    for (block in blocks) {
        if (block.kind == "hr") {
            val spec = specFor("hr", palette)
            val total = 19f + 1f + 19f
            if (used + total > maxContent) newPage()
            page += Part("", spec, 19f, 19f, null, true)
            used += total
            continue
        }
        val spec = specFor(block.kind, palette)
        val width = contentWidth(spec)
        var remaining = block.text
        var first = true
        while (remaining.isNotBlank()) {
            val layout = makeLayout(remaining, spec, width, fonts)
            val before = if (first) spec.before else 0f
            val fullHeight = before + layout.height + spec.after
            val available = maxContent - used
            if (fullHeight <= available) {
                page += Part(remaining, spec, before, spec.after, layout, false)
                used += fullHeight
                remaining = ""
            } else {
                val availableForLayout = available - before
                if (availableForLayout < spec.size * 1.3f) {
                    newPage()
                    continue
                }
                val lineCount = layout.lineCount
                var fit = 0
                for (i in 0 until lineCount) {
                    if (layout.getLineBottom(i) <= availableForLayout) fit = i + 1 else break
                }
                if (fit <= 0) {
                    newPage()
                    continue
                }
                val end = layout.getLineEnd(fit - 1)
                val part = remaining.substring(0, end).trimEnd()
                if (part.isEmpty()) {
                    newPage()
                    continue
                }
                page += Part(part, spec, before, 0f, makeLayout(part, spec, width, fonts), false)
                remaining = remaining.substring(end).trimStart()
                first = false
                newPage()
            }
        }
    }
    if (page.isNotEmpty()) pages += page
    if (pages.isEmpty()) pages += mutableListOf(Part("", specFor("p", palette), 0f, 0f, null, false))
    return pages
}

private fun drawPage(page: List<Part>, index: Int, total: Int, palette: Palette, kicker: String, fonts: Fonts): Bitmap {
    val used = page.sumOf { (it.before + (it.layout?.height ?: 1) + it.after).toDouble() }.toFloat()
    val height = (PAD * 2 + used + FOOTER).toInt().coerceIn(360, MAX_PAGE)
    val bitmap = Bitmap.createBitmap(IMG_WIDTH, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    canvas.drawColor(palette.bg)
    var y = PAD.toFloat()
    val sans = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 15f; color = palette.muted }
    if (index == 0 && kicker.isNotBlank()) {
        canvas.drawText(kicker.uppercase(Locale.getDefault()), PAD.toFloat(), y + 14f, sans)
        y += 30f
    }
    for (part in page) {
        y += part.before
        if (part.hr) {
            val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.border; strokeWidth = 1f }
            canvas.drawLine(PAD.toFloat(), y, (IMG_WIDTH - PAD).toFloat(), y, line)
            y += 1f + part.after
            continue
        }
        val layout = part.layout ?: continue
        val spec = part.spec
        val x = PAD + spec.indent + if (spec.bullet) 18f else 0f
        if (spec.indent > 20f && spec.italic) {
            val bar = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
            canvas.drawRect(PAD.toFloat(), y + 2f, PAD + 3f, y + layout.height.toFloat(), bar)
        }
        if (spec.bullet) {
            val dot = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.accent }
            canvas.drawCircle(PAD + spec.indent + 6f, y + spec.size * 0.62f, 3f, dot)
        }
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        y += layout.height + part.after
    }
    sans.textAlign = Paint.Align.CENTER
    canvas.drawText("${index + 1} / $total", IMG_WIDTH / 2f, height - FOOTER + 26f, sans)
    return bitmap
}

private fun bitmapPng(bitmap: Bitmap): ByteArray {
    val out = ByteArrayOutputStream()
    bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
    return out.toByteArray()
}

private fun slugify(text: String): String {
    val normalized = java.text.Normalizer.normalize(text, java.text.Normalizer.Form.NFKD)
        .replace(Regex("[\\u0300-\\u036f]"), "")
        .lowercase(Locale.getDefault())
        .replace(Regex("[^a-z0-9]+"), "-")
        .trim('-')
    return normalized.take(60).ifEmpty { "gydust" }
}

private fun saveBytes(context: Context, filename: String, mime: String, bytes: ByteArray): String {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, filename)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/Gydust Reader")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Penyimpanan unduhan tidak tersedia.")
        resolver.openOutputStream(uri)?.use { it.write(bytes) }
            ?: throw IllegalStateException("Berkas PNG tidak bisa disimpan.")
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
        return "Downloads/Gydust Reader/$filename"
    }
    val dir = context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS) ?: context.filesDir
    dir.mkdirs()
    val file = java.io.File(dir, filename)
    file.writeBytes(bytes)
    return file.absolutePath
}

suspend fun exportChapterPng(
    context: Context,
    bookTitle: String,
    chapterTitle: String,
    html: String,
    theme: Theme,
    author: String,
): ExportResult = withContext(Dispatchers.IO) {
    val fonts = Fonts(
        runCatching { ResourcesCompat.getFont(context, R.font.literata_regular) }.getOrNull(),
        runCatching { ResourcesCompat.getFont(context, R.font.literata_bold) }.getOrNull(),
        runCatching { ResourcesCompat.getFont(context, R.font.literata_italic) }.getOrNull(),
    )
    val palette = palette(theme)
    val blocks = mutableListOf(Block("h1", chapterTitle.trim().ifEmpty { "Tanpa judul" }))
    if (author.isNotBlank()) blocks += Block("p", author.trim())
    blocks += blocksFromHtml(html)
    val pages = paginate(blocks, palette, fonts)
    val pagesPng = pages.mapIndexed { index, parts ->
        bitmapPng(drawPage(parts, index, pages.size, palette, bookTitle.trim(), fonts))
    }
    val base = slugify("$bookTitle-$chapterTitle")
    if (pagesPng.size == 1) {
        val filename = "$base.png"
        val location = saveBytes(context, filename, "image/png", pagesPng[0])
        ExportResult(filename, 1, location)
    } else {
        val zipOut = ByteArrayOutputStream()
        ZipOutputStream(zipOut).use { zip ->
            pagesPng.forEachIndexed { index, png ->
                zip.putNextEntry(ZipEntry("$base-${index + 1}.png"))
                zip.write(png)
                zip.closeEntry()
            }
        }
        val filename = "$base.zip"
        val location = saveBytes(context, filename, "application/zip", zipOut.toByteArray())
        ExportResult(filename, pagesPng.size, location)
    }
}
