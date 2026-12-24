import type { Book } from './types';

const DB_NAME = 'gydust-reader';
const STORE = 'books';

function openDb(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, 1);
    req.onupgradeneeded = () => {
      if (!req.result.objectStoreNames.contains(STORE)) {
        req.result.createObjectStore(STORE, { keyPath: 'id' });
      }
    };
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error ?? new Error('IndexedDB tidak tersedia'));
  });
}

async function withStore<T>(mode: IDBTransactionMode, fn: (store: IDBObjectStore) => IDBRequest<T>): Promise<T> {
  const db = await openDb();
  try {
    return await new Promise<T>((resolve, reject) => {
      const tx = db.transaction(STORE, mode);
      const req = fn(tx.objectStore(STORE));
      req.onsuccess = () => resolve(req.result);
      req.onerror = () => reject(req.error ?? new Error('Gagal mengakses penyimpanan'));
      tx.onabort = () => reject(tx.error ?? new Error('Penyimpanan dibatalkan'));
    });
  } finally {
    db.close();
  }
}

export async function listBooks(): Promise<Book[]> {
  const books = await withStore<Book[]>('readonly', (s) => s.getAll());
  return books.sort((a, b) => b.addedAt - a.addedAt);
}

export function putBook(book: Book): Promise<IDBValidKey> {
  return withStore('readwrite', (s) => s.put(book));
}

export function removeBook(id: string): Promise<undefined> {
  return withStore('readwrite', (s) => s.delete(id));
}
