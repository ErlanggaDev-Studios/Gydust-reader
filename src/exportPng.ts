import type { Theme } from './types';

interface Palette {
  bg: string;
  ink: string;
  muted: string;
  accent: string;
  border: string;
}

const PALETTES: Record<Theme, Palette> = {
  light: { bg: '#f4efe4', ink: '#241f18', muted: '#6b5f4f', accent: '#1f6b5a', border: '#ded3c0' },
  sepia: { bg: '#ebdfc9', ink: '#2a2117', muted: '#665741', accent: '#1f6b5a', border: '#d9c8ac' },
  dark: { bg: '#111615', ink: '#ece7db', muted: '#a6b3ac', accent: '#7fc1ae', border: '#2a3834' },
};

type Kind = 'h1' | 'h2' | 'h3' | 'p' | 'quote' | 'li' | 'hr' | 'code';

interface Block {
  kind: Kind;
  text: string;
}

const IMG_WIDTH = 900;
const PAD = 64;
const FOOTER = 56;
const MAX_PAGE = 9000;
const CONTENT_WIDTH = IMG_WIDTH - PAD * 2;
const SERIF = 'Literata, Georgia, "Times New Roman", serif';
const MONO = 'ui-monospace, SFMono-Regular, Menlo, Consolas, monospace';

function blocksFromElement(root: Element, out: Block[]): void {
  for (const node of Array.from(root.childNodes)) {
    if (node.nodeType === Node.TEXT_NODE) {
      const text = (node.textContent ?? '').replace(/\s+/g, ' ').trim();
      if (text) out.push({ kind: 'p', text });
      continue;
    }
    if (node.nodeType !== Node.ELEMENT_NODE) continue;
    const el = node as Element;
    const tag = el.tagName.toLowerCase();
    if (tag === 'h1') out.push({ kind: 'h1', text: (el.textContent ?? '').trim() });
    else if (tag === 'h2') out.push({ kind: 'h2', text: (el.textContent ?? '').trim() });
    else if (tag === 'h3' || tag === 'h4') out.push({ kind: 'h3', text: (el.textContent ?? '').trim() });
    else if (tag === 'p') {
      const text = (el.textContent ?? '').replace(/\s+/g, ' ').trim();
      if (text) out.push({ kind: 'p', text });
    } else if (tag === 'blockquote') {
      const text = (el.textContent ?? '').replace(/\s+/g, ' ').trim();
      if (text) out.push({ kind: 'quote', text });
    } else if (tag === 'ul' || tag === 'ol') {
      for (const li of Array.from(el.children)) {
        if (li.tagName.toLowerCase() !== 'li') continue;
        const text = (li.textContent ?? '').replace(/\s+/g, ' ').trim();
        if (text) out.push({ kind: 'li', text });
      }
    } else if (tag === 'pre') {
      const text = (el.textContent ?? '').replace(/\s+$/, '');
      if (text) out.push({ kind: 'code', text });
    } else if (tag === 'hr') out.push({ kind: 'hr', text: '' });
    else if (tag === 'img') {
      const alt = el.getAttribute('alt')?.trim();
      if (alt) out.push({ kind: 'p', text: `[Gambar: ${alt}]` });
    } else if (['div', 'section', 'article', 'main', 'figure', 'table', 'tbody', 'tr'].includes(tag)) {
      blocksFromElement(el, out);
    } else {
      const text = (el.textContent ?? '').replace(/\s+/g, ' ').trim();
      if (text) out.push({ kind: 'p', text });
    }
  }
}

export function blocksFromHtml(html: string): Block[] {
  const doc = new DOMParser().parseFromString(`<!doctype html><html><body>${html}</body></html>`, 'text/html');
  const out: Block[] = [];
  blocksFromElement(doc.body, out);
  return out;
}

function blocksFromDocument(container: Element): Block[] {
  const out: Block[] = [];
  blocksFromElement(container, out);
  return out;
}

interface Style {
  size: number;
  lineHeight: number;
  before: number;
  after: number;
  bold: boolean;
  italic: boolean;
  indent: number;
  font: string;
  color: string;
  bullet: boolean;
}

interface Line {
  text: string;
  style: Style;
  width: number;
}

