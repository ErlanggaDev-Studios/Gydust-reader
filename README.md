# Gydust Reader — Prototipe

Pembaca buku pendamping untuk Gydust. Satu aplikasi web (React + TypeScript + Vite) yang nyaman dibuka di browser HP.

Prototipe ini **tanpa akun, tanpa server, dan tanpa kunci API**. Semua buku, posisi baca, dan pengaturan tersimpan di browser (IndexedDB dan localStorage). Tidak ada backend.

## Cara menjalankan

Butuh Node.js 20 atau lebih baru.

```bash
npm install
npm run dev
```

Lalu buka alamat yang muncul di terminal (biasanya `http://localhost:3000`).

Untuk membuat versi produksi:

```bash
npm run build
npm run preview
```

Hasil build ada di folder `dist/`.

## Format yang didukung

| Format | Pembaca | Keterangan |
| --- | --- | --- |
| EPUB | epubjs | Gulir langsung (continuous scroll), daftar isi, progres bab dan posisi scroll |
| PDF | pdfjs-dist | Halaman dirender bertahap, navigasi halaman, zoom halaman |
| DOCX | mammoth | Diubah ke teks; bab dari H1/H2, termasuk format langsung ekspor Gydust |
| HTML | bawaan browser | Tag script dan gaya dibuang; bab dari H1/H2 |
| Markdown | marked | Bab dipecah dari H1/H2 |
| TXT | bawaan browser | Paragraf dipertahankan; baris judul bab (mis. "Bab 1 ..." atau #) jadi bab |

Fitur pembaca: sampul di luar daftar bab, daftar isi, tombol bab sebelumnya/berikutnya, ukuran huruf, ekspor bab ke gambar PNG, tema Terang/Sepia/Gelap di menu Pengaturan, huruf Literata, dan progres baca yang tersimpan otomatis.

## Struktur folder

```text
.
├── index.html                  Halaman masuk aplikasi
├── package.json                Daftar pustaka dan skrip
├── package-lock.json           Kunci versi pustaka
├── tsconfig.json               Konfigurasi TypeScript
├── vite.config.ts              Konfigurasi Vite (port 3000)
├── src/
│   ├── main.tsx                Titik masuk React
│   ├── App.tsx                 Layar utama, impor, hapus, toast
│   ├── types.ts                Tipe data dan daftar format
│   ├── db.ts                   Penyimpanan buku di IndexedDB
│   ├── storage.ts              Pengaturan dan progres di localStorage
│   ├── importer.ts             Impor dan validasi file
│   ├── content.ts              Ubah DOCX/HTML/MD/TXT menjadi bab
│   ├── pdf.ts                  Pemuat pdfjs-dist dan worker-nya
│   ├── styles.css              Tema dan tata letak
│   └── components/
│       ├── Library.tsx         Pustaka buku
│       ├── Connect.tsx         Layar "Sambungkan ke Gydust"
│       ├── Reader.tsx          Pemilih pembaca sesuai format
│       ├── EpubReader.tsx      Pembaca EPUB
│       ├── PdfReader.tsx       Pembaca PDF
│       ├── FlowReader.tsx      Pembaca DOCX, HTML, MD, TXT
│       └── ReaderChrome.tsx    Bilah atas/bawah, daftar isi, panel pengaturan
├── scripts/
│   └── make-samples.mjs        Pembuat file contoh di folder samples/
└── samples/                    File contoh untuk uji impor semua format
```

## Emulator Android (tes visual)

App Android ada di folder `android/`. Untuk tes visual dipakai emulator headless dari Android SDK command line. Unduhan SDK dan AVD tidak masuk repo (lihat `.gitignore`).

```bash
export ANDROID_HOME=/path/ke/android-sdk
./scripts/emulator-setup.sh   # sekali saja: pasang emulator + system image, buat AVD
export ANDROID_HOME=/path/ke/android-sdk
./scripts/emulator-run.sh     # jalankan emulator tanpa jendela, tunggu boot selesai
$ANDROID_HOME/platform-tools/adb devices
```

- `emulator-setup.sh` memakai `system-images;android-28;default;x86_64` dan AVD `gydust_reader_api28` (layar 720×1280, density 320 = 360dp agar ringan tanpa KVM). Bisa diganti lewat `EMULATOR_IMAGE` dan `EMULATOR_AVD`.
- `emulator-run.sh` memakai KVM bila `/dev/kvm` ada. Bila tidak ada, emulator memakai emulasi software (`-accel off` dengan `ANDROID_I_WANT_MY_TCG=yes`) sehingga boot lebih lambat. Tanpa KVM, API 34 dan API 30 tidak stabil (watchdog mematikan `system_server`); API 28 boot sekitar 3–4 menit dan stabil.
- Bila host tidak punya pustaka X11/pulse/NSS untuk emulator, letakkan hasil ekstrak paket `.deb` di `$(dirname "$ANDROID_HOME")/emulator-libs` atau set `EMULATOR_LIBS`; skrip run menambahkannya ke `LD_LIBRARY_PATH`.
- Ambil tangkapan layar dengan `adb -e exec-out screencap -p > layar.png`.

## Catatan prototipe

- **Belum ada login Google dan belum ada sinkron sungguhan dengan Gydust.** Layar "Sambungkan ke Gydust" hanya menjelaskan rencana alurnya.
- Cara sementara memakai buku dari Gydust: ekspor buku sebagai EPUB, PDF, HTML, atau Markdown, lalu impor lewat tombol di layar "Sambungkan" atau "Tambah buku".
- Buku hanya tersimpan di browser yang dipakai. Menghapus data situs akan menghapus pustaka.
- Struktur bab untuk DOCX, HTML, MD, dan TXT dipecah dari heading H1 (H2 dipakai bila tidak ada H1). Bila hanya ada satu H1 di awal diikuti H2 (ekspor Gydust), H1 menjadi sampul dan H2 menjadi bab. Isi sebelum heading pertama menjadi layar sampul di luar daftar bab.
- Posisi baca EPUB disimpan sebagai bab dan rasio scroll, jadi bisa bergeser sedikit bila ukuran huruf atau lebar layar berubah drastis.
- Untuk mencoba: jalankan `node scripts/make-samples.mjs`, lalu impor file dari folder `samples/`.
