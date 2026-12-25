package id.gydust.reader.ui

import id.gydust.reader.data.Book
import id.gydust.reader.data.Chapter
import id.gydust.reader.data.EpubDocument
import id.gydust.reader.data.FontCatalog
import id.gydust.reader.data.Settings
import id.gydust.reader.data.Theme
import id.gydust.reader.data.escapeHtml

data class WebPalette(
    val bg: String,
    val fg: String,
    val muted: String,
    val accent: String,
    val surface: String,
    val border: String,
)

fun webPalette(theme: Theme): WebPalette = when (theme) {
    Theme.LIGHT -> WebPalette("#f4efe4", "#241f18", "#6b5f4f", "#1f6b5a", "#fbf7ee", "#ded3c0")
    Theme.SEPIA -> WebPalette("#ebdfc9", "#2a2117", "#665741", "#1f6b5a", "#f8eedb", "#d9c8ac")
    Theme.DARK -> WebPalette("#111615", "#ece7db", "#a6b3ac", "#7fc1ae", "#18211f", "#2a3834")
}

private fun baseCss(settings: Settings): String {
    val p = webPalette(settings.theme)
    val scale = settings.fontSize / 100.0
    val bodySize = 18.0 * scale
    val font = FontCatalog.byKey(settings.fontFamily)
    val fontFaces = buildString {
        appendLine("        @font-face { font-family: ${font.cssFamily}; font-style: normal; font-weight: 400; src: url('${font.regularFile()}') format('truetype'); }")
        if (font.hasBold) appendLine("        @font-face { font-family: ${font.cssFamily}; font-style: normal; font-weight: 700; src: url('${font.boldFile()}') format('truetype'); }")
        if (font.hasItalic) appendLine("        @font-face { font-family: ${font.cssFamily}; font-style: italic; font-weight: 400; src: url('${font.italicFile()}') format('truetype'); }")
    }.trimEnd()
    val fontStack = "${font.cssFamily}, Georgia, 'Times New Roman', serif"
    return """
        $fontFaces
        :root { color-scheme: ${if (p.bg == "#111615") "dark" else "light"}; }
        html { -webkit-text-size-adjust: 100%; background: ${p.bg}; }
        body {
          margin: 0; background: ${p.bg}; color: ${p.fg};
          font-family: $fontStack;
          font-size: ${"%.2f".format(java.util.Locale.US, bodySize)}px; line-height: 1.78;
          padding: 18px 20px 52px; word-wrap: break-word; overflow-wrap: break-word;
        }
        .wrap { max-width: 720px; margin: 0 auto; }
        .chapter-kicker { text-transform: uppercase; letter-spacing: .12em; font-size: 11px; font-weight: 700; color: ${p.accent}; margin: 0 0 6px; }
        h1.chapter-title, .cover-title { font-family: $fontStack; font-size: ${"%.2f".format(java.util.Locale.US, 28.0 * scale)}px; line-height: 1.2; letter-spacing: -0.01em; margin: 0 0 .9em; font-weight: 700; color: ${p.fg}; }
        h1, h2, h3, h4 { font-family: $fontStack; line-height: 1.28; color: ${p.fg}; margin: 1.35em 0 .55em; }
        h1 { font-size: 1.5em; } h2 { font-size: 1.3em; } h3 { font-size: 1.14em; } h4 { font-size: 1.02em; }
        p { margin: 0 0 1em; }
        a { color: ${p.accent}; text-decoration-thickness: 1px; text-underline-offset: 2px; }
        blockquote { margin: 1em 0; padding: .1em 0 .1em 1em; border-left: 3px solid ${p.accent}; color: ${p.muted}; font-style: italic; }
        blockquote p:last-child { margin-bottom: 0; }
        img, svg, video { max-width: 100%; height: auto; border-radius: 8px; }
        pre { font-family: ui-monospace, Menlo, Consolas, monospace; font-size: .82em; line-height: 1.55; background: ${p.surface}; border: 1px solid ${p.border}; border-radius: 12px; padding: 12px 14px; overflow-x: auto; white-space: pre-wrap; word-break: break-word; }
        code { font-family: ui-monospace, Menlo, Consolas, monospace; font-size: .85em; background: ${p.surface}; border-radius: 5px; padding: .1em .35em; }
        pre code { background: transparent; padding: 0; font-size: inherit; }
        hr { border: none; border-top: 1px solid ${p.border}; margin: 1.8em auto; width: 40%; }
        table { display: block; max-width: 100%; overflow-x: auto; border-collapse: collapse; font-size: .88em; margin: 0 0 1em; }
        th, td { border: 1px solid ${p.border}; padding: 6px 10px; text-align: left; vertical-align: top; }
        ul, ol { padding-left: 1.4em; margin: 0 0 1em; }
        li { margin: .2em 0; }
        .cover-doc p { font-size: 1.02em; line-height: 1.65; color: ${p.muted}; margin: 0 0 .8em; }
        .cover-doc p:first-child { color: ${p.fg}; font-weight: 700; font-size: 1.55em; line-height: 1.22; margin-bottom: .35em; }
        .cover-doc img { max-width: min(100%, 320px); display: block; margin: 0 0 20px; border-radius: 10px; }
        .cover-author { font-size: 1.05em; color: ${p.muted}; font-style: italic; margin: 0 0 1.5em; }
        .cover-start {
          display: flex; flex-direction: column; gap: 4px; width: 100%; margin: 28px 0 10px;
          padding: 16px 18px; border: 1px solid ${p.border}; border-radius: 16px;
          background: ${p.surface}; color: ${p.fg}; text-align: left; cursor: pointer;
          font-family: -apple-system, 'Segoe UI', Roboto, sans-serif;
        }
        .cover-start span { font-size: 11px; font-weight: 700; letter-spacing: .1em; text-transform: uppercase; color: ${p.muted}; }
        .cover-start strong { font-family: $fontStack; font-size: 17px; line-height: 1.35; }
        .gd-chapter { padding-bottom: 28px; scroll-margin-top: 8px; }
        .gd-chapter + .gd-chapter { border-top: 1px solid ${p.border}; padding-top: 26px; }
    """.trimIndent()
}

