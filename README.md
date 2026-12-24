# Foto Tiang — Final Release v2.0.0

> **Status: FINAL RILIS (v2.0.0) — Sudah FIX & Siap Dipakai**
> **Untuk: Para Mitra Starlite & pemakaian pribadi**
> **Dibuat oleh: ewith revenge**

**Foto Tiang** adalah aplikasi Android (Kotlin & Jetpack Compose) untuk menyisipkan foto dokumentasi aset FTTH (**TIANG 6m, 7m, 8m, 9m, ODC, dan ODP**) ke dalam template Excel (`.xlsx`) secara otomatis, cepat, dan 100% **offline** langsung dari HP tanpa perlu internet atau server tambahan.

---

## Panduan Penting Pemakaian (Template 2026)

1. **Sudah kompatibel dengan Template 2026** untuk semua aset: **Tiang 6m**, **Tiang 7m**, **Tiang 9m**, **ODC**, dan **ODP**.
2. **Pisahkan tiap sheet menjadi file `.xlsx` sendiri** agar proses mudah, cepat, dan akurat:
   - File khusus **Tiang 6m**
   - File khusus **Tiang 7m**
   - File khusus **Tiang 9m**
   - File khusus **ODC**
   - File khusus **ODP**
3. Pilih profil aset yang sesuai di aplikasi, pilih file `.xlsx` dan folder induk foto, lalu jalankan proses.
4. Hasil akan tersimpan sebagai **1 file `.xlsx` tunggal** (`<nama_template>_output.xlsx`) tanpa file pecahan atau file log tambahan.

---

## Yang Sudah Diperbaiki di Final Rilis v2.0.0

- **Tiang 6m (`BLA-W1-060001`)**: Tetap stabil dan akurat seperti sebelumnya.
- **Tiang 7m (`BLA-W1-070001`) & Tiang 9m (`BLA-W1-090001`)**: Deteksi otomatis nama sheet, header ID (`ID TIANG`, `ID TIANG 7M/9M`, `KODE TIANG`, dll.), dan baris awal pada file `.xlsx` terpisah.
- **ODC (`WI-RBG-CJ.KNM-001`) & ODP (`WI-RBG-CJ.KNM-001-L1` s/d `L4`)**:
  - Mendukung penuh kategori dan kata kunci foto **terbuka / tertutup** (`terbuka`, `buka`, `open`, `tertutup`, `tutup`, `close`, `closed`).
  - Deteksi header kolom ID (`ID ODC`, `ID ODP`, `KODE ODC`, `KODE ODP`) serta pencegahan bentrok kode antara ODC induk (`-001`) dan ODP turunan (`-001-L1` s/d `L4`).
- **Pembacaan & Kompresi Foto Lebih Andal**:
  - Mendukung folder bersarang dalam (`ID/Aksesoris/...`, `ID/Terbuka/...`, dll.).
  - Mendukung format `.jpg`, `.jpeg`, `.png`, `.webp`, `.heic`, `.heif`, `.jfif`, dan `.bmp` dengan koreksi rotasi **EXIF** otomatis.
  - Penulisan ribuan foto langsung ke disk agar aman dari kehabisan RAM untuk batch besar (1.500+ ID / 6.000+ foto).
  - Status `ERR` dan penyebab kegagalan tampil jelas di tab **Log & Hasil**.

---

## Pemetaan Kolom Default

### TIANG 6m – 9m
| Kolom | Kategori | Kata Kunci Pencocokan |
| :---: | --- | --- |
| **B** | Aksesoris | `aksesoris`, `acc`, `asesoris` |
| **C** | Label | `label`, `label tiang`, `label_tiang`, `label-tiang` |
| **D** | Pondasi | `pondasi`, `fondasi` |
| **E** | Full | `full`, `keseluruhan`, `full_keseluruhan`, `full-keseluruhan` |

### ODC & ODP
| Kolom | Kategori | Kata Kunci Pencocokan |
| :---: | --- | --- |
| **B** | Terbuka | `terbuka`, `buka`, `open`, `door open`, `pintu buka`, `odc terbuka`, `odp terbuka`, `dalam`, `inner` |
| **C** | Tertutup | `tertutup`, `tutup`, `close`, `closed`, `door close`, `pintu tutup`, `odc tertutup`, `odp tertutup`, `luar`, `outer` |
| **D** | Label | `label`, `qr`, `barcode`, `id`, `nama` |
| **E** | Full | `full`, `luar`, `keseluruhan`, `site`, `lokasi`, `tertutup`, `tutup`, `close`, `closed` |

> Aplikasi tetap membaca posisi kolom asli dari header file `.xlsx` Anda secara otomatis (termasuk jika melewati kolom tertentu atau memiliki grup kolom berdampingan).

---

## Unduh APK (Halaman Utama Repo)

1. Push/sync repo ke GitHub.
2. Pastikan **Settings → Actions → General → Workflow permissions** disetel ke **Read and write permissions**.
3. Workflow **Build Android APK (Foto Tiang)** otomatis membangun APK dan mempublikasikan **`FotoTiang.apk`** ke **halaman utama repositori** pada bagian **Releases → Foto Tiang Final Release v2.0.0** (ditandai *Latest*).
4. Unduh `FotoTiang.apk` dari Releases lalu pasang di perangkat Android Anda.

- Build lokal: `./gradlew :app:assembleDebug`
- Unit test: `./gradlew :app:testDebugUnitTest`

---

## Penutup

Aplikasi ini dibuat oleh **ewith revenge** — final rilis **v2.0.0** sudah fix dan siap dipakai untuk para **Mitra Starlite** maupun pemakaian pribadi dengan **Template 2026**. **Semoga bermanfaat!**
