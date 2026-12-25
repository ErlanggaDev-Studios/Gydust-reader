import { FONT_MAX, FONT_MIN, FONT_STEP } from '../storage';
import { READER_FONTS, fontByKey } from '../fonts';
import type { Settings as SettingsModel, Theme } from '../types';
import FontPicker from './FontPicker';

const THEMES: { id: Theme; label: string; bg: string; ink: string; accent: string }[] = [
  { id: 'light', label: 'Terang', bg: '#f4efe4', ink: '#241f18', accent: '#1f6b5a' },
  { id: 'sepia', label: 'Sepia', bg: '#ebdfc9', ink: '#2a2117', accent: '#1f6b5a' },
  { id: 'dark', label: 'Gelap', bg: '#111615', ink: '#ece7db', accent: '#7fc1ae' },
];

export default function SettingsScreen(props: { settings: SettingsModel; onSettings: (next: SettingsModel) => void }) {
  const { settings, onSettings } = props;
  return (
    <main className="page settings-page">
      <header className="topbar">
        <div className="topbar-main">
          <h1 className="topbar-title">Pengaturan</h1>
          <p className="topbar-sub">Tema dan tampilan bacaan</p>
        </div>
      </header>

      <div className="page-body">
        <section className="card card-pad settings-banner">
          <h2 className="banner-title">Nyaman dibaca di HP</h2>
          <p className="banner-text">
            Tema yang dipilih berlaku untuk Pustaka dan semua layar baca: EPUB, PDF, DOCX, HTML, Markdown, dan TXT.
          </p>
        </section>

        <section className="settings-section">
          <h2 className="section-label">Tampilan</h2>
          <div className="card card-pad settings-card">
            <div className="field">
              <span className="field-label">Tema</span>
              <div className="theme-grid" role="group" aria-label="Tema aplikasi">
                {THEMES.map((theme) => (
                  <button
                    key={theme.id}
                    type="button"
                    className={`theme-swatch${settings.theme === theme.id ? ' theme-swatch--selected' : ''}`}
                    onClick={() => onSettings({ ...settings, theme: theme.id })}
                    aria-pressed={settings.theme === theme.id}
                  >
                    <span className="theme-preview" style={{ background: theme.bg, color: theme.ink }}>
                      <span className="theme-preview-line" style={{ background: theme.ink }} />
                      <span className="theme-preview-line theme-preview-line--short" style={{ background: theme.accent }} />
                      <span className="theme-preview-line" style={{ background: theme.ink, opacity: 0.5 }} />
                    </span>
                    <span className="theme-name">{theme.label}</span>
                  </button>
                ))}
              </div>
              <span className="field-hint">Terang dan sepia cocok untuk siang, gelap untuk malam.</span>
            </div>

            <div className="field">
              <span className="field-label">Huruf bacaan</span>
              <FontPicker
                value={settings.fontFamily}
                onChange={(fontFamily) => onSettings({ ...settings, fontFamily })}
              />
              <span className="field-hint">
                Dipakai untuk teks dan EPUB. Semua font sudah tersimpan di perangkat, tanpa unduh.
              </span>
            </div>

            <div className="setting-row">
              <div>
                <span className="field-label">Ukuran huruf bacaan</span>
                <span className="field-hint">Berlaku untuk teks dan EPUB.</span>
              </div>
              <div className="stepper">
                <button
                  type="button"
                  onClick={() => onSettings({ ...settings, fontSize: Math.max(FONT_MIN, settings.fontSize - FONT_STEP) })}
                  disabled={settings.fontSize <= FONT_MIN}
                  aria-label="Perkecil ukuran huruf bacaan"
                >
                  A−
                </button>
                <output aria-live="polite">{settings.fontSize}%</output>
                <button
                  type="button"
                  onClick={() => onSettings({ ...settings, fontSize: Math.min(FONT_MAX, settings.fontSize + FONT_STEP) })}
                  disabled={settings.fontSize >= FONT_MAX}
                  aria-label="Perbesar ukuran huruf bacaan"
                >
                  A+
                </button>
              </div>
            </div>
          </div>
        </section>

        <section className="settings-section">
          <h2 className="section-label">Tentang</h2>
          <div className="card card-pad settings-card">
            <p className="banner-text">
              Gydust Reader menyimpan buku, posisi baca, dan pengaturan hanya di browser ini. Tanpa akun, tanpa server.
            </p>
            <p className="fine-print">
              Huruf bacaan: {fontByKey(settings.fontFamily).label}, dari {READER_FONTS.length} font Gydust yang tersimpan di aplikasi. Ikon: Lucide, sama seperti Gydust.
            </p>
          </div>
        </section>
      </div>
    </main>
  );
}