fun flowChapterHtml(
    book: Book,
    chapter: Chapter,
    index: Int,
    total: Int,
    settings: Settings,
    startScroll: Double,
): String {
    val body = chapter.html
    return """
        <!doctype html>
        <html lang="id"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
        <style>${baseCss(settings)}</style></head>
        <body><div class="wrap">
        <p class="chapter-kicker">Bab ${index + 1} dari $total</p>
        <h1 class="chapter-title">${escapeHtml(chapter.title)}</h1>
        <div class="flow-body">$body</div>
        <p style="text-align:center;color:${webPalette(settings.theme).accent};opacity:.7;margin:22px 0 4px;">&#10022;</p>
        </div>
        <script>
        (function(){
          var START = ${"%.6f".format(java.util.Locale.US, startScroll)};
          function report(){
            var max = document.documentElement.scrollHeight - window.innerHeight;
            var r = max <= 1 ? 1 : (window.scrollY <= 0 ? 0 : (window.scrollY >= max - 2 ? 1 : window.scrollY / max));
            Android.onScroll($index, r);
          }
          window.addEventListener('load', function(){
            if (START > 0) {
              var max = document.documentElement.scrollHeight - window.innerHeight;
              if (max > 0) window.scrollTo(0, START * max);
            }
            report(); setTimeout(report, 100);
          });
          window.addEventListener('scroll', report, { passive: true });
          window.gdScrollToRatio = function(r){ var max = document.documentElement.scrollHeight - window.innerHeight; if (max > 0) window.scrollTo(0, r * max); report(); };
        })();
        </script>
        </body></html>
    """.trimIndent()
}

