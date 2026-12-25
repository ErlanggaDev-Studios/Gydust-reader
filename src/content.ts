import { marked } from 'marked';
import type { Book } from './types';

export interface Chapter {
  title: string;
  html: string;
}

export interface BookContent {
  chapters: Chapter[];
  /** Isi pembuka/sampul di luar daftar bab (null bila tidak ada). */
  cover: string | null;
}

const DROP_SELECTOR = 'script,style,iframe,link,meta,object,embed,form,input,button,textarea,select';

function clean(root: HTMLElement): void {
  root.querySelectorAll(DROP_SELECTOR).forEach((n) => n.remove());
  root.querySelectorAll('*').forEach((el) => {
    for (const attr of Array.from(el.attributes)) {
      if (/^on/i.test(attr.name)) el.removeAttribute(attr.name);
      else if ((attr.name === 'href' || attr.name === 'src') && /^\s*javascript:/i.test(attr.value)) {
        el.removeAttribute(attr.name);
      }
    }
  });
}

export function escapeHtml(text: string): string {
  return text
    .replace(/&/g, '&amp;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;')
    .replace(/"/g, '&quot;');
}

function hasMeaningfulHtml(html: string): boolean {
  return html.replace(/<[^>]*>/g, '').replace(/&nbsp;/g, ' ').trim().length > 0 || /<(img|svg|table|hr)\b/i.test(html);
}

const CHAPTER_LINE = /^(bab|chapter|bagian|prolog|epilog|pendahuluan|penutup)\b/i;

/** Ubah teks polos menjadi HTML; baris yang mirip judul bab dijadikan H1/H2. */
export function textToHtml(text: string): string {
  const blocks = text.replace(/\r\n?/g, '\n').split(/\n\s*\n+/);
  const total = blocks.filter((b) => b.trim()).length;
  let index = 0;
  return blocks
    .map((raw) => raw.trim())
    .filter(Boolean)
    .map((block) => {
      const order = index++;
      const lines = block.split('\n');
      const single = lines.length === 1 ? lines[0].trim() : '';
      const md = single.match(/^(#{1,6})\s+(.+)$/);
      if (md) {
        const level = Math.min(3, md[1].length);
        return `<h${level}>${escapeHtml(md[2].trim())}</h${level}>`;
      }
      if (single && single.length <= 120 && CHAPTER_LINE.test(single)) {
        return `<h1>${escapeHtml(single)}</h1>`;
      }
      // Baris pertama yang pendek tanpa tanda akhir kalimat dianggap judul.
      if (order === 0 && total > 1 && single && single.length <= 70 && !/[.!?,;:]$/.test(single)) {
        return `<h1>${escapeHtml(single)}</h1>`;
      }
      // Baris pendek HURUF BESAR dianggap subjudul H2.
      if (single && single.length >= 3 && single.length <= 80 && single === single.toUpperCase() && /[A-ZÀ-Ý]/.test(single)) {
        return `<h2>${escapeHtml(single)}</h2>`;
      }
      return `<p>${escapeHtml(block).replace(/\n/g, '<br />')}</p>`;
    })
    .join('\n');
}

function cleanHtml(html: string): string {
  const doc = new DOMParser().parseFromString(`<!doctype html><html><body><div id="__root">${html}</div></body></html>`, 'text/html');
  const root = doc.getElementById('__root');
  if (!root) return '';
  clean(root);
  return root.innerHTML;
}

const isElement = (node: Node): node is Element => node.nodeType === Node.ELEMENT_NODE;

/**
 * Pecah HTML menjadi bab + sampul.
 * Aturan: H1 menjadi batas bab; bila tidak ada H1, H2 menjadi batas bab.
 * Bila hanya ada satu H1 di awal diikuti beberapa H2 (ekspor Gydust: judul buku
 * lalu bab), H1 dianggap judul sampul dan H2 menjadi batas bab.
 * Semua isi sebelum heading pertama menjadi layar sampul, bukan bab.
 */
export function splitChapters(html: string): BookContent {
  const doc = new DOMParser().parseFromString(`<!doctype html><html><body><div id="__root">${html}</div></body></html>`, 'text/html');
  const root = doc.getElementById('__root');
  if (!root) return { chapters: [{ title: 'Bacaan', html: cleanHtml(html) }], cover: null };

  clean(root);
  const h1s = Array.from(root.querySelectorAll('h1'));
  const h2s = Array.from(root.querySelectorAll('h2'));
  if (!h1s.length && !h2s.length) {
    const fallback = root.innerHTML.trim() || '<p>Dokumen ini tidak berisi teks.</p>';
    return { chapters: [{ title: 'Bacaan', html: fallback }], cover: null };
  }

  let headingTag: 'H1' | 'H2' = 'H1';
  if (!h1s.length) headingTag = 'H2';
  else if (h1s.length === 1 && h2s.length > 0) headingTag = 'H2';

  const cover = doc.createElement('div');
  let coverUsed = false;
  const appendCover = (node: Node) => {
    cover.appendChild(node);
    coverUsed = true;
  };

  if (headingTag === 'H2' && h1s.length === 1) {
    const titleNode = h1s[0];
    appendCover(titleNode.cloneNode(true));
    titleNode.remove();
  }

  const chapters: Chapter[] = [];
  let current: HTMLElement | null = null;
  let title = '';
  let sawHeading = false;

  const flush = () => {
    if (!current) return;
    if ((current.textContent ?? '').trim() || current.querySelector('img,table,hr')) {
      chapters.push({ title: title || 'Pembuka', html: current.innerHTML });
    }
    current = null;
  };

  const append = (node: Node) => {
    if (!sawHeading) {
      appendCover(node);
      return;
    }
    if (!current) current = doc.createElement('div');
    current.appendChild(node);
  };

  const walk = (parent: Element) => {
    for (const node of Array.from(parent.childNodes)) {
      if (isElement(node)) {
        if (node.tagName === headingTag) {
          flush();
          title = ((node.textContent ?? '').replace(/\s+/g, ' ').trim() || 'Bab').slice(0, 120);
          current = doc.createElement('div');
          sawHeading = true;
          node.remove();
          continue;
        }
        // Wrapper (mis. <section>) yang berisi heading dibongkar agar bab terbaca.
        if (node.querySelector(headingTag.toLowerCase())) {
          walk(node);
          node.remove();
          continue;
        }
      }
      append(node);
    }
  };

  walk(root);
  flush();

  if (!chapters.length) {
    const fallback = root.innerHTML.trim() || '<p>Dokumen ini tidak berisi teks.</p>';
    return { chapters: [{ title: 'Bacaan', html: fallback }], cover: null };
  }

  const coverHtml = coverUsed ? cover.innerHTML.trim() : '';
  return { chapters, cover: coverHtml && hasMeaningfulHtml(coverHtml) ? coverHtml : null };
}

const W_NS = 'http://schemas.openxmlformats.org/wordprocessingml/2006/main';

function childByLocal(el: Element, local: string): Element | null {
  for (const child of Array.from(el.children)) {
    if (child.localName === local) return child;
  }
  return null;
}

/**
 * DOCX ekspor Gydust memakai format langsung (tebal + ukuran), bukan gaya Heading.
 * Ubah paragraf tebal berukuran judul bab menjadi Heading1/Heading2 agar mammoth
 * menghasilkannya sebagai h1/h2. Judul buku berukuran paling besar dibiarkan
 * sebagai pembuka (sampul).
 */
async function normalizeDocxDocument(buffer: ArrayBuffer): Promise<ArrayBuffer> {
  const { default: JSZip } = await import('jszip');
  const zip = await JSZip.loadAsync(buffer);
  const file = zip.file('word/document.xml');
  if (!file) return buffer;
  const xml = await file.async('string');
  const doc = new DOMParser().parseFromString(xml, 'application/xml');
  if (doc.getElementsByTagName('parsererror').length) return buffer;

  const paragraphs = Array.from(doc.getElementsByTagNameNS(W_NS, 'p'));
  let changed = false;
  for (const p of paragraphs) {
    const pPr = childByLocal(p, 'pPr');
    if (pPr && childByLocal(pPr, 'pStyle')) continue;
    const runs = Array.from(p.children).filter((child) => child.localName === 'r');
    if (!runs.length) continue;
    let hasText = false;
    let allBold = true;
    let maxSize = 0;
    for (const run of runs) {
      const text = Array.from(run.getElementsByTagNameNS(W_NS, 't'))
        .map((t) => t.textContent ?? '')
        .join('');
      if (!text.trim()) continue;
      hasText = true;
      const rPr = childByLocal(run, 'rPr');
      if (!rPr) {
        allBold = false;
        continue;
      }
      const bold = childByLocal(rPr, 'b');
      if (!bold || bold.getAttributeNS(W_NS, 'val') === '0' || bold.getAttribute('w:val') === '0') allBold = false;
      const sz = childByLocal(rPr, 'sz');
      const val = sz ? Number(sz.getAttributeNS(W_NS, 'val') ?? sz.getAttribute('w:val')) : 0;
      if (Number.isFinite(val)) maxSize = Math.max(maxSize, val);
    }
    if (!hasText || !allBold || maxSize <= 0) continue;
    let style = '';
    if (maxSize >= 36 && maxSize < 52) style = 'Heading1';
    else if (maxSize >= 28 && maxSize < 36) style = 'Heading2';
    if (!style) continue;
    let props = pPr;
    if (!props) {
      props = doc.createElementNS(W_NS, 'w:pPr');
      p.insertBefore(props, p.firstChild);
    }
    const styleEl = doc.createElementNS(W_NS, 'w:pStyle');
    styleEl.setAttributeNS(W_NS, 'w:val', style);
    props.insertBefore(styleEl, props.firstChild);
    changed = true;
  }

  if (!changed) return buffer;
  zip.file('word/document.xml', new XMLSerializer().serializeToString(doc));
  return zip.generateAsync({ type: 'arraybuffer' });
}

export async function loadContent(book: Book): Promise<BookContent> {
  switch (book.format) {
    case 'md': {
      const text = await book.blob.text();
      if (!text.trim()) throw new Error('File Markdown kosong.');
      const html = await marked.parse(text);
      return splitChapters(html);
    }
    case 'html':
    case 'gydust': {
      const text = await book.blob.text();
      if (!text.trim()) throw new Error('File HTML kosong.');
      const doc = new DOMParser().parseFromString(text, 'text/html');
      return splitChapters(doc.body.innerHTML);
    }
    case 'docx': {
      try {
        const { default: mammoth } = await import('mammoth');
        const raw = await book.blob.arrayBuffer();
        const prepared = await normalizeDocxDocument(raw);
        const result = await mammoth.convertToHtml({ arrayBuffer: prepared });
        if (!result.value.trim()) throw new Error('Dokumen Word tidak berisi teks yang bisa dibaca.');
        return splitChapters(result.value);
      } catch (e) {
        if (e instanceof Error && e.message.startsWith('Dokumen Word')) throw e;
        throw new Error('Dokumen Word tidak bisa dibaca. File mungkin rusak atau bukan file .docx yang valid.');
      }
    }
    case 'txt': {
      const text = await book.blob.text();
      if (!text.trim()) throw new Error('File teks kosong.');
      return splitChapters(textToHtml(text));
    }
    default:
      throw new Error('Format ini tidak dibaca oleh pembaca teks.');
  }
}

/** @deprecated gunakan loadContent. Dipertahankan untuk kompatibilitas. */
export async function loadChapters(book: Book): Promise<Chapter[]> {
  return (await loadContent(book)).chapters;
}

export function errorMessage(e: unknown): string {
  if (e instanceof Error && e.message) return e.message;
  if (typeof e === 'string' && e) return e;
  return 'Terjadi kesalahan yang tidak diketahui.';
}
