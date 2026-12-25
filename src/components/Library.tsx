import { useRef } from 'react';
import { Plus, Trash2 } from 'lucide-react';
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
            background: `linear-gradient(150deg, hsl(${hue} 34% 90%), hsl(${(hue + 28) % 360} 30% 78%))`,
            color: `hsl(${hue} 34% 22%)`,
          }}
        >
          <span className="book-cover-spine" aria-hidden="true" />
          <span className="book-cover-ornament" aria-hidden="true">
            {book.title.trim().charAt(0).toUpperCase() || 'G'}
          </span>
          <span className="book-cover-author">{book.author || 'Penulis tidak diketahui'}</span>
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
        <Trash2 size={14} aria-hidden="true" />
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
    <main className="page page--wide">
      <header className="topbar">
        <div className="topbar-main">
          <h1 className="topbar-title">Pustaka</h1>
          <p className="topbar-sub">{books.length ? `${books.length} buku · ${bookSummary(books)}` : 'Belum ada buku'}</p>
        </div>
        <div className="topbar-actions">
          <button type="button" className="btn btn-primary btn-sm" onClick={() => inputRef.current?.click()}>
            <Plus size={17} aria-hidden="true" />
            Tambah buku
          </button>
        </div>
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
      </header>

      <div className="page-body stack">
        <div className="shelf-head">
          <h2 className="section-heading">Rak buku</h2>
          <span className="shelf-count">{books.length} buku</span>
        </div>

        {loading ? (
          <p className="empty-note">Memuat pustaka…</p>
        ) : books.length === 0 ? (
          <section className="card empty-card">
            <div className="empty-illustration" aria-hidden="true">
              <span />
              <span />
              <span />
            </div>
            <h3>Mulai dari satu file</h3>
            <p>Tambahkan EPUB, PDF, DOCX, HTML, Markdown, atau TXT dari penyimpanan HP. Buku akan muncul di sini dan bisa langsung dibaca.</p>
            <button type="button" className="btn btn-primary" onClick={() => inputRef.current?.click()}>
              <Plus size={17} aria-hidden="true" />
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
      </div>
    </main>
  );
}

function bookSummary(books: Book[]): string {
  const formats = new Set(books.map((b) => b.format));
  return `${formats.size} format`;
}
