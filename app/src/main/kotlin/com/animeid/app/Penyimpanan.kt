@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

// ================= Penyimpanan lokal =================
internal fun prefs(ctx: Context) = ctx.getSharedPreferences("animeid", Context.MODE_PRIVATE)

// Kunci login Google (proyek Cloud "anime-id-login"; klien Web dipakai sebagai serverClientId)
internal const val ID_KLIEN_WEB = "922679004228-j054jmvtb0gke90d8uuh35jntc9gnfg7.apps.googleusercontent.com"

data class AkunGoogle(
    val nama: String,
    val email: String,
    val foto: String,
)

internal fun bacaFavorit(ctx: Context): Set<String> = prefs(ctx).getStringSet("favorit", emptySet())?.toSet() ?: emptySet()

internal fun simpanFavorit(
    ctx: Context,
    fav: Set<String>,
) {
    prefs(ctx)
        .edit()
        .putStringSet("favorit", fav)
        .putLong("favorit_ts", System.currentTimeMillis())
        .apply()
    SinkronAkun.jadwalkan(ctx)
}

// ===== Kabar rilis baru (gaya aplikasi populer) =====
// Potret seluruh katalog (per judul: tanggal segar + jumlah episode) disimpan
// di prefs. Sesudah katalog selesai dimuat ulang (saat aplikasi dibuka/kembali
// ke depan DAN oleh PemeriksaKabarWorker tiap ±15 menit di latar, juga saat
// aplikasi tertutup), perubahan sejak potret terakhir memicu pemberitahuan setempat:
//   - judul yang BARU masuk katalog -> pemberitahuan "Judul baru rilis";
//   - judul APA PUN yang jumlah episodenya bertambah -> "Episode baru".
// Tanpa syarat favorit (perintah pengguna 2026-11-23 18:16 WIB: yang
// diberitahukan adalah judul/episode yang benar-benar baru rilis).
// Jalan pertama hanya mencatat potret — tidak ada kabar palsu.
// ===== Kotak masuk notifikasi (ikon lonceng di Beranda) =====
// Setiap kabar yang dikirim juga disimpan di sini agar tetap bisa dibaca
// setelah notifikasi sistemnya dihapus. Titik hijau di lonceng muncul hanya
// selama masih ada yang belum dibaca.
data class Kabar(
    val judul: String,
    val isi: String,
    val idJudul: String?,
    val waktu: Long,
    val dibaca: Boolean,
)

internal var versiKabar by mutableStateOf(0)

// Semua baca-ubah-tulis "kotak_notif" (dari Worker, layar, dan tombol lonceng) memakai kunci
// ini supaya kabar baru tidak hilang dan status dibaca tidak tertimpa.
private val kunciKotak = Any()

private val penangkapUtama by lazy { android.os.Handler(android.os.Looper.getMainLooper()) }

// versiKabar adalah state Compose: dinaikkan hanya dari thread utama (Worker berjalan di thread latar).
private fun naikkanVersiKabar() {
    if (android.os.Looper.myLooper() == android.os.Looper.getMainLooper()) {
        versiKabar++
    } else {
        penangkapUtama.post { versiKabar++ }
    }
}

