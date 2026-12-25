import { useEffect, useRef, useState } from 'react';
import { exportChapterPng } from '../exportPng';
import { fontStack, readerFontFaceCss } from '../fonts';
import { FONT_MAX, FONT_MIN, FONT_STEP, getProgress, saveProgress } from '../storage';
import type { Progress, ReaderProps, Settings, Theme } from '../types';
import { BottomBar, ReaderError, ReaderLoading, SettingsSheet, TocDrawer, TopBar } from './ReaderChrome';

interface TocItem {
  title: string;
  href: string;
  depth: number;
}

function flattenToc(items: any[], depth = 0, out: TocItem[] = []): TocItem[] {
  for (const item of items ?? []) {
    const label = String(item?.label ?? '').replace(/\s+/g, ' ').trim();
    if (item?.href) out.push({ title: label || 'Bab', href: String(item.href), depth });
    if (Array.isArray(item?.subitems) && item.subitems.length) flattenToc(item.subitems, depth + 1, out);
  }
  return out;
}

const normHref = (href: string) => href.split('#')[0].replace(/^\.?\//, '');

function chapterOf(items: TocItem[], href: string): number {
  const target = normHref(href);
  if (!target) return -1;
  const exact = items.findIndex((it) => normHref(it.href) === target);
  if (exact >= 0) return exact;
  return items.findIndex((it) => {
    const base = normHref(it.href);
    return base.length > 0 && (target.endsWith(base) || base.endsWith(target));
  });
}

const PALETTES: Record<Theme, { bg: string; fg: string; link: string; muted: string }> = {
  light: { bg: '#f4efe4', fg: '#241f18', link: '#1f6b5a', muted: '#6b5f4f' },
  sepia: { bg: '#ebdfc9', fg: '#2a2117', link: '#1f6b5a', muted: '#665741' },
  dark: { bg: '#111615', fg: '#ece7db', link: '#7fc1ae', muted: '#a6b3ac' },
};

function epubTheme(theme: Theme, fontKey: string) {
  const p = PALETTES[theme];
  return {
    body: {
      background: p.bg,
      color: p.fg,
      'font-family': fontStack(fontKey),
      'line-height': '1.75',
      padding: '10px 4px 48px',
      margin: '0',
    },
    a: { color: p.link },
    h1: { 'line-height': '1.25', 'font-size': '1.5em' },
    h2: { 'line-height': '1.3', 'font-size': '1.28em' },
    h3: { 'line-height': '1.35', 'font-size': '1.12em' },
    p: { margin: '0 0 1em' },
    blockquote: { margin: '1em 0', 'padding-left': '1em', 'border-left': `3px solid ${p.link}`, opacity: '0.85' },
    'img,svg,video': { 'max-width': '100%', height: 'auto' },
    'pre,code': { 'white-space': 'pre-wrap', 'word-break': 'break-word' },
    table: { 'max-width': '100%' },
  };
}

function fontCss(settings: Settings): string {
  const base = new URL('fonts/', document.baseURI).href;
  const faces = readerFontFaceCss().replace(/url\('fonts\//g, `url('${base}`);
  return `
    ${faces}
    html, body { font-family: ${fontStack(settings.fontFamily)} !important; }
  `;
}

function updateFontStyle(doc: Document, settings: Settings) {
  try {
    const style = doc.getElementById('gydust-font-faces') ?? doc.createElement('style');
    style.id = 'gydust-font-faces';
    style.textContent = fontCss(settings);
    if (!style.parentNode) doc.head.appendChild(style);
  } catch {
    /* abaikan */
  }
}

function applySettings(rendition: any, settings: Settings) {
  for (const theme of ['light', 'sepia', 'dark'] as Theme[]) {
    rendition.themes.register(theme, epubTheme(theme, settings.fontFamily));
  }
  rendition.themes.select(settings.theme);
  rendition.themes.fontSize(`${settings.fontSize}%`);
  try {
    const contents: any[] = rendition.getContents?.() ?? [];
    for (const content of contents) {
      const doc = content?.document;
      if (doc) updateFontStyle(doc, settings);
    }
  } catch {
    /* iframe belum siap: gaya akan dipasang lewat hook content */
  }
}

export default function EpubReader({ book, settings, onSettings, onBack }: ReaderProps) {
  const [toc, setToc] = useState<TocItem[]>([]);
  const [current, setCurrent] = useState(0);
  const [pct, setPct] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [tocOpen, setTocOpen] = useState(false);
  const [settingsOpen, setSettingsOpen] = useState(false);

  const hostRef = useRef<HTMLDivElement>(null);
  const renditionRef = useRef<any>(null);
  const epubBookRef = useRef<any>(null);
  const tocRef = useRef<TocItem[]>([]);
  const currentRef = useRef(0);
  const lastCfi = useRef<string | undefined>(undefined);
  const scrollRef = useRef(0);
  const settingsRef = useRef(settings);
  settingsRef.current = settings;
  const saveTimer = useRef<number | undefined>(undefined);
  const pending = useRef<Progress | null>(null);

  const flush = () => {
    window.clearTimeout(saveTimer.current);
    if (pending.current) {
      saveProgress(book.id, pending.current);
      pending.current = null;
    }
  };
  const flushRef = useRef(flush);
  flushRef.current = flush;
  const scheduleRef = useRef((p: Progress) => {
    pending.current = p;
    window.clearTimeout(saveTimer.current);
    saveTimer.current = window.setTimeout(() => flushRef.current(), 300);
  });

  useEffect(() => {
    let alive = true;
    let rendition: any = null;
    let epubBook: any = null;
    let stopScrollListener: (() => void) | null = null;
    let scrollTimers: number[] = [];
    const saved = getProgress(book.id);
    lastCfi.current = saved?.cfi;
    const savedScroll = typeof saved?.scroll === 'number' ? Math.min(Math.max(saved.scroll, 0), 1) : 0;
    scrollRef.current = savedScroll;

    (async () => {
      try {
        const { default: ePub } = await import('epubjs');
        const buffer = await book.blob.arrayBuffer();
        epubBook = ePub(buffer);
        epubBookRef.current = epubBook;
        await epubBook.ready;
        if (!alive) return;

        const nav = await epubBook.loaded.navigation;
        const items = flattenToc(nav?.toc ?? []);
        if (!items.length) items.push({ title: 'Awal buku', href: '', depth: 0 });
        tocRef.current = items;
        setToc(items);

        const savedIdx = typeof saved?.chapter === 'number' ? Math.min(Math.max(saved.chapter, 0), items.length - 1) : 0;
        const startIdx = savedIdx;
        currentRef.current = startIdx;
        setCurrent(startIdx);

        rendition = epubBook.renderTo(hostRef.current!, {
          width: '100%',
          height: '100%',
          flow: 'scrolled',
          manager: 'continuous',
          spread: 'none',
        });
        renditionRef.current = rendition;
        applySettings(rendition, settingsRef.current);
        rendition.hooks.content.register((contents: any) => {
          try {
            updateFontStyle(contents.document, settingsRef.current);
          } catch {
            /* abaikan */
          }
        });

        const containerEl = () => (hostRef.current?.querySelector('.epub-container') as HTMLElement | null) ?? null;

        const ratioOf = (container: HTMLElement): number => {
          const max = container.scrollHeight - container.clientHeight;
          if (max <= 1) return 1;
          if (container.scrollTop <= 0) return 0;
          if (container.scrollTop >= max - 2) return 1;
          return Math.min(1, Math.max(0, container.scrollTop / max));
        };

        const onContainerScroll = () => {
          const container = containerEl();
          if (!alive || !container) return;
          const ratio = ratioOf(container);
          scrollRef.current = ratio;
          setPct(Math.round(ratio * 100));
          scheduleRef.current({ chapter: currentRef.current, ...(lastCfi.current ? { cfi: lastCfi.current } : {}), scroll: ratio });
        };

        rendition.on('relocated', (loc: any) => {
          if (!alive) return;
          const start = loc?.start;
          if (!start?.cfi) return;
          lastCfi.current = start.cfi;
          const idx = chapterOf(tocRef.current, String(start.href ?? ''));
          if (idx >= 0) {
            currentRef.current = idx;
            setCurrent(idx);
          }
          const container = containerEl();
          if (container) {
            const ratio = ratioOf(container);
            scrollRef.current = ratio;
            setPct(Math.round(ratio * 100));
          } else if (typeof start.percentage === 'number' && Number.isFinite(start.percentage)) {
            setPct(Math.round(Math.min(1, Math.max(0, start.percentage)) * 100));
          }
          scheduleRef.current({ chapter: currentRef.current, cfi: start.cfi, scroll: scrollRef.current });
        });

        const target = saved?.cfi || items[startIdx]?.href || undefined;
        try {
          await rendition.display(target);
        } catch {
          try {
            await rendition.display(items[startIdx]?.href || undefined);
          } catch {
            await rendition.display();
          }
        }
        // Kontainer baru ada setelah display pertama, jadi pasang listener scroll di sini.
        const container = containerEl() ?? rendition.manager?.container ?? null;
        container?.addEventListener('scroll', onContainerScroll, { passive: true });
        stopScrollListener = () => container?.removeEventListener('scroll', onContainerScroll);
        if (alive && container) {
          const ratio = ratioOf(container);
          scrollRef.current = ratio;
          setPct(Math.round(ratio * 100));
        }
        if (alive && savedScroll > 0 && container) {
          const applyScroll = () => {
            if (!alive) return;
            const max = container.scrollHeight - container.clientHeight;
            if (max > 0) {
              container.scrollTop = savedScroll * max;
              scrollRef.current = savedScroll;
              setPct(Math.round(savedScroll * 100));
            }
          };
          // Layout iframe bisa berubah setelah display, jadi posisi diterapkan ulang beberapa kali.
          applyScroll();
          scrollTimers = [80, 250, 500].map((ms) => window.setTimeout(applyScroll, ms));
        }
        if (alive) setLoading(false);
      } catch {
        if (alive) {
          setError('EPUB tidak bisa dibuka. File mungkin rusak atau tidak lengkap.');
          setLoading(false);
        }
      }
    })();

    return () => {
      alive = false;
      flushRef.current();
      stopScrollListener?.();
      scrollTimers.forEach((t) => window.clearTimeout(t));
      renditionRef.current = null;
      epubBookRef.current = null;
      try {
        rendition?.destroy();
      } catch {
        /* abaikan */
      }
      try {
        epubBook?.destroy();
      } catch {
        /* abaikan */
      }
    };
  }, [book]);

  useEffect(() => {
    const rendition = renditionRef.current;
    if (!rendition) return;
    try {
      applySettings(rendition, settings);
    } catch {
      /* abaikan */
    }
  }, [settings]);

  const goToChapter = (i: number) => {
    const rendition = renditionRef.current;
    const items = tocRef.current;
    const next = Math.min(Math.max(i, 0), items.length - 1);
    const item = items[next];
    if (!rendition || !item?.href) return;
    const target = item.href;
    const container: HTMLElement | null =
      rendition.manager?.container ?? hostRef.current?.querySelector('.epub-container') ?? null;
    if (container) container.scrollTop = 0;
    scrollRef.current = 0;
    lastCfi.current = undefined;
    rendition.display(target).catch(() => {
      /* biarkan pembaca tetap di posisi sekarang */
    });
    currentRef.current = next;
    setCurrent(next);
    setPct(0);
    pending.current = { chapter: next, scroll: 0 };
    window.clearTimeout(saveTimer.current);
    flushRef.current();
  };

  const exportCurrentPng = async () => {
    const rendition = renditionRef.current;
    const items = tocRef.current;
    const idx = currentRef.current;
    const item = items[idx];
    const epubBook = epubBookRef.current;
    let html = '';
    if (rendition) {
      const href = item?.href ?? '';
      const section = href && epubBook?.spine?.get ? epubBook.spine.get(href) : null;
      const spineIndex = typeof section?.index === 'number' ? section.index : -1;
      const contents: any[] = rendition.getContents?.() ?? [];
      const target =
        contents.find((c) => c.sectionIndex === spineIndex) ??
        contents.find((c) => c.sectionIndex === currentRef.current) ??
        contents[0];
      html = target?.document?.body?.innerHTML ?? '';
    }
    if (!html.trim()) throw new Error('Isi bab belum siap diekspor.');
    return exportChapterPng({
      bookTitle: book.title,
      chapterTitle: item?.title ?? 'Bab',
      html,
      theme: settings.theme,
      author: book.author,
    });
  };

  const themeClass = `reader theme-${settings.theme}`;
  const style = { '--scale': settings.fontSize / 100 } as React.CSSProperties;

  return (
    <div className={themeClass} style={style}>
      <TopBar title={book.title} onBack={onBack} onToc={toc.length ? () => setTocOpen(true) : undefined} onSettings={() => setSettingsOpen(true)} />
      {error ? (
        <ReaderError message={error} onBack={onBack} />
      ) : (
        <div className="epub-wrap">
          <div className="epub-host" ref={hostRef} />
          {loading && <ReaderLoading label="Membuka buku…" />}
        </div>
      )}
      {!error && !loading && (
        <>
          <BottomBar
            onPrev={current > 0 ? () => goToChapter(current - 1) : undefined}
            onNext={current < toc.length - 1 ? () => goToChapter(current + 1) : undefined}
            progress={pct}
            center={`Bab ${current + 1}/${toc.length}`}
          />
          <TocDrawer
            open={tocOpen}
            onClose={() => setTocOpen(false)}
            items={toc.map((t) => ({ title: t.title, depth: t.depth }))}
            current={current}
            onSelect={goToChapter}
          />
        </>
      )}
      <SettingsSheet
        open={settingsOpen}
        onClose={() => setSettingsOpen(false)}
        settings={settings}
        onChange={onSettings}
        sizeTitle="Ukuran huruf"
        sizeLabel={`${settings.fontSize}%`}
        onSmaller={() => onSettings({ ...settings, fontSize: Math.max(FONT_MIN, settings.fontSize - FONT_STEP) })}
        onBigger={() => onSettings({ ...settings, fontSize: Math.min(FONT_MAX, settings.fontSize + FONT_STEP) })}
        canSmaller={settings.fontSize > FONT_MIN}
        canBigger={settings.fontSize < FONT_MAX}
        onExportPng={exportCurrentPng}
      />
    </div>
  );
}
