## Konteks repo
- Repo: https://github.com/ErlanggaDev-Studios/Gydust-reader, branch `main`. Gydust Reader adalah aplikasi pembaca pendamping Gydust (https://github.com/ErlanggaDev-Studios/Gydust), memakai project Google Cloud yang sama.
- Kerja HANYA di repo Gydust-reader (folder project ini). Jangan menyentuh repo lain.

## Aturan kerja
- Simpan prompt ini verbatim di `Should-do.md`, lalu commit dan push ke `main` sebelum mulai kerja.
- Jangan sentuh keystore, signing, `.github/workflows/` (kecuali benar-benar perlu dan aman), nama secret `READER_*`, package `id.gydust.reader`, URL web, maupun file data/sync/OAuth yang tidak berkaitan.
- Commit dan push hanya ke `main`, tanpa force push.
- Naikkan `versionName` dan `versionCode` bersamaan: 1.2.2 / 4.
- Build rilis harus bertanda tangan (release), bukan debug. Jangan pakai `assembleDebug` untuk paket rilis.
- Jalankan compile check dan unit test sebelum push. Emulator tidak perlu.
- Jangan menulis nilai secret apa pun di kode atau laporan.

## Masalah yang harus diperbaiki (dari tes di HP Putra dengan APK 1.2.1)
1. **Client ID Desktop sudah diganti.** Putra membuat OAuth client Desktop baru di project Google Cloud "Gydust": `555058152873-1pbum84tleg639lbso1gsupg2ec5h3jp.apps.googleusercontent.com`. Ganti `DESKTOP_CLIENT_ID` di `android/app/src/main/java/id/gydust/reader/sync/DriveSync.kt` ke ID baru ini. Secret barunya SUDAH dipasang Putra di GitHub secret `READER_GOOGLE_CLIENT_SECRET`; workflow sudah membacanya menjadi `BuildConfig.GOOGLE_CLIENT_SECRET`. Jangan ubah nama secret atau cara pembacaan secret.
2. **Pesan palsu "Akun tersambung".** Di alur login peramban (loopback `127.0.0.1:53682`), halaman balasan di peramban langsung menampilkan "Akun tersambung" padahal penukaran token (code -> token) belum terjadi, lalu di app muncul error `Tukar token ditolak (401). invalid_client (The provided client secret is invalid.)`. Perbaiki urutannya: lakukan penukaran token dulu, lalu halaman peramban menampilkan berhasil hanya bila token benar-benar didapat; bila gagal, halaman peramban harus menampilkan gagal beserta pesan error yang jelas, dan app juga menampilkan error itu. Halaman peramban tidak boleh mengklaim tersambung sebelum token berhasil.
3. **Pesan error jalur utama menutupi kode asli.** Di login utama (Google Authorization API, `Identity.getAuthorizationClient`), error nyata ditutupi pesan generik "Layanan Google sedang bermasalah. Coba lagi beberapa saat." untuk kode 8, 13, 14, 17. Ubah supaya pesan selalu menyertakan kode status asli dan nama statusnya, misalnya `kode 8 (INTERNAL_ERROR)`, plus pesan aslinya bila ada. Jangan hapus jalur utama; jalur peramban tetap jadi cadangan.
4. **Coba pasang server client ID di jalur utama.** `DriveAuth.request()` saat ini hanya `setRequestedScopes(listOf(Scope(SCOPE)))` tanpa `setServerClientId`. Tambahkan `.setServerClientId(WEB_CLIENT_ID)` memakai client Web project Gydust yang sudah ada di `DriveAuth.WEB_CLIENT_ID` (`...fsbav6...`), sesuai anjuran Google untuk Authorization API. Pastikan kompilasi jalan dan tidak ada perubahan lain di luar ini. Bila ada alasan teknis kenapa ini tidak cocok, laporkan alasannya.

## Hasil yang diharapkan
- `main` terbaru berisi perbaikan di atas, versionName 1.2.2 / versionCode 4.
- CI "Android Release APK" hijau dan rilis GitHub `v1.2.2` berisi APK bertanda tangan (tag diambil otomatis dari versionName).
- Laporan singkat: commit, file yang diubah, hasil tes, link APK v1.2.2, dan hal yang perlu dites Putra di HP (login utama dan login peramban).