internal fun bacaKabar(ctx: Context): List<Kabar> =
    try {
        val arr = org.json.JSONArray(prefs(ctx).getString("kotak_notif", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Kabar(o.optString("t"), o.optString("i"), o.optString("id").ifEmpty { null }, o.optLong("w"), o.optBoolean("b"))
        }
    } catch (e: Exception) {
        emptyList()
    }

internal fun tulisKabar(
    ctx: Context,
    daftar: List<Kabar>,
) {
    val arr = org.json.JSONArray()
    for (k in daftar.take(30)) {
        arr.put(
            org.json
                .JSONObject()
                .put("t", k.judul)
                .put("i", k.isi)
                .put("id", k.idJudul ?: "")
                .put("w", k.waktu)
                .put("b", k.dibaca),
        )
    }
    prefs(ctx).edit().putString("kotak_notif", arr.toString()).apply()
    naikkanVersiKabar()
}

internal fun simpanKabar(
    ctx: Context,
    judul: String,
    isi: String,
    idJudul: String?,
) {
    synchronized(kunciKotak) {
        tulisKabar(ctx, listOf(Kabar(judul, isi, idJudul, System.currentTimeMillis(), false)) + bacaKabar(ctx))
    }
}

internal fun tandaiKabarDibaca(ctx: Context) {
    synchronized(kunciKotak) {
        val d = bacaKabar(ctx)
        if (d.any { !it.dibaca }) tulisKabar(ctx, d.map { it.copy(dibaca = true) })
    }
}

internal fun waktuRelatif(w: Long): String {
    val m = (System.currentTimeMillis() - w) / 60000
    return when {
        m < 1 -> "Baru saja"
        m < 60 -> "$m menit lalu"
        m < 1440 -> "${m / 60} jam lalu"
        else -> "${m / 1440} hari lalu"
    }
}

internal const val CHANNEL_KABAR = "kabar_rilis_v2"

// Idempoten: membuat channel hanya bila belum ada, sehingga pengaturan suara/getar
// yang diubah pengguna tidak ikut ter-reset. Channel lama dibuang sekali.
internal fun siapkanChannelKabar(ctx: Context) {
    try {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        // channel lama berprioritas biasa dan prioritasnya tidak bisa dinaikkan setelah dibuat -> ganti baru
        if (nm.getNotificationChannel("kabar_episode") != null) nm.deleteNotificationChannel("kabar_episode")
        if (nm.getNotificationChannel(CHANNEL_KABAR) == null) {
            nm.createNotificationChannel(
                android.app
                    .NotificationChannel(
                        CHANNEL_KABAR,
                        "Rilis Baru",
                        android.app.NotificationManager.IMPORTANCE_HIGH,
                    ).apply { description = "Kabar judul dan episode baru di Anime.id" },
            )
        }
    } catch (e: Exception) {
        // abaikan
    }
}

// jenis: 7001 episode baru, 7002 judul baru, 7003 sudah tayang. ID notifikasi dibuat
// unik per kiriman (jenis + detik) supaya kabar yang belum dibuka tidak saling timpa.
internal fun kirimKabar(
    ctx: Context,
    jenis: Int,
    judulNotif: String,
    isi: String,
    idJudul: String? = null,
) {
    val app = ctx.applicationContext
    simpanKabar(app, judulNotif, isi, idJudul) // kotak masuk selalu terisi, walau izin notifikasi ditolak
    try {
        val nm = app.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
        siapkanChannelKabar(app)
        val idUnik = jenis * 100000 + ((System.currentTimeMillis() / 1000) % 100000).toInt()
        val niat =
            android.content
                .Intent(app, MainActivity::class.java)
                .addFlags(
                    android.content.Intent.FLAG_ACTIVITY_NEW_TASK or android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP,
                )
        if (idJudul != null) niat.putExtra(KeadaanBuka.EKSTRA, idJudul)
        val pi =
            android.app.PendingIntent.getActivity(
                app,
                idUnik,
                niat,
                android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
            )
        val notif =
            android.app.Notification
                .Builder(app, CHANNEL_KABAR)
                .setSmallIcon(R.drawable.ic_stat_kabar)
                .setColor(Zamrud.toArgb()) // Zamrud aplikasi
                .setContentTitle(judulNotif)
                .setContentText(isi)
                .setStyle(
                    android.app.Notification
                        .BigTextStyle()
                        .bigText(isi),
                ).setContentIntent(pi)
                .setAutoCancel(true)
                .build()
        nm.notify(idUnik, notif)
    } catch (e: Exception) {
        // gagal menampilkan notifikasi tidak boleh menggagalkan pemeriksaan
    }
}

// Pemeriksaan bisa datang bersamaan dari layar (LaunchedEffect) dan dari Worker:
// dikunci agar potret tidak dibaca ganda dan kabar tidak terkirim dua kali.

/** Penghitung "ketuk ikon tab yang sedang aktif" -> layar menggulir ke atas. */
internal object GulirAtas {
    var beranda: Int by androidx.compose.runtime.mutableStateOf(0)
    var favorit: Int by androidx.compose.runtime.mutableStateOf(0)
}

internal val kunciKabar = Any()

internal fun periksaKabarEpisode(ctx: Context) {
    synchronized(kunciKabar) { periksaKabarEpisodeLangsung(ctx) }
}

internal fun periksaKabarEpisodeLangsung(ctx: Context) {
    try {
        val p = prefs(ctx)
        val teksLama = p.getString("kabar_potret3", null)
        // potret lama: id -> (tanggal segar, jumlah episode)
        val lama = HashMap<String, Pair<String, Int>>()
        if (teksLama != null) {
            val o = org.json.JSONObject(teksLama)
            val kunci = o.keys()
            while (kunci.hasNext()) {
                val k = kunci.next()
                val bagian = o.optString(k).split("|")
                lama[k] = (bagian.getOrNull(0) ?: "") to (bagian.getOrNull(1)?.toIntOrNull() ?: 0)
            }
        }
        val judulBaru = ArrayList<Judul>()
        val epBaru = ArrayList<Judul>()
        // judul yang dipasangi pengingat dikabari lewat "Sudah tayang!" saja (tanpa kabar ganda)
        val pengingat = p.getStringSet("pengingat", emptySet()) ?: emptySet()
        // Potret baru = potret lama DIGABUNG katalog sekarang (jumlah episode diambil yang
        // terbesar, id yang hilang sementara tetap diingat). Katalog yang sesaat kurang
        // lengkap (mis. cermin lain) jadi tidak memicu "judul/episode baru" palsu sesudahnya.
        val oBaru = org.json.JSONObject()
        for ((id, v) in lama) oBaru.put(id, "${v.first}|${v.second}")
        for (j in KatalogSumber.daftar) {
            val dulu = lama[j.id]
            oBaru.put(j.id, "${j.segar}|${maxOf(j.jumlahTercatat, dulu?.second ?: 0)}")
            if (teksLama == null) continue
            if (dulu == null) {
                // judul "Segera Tayang" (0 episode) belum dikabari; dikabari begitu episodenya ada
                if (j.jumlahTercatat > 0) judulBaru.add(j)
            } else if (j.jumlahTercatat > dulu.second) {
                if (dulu.second == 0) {
                    // dari belum tayang jadi tayang. Bila dipasangi pengingat, dikabari lewat
                    // "Sudah tayang!" di bawah saja; bila tidak, ini judul baru rilis.
                    if (j.id !in pengingat) judulBaru.add(j)
                } else {
                    // sudah pernah tayang: episode baru (pengingat lama yang tersisa tidak menahannya)
                    epBaru.add(j)
                }
            }
        }
        if (judulBaru.isNotEmpty()) {
            val pertama = judulBaru.first()
            val isi =
                if (judulBaru.size == 1) {
                    "${rapikanJudul(pertama.judul)} — baru rilis dan sudah bisa ditonton."
                } else {
                    "${rapikanJudul(pertama.judul)} dan ${judulBaru.size - 1} judul baru lain baru saja rilis."
                }
            kirimKabar(ctx, 7002, "Judul baru rilis", isi, pertama.id)
        }
        if (epBaru.isNotEmpty()) {
            val pertama = epBaru.first()
            val isi =
                if (epBaru.size == 1) {
                    "${rapikanJudul(pertama.judul)} — episode baru sudah bisa ditonton."
                } else {
                    "${rapikanJudul(pertama.judul)} dan ${epBaru.size - 1} judul lain dapat episode baru."
                }
            kirimKabar(ctx, 7001, "Episode baru rilis", isi, pertama.id)
        }
        // Pengingat judul belum tayang: judul yang dipasangi lonceng dan kini
        // sudah punya episode -> kabari penunggunya, lalu lepas pengingatnya.
        if (pengingat.isNotEmpty() && teksLama != null) {
            val sudahAda = KatalogSumber.daftar.filter { it.id in pengingat && it.jumlahEpisode > 0 }
            // Hanya judul yang pada potret terakhir MASIH belum tayang yang dikabari. Pengingat
            // judul yang sudah lama tayang (mis. dihidupkan lagi oleh sinkron akun) dibuang diam-diam.
            val tayang = sudahAda.filter { (lama[it.id]?.second ?: 0) == 0 }
            if (tayang.isNotEmpty()) {
                val pertama = tayang.first()
                val isi =
                    if (tayang.size == 1) {
                        "${rapikanJudul(pertama.judul)} yang kamu tunggu sudah tayang — episode pertamanya sudah bisa ditonton."
                    } else {
                        "${rapikanJudul(pertama.judul)} dan ${tayang.size - 1} judul lain yang kamu tunggu sudah tayang."
                    }
                kirimKabar(ctx, 7003, "Sudah tayang!", isi, pertama.id)
            }
            if (sudahAda.isNotEmpty()) {
                // lewat simpanPengingat supaya sinkron akun ikut diperbarui
                simpanPengingat(ctx, bacaPengingat(ctx) - sudahAda.map { it.id }.toSet())
            }
        }
        // Potret disimpan PALING AKHIR, sesudah semua kabar terkirim/tersimpan di kotak masuk.
        p.edit().putString("kabar_potret3", oBaru.toString()).apply()
    } catch (e: Exception) {
        // kabar yang gagal tidak boleh mengganggu aplikasi
    }
}

// Pemeriksa latar (WorkManager): jalan tiap ±15 menit walau aplikasi tertutup, selama ada
// jaringan. Memuat katalog (ETag -> biasanya cukup 304), lalu memakai logika perbandingan yang sama.
class PemeriksaKabarWorker(
    ctx: Context,
    params: androidx.work.WorkerParameters,
) : androidx.work.CoroutineWorker(ctx, params) {
    override suspend fun doWork(): androidx.work.ListenableWorker.Result {
        val app = applicationContext
        return try {
            KonfigPabrik.berkas = java.io.File(app.filesDir, "pabrik_cache.json")
            KatalogSumber.muat()
            if (KatalogSumber.daftar.isEmpty()) {
                androidx.work.ListenableWorker.Result
                    .retry()
            } else {
                withContext(Dispatchers.IO) { periksaKabarEpisode(app) }
                androidx.work.ListenableWorker.Result
                    .success()
            }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            androidx.work.ListenableWorker.Result
                .retry()
        }
    }
}

internal fun jadwalkanPemeriksaanKabar(ctx: Context) {
    try {
        val syarat =
            androidx.work.Constraints
                .Builder()
                .setRequiredNetworkType(androidx.work.NetworkType.CONNECTED)
                .build()
        val minta =
            androidx.work
                .PeriodicWorkRequestBuilder<PemeriksaKabarWorker>(
                    15,
                    java.util.concurrent.TimeUnit.MINUTES,
                ).setConstraints(syarat)
                .build()
        androidx.work.WorkManager.getInstance(ctx.applicationContext).enqueueUniquePeriodicWork(
            "kabar_berkala",
            androidx.work.ExistingPeriodicWorkPolicy.KEEP,
            minta,
        )
    } catch (e: Exception) {
        // penjadwalan gagal: kabar tetap diperiksa saat aplikasi dibuka
    }
}

data class Progres(
    val idJudul: String,
    val indeksEpisode: Int,
    val posisi: Int,
    val durasi: Int,
    val waktu: Long = 0L,
)

internal fun bacaProgres(ctx: Context): List<Progres> {
    val set = prefs(ctx).getStringSet("lanjut", emptySet()) ?: emptySet()
    return set
        .mapNotNull { s ->
            val p = s.split("|")
            if (p.size >= 4) {
                val pos = p[2].toIntOrNull() ?: 0
                val dur = p[3].toIntOrNull() ?: 0
                if (dur > 0 && pos > 5000 && pos < dur - 3000) {
                    Progres(p[0], p[1].toIntOrNull() ?: 0, pos, dur, p.getOrNull(4)?.toLongOrNull() ?: 0L)
                } else {
                    null
                }
            } else {
                null
            }
        }.sortedByDescending { it.waktu }
}

// Posisi terakhir PER EPISODE (daftar "Lanjut Menonton" hanya mengingat satu episode per judul)
internal fun simpanPosisiEp(
    ctx: Context,
    id: String,
    idx: Int,
    pos: Int,
    dur: Int,
) {
    val kunci = "pos_${id}_$idx"
    val e = prefs(ctx).edit()
    if (dur > 0 && pos > 5000 && pos < dur - 20000) {
        e.putInt(kunci, pos)
    } else if (dur > 0) {
        e.remove(kunci)
    }
    e.apply()
    SinkronAkun.jadwalkan(ctx)
}

internal fun bacaPosisiEp(
    ctx: Context,
    id: String,
    idx: Int,
): Int = prefs(ctx).getInt("pos_${id}_$idx", 0)

internal fun simpanProgres(
    ctx: Context,
    pr: Progres,
) {
    val lama = bacaProgres(ctx).filter { it.idJudul != pr.idJudul }
    val baru = (listOf(pr.copy(waktu = System.currentTimeMillis())) + lama).take(12)
    val set = baru.map { "${it.idJudul}|${it.indeksEpisode}|${it.posisi}|${it.durasi}|${it.waktu}" }.toSet()
    prefs(ctx).edit().putStringSet("lanjut", set).apply()
    catatRiwayat(ctx, pr.idJudul)
    StatistikTonton.catat(ctx, pr.idJudul, pr.indeksEpisode, pr.posisi, pr.durasi)
}

// ===== Riwayat tontonan (semua judul yang pernah diputar, gaya aplikasi populer) =====
internal fun bacaRiwayat(ctx: Context): List<Pair<String, Long>> {
    val set = prefs(ctx).getStringSet("riwayat", emptySet()) ?: emptySet()
    return set
        .mapNotNull { s ->
            val p = s.split("|")
            if (p.size >= 2) p[0] to (p[1].toLongOrNull() ?: 0L) else null
        }.sortedByDescending { it.second }
}

// Salinan terakhir hasil baca di atas; hanya dipakai sebagai nilai awal tampilan Beranda.
internal object CacheBeranda {
    @Volatile var progres: List<Progres> = emptyList()

    @Volatile var riwayat: List<Pair<String, Long>> = emptyList()
}

internal fun tulisRiwayat(
    ctx: Context,
    daftar: List<Pair<String, Long>>,
) {
    prefs(ctx)
        .edit()
        .putStringSet("riwayat", daftar.map { "${it.first}|${it.second}" }.toSet())
        .apply()
    SinkronAkun.jadwalkan(ctx)
}

internal fun catatRiwayat(
    ctx: Context,
    id: String,
) {
    val lama = bacaRiwayat(ctx).filter { it.first != id }
    tulisRiwayat(ctx, (listOf(id to System.currentTimeMillis()) + lama).take(100))
}

internal fun hapusRiwayat(
    ctx: Context,
    id: String,
) {
    tulisRiwayat(ctx, bacaRiwayat(ctx).filter { it.first != id })
    // menghapus dari riwayat juga membersihkan sisa progres judul itu
    val p = prefs(ctx)
    val lanjutBaru = bacaProgres(ctx).filter { it.idJudul != id }
    val e = p.edit()
    e.putStringSet(
        "lanjut",
        lanjutBaru.map { "${it.idJudul}|${it.indeksEpisode}|${it.posisi}|${it.durasi}|${it.waktu}" }.toSet(),
    )
    p.all.keys
        .filter { it.startsWith("pos_${id}_") }
        .forEach { e.remove(it) }
    e.apply()
}

internal fun hapusSemuaRiwayat(ctx: Context) {
    val p = prefs(ctx)
    val e = p.edit()
    e.remove("riwayat")
    e.remove("lanjut")
    p.all.keys
        .filter { it.startsWith("pos_") }
        .forEach { e.remove(it) }
    e.apply()
    SinkronAkun.jadwalkan(ctx)
}

// ===== Pengingat judul belum tayang (lonceng "Ingatkan Saya", gaya Netflix) =====
internal fun bacaPengingat(ctx: Context): Set<String> = prefs(ctx).getStringSet("pengingat", emptySet())?.toSet() ?: emptySet()

internal fun simpanPengingat(
    ctx: Context,
    s: Set<String>,
) {
    prefs(ctx)
        .edit()
        .putStringSet("pengingat", s)
        .putLong("pengingat_ts", System.currentTimeMillis())
        .apply()
    SinkronAkun.jadwalkan(ctx)
}
