@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.Player
import kotlin.math.roundToInt

// Penanda halaman putar untuk nonton jendela kecil (PiP): diisi LayarPutar
// selama halaman putar tampil, dibaca MainActivity saat pengguna meninggalkan
// aplikasi (tombol Beranda) supaya video mengecil jadi jendela melayang.
object KeadaanPip {
    // state Compose: MainActivity memantaunya untuk menyalakan/mematikan masuk-PiP otomatis
    var halamanPutarAktif by mutableStateOf(false)

    // true selama aplikasi berada di jendela kecil (PiP) sistem; dibaca Compose
    var sedangPip by mutableStateOf(false)

    // pemutar yang sedang aktif (halaman putar ATAU mini pemutar): dipakai tombol putar/jeda PiP
    var pemutar: androidx.media3.common.Player? = null

    // status putar terakhir, supaya ikon aksi PiP selalu sesuai
    var sedangMain by mutableStateOf(true)

    // area video di layar (jendela), dipakai sebagai petunjuk animasi masuk/keluar PiP
    var rect by mutableStateOf<android.graphics.Rect?>(null)

    // PiP selalu 16:9 (sama dengan kartu mini dalam aplikasi): petunjuk area dipotong
    // jadi 16:9 di tengah area video, supaya animasi sistem tidak meregang.
    fun rectPip(b: androidx.compose.ui.geometry.Rect): android.graphics.Rect {
        val l = b.width
        val t = b.height
        if (l <= 1f || t <= 1f) return android.graphics.Rect()
        val w = if (l / t > 16f / 9f) t * 16f / 9f else l
        val h = w * 9f / 16f
        val x = b.left + (l - w) / 2f
        val y = b.top + (t - h) / 2f
        return android.graphics.Rect(x.roundToInt(), y.roundToInt(), (x + w).roundToInt(), (y + h).roundToInt())
    }
}

// Putar otomatis ke episode berikutnya membuat ulang halaman putar; penanda ini
// menjaga mode layar penuh (dan kunci lanskap) tetap menyala di antara dua episode.
// Judul yang diminta dibuka dari luar (ketuk notifikasi). Diisi MainActivity,
// dibaca Aplikasi() begitu katalog siap, lalu dikosongkan.
object KeadaanBuka {
    const val EKSTRA = "buka_judul"
    var id: String? by mutableStateOf(null)
}

object KeadaanPutar {
    var penuhLanjut = false
}

// Mini pemutar (PiP dalam aplikasi): saat pengguna menekan kembali dari halaman putar,
// video tidak mati tetapi mengecil jadi kartu melayang di atas halaman mana pun.
object KeadaanMini {
    var judul: Judul? by mutableStateOf(null)
    var indeks by mutableStateOf(0)
    var jalur by mutableStateOf("")
    var posisi by mutableStateOf(0)
    var versi by mutableStateOf(0) // naik tiap sesi baru supaya pemutar mini dibuat ulang

    // sudut tempat kartu terakhir diparkir; bertahan lintas sesi mini dan rotasi
    var diKanan by mutableStateOf(true)
    var diBawah by mutableStateOf(true)

    fun siapkan(
        j: Judul,
        idx: Int,
        alamat: String,
        pos: Int,
    ) {
        indeks = idx
        jalur = alamat
        posisi = pos
        judul = j
        versi += 1
    }

    fun tutup() {
        judul = null
    }
}

// Pengait pramuat: KartuPoster memanggilnya begitu poster mulai ditekan (sebelum jari
// diangkat), Aplikasi() mengisinya. Detail + banner sudah diambil saat ketukan selesai,
// jadi halaman detail terbuka dengan episode dan gambar siap.
object PramuatDetail {
    var aksi: ((Judul) -> Unit)? = null
}
