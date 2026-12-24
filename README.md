# Foto Tiang

> **Dibuat oleh: ewith revenge**
> **Tujuan: Pemakaian pribadi (Personal Field Utility Tool)**

**Foto Tiang** adalah aplikasi Android (Kotlin & Jetpack Compose) untuk menyisipkan foto dokumentasi/inspeksi tiang ke dalam workbook template Excel (`.xlsx`) secara otomatis, cepat, dan 100% **offline** langsung dari HP tanpa perlu internet atau server tambahan.

Aplikasi ini dibuat khusus sebagai versi Android praktis dari alur kerja skrip desktop *Insert Foto Tiang (Batch & Manual ID)* agar pengerjaan laporan lapangan bisa dilakukan langsung dari perangkat Android.

---

## Fitur Utama

- **Pemilih File Aman (Zero-Permission SAF)**
  - Memilih file template Excel (`.xlsx`) dan folder induk foto menggunakan Storage Access Framework bawaan Android tanpa meminta izin penyimpanan luas.
- **Template Contoh Instan**
  - Tombol **Buat Contoh** untuk langsung membuat file `template_foto_tiang.xlsx` dengan sheet `FOTO TIANG 7m`, header kolom `A`–`E`, lebar kolom, tinggi baris `120 pt`, serta ID contoh `T001`–`T005`.
- **Dua Mode Proses**
  - **Batch Semua ID**: Membaca seluruh ID tiang yang terdeteksi di **Kolom A** mulai dari **Baris Awal ID** (default baris `10`).
  - **Input ID Manual**: Memasukkan daftar ID manual yang dipisahkan oleh *enter*, koma (`,`), titik koma (`;`), atau spasi. Jika ID sudah ada di sheet, foto dimasukkan ke baris tersebut; jika belum ada, aplikasi otomatis menambahkan baris baru di bawahnya.
- **Pencocokan Folder & Foto Pintar (`KOLOM_MAP`)**
  - Mencari subfolder ID secara persis (*exact match*), tidak sensitif huruf besar/kecil, atau mengandung teks ID (*substring match*).
  - Memindai foto di dalam subfolder secara rekursif untuk format `.jpg`, `.jpeg`, `.png`, dan `.webp`.
  - Jika ada beberapa foto yang cocok dengan kata kunci, aplikasi otomatis memilih foto **terbaru** berdasarkan waktu modifikasi terakhir (`lastModified`).
- **Penyesuaian Ukuran & Kompresi Otomatis**
  - Menghitung batas maksimal dimensi gambar langsung dari tinggi baris (`(rowH - 8) / 0.75`) dan lebar kolom (`colW * 7.2`) dengan mempertahankan rasio aspek.
  - Koreksi rotasi **EXIF** otomatis agar foto dari kamera HP tidak miring.
  - Kualitas kompresi JPEG dapat diatur (`50%`–`95%`, default `80%`).
- **Mesin OOXML (`.xlsx`) Murni**
  - Membaca nama sheet, tinggi baris, lebar kolom, dan menyisipkan gambar (`oneCellAnchor`) langsung ke dalam struktur ZIP/XML `.xlsx` sambil mempertahankan sheet lain, format, border, rumus, serta gambar yang sudah ada.
  - Output disimpan sebagai `<nama_template>_output.xlsx` dan siap untuk **Simpan Ke…**, **Bagikan**, atau **Buka di Excel / WPS / Google Sheets**.
- **Log & Hasil Detail**
  - Ringkasan KPI (`Foto Masuk`, `Missing`, `Total ID`, `Ukuran Output`).
  - Filter status per ID (`Semua ID`, `Lengkap`, `Ada Missing`, `Konsol Log`) beserta tombol **Salin Log**.
- **Pilihan Tema & Warna Aksen**
  - Mode tampilan: **Sistem**, **Terang**, dan **Gelap**.
  - 5 pilihan warna aksen: **Biru Samudra** (default), **Hijau Zamrud**, **Oranye Senja**, **Ungu Modern**, dan **Merah Bata**.
  - Semua pengaturan (tema, kualitas JPEG, fallback tinggi/lebar sel, dan pemetaan kolom `KOLOM_MAP`) tersimpan otomatis menggunakan **DataStore Preferences**.

