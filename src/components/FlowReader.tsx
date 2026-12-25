import { useEffect, useLayoutEffect, useRef, useState } from 'react';
import type { MouseEvent } from 'react';
import { ArrowRight } from 'lucide-react';
import { chapterNavigation } from '../chapterOrder';
import { errorMessage, loadContent, type Chapter } from '../content';
import { exportChapterPng } from '../exportPng';
import { fontStack } from '../fonts';
import { FONT_MAX, FONT_MIN, FONT_STEP, getProgress, saveProgress } from '../storage';
import type { Progress, ReaderProps } from '../types';
import { BottomBar, ReaderError, ReaderLoading, SettingsSheet, TocDrawer, TopBar } from './ReaderChrome';

export default function FlowReader({ book, settings, onSettings, onBack }: ReaderProps) {
  const [chapters, setChapters] = useState<Chapter[] | null>(null);
  const [cover, setCover] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  // -1 berarti layar sampul (di luar daftar bab).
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
        const content = await loadContent(book);
        if (!alive) return;
        const ch = content.chapters;
        const saved = getProgress(book.id);
        const hasSavedChapter = typeof saved?.chapter === 'number' && saved.chapter >= 0;
        const start = hasSavedChapter ? Math.min(Math.max(saved!.chapter as number, 0), ch.length - 1) : content.cover ? -1 : 0;
        const scroll = typeof saved?.scroll === 'number' ? Math.min(Math.max(saved.scroll, 0), 1) : 0;
        pendingScroll.current = start >= 0 ? scroll : 0;
        currentRef.current = start;
        setCover(content.cover);
        setCurrent(start);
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

  const computeRatio = (el: HTMLElement): number => {
    const max = el.scrollHeight - el.clientHeight;
    if (max <= 1) return 1;
    if (el.scrollTop <= 0) return 0;
    if (el.scrollTop >= max - 2) return 1;
    return Math.min(1, Math.max(0, el.scrollTop / max));
  };

  const pctFor = (index: number, ratio: number, total: number): number => {
    if (index < 0 || total <= 0) return 0;
    return Math.round(((index + ratio) / total) * 100);
  };

  useLayoutEffect(() => {
    const el = scrollRef.current;
    if (!el || !chapters) return;
    if (current < 0) {
      el.scrollTop = 0;
      setPct(0);
      return;
    }
    if (pendingScroll.current !== null) {
      el.scrollTop = pendingScroll.current * Math.max(0, el.scrollHeight - el.clientHeight);
      pendingScroll.current = null;
    } else {
      el.scrollTop = 0;
    }
    setPct(pctFor(current, computeRatio(el), chapters.length));
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [chapters, current]);

  const onScroll = () => {
    const el = scrollRef.current;
    if (!el || !chapters || currentRef.current < 0) return;
    const ratio = computeRatio(el);
    setPct(pctFor(currentRef.current, ratio, chapters.length));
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
    setPct(pctFor(next, 0, chapters.length));
    pending.current = { chapter: next, scroll: 0 };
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
  const style = {
    '--scale': settings.fontSize / 100,
    '--font-serif': fontStack(settings.fontFamily),
  } as React.CSSProperties;
  const onCover = current < 0;
  const nav = chapterNavigation(current, chapters?.length ?? 0);
  const coverHasText = Boolean(cover && cover.replace(/<[^>]*>/g, '').replace(/&nbsp;/g, ' ').trim());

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
            {onCover ? (
              <article className="flow-content cover-screen">
                <p className="chapter-kicker">Sampul</p>
                {cover ? (
                  <div className="cover-doc" onClick={onContentClick} dangerouslySetInnerHTML={{ __html: cover }} />
                ) : null}
                {!coverHasText && (
                  <>
                    <h1 className="cover-title">{book.title}</h1>
                    {book.author ? <p className="cover-author">{book.author}</p> : null}
                  </>
                )}
                <button type="button" className="next-chapter-card cover-start" onClick={() => goToChapter(0)}>
                  <span>Bab berikutnya</span>
                  <strong>
                    <ArrowRight size={18} aria-hidden="true" /> {chapters[0].title}
                  </strong>
                </button>
              </article>
            ) : (
              <article className="flow-content">
                <p className="chapter-kicker">
                  Bab {nav.number} dari {nav.total}
                </p>
                <h1 className="chapter-title">{chapters[nav.index].title}</h1>
                <div className="flow-body" onClick={onContentClick} dangerouslySetInnerHTML={{ __html: chapters[nav.index].html }} />
                {nav.next !== null && (
                  <button type="button" className="next-chapter-card" onClick={() => goToChapter(nav.next as number)}>
                    <span>Bab berikutnya</span>
                    <strong>{chapters[nav.next].title}</strong>
                  </button>
                )}
                <p className="end-mark" aria-hidden="true">
                  ✦
                </p>
              </article>
            )}
          </main>
          <BottomBar
            onPrev={!onCover && nav.prev !== null ? () => goToChapter(nav.prev as number) : undefined}
            onNext={onCover ? () => goToChapter(0) : nav.next !== null ? () => goToChapter(nav.next as number) : undefined}
            progress={pct}
            center={onCover ? 'Sampul' : `Bab ${nav.number}/${nav.total}`}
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
        onExportPng={
          chapters && !onCover
            ? () =>
                exportChapterPng({
                  bookTitle: book.title,
                  chapterTitle: chapters[current].title,
                  html: chapters[current].html,
                  theme: settings.theme,
                  author: book.author,
                })
            : undefined
        }
      />
    </div>
  );
}
