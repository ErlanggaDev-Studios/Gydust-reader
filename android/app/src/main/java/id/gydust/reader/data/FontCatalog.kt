package id.gydust.reader.data

/**
 * Daftar font bacaan Gydust Reader yang dibundel di assets/fonts.
 * Sumber: 5 font buku bawaan Gydust + 5 paket font (.libratamentumfont).
 */
data class ReaderFont(
    val key: String,
    val label: String,
    val pack: String,
    val packLabel: String,
    val hasBold: Boolean,
    val hasItalic: Boolean,
) {
    val cssFamily: String
        get() = "'" + label.replace("\\", "\\\\").replace("'", "\\'") + "'"

    fun regularFile(): String = "fonts/$key-regular.ttf"
    fun boldFile(): String = "fonts/$key-bold.ttf"
    fun italicFile(): String = "fonts/$key-italic.ttf"
}

object FontCatalog {
    const val DEFAULT_KEY = "literata"

    val packs: List<Pair<String, String>> = listOf(
        "bawaan" to "Bawaan Gydust",
        "klasik" to "Klasik Buku",
        "puisi" to "Puisi & Surat",
        "catatan" to "Tulisan Cepat",
        "nonfiksi" to "Naskah Klasik",
        "judul" to "Aksen Judul",
    )

    val fonts: List<ReaderFont> = listOf(
        // Font buku bawaan Gydust
        ReaderFont("literata", "Literata", "bawaan", "Bawaan Gydust", hasBold = true, hasItalic = true),
        ReaderFont("garamond", "EB Garamond", "bawaan", "Bawaan Gydust", hasBold = true, hasItalic = true),
        ReaderFont("lora", "Lora", "bawaan", "Bawaan Gydust", hasBold = true, hasItalic = true),
        ReaderFont("merriweather", "Merriweather", "bawaan", "Bawaan Gydust", hasBold = true, hasItalic = true),
        ReaderFont("crimson", "Crimson Pro", "bawaan", "Bawaan Gydust", hasBold = true, hasItalic = true),
        // Paket Klasik Buku
        ReaderFont("source-serif-4", "Source Serif 4", "klasik", "Klasik Buku", hasBold = false, hasItalic = true),
        ReaderFont("vollkorn", "Vollkorn", "klasik", "Klasik Buku", hasBold = false, hasItalic = true),
        ReaderFont("libre-baskerville", "Libre Baskerville", "klasik", "Klasik Buku", hasBold = false, hasItalic = true),
        // Paket Puisi & Surat
        ReaderFont("cormorant-garamond", "Cormorant Garamond", "puisi", "Puisi & Surat", hasBold = false, hasItalic = true),
        ReaderFont("spectral", "Spectral", "puisi", "Puisi & Surat", hasBold = true, hasItalic = true),
        ReaderFont("im-fell-english", "IM Fell English", "puisi", "Puisi & Surat", hasBold = false, hasItalic = true),
        // Paket Tulisan Cepat
        ReaderFont("atkinson-hyperlegible", "Atkinson Hyperlegible", "catatan", "Tulisan Cepat", hasBold = true, hasItalic = true),
        // Paket Naskah Klasik
        ReaderFont("fraunces", "Fraunces", "nonfiksi", "Naskah Klasik", hasBold = false, hasItalic = true),
        ReaderFont("bitter", "Bitter", "nonfiksi", "Naskah Klasik", hasBold = false, hasItalic = true),
        // Paket Aksen Judul
        ReaderFont("josefin-sans", "Josefin Sans", "judul", "Aksen Judul", hasBold = false, hasItalic = true),
        ReaderFont("cinzel", "Cinzel", "judul", "Aksen Judul", hasBold = false, hasItalic = false),
    )

    fun byKey(key: String?): ReaderFont = fonts.firstOrNull { it.key == key } ?: fonts.first()
}
