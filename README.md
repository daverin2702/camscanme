# CamScanMe 📄📷

Aplikasi Android pemindai dokumen bergaya CamScanner. Dibuat ulang secara *clean room*
(mengikuti metode **Study → Build → Check** dari [storytold/craft-anything](https://github.com/storytold/craft-anything)):
fitur dipelajari dari halaman publik CamScanner, lalu ditulis dari nol dengan merek, logo, dan kode sendiri.
Semua dokumen tersimpan **offline** di HP.

## Unduh APK
Buka tab **[Releases](../../releases)** → unduh `CamScanMe-v1.0.x.apk` → buka di HP
(izinkan "Instal dari sumber tidak dikenal"). Setiap push ke `main` otomatis membangun APK baru
lewat GitHub Actions. Semua versi ditandatangani dengan kunci yang sama, jadi bisa dipasang menimpa versi lama.

## Fitur
| Kategori | Fitur |
|---|---|
| Pindai | Deteksi tepi otomatis, koreksi perspektif, potong & luruskan, multi-halaman (batch), impor dari galeri di dalam pemindai |
| Mode khusus | Kartu ID (depan + belakang dalam 1 halaman A4), Mode Buku, Papan Tulis (otomatis Warna Ajaib), Ekstrak Teks |
| Filter | Asli, Warna Ajaib, Tingkatkan, Abu-abu, Hitam Putih (adaptive threshold), Hemat Tinta, Hapus Bayangan + kecerahan & kontras |
| Edit | Putar, tanda tangan (gambar dengan jari, geser & atur ukuran), watermark teks |
| Edit PDF | Buka PDF yang sudah ada (dari File, Drive, WhatsApp, atau menu "Buka dengan"), lalu: coret dengan pena/stabilo, Tip-Ex (tutup tulisan lama), tambah teks (ukuran, warna, tebal, bisa digeser), tanda tangan, watermark, filter, putar, hapus/urutkan/sisipkan halaman, sisipkan halaman dari PDF lain, halaman kosong, simpan ulang sebagai PDF |
| Kompres PDF | Buka PDF lalu ekspor ulang dengan kualitas "Kecil" |
| OCR | Ekstrak teks offline (huruf Latin, termasuk Bahasa Indonesia), edit, salin, bagikan, simpan .txt |
| PDF | Ekspor A4/Letter/Legal/Sesuai gambar, 3 tingkat kualitas, margin, nomor halaman; bagikan atau simpan ke perangkat |
| Kelola | Cari, urutkan, tampilan daftar/grid, ganti nama, duplikat, hapus, gabung dokumen, pisahkan halaman, urutkan ulang halaman, bagikan JPG |
| Integrasi | Terima gambar yang dibagikan dari WhatsApp/Galeri langsung jadi dokumen |

## Teknologi
Kotlin · Jetpack Compose (Material 3) · ML Kit Document Scanner (Google Play Services) · ML Kit Text Recognition ·
`android.graphics.pdf.PdfDocument` · Coil. minSdk 24 (Android 7.0).

> Pemindai kamera memakai Google Play Services; di HP tanpa Play Services gunakan **Impor Gambar**.

## Build sendiri
```bash
./gradlew assembleRelease
# hasil: app/build/outputs/apk/release/app-release.apk
```

Catatan: kunci tanda tangan (`app/camscanme.jks`) disertakan di repo agar build CI konsisten.
Cocok untuk pemakaian pribadi; untuk Play Store buat kunci baru dan simpan di GitHub Secrets.
