/**
 * Urutan bab Gydust dan pemetaan indeks bab untuk pembaca.
 * Gydust mengurutkan bab per buku: volume sesuai urutan di buku, lalu bab
 * di dalam volume menurut `order` dan `createdAt`, lalu bab tanpa volume.
 */

export interface OrderableVolume {
  id: string;
}

export interface OrderableChapter {
  id: string;
  order: number;
  createdAt: number;
  volumeId?: string | null;
}

export function orderBookChapters<T extends OrderableChapter>(
  chapters: T[],
  volumes: OrderableVolume[] = [],
): T[] {
  const byOrder = (a: T, b: T) => a.order - b.order || a.createdAt - b.createdAt;
  const known = new Set(volumes.map((volume) => volume.id));
  const ordered: T[] = [];
  for (const volume of volumes) {
    ordered.push(...chapters.filter((chapter) => chapter.volumeId === volume.id).sort(byOrder));
  }
  // Bab tanpa volume, atau dengan volumeId yang tidak dikenal, tetap ditampilkan di belakang.
  ordered.push(...chapters.filter((chapter) => !chapter.volumeId || !known.has(chapter.volumeId)).sort(byOrder));
  return ordered;
}

export interface ChapterNavigation {
  /** Indeks 0-based bab yang sedang dibuka. */
  index: number;
  /** Nomor bab 1-based untuk label "Bab X dari N". */
  number: number;
  total: number;
  prev: number | null;
  next: number | null;
  isFirst: boolean;
  isLast: boolean;
}

/** Pemetaan indeks bab yang sama untuk label posisi, kartu berikutnya, dan tombol bawah. */
export function chapterNavigation(current: number, total: number): ChapterNavigation {
  const safeTotal = Math.max(0, total);
  const index = safeTotal === 0 ? 0 : Math.min(Math.max(current, 0), safeTotal - 1);
  return {
    index,
    number: safeTotal === 0 ? 0 : index + 1,
    total: safeTotal,
    prev: index > 0 ? index - 1 : null,
    next: safeTotal > 0 && index < safeTotal - 1 ? index + 1 : null,
    isFirst: index === 0,
    isLast: safeTotal === 0 || index === safeTotal - 1,
  };
}
