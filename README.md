# Foto Tiang

> **Dibuat oleh: ewith revenge**
> **Tujuan: Pemakaian pribadi (Personal Field Utility Tool)**

**Foto Tiang** adalah aplikasi Android (Kotlin & Jetpack Compose) untuk menyisipkan foto dokumentasi aset FTTH (**TIANG 6m, 7m, 8m, 9m, ODC, dan ODP**) ke dalam workbook template Excel (`.xlsx`) secara otomatis, cepat, dan 100% **offline** langsung dari HP tanpa perlu internet atau server tambahan.

---

## Fitur Utama (FTTH v5)

- **Profil Aset FTTH Siap Pakai**
  - Pilih langsung **TIANG 6m**, **TIANG 7m**, **TIANG 8m**, **TIANG 9m**, **ODC**, atau **ODP**.
  - Otomatis mengisi default sheet (`PHOTO TIANG 6m`, `FOTO TIANG 7m`, `FOTO TIANG 8m`, `FOTO TIANG 9m`, `FOTO ODC`, `FOTO ODP`) dan kata kunci sesuai jenis aset.
- **Deteksi Grup Kolom & Merged Cells Otomatis**
  - Memindai header baris `6`–`10` (termasuk dukungan beberapa grup kolom `ID TIANG` berdampingan) dan menghitung ukuran sel **merged** dengan konversi piksel presisi Excel (`w_char × 7 + 5` dan `h_pt × 96 / 72`).
- **Indeks Foto Cerdas (`normId`)**
  - Memindai seluruh file foto (`.jpg`, `.jpeg`, `.png`, `.webp`) secara rekursif — cocok baik dari nama folder maupun nama file (mengabaikan spasi/tanda hubung/underscore).
  - Mencegah satu foto dipakai ulang pada dua kategori berbeda dalam satu baris.
  - Mengganti gambar lama jika anchor sel yang sama diproses ulang (tidak menumpuk).
- **Perbaikan Posisi & Ukuran Foto ke-1 s/d ke-4**
  - Orientasi **EXIF** dikoreksi sebelum perhitungan ukuran, sehingga foto potret maupun lanskap (terutama **Pondasi** dan **Full**) tampil proporsional, seragam, dan **rata tengah** persis seperti foto **Aksesoris** dan **Label**.
  - Dimensi tampilan di Excel selalu dikunci ke kotak sel yang sesuai walaupun foto dikompres lebih kecil agar memenuhi target **Max KB**.
- **Auto-Compress & Mode Fit**
  - Pilih mode **Fit (Proporsional)** atau **Fill / Crop**.
  - Pengaturan **Quality** (default `72%`), **Max KB** (default `90 KB`), dan **Scale** (`0.5×`–`2.0×`) di tab **Pengaturan**.
- **Output Tunggal Tanpa File Log**
  - Seluruh hasil diproses ke dalam **1 file `.xlsx` saja** (`<nama_template>_output.xlsx`), tanpa dipecah menjadi `_part1/_part2` dan **tanpa membuat file CSV/Excel log tambahan**.
  - Ringkasan foto masuk & missing tetap bisa dilihat langsung di dalam tab **Log & Hasil**.
- **Template Contoh & Pilihan Tema**
  - Tombol **Buat Contoh** untuk langsung membuat template Excel siap uji.
  - Mode tampilan (**Sistem**, **Terang**, **Gelap**) + 5 pilihan warna aksen (**Biru Samudra**, **Hijau Zamrud**, **Oranye Senja**, **Ungu Modern**, **Merah Bata**).

---

## Pemetaan Kolom Default (`TIANG 6m–9m`)

| Kolom | Kategori | Kata Kunci Pencocokan (nama file) |
| :---: | --- | --- |
| **B** | Aksesoris | `aksesoris`, `acc`, `asesoris` |
| **C** | Label | `label`, `label tiang`, `label_tiang`, `label-tiang` |
| **D** | Pondasi | `pondasi`, `fondasi` |
| **E** | Full | `full`, `keseluruhan`, `full_keseluruhan`, `full-keseluruhan` |

Semua kolom dan kata kunci dapat disesuaikan melalui tab **Pengaturan** dan tersimpan otomatis di perangkat.

---

## Catatan Build & Pemakaian

- **Unduh APK langsung dari halaman awal repo (Releases)**:
  1. Push/sync repo ke GitHub.
  2. Pastikan **Settings → Actions → General → Workflow permissions** disetel ke **Read and write permissions**.
  3. Workflow **Build Android APK (Foto Tiang)** akan berjalan otomatis saat *push* ke `main`/`master` atau lewat tab **Actions → Run workflow**.
  4. Setelah selesai, **`FotoTiang.apk`** otomatis muncul di **halaman awal repositori** pada bagian **Releases → Foto Tiang (Latest APK)**.
- Build lokal: `./gradlew :app:assembleDebug`
- Unit test: `./gradlew :app:testDebugUnitTest`

---

## Kepemilikan

Aplikasi ini **dibuat oleh ewith revenge** untuk **dipakai sendiri**.
