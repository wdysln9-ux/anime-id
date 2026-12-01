package com.animeid.app

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ================= Halaman Notifikasi (kotak masuk kabar rilis) =================
// Dibuka dari lonceng di Beranda. Setiap kabar tampil sebagai kartu dengan poster judulnya,
// dikelompokkan per hari. Kabar yang belum dibaca saat halaman dibuka diberi tanda aksen.

private class KabarTampil(
    val jenis: String,
    val judul: String,
    val ringkas: String,
)

private fun awalHari(t: Long): Long =
    java.util.Calendar
        .getInstance()
        .apply {
            timeInMillis = t
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis

private fun namaGrup(w: Long): String {
    val selisih = Math.round((awalHari(System.currentTimeMillis()) - awalHari(w)) / 86_400_000.0).toInt()
    return when {
        selisih <= 0 -> "Hari ini"
        selisih == 1 -> "Kemarin"
        selisih <= 7 -> "7 hari terakhir"
        else -> "Lebih lama"
    }
}

private fun kapital(s: String): String = s.trim().replaceFirstChar { it.uppercase() }

// Memecah kalimat kabar ("Judul — episode baru sudah bisa ditonton.") jadi judul + keterangan,
// supaya judul anime jadi baris utama dan keterangannya baris kedua.
private fun uraiKabar(
    k: Kabar,
    j: Judul?,
): KabarTampil {
    val jenis =
        when {
            k.judul.startsWith("Judul baru", ignoreCase = true) -> "Judul baru"
            k.judul.startsWith("Episode baru", ignoreCase = true) -> "Episode baru"
            else -> k.judul.trimEnd('!', '.')
        }
    val isi = k.isi
    // "Judul A dan 2 judul lain dapat episode baru." -> baris utama "Judul A", keterangan
    // "+2 judul lain dapat episode baru." (dicek lebih dulu: kalau tidak, keterangannya berawalan "Dan").
    val lain = Regex(" dan (\\d+) judul (?:baru )?lain").find(isi)
    if (lain != null) {
        val depan = isi.substring(0, lain.range.first)
        val jumlah = lain.groupValues[1]
        val belakang = isi.substring(lain.range.last + 1)
        return KabarTampil(jenis, depan, "+$jumlah judul lain$belakang")
    }
    val namaKatalog = j?.let { rapikanJudul(it.judul) }
    if (namaKatalog != null && isi.startsWith(namaKatalog)) {
        val sisa =
            isi
                .removePrefix(namaKatalog)
                .trim()
                .removePrefix("—")
                .trim()
        return KabarTampil(jenis, namaKatalog, if (sisa.isEmpty()) isi else kapital(sisa))
    }
    val pisah = isi.indexOf(" — ")
    if (pisah > 0) return KabarTampil(jenis, isi.substring(0, pisah), kapital(isi.substring(pisah + 3)))
    return KabarTampil(jenis, k.judul, isi)
}

@Composable
fun HalamanNotifikasi(
    kabar: List<Kabar>,
    belumDibaca: Set<Long>,
    daftar: List<Judul>,
    onKembali: () -> Unit,
    onBuka: (Judul) -> Unit,
    modifier: Modifier = Modifier,
) {
    val ctx = LocalContext.current
    // izin/pengaturan notifikasi dicek tiap halaman dibuka dan tiap kembali dari Pengaturan
    var notifAktif by remember { mutableStateOf(true) }
    DisposableEffect(Unit) {
        fun cek() {
            notifAktif = izinNotifAktif(ctx)
        }
        cek()
        val pemilik = ctx.cariPemilikSiklus()
        val pengamat =
            androidx.lifecycle.LifecycleEventObserver { _, kejadian ->
                if (kejadian == androidx.lifecycle.Lifecycle.Event.ON_RESUME) cek()
            }
        pemilik?.lifecycle?.addObserver(pengamat)
        onDispose { pemilik?.lifecycle?.removeObserver(pengamat) }
    }
    val indeks = remember(daftar) { daftar.associateBy { it.id } }
    // Key tiap kartu dibuat dari isinya (bukan indeks) supaya tidak bergeser saat kabar baru masuk
    // di atas; sufiks #n menjamin keunikan bila dua kabar identik.
    val grup =
        remember(kabar) {
            val hitung = HashMap<String, Int>()
            kabar
                .map { k ->
                    val dasar = "kabar-${k.waktu}-${k.judul}-${k.idJudul.orEmpty()}"
                    val n = (hitung[dasar] ?: 0) + 1
                    hitung[dasar] = n
                    (if (n == 1) dasar else "$dasar#$n") to k
                }.groupBy { namaGrup(it.second.waktu) }
                .toList()
        }

    Column(
        modifier
            .fillMaxSize()
            // Halaman ini menimpa Beranda: tanpa pengait pointer, ketukan di area kosongnya
            // tembus ke poster Beranda di bawahnya. Hanya mendaftar sebagai sasaran sentuhan
            // (tidak meng-consume), jadi kartu dan gulir tetap bekerja.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent()
                }
            }.background(Latar)
            .background(
                Brush.radialGradient(
                    colors = listOf(Zamrud.copy(alpha = 0.14f), Color.Transparent),
                    center = Offset(160f, 0f),
                    radius = 1000f,
                ),
            ).statusBarsPadding(),
    ) {
        // Tombol kembali tetap di atas; judul besar ikut bergulir
        Box(
            Modifier
                .padding(start = 18.dp, top = 8.dp)
                .size(44.dp)
                .clip(CircleShape)
                .background(Color(0x14FFFFFF))
                .border(1.dp, Color(0x1FFFFFFF), CircleShape)
                .clickable { onKembali() }
                .semantics { contentDescription = "Kembali" },
            contentAlignment = Alignment.Center,
        ) { Ikon("kembali", Modifier.size(21.dp), Teks) }

        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 118.dp)) {
            item(key = "judul") {
                Column(Modifier.padding(start = 22.dp, end = 22.dp, top = 18.dp, bottom = 14.dp)) {
                    Text(
                        "Notifikasi",
                        fontSize = 32.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-1).sp,
                        color = Teks,
                    )
                    if (kabar.isNotEmpty()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            if (belumDibaca.isEmpty()) "Semua sudah dibaca" else "${belumDibaca.size} belum dibaca",
                            fontSize = 14.sp,
                            color = if (belumDibaca.isEmpty()) Samar else ZamrudTerang,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            if (!notifAktif) {
                item(key = "izin") {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(22.dp))
                            .background(Zamrud.copy(alpha = 0.10f))
                            .border(1.dp, Zamrud.copy(alpha = 0.28f), RoundedCornerShape(22.dp))
                            .clickable {
                                try {
                                    ctx.startActivity(
                                        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName),
                                    )
                                } catch (e: Exception) {
                                    // abaikan
                                }
                            }.padding(start = 16.dp, top = 14.dp, bottom = 14.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("Notifikasi dimatikan", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Teks)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Episode baru tidak akan muncul di bilah notifikasi HP.",
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = Redup,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(
                            "Aktifkan",
                            modifier =
                                Modifier
                                    .clip(CircleShape)
                                    .background(Zamrud)
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            color = DiAtasZamrud,
                        )
                    }
                }
            }
            if (kabar.isEmpty()) {
                item(key = "kosong") {
                    Column(
                        Modifier.fillMaxWidth().padding(top = 72.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Box(
                            Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(Kartu)
                                .border(1.dp, Garis, CircleShape),
                            contentAlignment = Alignment.Center,
                        ) { Ikon("lonceng", Modifier.size(30.dp), Samar) }
                        Spacer(Modifier.height(18.dp))
                        KeadaanKosong(
                            "Belum ada notifikasi",
                            "Judul dan episode baru akan muncul di sini begitu rilis.",
                        )
                    }
                }
            } else {
                var urutan = 0
                for ((nama, isiGrup) in grup) {
                    item(key = "grup-$nama") {
                        Text(
                            nama,
                            modifier = Modifier.padding(start = 22.dp, end = 22.dp, top = 14.dp, bottom = 6.dp),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Redup,
                        )
                    }
                    for ((kunciItem, k) in isiGrup) {
                        val ke = urutan++
                        item(key = kunciItem, contentType = "kabar") {
                            val j = k.idJudul?.let { indeks[it] }
                            KartuKabar(
                                k = k,
                                j = j,
                                baru = k.waktu in belumDibaca,
                                urutan = ke,
                                kunciAnim = kunciItem,
                                onKlik = { if (j != null) onBuka(j) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun KartuKabar(
    k: Kabar,
    j: Judul?,
    baru: Boolean,
    urutan: Int,
    kunciAnim: String,
    onKlik: () -> Unit,
) {
    val tampil = remember(k, j) { uraiKabar(k, j) }
    val bentuk = RoundedCornerShape(22.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .munculBertahap(kunciAnim, urutan)
            .padding(horizontal = 18.dp, vertical = 5.dp)
            .clip(bentuk)
            .background(if (baru) Kartu2 else Kartu)
            .border(1.dp, if (baru) Zamrud.copy(alpha = 0.38f) else Color(0x0FFFFFFF), bentuk)
            .clickable(enabled = j != null) { onKlik() }
            .padding(12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        // Poster judulnya; bila judul sudah tidak ada di katalog, tampil kotak ikon
        Box(
            Modifier
                .width(62.dp)
                .aspectRatio(0.70f)
                .clip(RoundedCornerShape(14.dp))
                .background(Kartu2),
            contentAlignment = Alignment.Center,
        ) {
            if (j != null) {
                Gambar(j.poster, Modifier.fillMaxSize())
            } else {
                Ikon("lonceng", Modifier.size(22.dp), Samar)
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    tampil.jenis,
                    modifier =
                        Modifier
                            .clip(CircleShape)
                            .background(Zamrud.copy(alpha = 0.16f))
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Bold,
                    color = ZamrudTerang,
                )
                Spacer(Modifier.weight(1f))
                if (baru) {
                    Box(Modifier.padding(end = 8.dp).size(8.dp).background(ZamrudTerang, CircleShape))
                }
                Text(waktuRelatif(k.waktu), fontSize = 12.sp, color = Samar)
            }
            Spacer(Modifier.height(8.dp))
            Text(
                tampil.judul,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Bold,
                color = Teks,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                tampil.ringkas,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = Redup,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
            )
        }
    }
}