function styleFor(kind: Kind, palette: Palette, ordered = false): Style {
  switch (kind) {
    case 'h1':
      return { size: 38, lineHeight: 1.28, before: 34, after: 16, bold: true, italic: false, indent: 0, font: SERIF, color: palette.ink, bullet: false };
    case 'h2':
      return { size: 31, lineHeight: 1.3, before: 28, after: 12, bold: true, italic: false, indent: 0, font: SERIF, color: palette.ink, bullet: false };
    case 'h3':
      return { size: 25, lineHeight: 1.35, before: 22, after: 10, bold: true, italic: false, indent: 0, font: SERIF, color: palette.ink, bullet: false };
    case 'quote':
      return { size: 22, lineHeight: 1.7, before: 10, after: 18, bold: false, italic: true, indent: 28, font: SERIF, color: palette.muted, bullet: false };
    case 'li':
      return { size: 22, lineHeight: 1.7, before: 0, after: 8, bold: false, italic: false, indent: 26, font: SERIF, color: palette.ink, bullet: !ordered };
    case 'code':
      return { size: 18, lineHeight: 1.55, before: 10, after: 18, bold: false, italic: false, indent: 16, font: MONO, color: palette.ink, bullet: false };
    case 'hr':
      return { size: 1, lineHeight: 1, before: 18, after: 18, bold: false, italic: false, indent: 0, font: SERIF, color: palette.border, bullet: false };
    default:
      return { size: 22, lineHeight: 1.72, before: 0, after: 18, bold: false, italic: false, indent: 0, font: SERIF, color: palette.ink, bullet: false };
  }
}

function fontString(style: Style): string {
  if (style.font === MONO) return `${style.size}px ${MONO}`;
  return `${style.italic ? 'italic ' : ''}${style.bold ? '700 ' : '400 '}${style.size}px ${SERIF}`;
}

function wrapText(ctx: CanvasRenderingContext2D, text: string, style: Style): Line[] {
  const maxWidth = CONTENT_WIDTH - (style.bullet ? style.indent + 16 : style.indent);
  ctx.font = fontString(style);
  const lines: Line[] = [];
  for (const raw of text.split('\n')) {
    const words = raw.split(/\s+/).filter(Boolean);
    if (!words.length) {
      lines.push({ text: '', style, width: 0 });
      continue;
    }
    let line = '';
    for (const word of words) {
      const candidate = line ? `${line} ${word}` : word;
      if (ctx.measureText(candidate).width <= maxWidth || !line) {
        if (ctx.measureText(candidate).width > maxWidth && !line) {
          // Kata sangat panjang: potong per karakter.
          let chunk = '';
          for (const ch of word) {
            if (ctx.measureText(chunk + ch).width > maxWidth && chunk) {
              lines.push({ text: chunk, style, width: ctx.measureText(chunk).width });
              chunk = ch;
            } else chunk += ch;
          }
          line = chunk;
        } else {
          line = candidate;
        }
      } else {
        lines.push({ text: line, style, width: ctx.measureText(line).width });
        line = word;
      }
    }
    if (line) lines.push({ text: line, style, width: ctx.measureText(line).width });
  }
  return lines;
}

interface RenderLine extends Line {
  before: number;
  after: number;
  bullet: boolean;
  bar: boolean;
}

function layout(blocks: Block[], palette: Palette, ctx: CanvasRenderingContext2D): RenderLine[] {
  const lines: RenderLine[] = [];
  blocks.forEach((block) => {
    if (block.kind === 'hr') {
      const style = styleFor('hr', palette);
      lines.push({ text: '', style, width: 0, before: style.before, after: style.after, bullet: false, bar: false });
      return;
    }
    const style = styleFor(block.kind, palette);
    const wrapped = wrapText(ctx, block.text, style);
    wrapped.forEach((line, index) => {
      lines.push({
        ...line,
        before: index === 0 ? style.before : 0,
        after: index === wrapped.length - 1 ? style.after : 0,
        bullet: style.bullet && index === 0,
        bar: block.kind === 'quote',
      });
    });
  });
  return lines;
}

function lineHeight(line: RenderLine): number {
  return Math.max(line.style.size * line.style.lineHeight, line.style.size) + (line.style.size === 1 ? 0 : 2);
}

function paginate(lines: RenderLine[]): RenderLine[][] {
  const maxContent = MAX_PAGE - PAD - FOOTER;
  const pages: RenderLine[][] = [];
  let current: RenderLine[] = [];
  let used = 0;
  for (const line of lines) {
    const h = (line.before || 0) + lineHeight(line) + (line.after || 0);
    if (used + h > maxContent && current.length) {
      pages.push(current);
      current = [];
      used = 0;
      line.before = 0;
    }
    current.push(line);
    used += h;
  }
  if (current.length) pages.push(current);
  return pages.length ? pages : [[]];
}

