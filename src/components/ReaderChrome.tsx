import { useState, type ReactNode } from 'react';
import { ArrowLeft, ImageDown, List, X } from 'lucide-react';
import type { Settings } from '../types';
import FontPicker from './FontPicker';

export function TopBar(props: {
  title: string;
  onBack: () => void;
  onToc?: () => void;
  onSettings: () => void;
}) {
  return (
    <header className="reader-top">
      <button type="button" className="icon-btn" onClick={props.onBack} aria-label="Kembali ke pustaka">
        <ArrowLeft size={22} aria-hidden="true" />
      </button>
      <div className="reader-top-title" title={props.title}>
        {props.title}
      </div>
      {props.onToc ? (
        <button type="button" className="icon-btn" onClick={props.onToc} aria-label="Daftar isi">
          <List size={22} aria-hidden="true" />
        </button>
      ) : (
        <span className="icon-spacer" aria-hidden="true" />
      )}
      <button type="button" className="icon-btn icon-type" onClick={props.onSettings} aria-label="Pengaturan tampilan">
        Aa
      </button>
    </header>
  );
}

export function SettingsSheet(props: {
  open: boolean;
  onClose: () => void;
  settings: Settings;
  onChange: (next: Settings) => void;
  sizeTitle: string;
  sizeLabel: string;
  onSmaller: () => void;
  onBigger: () => void;
  canSmaller: boolean;
  canBigger: boolean;
  onExportPng?: () => Promise<{ filename: string; count: number } | void> | void;
}) {
  const { open, onClose, sizeTitle, sizeLabel, onSmaller, onBigger, canSmaller, canBigger, onExportPng } = props;
  const [exporting, setExporting] = useState(false);
  const [exportNote, setExportNote] = useState<string | null>(null);

  const handleExport = async () => {
    if (!onExportPng || exporting) return;
    setExporting(true);
    setExportNote(null);
    try {
      const result = await onExportPng();
      if (result) {
        setExportNote(result.count > 1 ? `${result.count} halaman disimpan sebagai ${result.filename}` : `${result.filename} tersimpan`);
      } else {
        setExportNote('Gambar PNG tersimpan.');
      }
    } catch (e) {
      setExportNote(e instanceof Error ? e.message : 'Gagal mengekspor gambar.');
    } finally {
      setExporting(false);
    }
  };

  return (
    <div className={`sheet-wrap${open ? ' open' : ''}`} aria-hidden={!open}>
      <div className="backdrop" onClick={onClose} />
      <section className="sheet" role="dialog" aria-modal="true" aria-label="Pengaturan tampilan">
        <div className="sheet-handle" aria-hidden="true" />
        <h2>Tampilan baca</h2>
        <div className="setting-row">
          <span className="setting-label">{sizeTitle}</span>
          <div className="stepper">
            <button type="button" onClick={onSmaller} disabled={!canSmaller} aria-label={`Perkecil ${sizeTitle.toLowerCase()}`}>
              A−
            </button>
            <output aria-live="polite">{sizeLabel}</output>
            <button type="button" onClick={onBigger} disabled={!canBigger} aria-label={`Perbesar ${sizeTitle.toLowerCase()}`}>
              A+
            </button>
          </div>
        </div>
        <div className="sheet-fonts">
          <span className="setting-label">Huruf bacaan</span>
          <FontPicker compact value={props.settings.fontFamily} onChange={(fontFamily) => props.onChange({ ...props.settings, fontFamily })} />
        </div>
        <p className="sheet-hint">Tema terang, sepia, dan gelap diatur di menu Pengaturan.</p>
        {onExportPng && (
          <div className="sheet-export">
            <button type="button" className="btn btn-secondary btn-wide" onClick={() => void handleExport()} disabled={exporting}>
              <ImageDown size={18} aria-hidden="true" />
              {exporting ? 'Menyiapkan PNG…' : 'Ekspor PNG'}
            </button>
            {exportNote && (
              <p className="sheet-export-note" role="status">
                {exportNote}
              </p>
            )}
          </div>
        )}
        <button type="button" className="sheet-close" onClick={onClose}>
          Selesai
        </button>
      </section>
    </div>
  );
}

export interface TocEntry {
  title: string;
  depth?: number;
}

export function TocDrawer(props: {
  open: boolean;
  onClose: () => void;
  items: TocEntry[];
  current: number;
  onSelect: (index: number) => void;
}) {
  return (
    <div className={`drawer-wrap${props.open ? ' open' : ''}`} aria-hidden={!props.open}>
      <div className="backdrop" onClick={props.onClose} />
      <aside className="drawer" role="dialog" aria-modal="true" aria-label="Daftar isi">
        <header className="drawer-head">
          <h2>Daftar isi</h2>
          <button type="button" className="icon-btn" onClick={props.onClose} aria-label="Tutup daftar isi">
            <X size={20} aria-hidden="true" />
          </button>
        </header>
        <nav className="toc-list" aria-label="Bab">
          {props.items.map((item, i) => (
            <button
              key={i}
              type="button"
              className={i === props.current ? 'active' : ''}
              style={{ paddingLeft: `${14 + Math.min(item.depth ?? 0, 3) * 14}px` }}
              aria-current={i === props.current ? 'true' : undefined}
              onClick={() => {
                props.onSelect(i);
                props.onClose();
              }}
            >
              {item.title}
            </button>
          ))}
        </nav>
      </aside>
    </div>
  );
}

export function BottomBar(props: {
  onPrev?: () => void;
  onNext?: () => void;
  prevLabel?: string;
  nextLabel?: string;
  progress: number;
  center?: ReactNode;
}) {
  return (
    <footer className="reader-bottom">
      <button type="button" className="nav-btn" onClick={props.onPrev} disabled={!props.onPrev}>
        <span aria-hidden="true">‹</span> {props.prevLabel ?? 'Sebelumnya'}
      </button>
      <div className="reader-progress">
        <span>{props.center ?? `${props.progress}%`}</span>
        <div className="progress-track" role="progressbar" aria-label="Progres bacaan" aria-valuemin={0} aria-valuemax={100} aria-valuenow={props.progress}>
          <div className="progress-fill" style={{ width: `${Math.max(0, Math.min(100, props.progress))}%` }} />
        </div>
      </div>
      <button type="button" className="nav-btn" onClick={props.onNext} disabled={!props.onNext}>
        {props.nextLabel ?? 'Berikutnya'} <span aria-hidden="true">›</span>
      </button>
    </footer>
  );
}

export function ReaderLoading({ label }: { label: string }) {
  return (
    <div className="reader-state" role="status">
      <span className="spinner" aria-hidden="true" />
      <p>{label}</p>
    </div>
  );
}

export function ReaderError({ message, onBack }: { message: string; onBack: () => void }) {
  return (
    <div className="reader-state" role="alert">
      <div className="state-icon" aria-hidden="true">
        !
      </div>
      <h2>Buku tidak bisa dibuka</h2>
      <p>{message}</p>
      <button type="button" className="btn btn-primary" onClick={onBack}>
        Kembali ke pustaka
      </button>
    </div>
  );
}
