# Changelog

Semua perubahan penting proyek ini dicatat di sini.
Format mengikuti [Keep a Changelog](https://keepachangelog.com/id/1.1.0/).

## [Belum dirilis]

### Ditambahkan
- Kartu statistik di layar Akun (waktu menonton 7 hari, episode, disimpan, unduhan), tampil setelah masuk.

### Diubah
- Tombol Keluar pindah ke dalam kartu profil.
- Menu Bantuan pindah ke bawah Cache.

### Diperbaiki
- Halaman Notifikasi tidak lagi meneruskan ketukan ke poster Beranda di bawahnya.
- Pengingat "Ingatkan Saya" tidak lagi memicu "Sudah tayang!" berulang: pelepasan pengingat kini ikut tersinkron, dan pengingat judul yang sudah lama tayang dibuang diam-diam.
- Judul yang punya pengingat lalu dapat episode baru sekarang tetap dikabari "Episode baru".
- Tanda "belum dibaca" bertahan saat Activity dibuat ulang, dan kabar yang masuk selagi halaman terbuka ikut ditandai.
- Kotak masuk notifikasi aman dari balapan Worker vs. layar (kabar baru tidak hilang, status dibaca tidak tertimpa).
- Teks kartu "Dan 2 judul lain…" kini "+2 judul lain…"; label grup "Minggu ini" menjadi "7 hari terakhir".
- Key kartu notifikasi stabil (tidak lagi memakai indeks), jadi kartu tidak dibuat ulang tiap ada kabar baru.
- Favorit/pengingat yang sengaja dihapus tidak hidup lagi dari cloud setelah sinkron (memakai stempel waktu perubahan).
- Header Beranda tidak lagi memakai latar hitam transparan di belakangnya.
- Pengamat siklus hidup tidak lagi gagal terpasang bila Context dibungkus ContextWrapper.
- Penanda pemuatan katalog (`jalan`) kini atomik karena diakses dari thread utama dan Worker.

### Dihapus
- Kartu dan halaman Premium.
- Menu dan halaman Tentang.

## [1.0.0] - 2026-11-27

### Ditambahkan
- Build hijau pertama di GitHub Actions (JDK 17, Gradle 9.9.2, AGP 9.1.0).
- Pemutar HLS (Media3 ExoPlayer) dengan katalog dari Cloudflare Pages.
- Build APK debug dan release otomatis tiap push, plus build malam harian.
- Keystore debug tetap supaya tanda tangan APK konsisten antar build.
- versionCode otomatis dari nomor run GitHub.

### Diperbaiki
- Perilaku Picture-in-Picture (PiP): video tidak lagi mengecil saat membuka chooser Bagikan.
- Kunci orientasi portrait hanya sementara supaya rotasi otomatis tetap hidup.
- Status tamat pemutar di-reset saat state berubah, supaya aksi selesai bisa jalan lagi saat memutar ulang.