function drawPage(page: RenderLine[], pageIndex: number, pageCount: number, palette: Palette, kicker: string): HTMLCanvasElement {
  const used = page.reduce((sum, line) => sum + (line.before || 0) + lineHeight(line) + (line.after || 0), 0);
  const height = Math.min(MAX_PAGE, Math.max(360, Math.round(PAD * 2 + used + FOOTER)));
  const canvas = document.createElement('canvas');
  canvas.width = IMG_WIDTH;
  canvas.height = height;
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Peramban ini tidak bisa menggambar.');
  ctx.fillStyle = palette.bg;
  ctx.fillRect(0, 0, IMG_WIDTH, height);
  ctx.textBaseline = 'top';

  let y = PAD;
  if (pageIndex === 0 && kicker) {
    ctx.font = `600 15px -apple-system, "Segoe UI", sans-serif`;
    ctx.fillStyle = palette.muted;
    ctx.fillText(kicker.toUpperCase(), PAD, y);
    y += 30;
  }

  for (const line of page) {
    y += line.before || 0;
    const style = line.style;
    if (style.size === 1) {
      ctx.fillStyle = palette.border;
      ctx.fillRect(PAD, y, CONTENT_WIDTH, 1);
      y += 1 + (line.after || 0);
      continue;
    }
    const lh = lineHeight(line);
    const x = PAD + style.indent + (line.bullet ? 18 : 0);
    if (line.bar) {
      ctx.fillStyle = palette.accent;
      ctx.fillRect(PAD, y + 2, 3, lh * Math.max(1, 1));
    }
    if (line.bullet) {
      ctx.fillStyle = palette.accent;
      ctx.beginPath();
      ctx.arc(PAD + style.indent + 6, y + style.size * 0.62, 3, 0, Math.PI * 2);
      ctx.fill();
    }
    ctx.font = fontString(style);
    ctx.fillStyle = style.color;
    ctx.fillText(line.text, x, y + 1);
    y += lh + (line.after || 0);
  }

  ctx.font = `400 15px -apple-system, "Segoe UI", sans-serif`;
  ctx.fillStyle = palette.muted;
  ctx.textAlign = 'center';
  ctx.fillText(`${pageIndex + 1} / ${pageCount}`, IMG_WIDTH / 2, height - FOOTER + 12);
  ctx.textAlign = 'left';
  return canvas;
}

function canvasToBlob(canvas: HTMLCanvasElement): Promise<Blob> {
  return new Promise((resolve, reject) => {
    canvas.toBlob((blob) => (blob ? resolve(blob) : reject(new Error('Gambar PNG tidak bisa dibuat.'))), 'image/png');
  });
}

function slugify(text: string): string {
  return (
    text
      .normalize('NFKD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase()
      .replace(/[^a-z0-9]+/g, '-')
      .replace(/^-+|-+$/g, '')
      .slice(0, 60) || 'gydust'
  );
}

function download(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  document.body.appendChild(a);
  a.click();
  a.remove();
  window.setTimeout(() => URL.revokeObjectURL(url), 4000);
}

let measureCanvas: HTMLCanvasElement | null = null;

export async function exportChapterPng(options: {
  bookTitle: string;
  chapterTitle: string;
  html?: string;
  container?: Element;
  theme: Theme;
  author?: string;
}): Promise<{ filename: string; count: number }> {
  try {
    await document.fonts.load(`400 22px Literata`);
    await document.fonts.load(`700 22px Literata`);
    await document.fonts.load(`italic 400 22px Literata`);
    await document.fonts.ready;
  } catch {
    /* font sistem tetap dipakai */
  }
  const palette = PALETTES[options.theme];
  const blocks: Block[] = [{ kind: 'h1', text: options.chapterTitle.trim() || 'Tanpa judul' }];
  if (options.author?.trim()) blocks.push({ kind: 'p', text: options.author.trim() });
  const bodyBlocks = options.container ? blocksFromDocument(options.container) : blocksFromHtml(options.html ?? '');
  blocks.push(...bodyBlocks);

  if (!measureCanvas) measureCanvas = document.createElement('canvas');
  measureCanvas.width = 16;
  measureCanvas.height = 16;
  const ctx = measureCanvas.getContext('2d');
  if (!ctx) throw new Error('Peramban ini tidak bisa menggambar.');

  const lines = layout(blocks, palette, ctx);
  const pages = paginate(lines);
  const kicker = options.bookTitle.trim();
  const images: Blob[] = [];
  for (let i = 0; i < pages.length; i++) {
    const canvas = drawPage(pages[i], i, pages.length, palette, kicker);
    images.push(await canvasToBlob(canvas));
  }

  const base = slugify(`${options.bookTitle}-${options.chapterTitle}`);
  if (images.length === 1) {
    const filename = `${base}.png`;
    download(images[0], filename);
    return { filename, count: 1 };
  }
  const { default: JSZip } = await import('jszip');
  const zip = new JSZip();
  images.forEach((blob, i) => zip.file(`${base}-${i + 1}.png`, blob));
  const archive = await zip.generateAsync({ type: 'blob' });
  const filename = `${base}.zip`;
  download(archive, filename);
  return { filename, count: images.length };
}
