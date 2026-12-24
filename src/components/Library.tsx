import { useRef } from 'react';
import { ACCEPT_ATTR, FORMAT_LABEL, type Book } from '../types';

function coverTone(seed: string): number {
  let h = 0;
  for (let i = 0; i < seed.length; i++) h = (h * 31 + seed.charCodeAt(i)) % 360;
  return h;
}

function formatSize(bytes: number): string {
  if (bytes < 1024) return `${bytes} B`;
  if (bytes < 1024 * 1024) return `${Math.round(bytes / 1024)} KB`;
  return `${(bytes / (1024 * 1024)).toFixed(1)} MB`;
}

export function BookCard({ book, onOpen, onDelete }: { book: Book; onOpen: () => void; onDelete: () => void }) {
  const hue = coverTone(book.id + book.title);
  return (
    <li className="book-card">
      <button type="button" className="book-open" onClick={onOpen} aria-label={`Baca ${book.title}`}>
        <span
          className="book-cover"
          style={{
            background: `linear-gradient(150deg, hsl(${hue} 42% 88%), hsl(${(hue + 28) % 360} 38% 74%))`,
            color: `hsl(${hue} 38% 22%)`,
          }}
        >
          <span className="book-cover-title">{book.title}</span>
          <span className="book-cover-author">{book.author || 'Penulis tidak diketahui'}</span>
          <span className="book-cover-spine" aria-hidden="true" />
        </span>
        <span className="book-meta">
          <span className="book-title">{book.title}</span>
          <span className="book-author">{book.author || 'Penulis tidak diketahui'}</span>
          <span className="book-tags">
            <span className="chip">{FORMAT_LABEL[book.format]}</span>
            <span className="chip chip-quiet">{formatSize(book.size)}</span>
          </span>
        </span>
      </button>
      <button type="button" className="book-delete" onClick={onDelete} aria-label={`Hapus ${book.title}`} title="Hapus buku">
        <svg viewBox="0 0 24 24" width="16" height="16" aria-hidden="true">
          <path d="M5 7h14M10 7V5h4v2M7 7l1 12h8l1-12M10 11v5M14 11v5" fill="none" stroke="currentColor" strokeWidth="1.8" strokeLinecap="round" strokeLinejoin="round" />
        </svg>
      </button>
    </li>
  );
}

export default function Library(props: {
  books: Book[];
  loading: boolean;
  onImport: (files: FileList | File[]) => void;
  onOpen: (book: Book) => void;
  onDelete: (book: Book) => void;
}) {
  const inputRef = useRef<HTMLInputElement>(null);
  const { books, loading, onImport, onOpen, onDelete } = props;

  return (
    <main className="page">
      <header className="hero">
        <div className="brand-row">
          <span className="brand-mark" aria-hidden="true">
            G
          </span>
          <div>
            <p className="eyebrow">Pendamping Gydust</p>
            <h1>Gydust Reader</h1>
          </div>
        </div>
        <p className="hero-copy">
          Baca naskah dan buku dari HP tanpa aplikasi tambahan. Semua file tersimpan di browser ini.
        </p>
      </header>

      <div className="library-head">
        <div>
          <h2>Pustaka</h2>
          <p className="muted">{books.length ? `${books.length} buku tersimpan` : 'Belum ada buku'}</p>
        </div>
        <button type="button" className="btn btn-primary" onClick={() => inputRef.current?.click()}>
          <svg viewBox="0 0 24 24" width="18" height="18" aria-hidden="true">
            <path d="M12 5v14M5 12h14" fill="none" stroke="currentColor" strokeWidth="2.2" strokeLinecap="round" />
          </svg>
          Tambah buku
        </button>
        <input
          ref={inputRef}
          type="file"
          className="sr-only"
          accept={ACCEPT_ATTR}
          multiple
          onChange={(e) => {
            if (e.target.files?.length) onImport(e.target.files);
            e.target.value = '';
          }}
          aria-label="Pilih file buku dari perangkat"
        />
      </div>

      {loading ? (
        <p className="empty-note">Memuat pustaka…</p>
      ) : books.length === 0 ? (
        <section className="empty-card">
          <div className="empty-illustration" aria-hidden="true">
            <span />
            <span />
            <span />
          </div>
          <h3>Mulai dari satu file</h3>
          <p>Tambahkan EPUB, PDF, DOCX, HTML, Markdown, atau TXT dari penyimpanan HP. Buku akan muncul di sini dan bisa langsung dibaca.</p>
          <button type="button" className="btn btn-primary" onClick={() => inputRef.current?.click()}>
            Pilih file buku
          </button>
        </section>
      ) : (
        <ul className="book-grid">
          {books.map((book) => (
            <BookCard key={book.id} book={book} onOpen={() => onOpen(book)} onDelete={() => onDelete(book)} />
          ))}
        </ul>
      )}
      <p className="local-note">Tanpa akun. Tanpa server. Data hanya ada di perangkat ini.</p>
    </main>
  );
}
