import type { Book, BookFormat } from './types';

const EXT_TO_FORMAT: Record<string, BookFormat> = {
  epub: 'epub',
  pdf: 'pdf',
  docx: 'docx',
  html: 'html',
  htm: 'html',
  md: 'md',
  markdown: 'md',
  txt: 'txt',
};

function titleFromName(name: string): string {
  return (
    name
      .replace(/\.[^.]+$/, '')
      .replace(/[_]+/g, ' ')
      .replace(/\s+/g, ' ')
      .trim() || 'Tanpa judul'
  );
}

function withTimeout<T>(promise: Promise<T>, ms: number, message: string): Promise<T> {
  return new Promise<T>((resolve, reject) => {
    const timer = window.setTimeout(() => reject(new Error(message)), ms);
    promise.then(
      (value) => {
        window.clearTimeout(timer);
        resolve(value);
      },
      (error) => {
        window.clearTimeout(timer);
        reject(error);
      },
    );
  });
}

async function hasZipMagic(file: File): Promise<boolean> {
  const head = new Uint8Array(await file.slice(0, 4).arrayBuffer());
  return head.length === 4 && head[0] === 0x50 && head[1] === 0x4b && (head[2] === 3 || head[2] === 5 || head[2] === 7);
}

async function readEpubMeta(file: File): Promise<{ title?: string; author?: string }> {
  if (!(await hasZipMagic(file))) throw new Error('EPUB tidak bisa dibaca. File mungkin rusak atau tidak lengkap.');
  const { default: ePub } = await import('epubjs');
  let book: { ready: Promise<unknown>; packaging?: { metadata?: { title?: string; creator?: string } }; destroy?: () => void } | undefined;
  try {
    book = ePub(await file.arrayBuffer());
    await withTimeout(book.ready, 8000, 'epub-timeout');
    const meta = book.packaging?.metadata;
    const title = meta?.title?.replace(/\s+/g, ' ').trim();
    const author = meta?.creator?.replace(/\s+/g, ' ').trim();
    return { title: title || undefined, author: author || undefined };
  } catch {
    throw new Error('EPUB tidak bisa dibaca. File mungkin rusak atau tidak lengkap.');
  } finally {
    try {
      book?.destroy?.();
    } catch {
      /* abaikan */
    }
  }
}

async function readPdfMeta(file: File): Promise<{ title?: string; author?: string }> {
  const { pdfjs } = await import('./pdf');
  const task = pdfjs.getDocument({ data: new Uint8Array(await file.arrayBuffer()) });
  try {
    const doc = await withTimeout(task.promise, 12000, 'pdf-timeout');
    const { info } = await doc.getMetadata();
    const meta = info as Record<string, unknown>;
    const title = typeof meta?.Title === 'string' ? meta.Title.replace(/\s+/g, ' ').trim() : '';
    const author = typeof meta?.Author === 'string' ? meta.Author.replace(/\s+/g, ' ').trim() : '';
    return { title: title || undefined, author: author || undefined };
  } catch {
    throw new Error('PDF tidak bisa dibaca. File mungkin rusak atau terkunci kata sandi.');
  } finally {
    try {
      await task.destroy();
    } catch {
      /* abaikan */
    }
  }
}

export async function importFile(file: File): Promise<Book> {
  const ext = file.name.includes('.') ? file.name.split('.').pop()!.toLowerCase() : '';
  const format = EXT_TO_FORMAT[ext];
  if (!format) {
    throw new Error(`Format "${ext ? '.' + ext : 'tanpa ekstensi'}" tidak didukung. Gunakan EPUB, PDF, DOCX, HTML, MD, atau TXT.`);
  }
  if (file.size === 0) throw new Error('File kosong.');

  let title = titleFromName(file.name);
  let author = '';

  if (format === 'epub') {
    const meta = await readEpubMeta(file);
    title = meta.title || title;
    author = meta.author || '';
  } else if (format === 'pdf') {
    const meta = await readPdfMeta(file);
    title = meta.title || title;
    author = meta.author || '';
  } else if (format === 'docx') {
    if (!(await hasZipMagic(file))) throw new Error('DOCX tidak bisa dibaca. File mungkin rusak atau bukan dokumen Word yang valid.');
  } else if (format === 'txt' || format === 'md') {
    const text = await file.text();
    if (!text.trim()) throw new Error('File teks kosong.');
  } else if (format === 'html') {
    const text = await file.text();
    if (!text.trim()) throw new Error('File HTML kosong.');
  }

  return {
    id: crypto.randomUUID(),
    title,
    author,
    format,
    size: file.size,
    addedAt: Date.now(),
    blob: file,
  };
}
