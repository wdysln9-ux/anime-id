package com.animeid.app

import android.content.Context
import java.util.Calendar
import java.util.Locale

// Statistik tontonan untuk kartu di layar Akun. Semua disimpan lokal di SharedPreferences:
// - waktu menonton per hari (ms), 14 hari terakhir saja
// - episode yang dianggap ditonton (diputar sampai 70%), tanpa batas waktu
data class RingkasanStatistik(
    val perHari: List<Long>, // 7 hari terakhir, paling lama di depan, hari ini di belakang
    val labelHari: List<String>,
    val msMinggu: Long,
    val msMingguLalu: Long,
    val episode: Int,
) {
    // Perubahan dibanding 7 hari sebelumnya (persen); null bila minggu lalu belum ada data
    val perubahanPersen: Int?
        get() =
            if (msMingguLalu > 0L) {
                Math.round((msMinggu - msMingguLalu) * 100.0 / msMingguLalu).toInt()
            } else {
                null
            }
}

object StatistikTonton {
    private const val BERKAS = "animeid"
    private const val KUNCI_HARI = "stat_hari"
    private const val KUNCI_EPISODE = "stat_episode"
    private const val SIMPAN_HARI = 14
    private const val AMBANG_TAMAT = 70 // persen durasi
    private const val LONCATAN_MAKS_MS = 30_000

    private val inisialHari = listOf("M", "S", "S", "R", "K", "J", "S") // Minggu .. Sabtu

    // Posisi terakhir yang dicatat untuk episode yang sedang diputar (hanya di memori)
    private var kunciAktif: String? = null
    private var posisiAktif = 0

    private fun sp(ctx: Context) = ctx.applicationContext.getSharedPreferences(BERKAS, Context.MODE_PRIVATE)

    private fun kodeHari(selisihHari: Int): String {
        val c = Calendar.getInstance()
        c.add(Calendar.DAY_OF_YEAR, -selisihHari)
        return String.format(
            Locale.US,
            "%04d%02d%02d",
            c.get(Calendar.YEAR),
            c.get(Calendar.MONTH) + 1,
            c.get(Calendar.DAY_OF_MONTH),
        )
    }

    private fun bacaHari(ctx: Context): MutableMap<String, Long> {
        val hasil = HashMap<String, Long>()
        val teks = sp(ctx).getString(KUNCI_HARI, "") ?: ""
        teks.split(';').forEach { s ->
            val p = s.split('=')
            if (p.size == 2) {
                val ms = p[1].toLongOrNull()
                if (ms != null) hasil[p[0]] = ms
            }
        }
        return hasil
    }

    private fun tulisHari(
        ctx: Context,
        data: Map<String, Long>,
    ) {
        val dipakai = (0 until SIMPAN_HARI).map { kodeHari(it) }.toSet()
        val teks =
            data
                .filterKeys { it in dipakai }
                .entries
                .joinToString(";") { it.key + "=" + it.value }
        sp(ctx).edit().putString(KUNCI_HARI, teks).apply()
    }

    // Dipanggil tiap progres pemutar disimpan (berkala + saat keluar). Waktu dihitung dari
    // selisih posisi antar catatan pada episode yang sama; loncatan (geser bilah) tidak dihitung.
    @Synchronized
    fun catat(
        ctx: Context,
        idJudul: String,
        indeks: Int,
        posisi: Int,
        durasi: Int,
    ) {
        if (durasi <= 0) return
        try {
            val kunci = "$idJudul|$indeks"
            if (kunci == kunciAktif) {
                val selisih = posisi - posisiAktif
                if (selisih in 1..LONCATAN_MAKS_MS) {
                    val data = bacaHari(ctx)
                    val hariIni = kodeHari(0)
                    data[hariIni] = (data[hariIni] ?: 0L) + selisih
                    tulisHari(ctx, data)
                }
            }
            kunciAktif = kunci
            posisiAktif = posisi
            if (posisi.toLong() * 100 >= durasi.toLong() * AMBANG_TAMAT) {
                val lama = sp(ctx).getStringSet(KUNCI_EPISODE, emptySet()) ?: emptySet()
                if (kunci !in lama) {
                    val baru = HashSet(lama)
                    baru.add(kunci)
                    sp(ctx).edit().putStringSet(KUNCI_EPISODE, baru).apply()
                }
            }
        } catch (e: Exception) {
            // statistik tidak boleh mengganggu pemutaran
        }
    }

    fun ringkasan(ctx: Context): RingkasanStatistik {
        val data = bacaHari(ctx)
        val perHari = (6 downTo 0).map { data[kodeHari(it)] ?: 0L }
        val lalu = (13 downTo 7).sumOf { data[kodeHari(it)] ?: 0L }
        val label =
            (6 downTo 0).map {
                val c = Calendar.getInstance()
                c.add(Calendar.DAY_OF_YEAR, -it)
                inisialHari[c.get(Calendar.DAY_OF_WEEK) - 1]
            }
        val jumlahEpisode = (sp(ctx).getStringSet(KUNCI_EPISODE, emptySet()) ?: emptySet()).size
        return RingkasanStatistik(perHari, label, perHari.sum(), lalu, jumlahEpisode)
    }

    // 12,5 jam / 45 menit: angka dan satuannya dipisah supaya bisa ditata berbeda
    fun fmtDurasi(ms: Long): Pair<String, String> {
        val menit = ms / 60_000L
        return if (menit < 60) {
            menit.toString() to "menit"
        } else {
            String.format(Locale.US, "%.1f", menit / 60.0).replace('.', ',') to "jam"
        }
    }
}
