import { useCallback, useEffect, useRef, useState } from 'react';
import { BookOpenText, LibraryBig, Link2, Settings as SettingsIcon } from 'lucide-react';
import Connect from './components/Connect';
import Library from './components/Library';
import Reader from './components/Reader';
import SettingsScreen from './components/Settings';
import { listBooks, putBook, removeBook } from './db';
import { errorMessage } from './content';
import { importFile } from './importer';
import { clearProgress, getSettings, saveSettings } from './storage';
import { syncDrive } from './gdrive';
import type { Book, Settings } from './types';

type View = { name: 'library' | 'connect' | 'settings' } | { name: 'reader'; book: Book };
type Toast = { kind: 'ok' | 'error'; text: string };

export default function App() {
  const [books, setBooks] = useState<Book[]>([]);
  const [loading, setLoading] = useState(true);
  const [view, setView] = useState<View>({ name: 'library' });
  const [settings, setSettings] = useState<Settings>(() => getSettings());
  const [toast, setToast] = useState<Toast | null>(null);
  const [importing, setImporting] = useState(false);
  const toastTimer = useRef<number | undefined>(undefined);

  const reloadBooks = useCallback(async () => {
    try {
      setBooks(await listBooks());
    } catch {
      setToast({ kind: 'error', text: 'Pustaka tidak bisa dimuat. Penyimpanan browser mungkin diblokir.' });
    }
  }, []);

  const handleDriveSync = useCallback(
    async (userInitiated = true) => {
      const result = await syncDrive(userInitiated);
      if (result.changed) await reloadBooks();
    },
    [reloadBooks],
  );

  // Sinkronkan buku yang sedang dibuka dengan data terbaru dari daftar buku.
  useEffect(() => {
    if (view.name !== 'reader') return;
    const latest = books.find((book) => book.id === view.book.id);
    if (latest && latest !== view.book) setView({ name: 'reader', book: latest });
  }, [books, view]);

  const activeBook =
    view.name === 'reader' ? books.find((book) => book.id === view.book.id) ?? view.book : null;

  useEffect(() => {
    let alive = true;
    listBooks()
      .then((list) => {
        if (alive) setBooks(list);
      })
      .catch(() => {
        if (alive) setToast({ kind: 'error', text: 'Pustaka tidak bisa dimuat. Penyimpanan browser mungkin diblokir.' });
      })
      .finally(() => {
        if (alive) setLoading(false);
      });
    // Tarik otomatis saat aplikasi dibuka dan saat tab kembali aktif.
    void handleDriveSync(false);
    const onVisible = () => {
      if (document.visibilityState === 'visible') void handleDriveSync(false);
    };
    document.addEventListener('visibilitychange', onVisible);
    return () => {
      alive = false;
      document.removeEventListener('visibilitychange', onVisible);
    };
  }, [handleDriveSync]);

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

  const go = (name: 'library' | 'connect' | 'settings') => {
    setView({ name });
    window.scrollTo(0, 0);
  };

  const NAV: { key: 'library' | 'connect' | 'settings'; label: string; icon: typeof LibraryBig }[] = [
    { key: 'library', label: 'Pustaka', icon: LibraryBig },
    { key: 'connect', label: 'Sambungkan', icon: Link2 },
    { key: 'settings', label: 'Pengaturan', icon: SettingsIcon },
  ];

  return (
    <div className="app-shell" data-theme={settings.theme}>
      {view.name !== 'reader' && (
        <aside className="sidebar" aria-label="Navigasi utama">
          <button type="button" className="sidebar-brand" onClick={() => go('library')}>
            <span className="brand-mark" aria-hidden="true">
              <BookOpenText size={18} />
            </span>
            <span className="brand-text">
              <span className="brand-name">Gydust</span>
              <span className="brand-tag">Pembaca pendamping</span>
            </span>
          </button>
          <nav className="side-nav">
            {NAV.map((item) => {
              const Icon = item.icon;
              const active = view.name === item.key;
              return (
                <button
                  key={item.key}
                  type="button"
                  className={`side-item${active ? ' side-item--active' : ''}`}
                  aria-current={active ? 'page' : undefined}
                  onClick={() => go(item.key)}
                >
                  <Icon size={18} className="side-icon" aria-hidden="true" />
                  <span className="side-label">{item.label}</span>
                </button>
              );
            })}
          </nav>
          <div className="side-spacer" />
          <div className="side-card">
            <p className="side-card-title">Semua terbuka</p>
            <p className="side-card-text">Buku dan posisi baca tinggal di perangkat ini. Sambungkan Google Drive untuk menarik backup Gydust.</p>
          </div>
          <p className="sidebar-foot">Gydust Reader 0.1.0 · lokal-first</p>
        </aside>
      )}

      <div className="shell-main">
        {view.name === 'reader' && activeBook ? (
          <Reader
            key={activeBook.id}
            book={activeBook}
            settings={settings}
            onSettings={updateSettings}
            onBack={() => setView({ name: 'library' })}
          />
        ) : view.name === 'connect' ? (
          <Connect onImport={handleImport} bookCount={books.length} onSync={handleDriveSync} />
        ) : view.name === 'settings' ? (
          <SettingsScreen settings={settings} onSettings={updateSettings} />
        ) : (
          <Library books={books} loading={loading} onImport={handleImport} onOpen={openBook} onDelete={handleDelete} />
        )}
      </div>

      {view.name !== 'reader' && (
        <nav className="bottom-nav" aria-label="Navigasi bawah">
          {NAV.map((item) => {
            const Icon = item.icon;
            const active = view.name === item.key;
            return (
              <button
                key={item.key}
                type="button"
                className={`bottom-item${active ? ' bottom-item--active' : ''}`}
                aria-current={active ? 'page' : undefined}
                onClick={() => go(item.key)}
              >
                <span className="bottom-icon-wrap">
                  <Icon size={20} aria-hidden="true" />
                </span>
                <span className="bottom-label">{item.label}</span>
              </button>
            );
          })}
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
