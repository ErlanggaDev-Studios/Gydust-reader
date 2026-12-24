import { useRef } from 'react';
import { FileUp, Link2 } from 'lucide-react';
import { ACCEPT_ATTR } from '../types';

export default function Connect(props: { onImport: (files: FileList | File[]) => void; bookCount: number }) {
  const inputRef = useRef<HTMLInputElement>(null);
  const { onImport, bookCount } = props;

  return (
    <main className="page page--medium">
      <header className="topbar">
        <div className="topbar-main">
          <h1 className="topbar-title">Sambungkan</h1>
          <p className="topbar-sub">Versi prototipe · belum ada login</p>
        </div>
      </header>

      <div className="page-body stack">
        <section className="card card-pad settings-banner">
          <h2 className="banner-title">Satu Gydust, banyak layar baca</h2>
          <p className="banner-text">
            Gydust Reader adalah aplikasi pendamping untuk membaca. Nantinya pembaca ini bisa menarik buku langsung dari sinkron Gydust di HP-mu.
          </p>
        </section>

        <section className="card card-pad connect-card">
          <span className="badge-soon">
            <Link2 size={13} aria-hidden="true" /> Segera hadir
          </span>
          <h2>Alur sinkron nanti</h2>
          <ol className="steps">
            <li>
              <span className="step-num">1</span>
              <div>
                <strong>Masuk dengan akun Gydust</strong>
                <p>Kamu memilih akun Google yang sama dengan yang dipakai di aplikasi Gydust.</p>
              </div>
            </li>
            <li>
              <span className="step-num">2</span>
              <div>
                <strong>Pembaca mengambil daftar bukumu</strong>
                <p>Judul, sampul, dan progres baca dari Gydust muncul di pustaka pembaca ini.</p>
              </div>
            </li>
            <li>
              <span className="step-num">3</span>
              <div>
                <strong>Baca di mana saja, lanjut di perangkat lain</strong>
                <p>Posisi terakhir tersimpan dan ikut tersinkron kembali ke Gydust.</p>
              </div>
            </li>
          </ol>
        </section>

        <section className="card card-pad connect-card warm">
          <h2>Cara sementara: impor file ekspor</h2>
          <p>
            Untuk sekarang, ekspor buku dari Gydust (EPUB, PDF, HTML, atau Markdown), lalu buka filenya di sini. File akan masuk ke Pustaka dan bisa dibaca seperti biasa.
          </p>
          <button type="button" className="btn btn-primary btn-wide" onClick={() => inputRef.current?.click()}>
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
            {bookCount > 0 ? `${bookCount} buku sudah ada di pustaka. ` : ''}
            Saat ini belum ada login Google atau sinkron sungguhan. File tetap di perangkat ini saja.
          </p>
        </section>
      </div>
    </main>
  );
}
