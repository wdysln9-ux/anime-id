package com.animeid.app

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.memory.MemoryCache
import okio.Path.Companion.toOkioPath

/**
 * Application: tempat konfigurasi pemuat gambar tunggal (Coil) supaya ukuran cache
 * eksplisit dan satu pemuat dipakai seluruh aplikasi (layar, pramuat, penghitung cache).
 *
 * Fade-in poster sudah ditangani sendiri oleh composable Gambar (alfa + skala),
 * jadi crossfade bawaan Coil sengaja TIDAK diaktifkan agar animasinya tidak ganda.
 */
class AnimeIdApp :
    Application(),
    SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        // channel dibuat sekali di sini supaya "Rilis Baru" sudah muncul di pengaturan sistem
        // sebelum kabar pertama terkirim
        siapkanChannelKabar(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader
            .Builder(context)
            .memoryCache {
                // 25% memori kelas aplikasi untuk bitmap yang sedang dipakai layar
                MemoryCache
                    .Builder()
                    .maxSizePercent(context, 0.25)
                    .build()
            }.diskCache {
                // poster/banner yang sudah pernah dilihat tampil langsung tanpa jaringan
                DiskCache
                    .Builder()
                    .directory(cacheDir.resolve("image_cache").toOkioPath())
                    .maxSizeBytes(256L * 1024 * 1024)
                    .build()
            }.build()
}
