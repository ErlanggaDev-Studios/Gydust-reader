import { useCallback, useEffect, useRef, useState } from 'react';
import Connect from './components/Connect';
import Library from './components/Library';
import Reader from './components/Reader';
import { listBooks, putBook, removeBook } from './db';
import { errorMessage } from './content';
import { importFile } from './importer';
import { clearProgress, getSettings, saveSettings } from './storage';
import type { Book, Settings } from './types';

type View = { name: 'library' } | { name: 'connect' } | { name: 'reader'; book: Book };
type Toast = { kind: 'ok' | 'error'; text: string };

export default function App() {
  const [books, setBooks] = useState<Book[]>([]);
  const [loading, setLoading] = useState(true);
  const [view, setView] = useState<View>({ name: 'library' });
  const [settings, setSettings] = useState<Settings>(() => getSettings());
  const [toast, setToast] = useState<Toast | null>(null);
  const [importing, setImporting] = useState(false);
  const toastTimer = useRef<number | undefined>(undefined);

  useEffect(() => {
    listBooks()
      .then(setBooks)
      .catch(() => {
        setToast({ kind: 'error', text: 'Pustaka tidak bisa dimuat. Penyimpanan browser mungkin diblokir.' });
      })
      .finally(() => setLoading(false));
  }, []);

  const showToast = useCallback((next: Toast) => {
    window.clearTimeout(toastTimer.current);
    setToast(next);
    toastTimer.current = window.setTimeout(() => setToast(null), next.kind === 'error' ? 8000 : 3500);
  }, []);

  useEffect(() => () => window.clearTimeout(toastTimer.current), []);

  const updateSettings = useCallback((next: Settings) => {
    setSettings(next);
    saveSettings(next);
  }, []);

  const handleImport = useCallback(
    async (files: FileList | File[]) => {
      const list = Array.from(files);
      if (!list.length) return;
      setImporting(true);
      const added: Book[] = [];
      const errors: string[] = [];
      for (const file of list) {
        try {
          const book = await importFile(file);
          await putBook(book);
          added.push(book);
        } catch (e) {
          errors.push(`${file.name}: ${errorMessage(e)}`);
        }
      }
      if (added.length) setBooks((prev) => [...added, ...prev]);
      setImporting(false);
      if (errors.length) {
        showToast({ kind: 'error', text: errors.join(' ') });
      } else if (added.length) {
        showToast({ kind: 'ok', text: added.length === 1 ? `"${added[0].title}" ditambahkan ke pustaka.` : `${added.length} buku ditambahkan ke pustaka.` });
      }
    },
    [showToast],
  );

  const handleDelete = useCallback(
    async (book: Book) => {
      if (!window.confirm(`Hapus "${book.title}" dari pustaka?`)) return;
      try {
        await removeBook(book.id);
        clearProgress(book.id);
        setBooks((prev) => prev.filter((b) => b.id !== book.id));
        showToast({ kind: 'ok', text: `"${book.title}" dihapus.` });
      } catch {
        showToast({ kind: 'error', text: 'Buku gagal dihapus. Coba lagi.' });
      }
    },
    [showToast],
  );

  const openBook = useCallback((book: Book) => {
    setView({ name: 'reader', book });
    window.scrollTo(0, 0);
  }, []);

  return (
    <div className="app">
      {view.name === 'reader' ? (
        <Reader
          key={view.book.id}
          book={view.book}
          settings={settings}
          onSettings={updateSettings}
          onBack={() => setView({ name: 'library' })}
        />
      ) : view.name === 'connect' ? (
        <Connect onImport={handleImport} bookCount={books.length} />
      ) : (
        <Library books={books} loading={loading} onImport={handleImport} onOpen={openBook} onDelete={handleDelete} />
      )}

      {view.name !== 'reader' && (
        <nav className="bottom-nav" aria-label="Navigasi utama">
          <button
            type="button"
            className={view.name === 'library' ? 'active' : ''}
            aria-current={view.name === 'library' ? 'page' : undefined}
            onClick={() => setView({ name: 'library' })}
          >
            <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
              <path d="M4 5.5A1.5 1.5 0 015.5 4H10a2 2 0 012 2v13a1.5 1.5 0 00-1.5-1.5h-5A1.5 1.5 0 014 16V5.5zM20 5.5A1.5 1.5 0 0018.5 4H14a2 2 0 00-2 2v13a1.5 1.5 0 011.5-1.5h5A1.5 1.5 0 0020 16V5.5z" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinejoin="round" />
            </svg>
            Pustaka
          </button>
          <button
            type="button"
            className={view.name === 'connect' ? 'active' : ''}
            aria-current={view.name === 'connect' ? 'page' : undefined}
            onClick={() => {
              setView({ name: 'connect' });
              window.scrollTo(0, 0);
            }}
          >
            <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
              <path d="M10 14a4 4 0 005.66 0l3-3a4 4 0 10-5.66-5.66l-1.2 1.2M14 10a4 4 0 00-5.66 0l-3 3a4 4 0 105.66 5.66l1.2-1.2" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" />
            </svg>
            Sambungkan
          </button>
        </nav>
      )}

      {importing && (
        <div className="import-pill" role="status">
          <span className="spinner small" aria-hidden="true" /> Mengimpor buku…
        </div>
      )}

      {toast && (
        <div className={`toast toast-${toast.kind}`} role={toast.kind === 'error' ? 'alert' : 'status'}>
          <span>{toast.text}</span>
          <button type="button" onClick={() => setToast(null)} aria-label="Tutup pesan">
            ✕
          </button>
        </div>
      )}
    </div>
  );
}