---

## Pemetaan Kolom Default (`KOLOM_MAP`)

| Kolom | Kategori | Kata Kunci Pencocokan (nama file) |
| :---: | --- | --- |
| **B** | Aksesoris | `aksesoris`, `acc` |
| **C** | Label Tiang | `label`, `label tiang`, `id tiang` |
| **D** | Pondasi | `pondasi`, `fondasi` |
| **E** | Full Keseluruhan | `full`, `keseluruhan`, `full keseluruhan` |

Semua kolom dan kata kunci ini dapat ditambah, diubah, dihapus, atau dikembalikan ke pengaturan awal melalui tab **Pengaturan**.

---

## Struktur Folder Foto yang Disarankan

```text
Folder Induk Foto/
├── T001/
│   ├── aksesoris_01.jpg
│   ├── label_tiang.jpg
│   ├── pondasi.jpg
│   └── full_keseluruhan.jpg
├── T002/
│   ├── acc.png
│   ├── id_tiang.jpg
│   ├── fondasi.webp
│   └── full.jpg
└── ...
```

---

## Cara Pakai Singkat

1. Buka aplikasi **Foto Tiang** dari halaman utama HP Anda.
2. Pada tab **Proses**, tekan **Pilih .xlsx** untuk memilih template Excel (atau tekan **Buat Contoh** untuk mencoba).
3. Tekan **Pilih Folder Foto** dan pilih folder induk yang berisi subfolder ID tiang.
4. Pastikan **Nama Sheet** dan **Baris Awal** sesuai dengan template Anda.
5. Pilih mode **Batch Semua ID** atau **Input ID Manual**.
6. Tekan **Jalankan & Simpan Output** dan tunggu proses selesai.
7. Gunakan tombol **Simpan Ke…**, **Bagikan**, atau **Buka di Excel** untuk mengambil file hasil (`_output.xlsx`).
8. Periksa detail foto masuk atau yang hilang pada tab **Log & Hasil**.

---

## Teknologi yang Digunakan

- **Bahasa**: Kotlin
- **UI Framework**: Jetpack Compose + Material Design 3 (adaptif untuk HP & tablet)
- **Arsitektur**: MVVM (`ViewModel` + `StateFlow`)
- **Penyimpanan Pengaturan**: AndroidX DataStore Preferences
- **Pemrosesan File & Gambar**: Android SAF (`DocumentsContract`), `BitmapFactory`, `ExifInterface`, `java.util.zip` + OOXML XML DOM
- **Visual & Tipografi**: Coil (`AsyncImage`), `Space Grotesk`, `Inter`, dan `JetBrains Mono` (bundel lokal)
- **Pengujian Unit**: JUnit 4 + Robolectric (`PoleLogicAndXlsxTest`)

---

## Catatan Build & Pemakaian

- **Unduh APK langsung dari halaman awal repo (Releases)**:
  1. Push/sync repo ke GitHub.
  2. Pastikan **Settings → Actions → General → Workflow permissions** disetel ke **Read and write permissions**.
  3. Workflow **Build Android APK (Foto Tiang)** akan berjalan otomatis saat *push* ke `main`/`master` atau lewat tab **Actions → Run workflow**.
  4. Setelah selesai, **`FotoTiang.apk`** otomatis muncul di **halaman awal repositori** pada bagian **Releases → Foto Tiang (Latest APK)** (dan tetap tersedia di **Actions → Artifacts**).
- Untuk membangun APK Debug secara lokal:
  ```bash
  ./gradlew :app:assembleDebug
  ```
- Untuk menjalankan unit test:
  ```bash
  ./gradlew :app:testDebugUnitTest
  ```
- Setelah terpasang, aplikasi akan tampil di halaman utama (launcher) dengan nama **Foto Tiang**.

---

## Kepemilikan

Aplikasi ini **dibuat oleh ewith revenge** untuk **dipakai sendiri**.
