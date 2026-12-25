export type BookFormat = 'epub' | 'pdf' | 'docx' | 'html' | 'md' | 'txt' | 'gydust';

export type Theme = 'light' | 'sepia' | 'dark';

export interface Book {
  id: string;
  title: string;
  author: string;
  format: BookFormat;
  size: number;
  addedAt: number;
  blob: Blob;
}

export interface Progress {
  chapter?: number;
  scroll?: number;
  cfi?: string;
  page?: number;
  updatedAt?: number;
}

export interface Settings {
  theme: Theme;
  fontSize: number;
  /** Kunci font bacaan dari src/fonts.ts. Default: literata. */
  fontFamily: string;
}

export interface ReaderProps {
  book: Book;
  settings: Settings;
  onSettings: (next: Settings) => void;
  onBack: () => void;
}

export const FORMAT_LABEL: Record<BookFormat, string> = {
  epub: 'EPUB',
  pdf: 'PDF',
  docx: 'DOCX',
  html: 'HTML',
  md: 'Markdown',
  txt: 'TXT',
  gydust: 'Gydust',
};

export const ACCEPT_ATTR = '.epub,.pdf,.docx,.html,.htm,.md,.markdown,.txt,text/plain,text/html,text/markdown';
