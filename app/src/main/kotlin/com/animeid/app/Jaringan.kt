@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import androidx.compose.foundation.layout.size
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.net.HttpURLConnection
import java.net.URL

// ===== Jaringan cepat: balapan cermin + ETag =====
// User-Agent untuk semua permintaan HTTP langsung (HttpURLConnection)
internal const val UA_JARINGAN = "AnimeId/1.1"

internal const val TIDAK_BERUBAH = "\u0000304"

internal class HasilAmbil(
    val url: String,
    val teks: String,
    val etag: String?,
)

// Pelaksana balapan: lepas dari lingkup pemanggil supaya pemanggil tidak ikut
// menunggu cermin yang lambat (HttpURLConnection tidak bisa dibatalkan).
internal val lingkupBalap = CoroutineScope(SupervisorJob() + Dispatchers.IO)

internal fun sidecarEtag(f: java.io.File?) = f?.let { java.io.File(it.path + ".etag") }

// (alamat, etag) hanya bila salinan di disk masih ada — 304 tanpa salinan tak berguna.
internal fun bacaEtag(f: java.io.File?): Pair<String, String>? =
    try {
        if (f == null || !f.exists()) {
            null
        } else {
            val b = sidecarEtag(f)?.takeIf { it.exists() }?.readLines()
            if (b != null && b.size >= 2 && b[1].isNotBlank()) b[0] to b[1] else null
        }
    } catch (e: Exception) {
        null
    }

internal fun tulisEtag(
    f: java.io.File?,
    url: String?,
    etag: String?,
) {
    try {
        val s = sidecarEtag(f) ?: return
        if (url != null && !etag.isNullOrBlank()) s.writeText(url + "\n" + etag) else s.delete()
    } catch (e: Exception) {
    }
}

// Tulis lewat berkas sementara lalu rename: proses mati di tengah menulis tidak
// meninggalkan salinan setengah jadi (yang membuat buka-cepat hilang satu kali).
internal fun tulisAtomik(
    f: java.io.File?,
    teks: String,
) {
    if (f == null) return
    val tmp = java.io.File(f.path + ".tmp")
    try {
        tmp.writeText(teks)
        if (!tmp.renameTo(f)) {
            f.writeText(teks)
            tmp.delete()
        }
    } catch (e: Exception) {
        try {
            tmp.delete()
        } catch (x: Exception) {
        }
    }
}

internal fun hapusSalinan(f: java.io.File?) {
    try {
        f?.delete()
        sidecarEtag(f)?.delete()
    } catch (e: Exception) {
    }
}

internal fun ambilTeksCond(
    url: String,
    etag: String?,
): Pair<String?, String?> {
    var conn: HttpURLConnection? = null
    return try {
        conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000
        conn.readTimeout = 15000
        conn.setRequestProperty("User-Agent", UA_JARINGAN)
        if (etag != null) conn.setRequestProperty("If-None-Match", etag)
        val kode = conn.responseCode
        when {
            kode == 304 -> TIDAK_BERUBAH to etag
            kode in 200..299 -> conn.inputStream.bufferedReader().readText() to conn.getHeaderField("ETag")
            else -> null to null
        }
    } catch (e: Exception) {
        null to null
    } finally {
        conn?.disconnect()
    }
}

// Minta semua alamat bersamaan, kembalikan yang PERTAMA sah (lolos `sah` atau 304).
// etag hanya dikirim ke alamat yang menghasilkan salinan di disk.
internal suspend fun balapTeks(
    urls: List<String>,
    etagUrl: String?,
    etag: String?,
    sah: (String) -> Boolean,
): HasilAmbil? {
    if (urls.isEmpty()) return null
    val kanal = kotlinx.coroutines.channels.Channel<HasilAmbil?>(urls.size)
    val tugas =
        urls.map { u ->
            lingkupBalap.launch {
                // Hasil SELALU dikirim (null bila gagal), bahkan bila yang terlempar Error
                // seperti OutOfMemoryError. Tanpa ini receive() di bawah menunggu selamanya,
                // bendera `jalan` di KatalogSumber tak pernah turun, dan katalog tak bisa
                // dimuat ulang lagi sampai aplikasi dimatikan.
                var hasil: HasilAmbil? = null
                try {
                    val (b, e) = ambilTeksCond(u, if (u == etagUrl) etag else null)
                    if (b != null && (b == TIDAK_BERUBAH || sah(b))) hasil = HasilAmbil(u, b, e)
                } catch (t: Throwable) {
                    hasil = null
                } finally {
                    kanal.trySend(hasil)
                }
            }
        }
    var sisa = urls.size
    var menang: HasilAmbil? = null
    while (sisa > 0 && menang == null) {
        menang = kanal.receive()
        sisa--
    }
    tugas.forEach { it.cancel() }
    kanal.close()
    return menang
}

internal fun ambilTeksUrl(url: String): String? {
    // Dua kali coba: satu paket hilang / sambungan putus sesaat tidak boleh membuat
    // daftar episode atau playlist unduhan langsung dianggap gagal. Kode 4xx tidak
    // diulang (alamatnya memang tidak ada).
    for (percobaan in 1..2) {
        var conn: HttpURLConnection? = null
        var ulang = true
        try {
            conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = 12000
            conn.readTimeout = 15000
            conn.setRequestProperty("User-Agent", UA_JARINGAN)
            val kode = conn.responseCode
            if (kode in 200..299) return conn.inputStream.bufferedReader().readText()
            if (kode in 400..499 && kode != 408 && kode != 429) ulang = false
        } catch (e: Exception) {
            // gangguan jaringan: coba lagi
        } finally {
            conn?.disconnect()
        }
        if (!ulang || percobaan == 2) break
        try {
            Thread.sleep(700L)
        } catch (x: InterruptedException) {
            break
        }
    }
    return null
}
