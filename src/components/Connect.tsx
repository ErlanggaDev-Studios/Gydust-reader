import { useRef, useState, useSyncExternalStore } from 'react';
import { FileUp, Link2 } from 'lucide-react';
import { ACCEPT_ATTR } from '../types';
import { disconnectGoogle, getDriveState, loginGoogle, subscribeDrive } from '../gdrive';

function formatWhen(ts: number): string {
  if (!ts) return 'Belum pernah';
  try {
    return new Intl.DateTimeFormat('id-ID', {
      day: 'numeric',
      month: 'short',
      year: 'numeric',
      hour: '2-digit',
      minute: '2-digit',
    }).format(new Date(ts));
  } catch {
    return new Date(ts).toLocaleString();
  }
}

export default function Connect(props: {
  onImport: (files: FileList | File[]) => void;
  bookCount: number;
  onSync: (userInitiated?: boolean) => Promise<void>;
}) {
  const inputRef = useRef<HTMLInputElement>(null);
  const { onImport, bookCount, onSync } = props;
  const drive = useSyncExternalStore(subscribeDrive, getDriveState);
  const [working, setWorking] = useState(false);
  const busy = working || drive.busy;

  const handleLogin = async () => {
    if (busy) return;
    setWorking(true);
    try {
      await loginGoogle();
      await onSync(true);
    } catch {
      /* pesan galat sudah dipasang di state Drive */
    } finally {
      setWorking(false);
    }
  };

  const handleSync = async () => {
    if (busy) return;
    setWorking(true);
    try {
      await onSync(true);
    } finally {
      setWorking(false);
    }
  };

  return (
    <main className="page page--medium">
      <header className="topbar">
        <div className="topbar-main">
          <h1 className="topbar-title">Sambungkan</h1>
          <p className="topbar-sub">Google Drive · hanya membaca</p>
        </div>
      </header>

      <div className="page-body stack">
        <section className="card card-pad settings-banner">
          <h2 className="banner-title">Satu Gydust, banyak layar baca</h2>
          <p className="banner-text">
            Gydust Reader memakai project Google Cloud yang sama dengan Gydust. Masuk dengan akun Google yang sama, lalu
            Reader menarik backup Gydust dari folder aplikasi Google Drive dan menampilkan bukunya di Pustaka.
          </p>
        </section>

        <section className="card card-pad connect-card">
          <div className="drive-status-head">
            <span className={`drive-dot${drive.signedIn ? ' drive-dot--on' : ''}`} aria-hidden="true" />
            <h2>{drive.signedIn ? (drive.connected ? 'Akun Google tersambung' : 'Sesi Google habis') : 'Belum tersambung'}</h2>
            {busy && <span className="spinner small" aria-hidden="true" />}
          </div>

          <dl className="drive-facts">
            <div>
              <dt>Sinkron terakhir</dt>
              <dd>{formatWhen(drive.lastSyncAt)}</dd>
            </div>
            <div>
              <dt>Buku dari Drive</dt>
              <dd>{drive.signedIn ? `${drive.bookCount} buku` : '—'}</dd>
            </div>
            <div>
              <dt>Buku di Pustaka</dt>
              <dd>{bookCount} buku</dd>
            </div>
          </dl>

          {drive.error ? (
            <p className="drive-message drive-message--error" role="alert">
              {drive.error}
            </p>
          ) : drive.message ? (
            <p className="drive-message" role="status">
              {drive.message}
            </p>
          ) : null}

          <div className="drive-actions">
            {!drive.signedIn ? (
              <button type="button" className="btn btn-primary btn-wide" onClick={() => void handleLogin()} disabled={busy}>
                <Link2 size={17} aria-hidden="true" />
                {working ? 'Membuka akun Google…' : 'Masuk dengan Google'}
              </button>
            ) : (
              <>
                {drive.connected ? (
                  <button type="button" className="btn btn-primary btn-wide" onClick={() => void handleSync()} disabled={busy}>
                    {busy ? 'Menyinkronkan…' : 'Sinkronkan sekarang'}
                  </button>
                ) : (
                  <button type="button" className="btn btn-primary btn-wide" onClick={() => void handleLogin()} disabled={busy}>
                    {working ? 'Membuka akun Google…' : 'Masuk ulang dengan Google'}
                  </button>
                )}
                <button
                  type="button"
                  className="btn btn-secondary btn-wide"
                  onClick={() => disconnectGoogle()}
                  disabled={busy}
                >
                  Keluar
                </button>
              </>
            )}
          </div>

          <p className="fine-print">
            Arah saat ini hanya membaca: Reader menarik <code>libratamentum.json</code> dan tidak menulis balik ke Gydust.
            Progres baca Reader disimpan di browser ini saja. Izin Google yang diminta hanya{' '}
            <code>drive.appdata</code>.
          </p>
        </section>

        <section className="card card-pad connect-card">
          <h2>Cara kerjanya</h2>
          <ol className="steps">
            <li>
              <span className="step-num">1</span>
              <div>
                <strong>Masuk dengan Google</strong>
                <p>Pilih akun yang sama dengan aplikasi Gydust. Jendela login Google dibuka lewat Google Identity Services.</p>
              </div>
            </li>
            <li>
              <span className="step-num">2</span>
              <div>
                <strong>Reader menarik backup</strong>
                <p>
                  Berkas backup Gydust di folder aplikasi Google Drive dibaca. Buku dan babnya muncul di Pustaka Reader
                  dengan format Gydust.
                </p>
              </div>
            </li>
            <li>
              <span className="step-num">3</span>
              <div>
                <strong>Lanjut membaca</strong>
                <p>
                  Posisi baca terakhir ikut dipulihkan bila ada di data Gydust. Reader menarik otomatis saat halaman dibuka
                  dan saat tab kembali aktif, atau lewat tombol Sinkronkan sekarang.
                </p>
              </div>
            </li>
          </ol>
          <p className="fine-print">
            Bila login gagal, akun belum tersambung, atau backup kosong, pesan muncul di kartu status di atas dan halaman
            tetap bisa dipakai.
          </p>
        </section>

        <section className="card card-pad connect-card warm">
          <h2>Cara lain: impor file ekspor</h2>
          <p>
            Kamu juga bisa mengekspor buku dari Gydust (EPUB, PDF, HTML, atau Markdown), lalu membuka filenya di sini. File
            masuk ke Pustaka dan bisa dibaca seperti biasa.
          </p>
          <button type="button" className="btn btn-secondary btn-wide" onClick={() => inputRef.current?.click()}>
            <FileUp size={18} aria-hidden="true" />
            Impor file dari Gydust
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
            aria-label="Pilih file hasil ekspor Gydust"
          />
          <p className="fine-print">
            {bookCount > 0 ? `${bookCount} buku sudah ada di Pustaka. ` : ''}File impor tetap tinggal di perangkat ini saja.
          </p>
        </section>
      </div>
    </main>
  );
}
