/**
 * Daftar font bacaan Gydust Reader.
 * Semua font berasal dari Gydust (5 font buku bawaan + 5 paket font)
 * dan ikut dibundel di public/fonts supaya langsung tersedia offline.
 */

export interface ReaderFont {
  key: string;
  label: string;
  pack: string;
  /** Ada berkas bold/italic terpisah? Bila tidak, peramban memakai sintesis. */
  bold: boolean;
  italic: boolean;
}

export const FONT_PACKS: { key: string; label: string }[] = [
  { key: 'bawaan', label: 'Bawaan Gydust' },
  { key: 'klasik', label: 'Klasik Buku' },
  { key: 'puisi', label: 'Puisi & Surat' },
  { key: 'catatan', label: 'Tulisan Cepat' },
  { key: 'nonfiksi', label: 'Naskah Klasik' },
  { key: 'judul', label: 'Aksen Judul' },
];

export const READER_FONTS: ReaderFont[] = [
  // Font buku bawaan Gydust
  { key: 'literata', label: 'Literata', pack: 'bawaan', bold: true, italic: true },
  { key: 'garamond', label: 'EB Garamond', pack: 'bawaan', bold: true, italic: true },
  { key: 'lora', label: 'Lora', pack: 'bawaan', bold: true, italic: true },
  { key: 'merriweather', label: 'Merriweather', pack: 'bawaan', bold: true, italic: true },
  { key: 'crimson', label: 'Crimson Pro', pack: 'bawaan', bold: true, italic: true },
  // Paket Klasik Buku
  { key: 'source-serif-4', label: 'Source Serif 4', pack: 'klasik', bold: false, italic: true },
  { key: 'vollkorn', label: 'Vollkorn', pack: 'klasik', bold: false, italic: true },
  { key: 'libre-baskerville', label: 'Libre Baskerville', pack: 'klasik', bold: false, italic: true },
  // Paket Puisi & Surat
  { key: 'cormorant-garamond', label: 'Cormorant Garamond', pack: 'puisi', bold: false, italic: true },
  { key: 'spectral', label: 'Spectral', pack: 'puisi', bold: true, italic: true },
  { key: 'im-fell-english', label: 'IM Fell English', pack: 'puisi', bold: false, italic: true },
  // Paket Tulisan Cepat
  { key: 'atkinson-hyperlegible', label: 'Atkinson Hyperlegible', pack: 'catatan', bold: true, italic: true },
  // Paket Naskah Klasik
  { key: 'fraunces', label: 'Fraunces', pack: 'nonfiksi', bold: false, italic: true },
  { key: 'bitter', label: 'Bitter', pack: 'nonfiksi', bold: false, italic: true },
  // Paket Aksen Judul
  { key: 'josefin-sans', label: 'Josefin Sans', pack: 'judul', bold: false, italic: true },
  { key: 'cinzel', label: 'Cinzel', pack: 'judul', bold: false, italic: false },
];

export const DEFAULT_FONT_KEY = 'literata';

export function fontByKey(key: string | undefined): ReaderFont {
  return READER_FONTS.find((font) => font.key === key) ?? READER_FONTS[0];
}

export function fontStack(key: string | undefined): string {
  const font = fontByKey(key);
  return `'${font.label.replace(/'/g, "\\'")}', Georgia, 'Times New Roman', serif`;
}

function face(font: ReaderFont, suffix: string, weight: number, style: 'normal' | 'italic'): string {
  return `@font-face { font-family: '${font.label}'; font-style: ${style}; font-weight: ${weight}; font-display: swap; src: url('fonts/${font.key}-${suffix}.ttf') format('truetype'); }`;
}

/** Semua @font-face untuk layar baca EPUB (di dalam iframe). Path relatif ke origin aplikasi. */
export function readerFontFaceCss(): string {
  const lines: string[] = [];
  for (const font of READER_FONTS) {
    lines.push(face(font, 'regular', 400, 'normal'));
    if (font.bold) lines.push(face(font, 'bold', 700, 'normal'));
    if (font.italic) lines.push(face(font, 'italic', 400, 'italic'));
  }
  return lines.join('\n');
}

let installed = false;

/** Daftarkan @font-face ke dokumen utama supaya font bisa dipilih dan dipakai semua layar baca. */
export function installReaderFonts(): void {
  if (installed || typeof document === 'undefined') return;
  const existing = document.getElementById('gydust-font-faces');
  if (existing) {
    installed = true;
    return;
  }
  const base = new URL('fonts/', document.baseURI).href;
  const css = readerFontFaceCss().replace(/url\('fonts\//g, `url('${base}`);
  const style = document.createElement('style');
  style.id = 'gydust-font-faces';
  style.textContent = css;
  document.head.appendChild(style);
  installed = true;
}
