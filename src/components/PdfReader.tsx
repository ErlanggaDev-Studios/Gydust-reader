import { useEffect, useRef, useState } from 'react';
import { FONT_MAX, FONT_MIN, FONT_STEP, getProgress, saveProgress } from '../storage';
import type { Progress, ReaderProps } from '../types';
import { BottomBar, ReaderError, ReaderLoading, SettingsSheet, TopBar } from './ReaderChrome';

interface Dim {
  w: number;
  h: number;
}

export default function PdfReader({ book, settings, onSettings, onBack }: ReaderProps) {
  const [doc, setDoc] = useState<any>(null);
  const [dims, setDims] = useState<Dim[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [page, setPage] = useState(0);
  const [pct, setPct] = useState(0);
  const [settingsOpen, setSettingsOpen] = useState(false);
  const [width, setWidth] = useState(0);

  const docRef = useRef<any>(null);
  const dimsRef = useRef<Dim[]>([]);
  const fontSizeRef = useRef(settings.fontSize);
  fontSizeRef.current = settings.fontSize;
  const scrollRef = useRef<HTMLDivElement>(null);
  const pageEls = useRef<(HTMLDivElement | null)[]>([]);
  const canvasEls = useRef<(HTMLCanvasElement | null)[]>([]);
  const rendered = useRef(new Set<number>());
  const rendering = useRef(new Set<number>());
  const tasks = useRef(new Map<number, any>());
  const pageRef = useRef(0);
  const restored = useRef(false);
  const pending = useRef<Progress | null>(null);
  const saveTimer = useRef<number | undefined>(undefined);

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

  useEffect(() => {
    let alive = true;
    (async () => {
      try {
        const { pdfjs } = await import('../pdf');
        const data = new Uint8Array(await book.blob.arrayBuffer());
        const pdf = await pdfjs.getDocument({ data }).promise;
        if (!alive) {
          pdf.loadingTask.destroy().catch(() => {});
          return;
        }
        const list: Dim[] = [];
        for (let i = 1; i <= pdf.numPages; i++) {
          const p = await pdf.getPage(i);
          const vp = p.getViewport({ scale: 1 });
          list.push({ w: vp.width, h: vp.height });
        }
        if (!alive) {
          pdf.loadingTask.destroy().catch(() => {});
          return;
        }
        dimsRef.current = list;
        docRef.current = pdf;
        setDims(list);
        setDoc(pdf);
        setLoading(false);
      } catch {
        if (alive) {
          setError('PDF tidak bisa dibuka. File mungkin rusak atau terkunci kata sandi.');
          setLoading(false);
        }
      }
    })();
    return () => {
      alive = false;
    };
  }, [book]);

  // Ukur lebar area baca.
  useEffect(() => {
    const el = scrollRef.current;
    if (!el || !doc) return;
    const update = () => setWidth(Math.max(200, el.clientWidth - 24));
    update();
    const ro = new ResizeObserver(update);
    ro.observe(el);
    return () => ro.disconnect();
  }, [doc]);

  // Pulihkan halaman terakhir satu kali setelah layout siap.
  useEffect(() => {
    if (!doc || width <= 0 || restored.current) return;
    restored.current = true;
    const saved = getProgress(book.id);
    const total = dimsRef.current.length;
    const start = typeof saved?.page === 'number' ? Math.min(Math.max(saved.page, 0), total - 1) : 0;
    pageRef.current = start;
    setPage(start);
    requestAnimationFrame(() => {
      const el = scrollRef.current;
      const target = pageEls.current[start];
      if (el && target) el.scrollTop = Math.max(0, target.offsetTop - 12);
    });
  }, [doc, width, book.id]);

  // Render malas: gambar halaman saat mendekati layar, ulangi saat ukuran berubah.
  useEffect(() => {
    if (!doc || width <= 0) return;
    rendered.current.clear();
    for (const canvas of canvasEls.current) {
      if (canvas) {
        tasks.current.forEach((t) => {
          try {
            t.cancel();
          } catch {
            /* abaikan */
          }
        });
        canvas.width = 0;
        canvas.height = 0;
      }
    }
    tasks.current.clear();

    const renderPage = async (index: number) => {
      const pdf = docRef.current;
      const canvas = canvasEls.current[index];
      const el = pageEls.current[index];
      const dim = dimsRef.current[index];
      if (!pdf || !canvas || !el || !dim || rendered.current.has(index) || rendering.current.has(index)) return;
      rendering.current.add(index);
      try {
        const p = await pdf.getPage(index + 1);
        const dpr = Math.min(window.devicePixelRatio || 1, 2);
        const cssWidth = el.clientWidth || dim.w;
        const viewport = p.getViewport({ scale: (cssWidth / dim.w) * dpr });
        canvas.width = Math.floor(viewport.width);
        canvas.height = Math.floor(viewport.height);
        const task = p.render({ canvas, viewport });
        tasks.current.set(index, task);
        await task.promise;
        rendered.current.add(index);
      } catch {
        /* render dibatalkan atau halaman gagal: biarkan kosong */
      } finally {
        rendering.current.delete(index);
        tasks.current.delete(index);
      }
    };

    const observer = new IntersectionObserver(
      (entries) => {
        for (const entry of entries) {
          if (entry.isIntersecting) {
            const index = Number((entry.target as HTMLElement).dataset.page);
            if (Number.isFinite(index)) void renderPage(index);
          }
        }
      },
      { root: scrollRef.current, rootMargin: '600px 0px' },
    );
    for (const el of pageEls.current) if (el) observer.observe(el);

    return () => {
      observer.disconnect();
      tasks.current.forEach((t) => {
        try {
          t.cancel();
        } catch {
          /* abaikan */
        }
      });
      tasks.current.clear();
      rendering.current.clear();
    };
  }, [doc, width, settings.fontSize]);

  useEffect(() => {
    return () => {
      flushRef.current();
      const pdf = docRef.current;
      docRef.current = null;
      try {
        pdf?.loadingTask?.destroy().catch(() => {});
      } catch {
        /* abaikan */
      }
    };
  }, []);

  const updatePageFromScroll = () => {
    const el = scrollRef.current;
    const total = dimsRef.current.length;
    if (!el || !total) return;
    const probe = el.scrollTop + el.clientHeight * 0.3;
    let idx = 0;
    for (let i = 0; i < total; i++) {
      const pe = pageEls.current[i];
      if (!pe) break;
      if (pe.offsetTop <= probe) idx = i;
      else break;
    }
    if (idx !== pageRef.current) {
      pageRef.current = idx;
      setPage(idx);
    }
    const max = Math.max(1, el.scrollHeight - el.clientHeight);
    setPct(Math.round(Math.min(1, Math.max(0, el.scrollTop / max)) * 100));
    scheduleSave({ page: idx });
  };

  const goToPage = (i: number) => {
    const total = dimsRef.current.length;
    const el = scrollRef.current;
    if (!el || !total) return;
    const next = Math.min(Math.max(i, 0), total - 1);
    const target = pageEls.current[next];
    if (!target) return;
    pageRef.current = next;
    setPage(next);
    el.scrollTo({ top: Math.max(0, target.offsetTop - 12), behavior: 'smooth' });
    pending.current = { page: next };
    window.clearTimeout(saveTimer.current);
    flushRef.current();
  };

  const themeClass = `reader theme-${settings.theme}`;
  const style = { '--scale': settings.fontSize / 100 } as React.CSSProperties;
  const pageWidth = width > 0 ? Math.round(Math.min(width, 920) * (settings.fontSize / 100)) : 0;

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
      <TopBar title={book.title} onBack={onBack} onSettings={() => setSettingsOpen(true)} />
      <main className="pdf-scroll" ref={scrollRef} onScroll={updatePageFromScroll}>
        {loading && <ReaderLoading label="Menyiapkan halaman…" />}
        {doc && (
          <div className="pdf-pages" style={{ width: pageWidth || undefined }}>
            {dims.map((d, i) => (
              <div
                key={i}
                className="pdf-page"
                data-page={i}
                ref={(el) => {
                  pageEls.current[i] = el;
                }}
                style={{ aspectRatio: `${d.w} / ${d.h}` }}
              >
                <canvas
                  ref={(el) => {
                    canvasEls.current[i] = el;
                  }}
                />
              </div>
            ))}
          </div>
        )}
      </main>
      {!loading && (
        <BottomBar
          onPrev={page > 0 ? () => goToPage(pageRef.current - 1) : undefined}
          onNext={page < dims.length - 1 ? () => goToPage(pageRef.current + 1) : undefined}
          prevLabel="Halaman"
          nextLabel="Halaman"
          progress={pct}
          center={`Hal. ${page + 1}/${dims.length}`}
        />
      )}
      <SettingsSheet
        open={settingsOpen}
        onClose={() => setSettingsOpen(false)}
        settings={settings}
        onChange={onSettings}
        sizeTitle="Ukuran halaman"
        sizeLabel={`${settings.fontSize}%`}
        onSmaller={() => onSettings({ ...settings, fontSize: Math.max(FONT_MIN, settings.fontSize - FONT_STEP) })}
        onBigger={() => onSettings({ ...settings, fontSize: Math.min(FONT_MAX, settings.fontSize + FONT_STEP) })}
        canSmaller={settings.fontSize > FONT_MIN}
        canBigger={settings.fontSize < FONT_MAX}
      />
    </div>
  );
}
