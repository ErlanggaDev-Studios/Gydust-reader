/**
 * Tarik backup Gydust dari Google Drive (appDataFolder) untuk Gydust Reader web.
 * Hanya membaca berkas kanonik `libratamentum.json`; tidak menulis balik.
 */

import { clearProgress, getProgress, saveProgress } from './storage';
import { listBooks, putBook, removeBook } from './db';
import type { Book } from './types';

export const DRIVE_FILE_NAME = 'libratamentum.json';
const DRIVE_BACKUP_NAME_RE = /^libratamentum(?:-[^.]+)?\.json$/;
export const DRIVE_SCOPE = 'https://www.googleapis.com/auth/drive.appdata';
const DEFAULT_WEB_CLIENT_ID = '91905330576-bscfjfjqeg6ht6k91hjekj3tt10o0dj9.apps.googleusercontent.com';
const TOKEN_KEY = 'gydust.reader.google.token';
const LAST_DOC_KEY = 'gydust.reader.drive.lastDocId';
const LAST_STATUS_KEY = 'gydust.reader.drive.status';
const GIS_SCRIPT = 'https://accounts.google.com/gsi/client';
const DRIVE_API = 'https://www.googleapis.com/drive/v3/files';

export class DriveError extends Error {}

export function googleClientId(): string {
  const env = (import.meta as unknown as { env?: Record<string, string | undefined> }).env;
  return env?.VITE_GOOGLE_CLIENT_ID?.trim() || DEFAULT_WEB_CLIENT_ID;
}

/* ---------- State ---------- */

export interface DriveState {
  signedIn: boolean;
  connected: boolean;
  busy: boolean;
  lastSyncAt: number;
  bookCount: number;
  message: string;
  error: string;
}

interface StoredToken {
  accessToken: string;
  expiresAt: number;
}

interface StoredStatus {
  lastSyncAt: number;
  bookCount: number;
  message: string;
}

function readStoredStatus(): StoredStatus {
  try {
    const raw = localStorage.getItem(LAST_STATUS_KEY);
    if (raw) {
      const parsed = JSON.parse(raw) as Partial<StoredStatus>;
      return {
        lastSyncAt: typeof parsed.lastSyncAt === 'number' ? parsed.lastSyncAt : 0,
        bookCount: typeof parsed.bookCount === 'number' ? parsed.bookCount : 0,
        message: typeof parsed.message === 'string' ? parsed.message : '',
      };
    }
  } catch {
    /* abaikan */
  }
  return { lastSyncAt: 0, bookCount: 0, message: '' };
}

