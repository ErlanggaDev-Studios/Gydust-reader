import { marked } from 'marked';
import type { Book } from './types';

export interface Chapter {
  title: string;
  html: string;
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

export function textToHtml(text: string): string {
  const blocks = text.replace(/\r\n?/g, '\n').split(/\n\s*\n+/);
  return blocks
    .map((b) => b.trim())
    .filter(Boolean)
    .map((b) => `<p>${escapeHtml(b).replace(/\n/g, '<br />')}</p>`)
    .join('\n');
}

function cleanHtml(html: string): string {
  const doc = new DOMParser().parseFromString(`<!doctype html><html><body><div id="__root">${html}</div></body></html>`, 'text/html');
  const root = doc.getElementById('__root');
  if (!root) return '';
  clean(root);
  return root.innerHTML;
}

/** Pecah HTML menjadi bab berdasarkan heading H1/H2. */
export function splitChapters(html: string): Chapter[] {
  const doc = new DOMParser().parseFromString(`<!doctype html><html><body><div id="__root">${html}</div></body></html>`, 'text/html');
  const root = doc.getElementById('__root');
  if (!root) return [{ title: 'Bacaan', html: cleanHtml(html) }];

  clean(root);
  // H1 menjadi batas bab. H2 hanya dipakai bila dokumen tidak punya H1.
  const hasH1 = Array.from(root.children).some((el) => el.tagName === 'H1');
  const isChapterHeading = (el: Element) => el.tagName === 'H1' || (!hasH1 && el.tagName === 'H2');
  const chapters: Chapter[] = [];
  let current: HTMLElement | null = null;
  let title = '';

  const flush = () => {
    if (!current) return;
    if ((current.textContent ?? '').trim() || current.querySelector('img,table,hr')) {
      chapters.push({ title: title || 'Pembuka', html: current.innerHTML });
    }
  };

  for (const node of Array.from(root.childNodes)) {
    const isHeading = node.nodeType === Node.ELEMENT_NODE && isChapterHeading(node as Element);
    if (isHeading) {
      flush();
      title = ((node.textContent ?? '').replace(/\s+/g, ' ').trim() || 'Bab').slice(0, 120);
      current = doc.createElement('div');
      node.remove();
    } else {
      if (!current) {
        current = doc.createElement('div');
        title = 'Pembuka';
      }
      current.appendChild(node);
    }
  }
  flush();

  if (!chapters.length) {
    const fallback = cleanHtml(html);
    chapters.push({ title: 'Bacaan', html: fallback.trim() || '<p>Dokumen ini tidak berisi teks.</p>' });
  }
  return chapters;
}

export async function loadChapters(book: Book): Promise<Chapter[]> {
  switch (book.format) {
    case 'md': {
      const text = await book.blob.text();
      if (!text.trim()) throw new Error('File Markdown kosong.');
      const html = await marked.parse(text);
      return splitChapters(html);
    }
    case 'html': {
      const text = await book.blob.text();
      if (!text.trim()) throw new Error('File HTML kosong.');
      const doc = new DOMParser().parseFromString(text, 'text/html');
      return splitChapters(doc.body.innerHTML);
    }
    case 'docx': {
      try {
        const { default: mammoth } = await import('mammoth');
        const result = await mammoth.convertToHtml({ arrayBuffer: await book.blob.arrayBuffer() });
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

export function errorMessage(e: unknown): string {
  if (e instanceof Error && e.message) return e.message;
  if (typeof e === 'string' && e) return e;
  return 'Terjadi kesalahan yang tidak diketahui.';
}