fun flowCoverHtml(book: Book, coverHtml: String?, settings: Settings): String {
    val coverText = coverHtml?.replace(Regex("<[^>]*>"), "")?.replace("&nbsp;", " ")?.trim().orEmpty()
    val content = if (!coverHtml.isNullOrBlank() && (coverText.isNotEmpty() || coverHtml.contains("<img", true))) {
        "<div class=\"cover-doc\">$coverHtml</div>"
    } else {
        "<h1 class=\"cover-title\">${escapeHtml(book.title)}</h1>" +
            if (book.author.isNotBlank()) "<p class=\"cover-author\">${escapeHtml(book.author)}</p>" else ""
    }
    return """
        <!doctype html>
        <html lang="id"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
        <style>${baseCss(settings)}</style></head>
        <body><div class="wrap">
        <p class="chapter-kicker">Sampul</p>
        $content
        <button class="cover-start" type="button" onclick="Android.onStartChapter()">
          <span>Bab berikutnya</span>
          <strong>Mulai membaca</strong>
        </button>
        </div>
        <script>
          window.addEventListener('scroll', function(){ Android.onScroll(-1, 0); }, { passive: true });
          window.addEventListener('load', function(){ Android.onScroll(-1, 0); });
        </script>
        </body></html>
    """.trimIndent()
}

fun epubBookHtml(
    document: EpubDocument,
    settings: Settings,
    startScroll: Double,
    startChapter: Int,
): String {
    val sections = document.chapters.mapIndexed { index, chapter ->
        "<section class=\"gd-chapter\" id=\"gd-ch-$index\" data-index=\"$index\">${chapter.html}</section>"
    }.joinToString("\n")
    return """
        <!doctype html>
        <html lang="id"><head><meta charset="utf-8">
        <meta name="viewport" content="width=device-width, initial-scale=1, maximum-scale=1">
        <style>${baseCss(settings)}</style></head>
        <body><div class="wrap" id="gd-book">
        $sections
        </div>
        <script>
        (function(){
          var START_SCROLL = ${"%.6f".format(java.util.Locale.US, startScroll)};
          var START_CHAPTER = $startChapter;
          var chapters = Array.prototype.slice.call(document.querySelectorAll('.gd-chapter'));
          function currentIndex(){
            var probe = window.scrollY + window.innerHeight * 0.3;
            var idx = 0;
            for (var i = 0; i < chapters.length; i++) {
              if (chapters[i].offsetTop <= probe) idx = i; else break;
            }
            return idx;
          }
          function report(){
            var max = document.documentElement.scrollHeight - window.innerHeight;
            var r = max <= 1 ? 1 : (window.scrollY <= 0 ? 0 : (window.scrollY >= max - 2 ? 1 : window.scrollY / max));
            Android.onScroll(currentIndex(), r);
          }
          function scrollToChapter(i, smooth){
            var el = chapters[i];
            if (!el) return;
            var top = Math.max(0, el.offsetTop - 8);
            if (smooth) window.scrollTo({ top: top, behavior: 'smooth' }); else window.scrollTo(0, top);
          }
          window.gdGoTo = function(i){ scrollToChapter(i, true); setTimeout(report, 350); };
          window.gdScrollToRatio = function(r){ var max = document.documentElement.scrollHeight - window.innerHeight; if (max > 0) window.scrollTo(0, r * max); report(); };
          window.addEventListener('load', function(){
            setTimeout(function(){
              if (START_SCROLL > 0) {
                var max = document.documentElement.scrollHeight - window.innerHeight;
                if (max > 0) window.scrollTo(0, START_SCROLL * max);
              } else if (START_CHAPTER > 0) {
                scrollToChapter(START_CHAPTER, false);
              }
              report(); setTimeout(report, 120);
            }, 30);
          });
          window.addEventListener('scroll', report, { passive: true });
        })();
        </script>
        </body></html>
    """.trimIndent()
}
