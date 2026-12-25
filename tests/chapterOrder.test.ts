import test from 'node:test';
import assert from 'node:assert/strict';
import { chapterNavigation, orderBookChapters } from '../src/chapterOrder.ts';

test('buku 3 bab dengan 2 volume diurutkan Bab 1, Bab 2, Bab 3', () => {
  const chapters = [
    { id: 'd-bab1', volumeId: 'v-satu', order: 0, createdAt: 60 },
    { id: 'd-bab2', volumeId: 'v-satu', order: 1, createdAt: 50 },
    { id: 'd-bab3', volumeId: 'v-dua', order: 0, createdAt: 20 },
  ];
  const ordered = orderBookChapters(chapters, [{ id: 'v-satu' }, { id: 'v-dua' }]);
  assert.deepEqual(
    ordered.map((c) => c.id),
    ['d-bab1', 'd-bab2', 'd-bab3'],
  );
});

test('bab tanpa volume atau volume tak dikenal tetap di belakang', () => {
  const chapters = [
    { id: 'c-lepas', volumeId: null, order: 0, createdAt: 1 },
    { id: 'c-asing', volumeId: 'v-hilang', order: 0, createdAt: 2 },
    { id: 'c-a', volumeId: 'v1', order: 2, createdAt: 3 },
    { id: 'c-b', volumeId: 'v1', order: 1, createdAt: 4 },
  ];
  const ordered = orderBookChapters(chapters, [{ id: 'v1' }]);
  assert.deepEqual(
    ordered.map((c) => c.id),
    ['c-b', 'c-a', 'c-lepas', 'c-asing'],
  );
});

test('navigasi bab pertama, tengah, dan terakhir konsisten', () => {
  const first = chapterNavigation(0, 3);
  assert.equal(first.number, 1);
  assert.equal(first.total, 3);
  assert.equal(first.prev, null);
  assert.equal(first.next, 1);
  assert.equal(first.isLast, false);

  const middle = chapterNavigation(1, 3);
  assert.equal(middle.number, 2);
  assert.equal(middle.prev, 0);
  assert.equal(middle.next, 2);
  assert.equal(middle.isLast, false);

  const last = chapterNavigation(2, 3);
  assert.equal(last.number, 3);
  assert.equal(last.prev, 1);
  assert.equal(last.next, null);
  assert.equal(last.isLast, true);
});

test('indeks di luar batas dijepit dan buku kosong aman', () => {
  assert.equal(chapterNavigation(-1, 3).number, 1);
  assert.equal(chapterNavigation(9, 3).number, 3);
  assert.equal(chapterNavigation(9, 3).next, null);
  const empty = chapterNavigation(0, 0);
  assert.equal(empty.number, 0);
  assert.equal(empty.next, null);
  assert.equal(empty.prev, null);
  assert.equal(empty.isLast, true);
});
