import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import type { MouseEvent } from 'react';
import { errorMessage, loadChapters, type Chapter } from '../content';
import { FONT_MAX, FONT_MIN, FONT_STEP, getProgress, saveProgress } from '../storage';
import type { Progress, ReaderProps } from '../types';
import { BottomBar, ReaderError, ReaderLoading, SettingsSheet, TocDrawer, TopBar } from './ReaderChrome';

export default function FlowReader({ book, settings, onSettings, onBack }: ReaderProps) {
  const [chapters, setChapters] = useState<Chapter[] | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [current, setCurrent] = useState(0);
  const [pct, setPct] = useState(0);
  const [tocOpen, setTocOpen] = useState(false);
  const [settingsOpen, setSettingsOpen] = useState(false);

  const scrollRef = useRef<HTMLDivElement>(null);
  const currentRef = useRef(0);
  const pendingScroll = useRef<number | null>(0);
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

  const scheduleSave = (p: Progress) => {
    pending.current = p;
    window.clearTimeout(saveTimer.current);
    saveTimer.current = window.setTimeout(() => flushRef.current(), 300);
  };
  const scheduleRef = useRef(scheduleSave);
  scheduleRef.current = scheduleSave;

  useEffect(() => {
    let alive = true;
    (async () => {
      try {
        const ch = await loadChapters(book);
        if (!alive) return;
        const saved = getProgress(book.id);
        const start = typeof saved?.chapter === 'number' ? Math.min(Math.max(saved.chapter, 0), ch.length - 1) : 0;
        const scroll = typeof saved?.scroll === 'number' ? Math.min(Math.max(saved.scroll, 0), 1) : 0;
        pendingScroll.current = scroll;
        currentRef.current = start;
        setCurrent(start);
        setPct(Math.round(((start + scroll) / ch.length) * 100));
        setChapters(ch);
      } catch (e) {
        if (alive) setError(errorMessage(e));
      }
    })();
    return () => {
      alive = false;
      flushRef.current();
    };
  }, [book]);

  useLayoutEffect(() => {
    const el = scrollRef.current;
    if (!el || !chapters) return;
    if (pendingScroll.current !== null) {
      el.scrollTop = pendingScroll.current * Math.max(0, el.scrollHeight - el.clientHeight);
      pendingScroll.current = null;
    } else {
      el.scrollTop = 0;
    }
  }, [chapters, current]);

  const onScroll = () => {
    const el = scrollRef.current;
    if (!el || !chapters) return;
    const max = Math.max(1, el.scrollHeight - el.clientHeight);
    const ratio = Math.min(1, Math.max(0, el.scrollTop / max));
    setPct(Math.round(((currentRef.current + ratio) / chapters.length) * 100));
    scheduleRef.current({ chapter: currentRef.current, scroll: ratio });
  };

  const goToChapter = (i: number) => {
    if (!chapters) return;
    const next = Math.min(Math.max(i, 0), chapters.length - 1);
    if (next === currentRef.current) {
      scrollRef.current?.scrollTo({ top: 0, behavior: 'smooth' });
      return;
    }
    currentRef.current = next;
    pendingScroll.current = 0;
    setCurrent(next);
    setPct(Math.round((next / chapters.length) * 100));
    scheduleRef.current({ chapter: next, scroll: 0 });
    window.clearTimeout(saveTimer.current);
    flushRef.current();
  };

  const onContentClick = (e: MouseEvent<HTMLDivElement>) => {
    const anchor = (e.target as HTMLElement).closest('a');
    if (!anchor) return;
    const href = anchor.getAttribute('href');
    if (!href) return;
    e.preventDefault();
    if (href.startsWith('#')) {
      const id = decodeURIComponent(href.slice(1));
      const target = id ? document.getElementById(id) : null;
      target?.scrollIntoView({ behavior: 'smooth', block: 'start' });
    } else if (/^https?:/i.test(anchor.href)) {
      window.open(anchor.href, '_blank', 'noopener,noreferrer');
    }
  };

  const themeClass = `reader theme-${settings.theme}`;
  const style = { '--scale': settings.fontSize / 100 } as React.CSSProperties;

  if (error) {
    return (
      <div className={themeClass} style={style}>
        <TopBar title={book.title} onBack={onBack} onSettings={() => setSettingsOpen(true)} />
        <ReaderError message={error} onBack={onBack} />
      </div>
    );
  }

  return (
    <div className={themeClass} style={style}>
      <TopBar
        title={book.title}
        onBack={onBack}
        onToc={chapters && chapters.length > 1 ? () => setTocOpen(true) : undefined}
        onSettings={() => setSettingsOpen(true)}
      />
      {!chapters ? (
        <ReaderLoading label="Membuka buku…" />
      ) : (
        <>
          <main className="flow-scroll" ref={scrollRef} onScroll={onScroll}>
            <article className="flow-content">
              <p className="chapter-kicker">
                Bab {current + 1} dari {chapters.length}
              </p>
              <h1 className="chapter-title">{chapters[current].title}</h1>
              <div className="flow-body" onClick={onContentClick} dangerouslySetInnerHTML={{ __html: chapters[current].html }} />
              {current < chapters.length - 1 && (
                <button type="button" className="next-chapter-card" onClick={() => goToChapter(current + 1)}>
                  <span>Bab berikutnya</span>
                  <strong>{chapters[current + 1].title}</strong>
                </button>
              )}
              <p className="end-mark" aria-hidden="true">
                ✦
              </p>
            </article>
          </main>
          <BottomBar
            onPrev={current > 0 ? () => goToChapter(current - 1) : undefined}
            onNext={current < chapters.length - 1 ? () => goToChapter(current + 1) : undefined}
            progress={pct}
            center={`Bab ${current + 1}/${chapters.length}`}
          />
          <TocDrawer
            open={tocOpen}
            onClose={() => setTocOpen(false)}
            items={chapters.map((c) => ({ title: c.title }))}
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
      />
    </div>
  );
}