function readStoredToken(): StoredToken | null {
  try {
    const raw = localStorage.getItem(TOKEN_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<StoredToken>;
    if (typeof parsed.accessToken !== 'string' || !parsed.accessToken) return null;
    return { accessToken: parsed.accessToken, expiresAt: Number(parsed.expiresAt) || 0 };
  } catch {
    return null;
  }
}

function tokenIsFresh(token: StoredToken | null): token is StoredToken {
  return Boolean(token && token.expiresAt > Date.now() + 30_000);
}

const storedAtBoot = readStoredToken();
const storedStatus = readStoredStatus();
let state: DriveState = {
  signedIn: Boolean(storedAtBoot),
  connected: tokenIsFresh(storedAtBoot),
  busy: false,
  lastSyncAt: storedStatus.lastSyncAt,
  bookCount: storedStatus.bookCount,
  message: storedStatus.message || (storedAtBoot && !tokenIsFresh(storedAtBoot) ? 'Sesi Google habis, tekan Masuk ulang.' : ''),
  error: '',
};
const listeners = new Set<() => void>();

function setState(patch: Partial<DriveState>) {
  state = { ...state, ...patch };
  listeners.forEach((fn) => fn());
}

export function getDriveState(): DriveState {
  return state;
}

export function subscribeDrive(listener: () => void): () => void {
  listeners.add(listener);
  return () => listeners.delete(listener);
}

function rememberStatus(lastSyncAt: number, bookCount: number, message: string) {
  try {
    localStorage.setItem(LAST_STATUS_KEY, JSON.stringify({ lastSyncAt, bookCount, message }));
  } catch {
    /* abaikan */
  }
}

function saveToken(token: StoredToken) {
  try {
    localStorage.setItem(TOKEN_KEY, JSON.stringify(token));
  } catch {
    /* token tetap hidup di memori tab ini */
  }
}

function clearToken() {
  try {
    localStorage.removeItem(TOKEN_KEY);
  } catch {
    /* abaikan */
  }
}

/* ---------- Google Identity Services ---------- */

interface GoogleTokenResponse {
  access_token?: string;
  expires_in?: number | string;
  error?: string;
  error_description?: string;
  type?: string;
}

interface GoogleTokenClient {
  requestAccessToken: (overrides?: { prompt?: string }) => void;
  callback?: (response: GoogleTokenResponse) => void;
  error_callback?: (error: GoogleTokenResponse) => void;
}

interface GoogleOAuth2 {
  initTokenClient: (config: {
    client_id: string;
    scope: string;
    callback: (response: GoogleTokenResponse) => void;
    error_callback?: (error: GoogleTokenResponse) => void;
  }) => GoogleTokenClient;
}

function gisOauth2(): GoogleOAuth2 | null {
  if (typeof window === 'undefined') return null;
  const w = window as unknown as { google?: { accounts?: { oauth2?: GoogleOAuth2 } } };
  return w.google?.accounts?.oauth2 ?? null;
}

let gisPromise: Promise<GoogleOAuth2> | null = null;

function loadGis(): Promise<GoogleOAuth2> {
  const ready = gisOauth2();
  if (ready) return Promise.resolve(ready);
  if (gisPromise) return gisPromise;
  gisPromise = new Promise<GoogleOAuth2>((resolve, reject) => {
    if (typeof document === 'undefined' || !document.head) {
      reject(new DriveError('Skrip Google Identity Services tidak bisa dimuat.'));
      return;
    }
    const script = document.createElement('script');
    script.src = GIS_SCRIPT;
    script.async = true;
    script.defer = true;
    script.onload = () => {
      const oauth2 = gisOauth2();
      if (oauth2) resolve(oauth2);
      else reject(new DriveError('Skrip Google Identity Services tidak lengkap. Coba muat ulang halaman.'));
    };
    script.onerror = () => reject(new DriveError('Skrip Google Identity Services gagal dimuat. Periksa internet lalu coba lagi.'));
    document.head.appendChild(script);
  }).catch((error) => {
    gisPromise = null;
    throw error;
  });
  return gisPromise;
}

function googleErrorMessage(error: string, description?: string): string {
  if (error === 'access_denied') return 'Izin akun Google dibatalkan.';
  if (error === 'popup_closed') return 'Jendela login Google ditutup.';
  if (error === 'popup_failed_to_open') return 'Jendela login Google tidak bisa dibuka. Periksa pemblokir pop-up.';
  const detail = description?.trim();
  return detail ? `Google menolak: ${error} (${detail})` : `Google menolak: ${error}.`;
}

function requestGoogleToken(prompt: string): Promise<StoredToken> {
  return (async () => {
    const oauth2 = await loadGis();
    return new Promise<StoredToken>((resolve, reject) => {
      let settled = false;
      const timer = window.setTimeout(() => {
        if (settled) return;
        settled = true;
        reject(new DriveError('Waktu menunggu izin Google habis. Coba lagi.'));
      }, 180_000);
      const settle = (fn: () => void) => {
        if (settled) return;
        settled = true;
        window.clearTimeout(timer);
        fn();
      };
      const client = oauth2.initTokenClient({
        client_id: googleClientId(),
        scope: DRIVE_SCOPE,
        callback: (response) => {
          if (response.error || response.type) {
            settle(() => reject(new DriveError(googleErrorMessage(response.error || response.type || 'token_error', response.error_description))));
            return;
          }
          const accessToken = typeof response.access_token === 'string' ? response.access_token : '';
          if (!accessToken) {
            settle(() => reject(new DriveError('Google tidak mengirim token akses.')));
            return;
          }
          const seconds = Math.min(86_400, Math.max(60, Number(response.expires_in) || 3_600));
          settle(() => resolve({ accessToken, expiresAt: Date.now() + seconds * 1_000 }));
        },
        error_callback: (err) => {
          settle(() => reject(new DriveError(googleErrorMessage(err.error || err.type || 'popup_error', err.error_description))));
        },
      });
      client.requestAccessToken({ prompt });
    });
  })();
}

/** Buka login Google lewat GIS. Setelah berhasil, App akan menarik backup. */
export async function loginGoogle(): Promise<void> {
  if (state.busy) return;
  setState({ error: '', message: 'Membuka akun Google…' });
  try {
    const token = await requestGoogleToken('consent');
    saveToken(token);
    setState({ signedIn: true, connected: true, error: '', message: 'Akun Google tersambung. Menarik backup…' });
  } catch (e) {
    const message = e instanceof Error && e.message ? e.message : 'Masuk dengan Google gagal.';
    setState({ error: message, message: '' });
    throw new DriveError(message);
  }
}

export function disconnectGoogle(): void {
  clearToken();
  setState({
    signedIn: false,
    connected: false,
    busy: false,
    error: '',
    message: 'Akun diputuskan di perangkat ini.',
  });
}

/* ---------- Backup Gydust ---------- */

import { orderBookChapters } from './chapterOrder';

interface GydustSpan {
  start: number;
  end: number;
  style: string;
}

export interface GydustData {
  books: { id: string; title: string; author: string; volumes: { id: string }[]; createdAt: number; updatedAt: number }[];
  chapters: {
    id: string;
    bookId: string;
    title: string;
    body: string;
    spans: GydustSpan[];
    volumeId: string | null;
    order: number;
    createdAt: number;
    updatedAt: number;
  }[];
  lastDocId: string | null;
  penName: string;
}

function asString(value: unknown, fallback = ''): string {
  return typeof value === 'string' ? value : fallback;
}

function asNumber(value: unknown): number {
  if (typeof value === 'number' && Number.isFinite(value)) return value;
  if (typeof value === 'string' && value.trim() !== '' && Number.isFinite(Number(value))) return Number(value);
  return 0;
}

function asObject(value: unknown): Record<string, unknown> {
  return typeof value === 'object' && value !== null && !Array.isArray(value) ? (value as Record<string, unknown>) : {};
}

function asArray(value: unknown): unknown[] {
  return Array.isArray(value) ? value : [];
}

export function parseGydustBackup(rawText: string): GydustData {
  let parsed: unknown;
  try {
    parsed = JSON.parse(rawText);
  } catch {
    throw new DriveError('Berkas di Google Drive bukan backup Gydust yang valid.');
  }
  const root = asObject(parsed);
  if (!Array.isArray(root.chapters) && !Array.isArray(root.books) && !Array.isArray(root.docs)) {
    throw new DriveError('Berkas di Google Drive bukan backup Gydust yang valid.');
  }
  // Terima backup dari versi Gydust yang lebih baru: schema boleh berapa pun selama >= 1.
  // Field yang dikenal dibaca, field asing diabaikan. Hanya tolak kalau benar-benar rusak.
  if (root.schema !== undefined && root.schema !== null && asNumber(root.schema) < 1) {
    throw new DriveError('Berkas di Google Drive bukan backup Gydust yang valid.');
  }
  const rootVolumes = asArray(root.volumes).map(asObject);
  const books = asArray(root.books)
    .map(asObject)
    .filter((b) => asString(b.id).trim() !== '' && asNumber(b.deletedAt) <= 0)
    .map((b) => {
      const bookId = asString(b.id).trim();
      // Urutan volume mengikuti urutan array di buku (sama seperti Gydust).
      const own = asArray(b.volumes).map(asObject);
      const source = own.length ? own : rootVolumes.filter((v) => asString(v.bookId) === bookId);
      const volumes = source
        .map((v) => ({ id: asString(v.id).trim() }))
        .filter((v) => v.id !== '');
      return {
        id: bookId,
        title: asString(b.title).trim() || 'Tanpa judul',
        author: asString(b.author).trim(),
        volumes,
        createdAt: asNumber(b.createdAt),
        updatedAt: asNumber(b.updatedAt),
      };
    });
  const bookIds = new Set(books.map((b) => b.id));
  // Cadangan web lama menyimpan bab di `docs`; pakai sebagai cadangan bila `chapters` kosong.
  const rawChapters =
    Array.isArray(root.chapters) && root.chapters.length > 0 ? root.chapters : asArray(root.docs);
  const allChapters = rawChapters
    .map(asObject)
    .filter((c) => asString(c.id).trim() !== '' && bookIds.has(asString(c.bookId)) && asNumber(c.deletedAt) <= 0)
    .map((c) => ({
      id: asString(c.id).trim(),
      bookId: asString(c.bookId),
      title: asString(c.title).trim() || 'Bab',
      body: asString(c.body),
      spans: asArray(c.spans)
        .map(asObject)
        .map((s) => ({
          start: Math.max(0, Math.round(asNumber(s.start))),
          end: Math.max(0, Math.round(asNumber(s.end))),
          style: asString(s.style).toUpperCase(),
        }))
        .filter((s) => s.end > s.start),
      volumeId: asString(c.volumeId).trim() || null,
      order: Math.round(asNumber(c.order)),
      createdAt: asNumber(c.createdAt),
      updatedAt: asNumber(c.updatedAt),
    }));
  // Urutkan per buku dengan volume lebih dulu, sama seperti orderedChapters di Gydust.
  const chapters: typeof allChapters = [];
  for (const book of books) {
    chapters.push(...orderBookChapters(allChapters.filter((c) => c.bookId === book.id), book.volumes));
  }
  const settings = asObject(root.settings);
  const profile = asObject(settings.profile);
  const lastDoc = asString(root.readerLastDocId).trim() || asString(settings.lastDocId).trim();
  return {
    books,
    chapters,
    lastDocId: lastDoc || null,
    penName: asString(profile.penName).trim(),
  };
}

function escapeText(text: string): string {
  return text.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;').replace(/"/g, '&quot;');
}

function renderInline(line: string, lineStart: number, bold: boolean[], italic: boolean[], code: boolean[]): string {
  if (!line) return '';
  let out = '';
  let i = 0;
  while (i < line.length) {
    const b = bold[lineStart + i] ?? false;
    const it = italic[lineStart + i] ?? false;
    const c = code[lineStart + i] ?? false;
    let j = i + 1;
    while (j < line.length && (bold[lineStart + j] ?? false) === b && (italic[lineStart + j] ?? false) === it && (code[lineStart + j] ?? false) === c) j += 1;
    let segment = escapeText(line.slice(i, j));
    if (c) segment = `<code>${segment}</code>`;
    if (it) segment = `<em>${segment}</em>`;
    if (b) segment = `<strong>${segment}</strong>`;
    out += segment;
    i = j;
  }
  return out;
}

export function gydustChapterHtml(chapter: GydustData['chapters'][number]): string {
  const body = chapter.body;
  const n = body.length;
  const bold = new Array<boolean>(n).fill(false);
  const italic = new Array<boolean>(n).fill(false);
  const code = new Array<boolean>(n).fill(false);
  const block = new Array<string | null>(n).fill(null);
  for (const span of chapter.spans) {
    const from = Math.max(0, Math.min(n, span.start));
    const to = Math.max(0, Math.min(n, span.end));
    for (let i = from; i < to; i += 1) {
      if (span.style === 'BOLD') bold[i] = true;
      else if (span.style === 'ITALIC') italic[i] = true;
      else if (span.style === 'CODE') code[i] = true;
      else if (span.style === 'HEADING' || span.style === 'BULLET' || span.style === 'QUOTE') block[i] = span.style;
    }
  }
  let html = '';
  let offset = 0;
  let openList = false;
  const closeList = () => {
    if (openList) {
      html += '</ul>';
      openList = false;
    }
  };
  for (const line of body.split('\n')) {
    const lineStart = offset;
    offset += line.length + 1;
    if (!line.trim()) {
      closeList();
      continue;
    }
    const first = Math.max(0, line.search(/\S/));
    const style = block[lineStart + first];
    const inline = renderInline(line, lineStart, bold, italic, code);
    if (style === 'HEADING') {
      closeList();
      html += `<h3>${inline}</h3>`;
    } else if (style === 'QUOTE') {
      closeList();
      html += `<blockquote><p>${inline}</p></blockquote>`;
    } else if (style === 'BULLET') {
      if (!openList) {
        html += '<ul>';
        openList = true;
      }
      html += `<li>${inline.trimStart()}</li>`;
    } else {
      closeList();
      html += `<p>${inline}</p>`;
    }
  }
  closeList();
  return html || '<p>Bab ini belum berisi teks.</p>';
}

export function gydustBookHtml(book: GydustData['books'][number], chapters: GydustData['chapters'], penName: string): string {
  const author = book.author || penName;
  let html = '<div class="cover-doc">';
  html += `<p><strong>${escapeText(book.title)}</strong></p>`;
  if (author) html += `<p class="cover-author">${escapeText(author)}</p>`;
  html += '</div>\n';
  if (!chapters.length) {
    html += '<h1>Belum ada bab</h1><p>Buku ini belum berisi bab.</p>';
  } else {
    for (const chapter of chapters) {
      html += `<h1>${escapeText(chapter.title)}</h1>${gydustChapterHtml(chapter)}\n`;
    }
  }
  return html;
}

async function applyBackupToLibrary(data: GydustData): Promise<{
  changed: boolean;
  added: number;
  updated: number;
  bookCount: number;
  skippedEmptyPrune: boolean;
}> {
  const existing = await listBooks();
  const managed = existing.filter((b) => b.id.startsWith('gydust-'));
  const skipEmptyPrune = data.books.length === 0 && managed.length > 0;
  const remoteIds = new Set<string>();
  const byBook = new Map<string, GydustData['chapters']>();
  for (const ch of data.chapters) {
    const list = byBook.get(ch.bookId) ?? [];
    list.push(ch);
    byBook.set(ch.bookId, list);
  }
  let added = 0;
  let updated = 0;
  const now = Date.now();
  for (const dto of data.books) {
    const id = `gydust-${dto.id}`;
    const chapters = byBook.get(dto.id) ?? [];
    const html = gydustBookHtml(dto, chapters, data.penName);
    const blob = new Blob([html], { type: 'text/html' });
    const book: Book = {
      id,
      title: dto.title,
      author: dto.author || data.penName,
      format: 'gydust',
      size: blob.size,
      addedAt: dto.updatedAt > 0 ? dto.updatedAt : dto.createdAt > 0 ? dto.createdAt : now,
      blob,
    };
    remoteIds.add(id);
    const prev = managed.find((b) => b.id === id);
    const same =
      prev &&
      prev.title === book.title &&
      prev.author === book.author &&
      prev.size === book.size &&
      prev.addedAt === book.addedAt &&
      (await prev.blob.text()) === html;
    if (!same) {
      await putBook(book);
      if (prev) updated += 1;
      else added += 1;
    }
  }
  let removed = 0;
  if (!skipEmptyPrune) {
    for (const old of managed) {
      if (!remoteIds.has(old.id)) {
        await removeBook(old.id);
        clearProgress(old.id);
        removed += 1;
      }
    }
  }

  // Pulihkan posisi baca terakhir dari data Gydust bila ada dan belum diterapkan.
  let lastApplied = '';
  try {
    lastApplied = localStorage.getItem(LAST_DOC_KEY) ?? '';
  } catch {
    /* abaikan */
  }
  if (data.lastDocId && data.lastDocId !== lastApplied) {
    const chapter = data.chapters.find((c) => c.id === data.lastDocId);
    if (chapter) {
      const bookChapters = byBook.get(chapter.bookId) ?? [];
      const index = bookChapters.findIndex((c) => c.id === chapter.id);
      if (index >= 0) {
        const bookId = `gydust-${chapter.bookId}`;
        const local = getProgress(bookId);
        if (!local || typeof local.chapter !== 'number') {
          saveProgress(bookId, { chapter: index, scroll: 0 });
        }
        try {
          localStorage.setItem(LAST_DOC_KEY, data.lastDocId);
        } catch {
          /* abaikan */
        }
      }
    }
  }

  return {
    changed: added + updated + removed > 0,
    added,
    updated,
    bookCount: skipEmptyPrune ? managed.length : data.books.length,
    skippedEmptyPrune: skipEmptyPrune,
  };
}

/* ---------- Drive API ---------- */

async function driveError(response: Response, action: string): Promise<DriveError> {
  let detail = '';
  try {
    const root = asObject(await response.json());
    const err = asObject(root.error);
    detail = asString(err.message);
  } catch {
    /* bukan JSON */
  }
  return new DriveError(`${action} gagal (${response.status}).${detail ? ` ${detail}` : ''}`);
}

async function fetchJson(url: string, token: string, action: string): Promise<unknown> {
  let response: Response;
  try {
    response = await fetch(url, { headers: { Authorization: `Bearer ${token}` }, cache: 'no-store' });
  } catch {
    throw new DriveError('Tidak bisa terhubung ke Google Drive. Periksa internet lalu coba lagi.');
  }
  if (response.status === 401) return Promise.reject(new DriveError('Sesi Google habis, tekan Masuk ulang.'));
  if (!response.ok) throw await driveError(response, action);
  return response.json();
}

async function fetchText(url: string, token: string, action: string): Promise<string> {
  let response: Response;
  try {
    response = await fetch(url, { headers: { Authorization: `Bearer ${token}` }, cache: 'no-store' });
  } catch {
    throw new DriveError('Tidak bisa terhubung ke Google Drive. Periksa internet lalu coba lagi.');
  }
  if (response.status === 401) throw new DriveError('Sesi Google habis, tekan Masuk ulang.');
  if (!response.ok) throw await driveError(response, action);
  return response.text();
}

let inFlight: Promise<{ changed: boolean; ok: boolean }> | null = null;

/**
 * Tarik backup dari Google Drive. `userInitiatedP` true = tombol/tombol login:
 * tampilkan pesan galat. False = otomatis: diam bila belum login.
 */
export function syncDrive(userInitiated = false): Promise<{ changed: boolean; ok: boolean }> {
  if (inFlight) return inFlight;
  const run = (async () => {
    const token = readStoredToken();
    if (!token) {
      if (userInitiated) setState({ error: 'Masuk dengan Google dulu untuk menarik backup.', message: '' });
      return { changed: false, ok: false };
    }
    if (!tokenIsFresh(token)) {
      const msg = 'Sesi Google habis, tekan Masuk ulang.';
      setState({ signedIn: true, connected: false, busy: false, error: userInitiated ? msg : '', message: msg });
      return { changed: false, ok: false };
    }
    setState({ busy: true, connected: true, signedIn: true, error: '', message: 'Menyinkronkan…' });
    try {
      const q = encodeURIComponent(
        `(name='${DRIVE_FILE_NAME}' or (name contains 'libratamentum-' and name contains '.json')) and trashed=false`,
      );
      const fields = encodeURIComponent('files(id,name,modifiedTime,trashed)');
      const order = encodeURIComponent('modifiedTime desc');
      const listing = (await fetchJson(
        `${DRIVE_API}?spaces=appDataFolder&q=${q}&fields=${fields}&orderBy=${order}&pageSize=20`,
        token.accessToken,
        'Cari berkas di Google Drive',
      )) as { files?: { id?: string; name?: string; modifiedTime?: string; trashed?: boolean }[] };
      const first = (listing.files ?? [])
        .filter(
          (f): f is { id: string; name: string; modifiedTime?: string; trashed?: boolean } =>
            typeof f.id === 'string' &&
            f.id.length > 0 &&
            typeof f.name === 'string' &&
            DRIVE_BACKUP_NAME_RE.test(f.name) &&
            f.trashed !== true,
        )
        .sort((a, b) => (Date.parse(b.modifiedTime ?? '') || 0) - (Date.parse(a.modifiedTime ?? '') || 0))[0];
      const stamp = Date.now();
      if (!first?.id) {
        const message = 'Belum ada backup Gydust di Google Drive akun ini.';
        rememberStatus(stamp, 0, message);
        setState({ busy: false, connected: true, signedIn: true, lastSyncAt: stamp, bookCount: 0, error: '', message });
        return { changed: false, ok: true };
      }
      const raw = await fetchText(`${DRIVE_API}/${first.id}?alt=media`, token.accessToken, 'Unduh dari Google Drive');
      const data = parseGydustBackup(raw);
      const result = await applyBackupToLibrary(data);
      const message = result.skippedEmptyPrune
        ? 'Backup di Google Drive kosong; buku lokal dipertahankan.'
        : result.bookCount === 0
          ? 'Backup Gydust belum berisi buku.'
          : `Tersinkron. ${result.bookCount} buku tersedia di Pustaka.`;
      rememberStatus(stamp, result.bookCount, message);
      setState({ busy: false, connected: true, signedIn: true, lastSyncAt: stamp, bookCount: result.bookCount, error: '', message });
      return { changed: result.changed, ok: true };
    } catch (e) {
      const message = e instanceof Error && e.message ? e.message : 'Sinkronisasi gagal.';
      const expired = message.includes('Sesi Google habis');
      setState({
        busy: false,
        connected: expired ? false : state.connected,
        signedIn: true,
        error: userInitiated || !expired ? message : '',
        message: expired ? message : '',
      });
      return { changed: false, ok: false };
    }
  })().finally(() => {
    inFlight = null;
  });
  inFlight = run;
  return run;
}
