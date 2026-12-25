import { DEFAULT_FONT_KEY, fontByKey } from './fonts';
import type { Progress, Settings, Theme } from './types';

const SETTINGS_KEY = 'gydust.settings';
const progressKey = (id: string) => `gydust.progress.${id}`;

const THEMES: Theme[] = ['light', 'sepia', 'dark'];

export const DEFAULT_SETTINGS: Settings = { theme: 'light', fontSize: 100, fontFamily: DEFAULT_FONT_KEY };
export const FONT_MIN = 80;
export const FONT_MAX = 200;
export const FONT_STEP = 10;

function readJson(key: string): unknown {
  try {
    const raw = localStorage.getItem(key);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function getSettings(): Settings {
  const raw = readJson(SETTINGS_KEY) as Partial<Settings> | null;
  const theme = raw?.theme && THEMES.includes(raw.theme) ? raw.theme : DEFAULT_SETTINGS.theme;
  const size = typeof raw?.fontSize === 'number' ? raw.fontSize : DEFAULT_SETTINGS.fontSize;
  const fontFamily = typeof raw?.fontFamily === 'string' ? fontByKey(raw.fontFamily).key : DEFAULT_FONT_KEY;
  return { theme, fontSize: Math.min(FONT_MAX, Math.max(FONT_MIN, size)), fontFamily };
}

export function saveSettings(settings: Settings): void {
  try {
    localStorage.setItem(SETTINGS_KEY, JSON.stringify(settings));
  } catch {
    /* storage penuh atau diblokir: pengaturan tetap berlaku di sesi ini */
  }
}

export function getProgress(id: string): Progress | null {
  const raw = readJson(progressKey(id)) as Progress | null;
  return raw && typeof raw === 'object' ? raw : null;
}

export function saveProgress(id: string, progress: Progress): void {
  try {
    localStorage.setItem(progressKey(id), JSON.stringify({ ...progress, updatedAt: Date.now() }));
  } catch {
    /* abaikan: progres tidak bisa disimpan */
  }
}

export function clearProgress(id: string): void {
  try {
    localStorage.removeItem(progressKey(id));
  } catch {
    /* abaikan */
  }
}
