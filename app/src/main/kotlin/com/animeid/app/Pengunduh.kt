@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// ================= Mesin Unduhan =================
data class Unduhan(
    val kunci: String,
    val idJudul: String,
    val judul: String,
    val poster: String,
    val nomorEp: Int,
    val indeksEp: Int,
    val berkas: String,
    val ukuran: Long,
    val waktu: Long,
)

fun fmtUkuran(b: Long): String =
    if (b >= 1_000_000_000L) {
        "%.1f GB".format(b / 1_000_000_000.0).replace('.', ',')
    } else {
        "${b / 1_000_000L} MB"
    }

// Mengunduh episode HLS: ambil semua segmen lalu gabung jadi satu berkas (.ts atau .mp4 untuk fMP4).
// Berjalan di lingkup aplikasi: tetap jalan selama proses aplikasi hidup.
object Pengunduh {
    fun kunci(
        idJudul: String,
        nomor: Int,
    ) = "${idJudul}__$nomor"

    private fun folder(ctx: Context): java.io.File {
        val dasar = ctx.applicationContext.getExternalFilesDir(null) ?: ctx.applicationContext.filesDir
        return java.io.File(dasar, "unduhan").also { it.mkdirs() }
    }

    fun daftar(ctx: Context): List<Unduhan> =
        try {
            val arr = org.json.JSONArray(prefs(ctx).getString("unduhan_meta", "[]") ?: "[]")
            val hasil = ArrayList<Unduhan>()
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val u =
                    Unduhan(
                        o.getString("kunci"),
                        o.getString("id"),
                        o.optString("judul"),
                        o.optString("poster"),
                        o.optInt("nomor"),
                        o.optInt("indeks"),
                        o.getString("berkas"),
                        o.optLong("ukuran"),
                        o.optLong("waktu"),
                    )
                if (java.io.File(u.berkas).exists()) hasil.add(u)
            }
            hasil.sortedByDescending { it.waktu }
        } catch (e: Exception) {
            emptyList()
        }

    private fun simpanMeta(
        ctx: Context,
        daftar: List<Unduhan>,
    ) {
        val arr = org.json.JSONArray()
        daftar.forEach { u ->
            arr.put(
                JSONObject()
                    .put("kunci", u.kunci)
                    .put("id", u.idJudul)
                    .put("judul", u.judul)
                    .put("poster", u.poster)
                    .put("nomor", u.nomorEp)
                    .put("indeks", u.indeksEp)
                    .put("berkas", u.berkas)
                    .put("ukuran", u.ukuran)
                    .put("waktu", u.waktu),
            )
        }
        prefs(ctx).edit().putString("unduhan_meta", arr.toString()).apply()
    }

    fun berkas(
        ctx: Context,
        idJudul: String,
        nomor: Int,
    ): java.io.File? {
        val k = kunci(idJudul, nomor)
        return daftar(ctx).firstOrNull { it.kunci == k }?.let { java.io.File(it.berkas) }
    }

    @Synchronized
    fun hapus(
        ctx: Context,
        u: Unduhan,
    ) {
        try {
            val b = java.io.File(u.berkas)
            b.delete()
            java.io.File(b.path.substringBeforeLast('.') + ".vtt").delete()
        } catch (e: Exception) {
        }
        simpanMeta(ctx, daftar(ctx).filter { it.kunci != u.kunci })
    }

    // ---- Pengunduhan HLS (jalan di lingkup aplikasi; tetap hidup selama proses aplikasi hidup) ----
    private val lingkupUn = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    // kunci -> persen (0..100) untuk unduhan yang sedang berjalan
    val aktif = mutableStateMapOf<String, Int>()

    // naik tiap unduhan selesai/gagal, supaya layar yang membaca daftar ikut segar
    var versi: Int by mutableStateOf(0)

    private fun aman(s: String) = s.replace(Regex("[^A-Za-z0-9_-]"), "_")

    // kunci unduhan yang diminta dibatalkan pengguna
    private val dibatalkan: MutableSet<String> = java.util.Collections.synchronizedSet(HashSet<String>())

    fun batal(
        idJudul: String,
        nomor: Int,
        kabar: (String) -> Unit,
    ) {
        val k = kunci(idJudul, nomor)
        if (aktif.containsKey(k)) {
            dibatalkan.add(k)
            kabar("Membatalkan unduhan Episode $nomor…")
        }
    }

    // Berkas .part sisa (proses dimatikan sistem / aplikasi ditutup saat mengunduh) tidak
    // dipakai lagi dan memakan ruang. Dipanggil sekali saat aplikasi mulai.
    fun bersihkanSisa(ctx: Context) {
        try {
            if (aktif.isNotEmpty()) return
            folder(ctx.applicationContext).listFiles { f -> f.name.endsWith(".part") }?.forEach { it.delete() }
        } catch (e: Exception) {
        }
    }

    @Synchronized
    private fun tambahMeta(
        ctx: Context,
        u: Unduhan,
    ) {
        simpanMeta(ctx, daftar(ctx).filter { it.kunci != u.kunci } + u)
    }

    private fun ambilBytes(url: String): ByteArray {
        var salah: Exception? = null
        for (percobaan in 1..3) {
            var conn: HttpURLConnection? = null
            try {
                conn = URL(url).openConnection() as HttpURLConnection
                conn.connectTimeout = 12000
                conn.readTimeout = 20000
                conn.setRequestProperty("User-Agent", UA_JARINGAN)
                if (conn.responseCode !in 200..299) throw java.io.IOException("HTTP ${conn.responseCode}")
                return conn.inputStream.use { it.readBytes() }
            } catch (e: Exception) {
                salah = e
                if (percobaan < 3) {
                    try {
                        Thread.sleep(800L * percobaan)
                    } catch (x: InterruptedException) {
                    }
                }
            } finally {
                conn?.disconnect()
            }
        }
        throw salah ?: java.io.IOException("Gagal mengunduh")
    }

    private fun alamatTerhadap(
        dasar: String,
        rel: String,
    ): String = URL(URL(dasar), rel).toString()

    // Menulis semua segmen berurutan ke `tujuan`; mengembalikan ekstensi akhir ("ts" atau "mp4" bila fMP4).
    private fun unduhHls(
        url: String,
        tujuan: java.io.File,
        batasBw: Long,
        batal: () -> Boolean,
        lapor: (Int) -> Unit,
    ): String {
        var alamat = url
        var teks = ambilTeksUrl(alamat) ?: throw java.io.IOException("Playlist tidak terbaca")
        if (teks.contains("#EXT-X-STREAM-INF")) {
            val baris = teks.lines()
            if (baris.any { it.startsWith("#EXT-X-MEDIA") && it.contains("TYPE=AUDIO") && it.contains("URI=") }) {
                throw java.io.IOException("Episode ini memakai audio terpisah dan belum bisa diunduh")
            }
            // rendisi terbaik yang bitrate-nya <= batas pilihan pengguna (Hemat ~480p, Seimbang ~720p, Terbaik tanpa batas); bila tak ada, yang terendah
            var terbaik: String? = null
            var bwTerbaik = -1L
            var terendah: String? = null
            var bwTerendah = Long.MAX_VALUE
            for (i in baris.indices) {
                val b = baris[i].trim()
                if (!b.startsWith("#EXT-X-STREAM-INF")) continue
                val bw =
                    Regex("(?<![A-Z-])BANDWIDTH=(\\d+)")
                        .find(b)
                        ?.groupValues
                        ?.get(1)
                        ?.toLongOrNull() ?: continue
                var j = i + 1
                while (j < baris.size && (baris[j].isBlank() || baris[j].startsWith("#"))) j++
                if (j >= baris.size) continue
                val u = baris[j].trim()
                if (bw <= batasBw && bw > bwTerbaik) {
                    bwTerbaik = bw
                    terbaik = u
                }
                if (bw < bwTerendah) {
                    bwTerendah = bw
                    terendah = u
                }
            }
            val pilih = terbaik ?: terendah ?: throw java.io.IOException("Rendisi video tidak ditemukan")
            alamat = alamatTerhadap(alamat, pilih)
            teks = ambilTeksUrl(alamat) ?: throw java.io.IOException("Playlist video tidak terbaca")
        }
        val baris = teks.lines()
        if (baris.any { it.startsWith("#EXT-X-KEY") && !it.contains("METHOD=NONE") }) {
            throw java.io.IOException("Episode ini terenkripsi dan belum bisa diunduh")
        }
        if (teks.contains("#EXT-X-BYTERANGE")) throw java.io.IOException("Format segmen ini belum bisa diunduh")
        val peta = Regex("#EXT-X-MAP:[^\\n]*URI=\"([^\"]+)\"").find(teks)?.groupValues?.get(1)
        val segmen = baris.map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        if (segmen.isEmpty()) throw java.io.IOException("Playlist kosong")
        val semua = (if (peta != null) listOf(peta) else emptyList()) + segmen
        java.io.FileOutputStream(tujuan).buffered().use { out ->
            for ((i, rel) in semua.withIndex()) {
                if (batal()) throw java.io.IOException("Dibatalkan")
                out.write(ambilBytes(alamatTerhadap(alamat, rel)))
                lapor(((i + 1) * 100) / semua.size)
            }
        }
        return if (peta != null) "mp4" else "ts"
    }

    fun mulai(
        ctx: Context,
        j: Judul,
        idx: Int,
        kabar: (String) -> Unit,
    ) {
        val app = ctx.applicationContext
        val ep = j.episodes.getOrNull(idx) ?: return
        val k = kunci(j.id, ep.number)
        if (aktif.containsKey(k)) {
            kabar("Episode ${ep.number} sedang diunduh.")
            return
        }
        if (berkas(app, j.id, ep.number) != null) {
            kabar("Episode ${ep.number} sudah terunduh.")
            return
        }
        val sumber = ep.playlist
        if (sumber == null || !sumber.startsWith("http")) {
            kabar("Episode ini belum punya sumber untuk diunduh.")
            return
        }
        // pengguna memilih unduh hanya lewat Wi-Fi (Pengaturan)
        if (Setelan.unduhHanyaWifi(app) && !PemanasanVideo.jaringanAman(app)) {
            kabar("Unduhan hanya lewat Wi-Fi. Sambungkan ke Wi-Fi atau ubah di Pengaturan > Unduhan & data.")
            return
        }
        // jangan mulai bila ruang penyimpanan hampir habis (satu episode bisa ratusan MB)
        if (folder(app).usableSpace < 300L * 1024 * 1024) {
            kabar("Ruang penyimpanan hampir penuh. Kosongkan dulu sebelum mengunduh.")
            return
        }
        aktif[k] = 0
        dibatalkan.remove(k)
        kabar("Mengunduh Episode ${ep.number}… tetap buka aplikasi sampai selesai. Ketuk lagi untuk membatalkan.")
        lingkupUn.launch {
            val sementara = java.io.File(folder(app), aman(k) + ".part")
            var pesanAkhir: String
            try {
                val batasBw = Setelan.batasBwUnduhan(app)
                val wajibWifi = Setelan.unduhHanyaWifi(app)
                val ext =
                    unduhHls(sumber, sementara, batasBw, { dibatalkan.contains(k) }) { p ->
                        aktif[k] = p
                        // pindah ke data seluler di tengah jalan: hentikan, jangan diam-diam menghabiskan kuota
                        if (wajibWifi && !PemanasanVideo.jaringanAman(app)) throw java.io.IOException("Wi-Fi terputus")
                    }
                val akhir = java.io.File(folder(app), aman(k) + "." + ext)
                if (akhir.exists()) akhir.delete()
                if (!sementara.renameTo(akhir)) throw java.io.IOException("Gagal menyimpan berkas")
                tambahMeta(
                    app,
                    Unduhan(k, j.id, j.judul, j.poster, ep.number, idx, akhir.absolutePath, akhir.length(), System.currentTimeMillis()),
                )
                dibatalkan.remove(k)
                pesanAkhir = "Episode ${ep.number} selesai diunduh."
            } catch (e: Exception) {
                try {
                    sementara.delete()
                } catch (x: Exception) {
                }
                val sebab = (e as? java.io.IOException)?.message
                pesanAkhir =
                    if (dibatalkan.remove(k)) {
                        "Unduhan Episode ${ep.number} dibatalkan."
                    } else {
                        "Unduhan Episode ${ep.number} gagal" + (if (sebab.isNullOrBlank()) "." else ": $sebab.")
                    }
            }
            aktif.remove(k)
            withContext(Dispatchers.Main) {
                versi += 1
                kabar(pesanAkhir)
            }
        }
    }
}
