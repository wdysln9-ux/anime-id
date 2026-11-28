@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

// ================= Jadwal Rilis =================
// Jam tayang asli diambil dari AniList (airingSchedules), 7 hari ke depan mulai hari ini,
// lalu dicocokkan dengan katalog lewat judul. Tidak ada jam karangan: bila gagal diambil,
// layar menampilkan tombol Coba Lagi.
class SlotRilis(
    val waktu: Long, // detik epoch
    val judul: String,
    val judul2: String, // judul Inggris (boleh kosong), untuk pencocokan katalog
    val episode: Int,
    val format: String,
    val sampul: String, // URL gambar sampul AniList (boleh kosong); poster cadangan bila tak cocok katalog
)

internal fun teksAmanJ(
    o: JSONObject?,
    k: String,
): String = if (o == null || o.isNull(k)) "" else o.optString(k)

internal fun awalHariLokal(offset: Int): Long {
    val c = java.util.Calendar.getInstance()
    c.set(java.util.Calendar.HOUR_OF_DAY, 0)
    c.set(java.util.Calendar.MINUTE, 0)
    c.set(java.util.Calendar.SECOND, 0)
    c.set(java.util.Calendar.MILLISECOND, 0)
    c.add(java.util.Calendar.DAY_OF_YEAR, offset)
    return c.timeInMillis
}

internal fun namaZona(): String {
    val tz = java.util.TimeZone.getDefault()
    return when (tz.id) {
        "Asia/Jakarta", "Asia/Pontianak" -> "WIB"
        "Asia/Makassar", "Asia/Ujung_Pandang" -> "WITA"
        "Asia/Jayapura" -> "WIT"
        else -> tz.getDisplayName(false, java.util.TimeZone.SHORT)
    }
}

internal fun normalJudul(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

internal fun cariKatalog(
    s: SlotRilis,
    katalog: List<Pair<String, Judul>>,
): Judul? {
    val a = normalJudul(s.judul)
    val b = normalJudul(s.judul2)
    if (a.isEmpty() && b.isEmpty()) return null
    katalog.firstOrNull { (n, _) -> n == a || (b.isNotEmpty() && n == b) }?.let { return it.second }
    return katalog
        .firstOrNull { (n, _) ->
            n.length >= 10 && (
                (a.length >= 10 && (a.contains(n) || n.contains(a))) ||
                    (b.length >= 10 && (b.contains(n) || n.contains(b)))
            )
        }?.second
}

object JadwalRilis {
    var slot: List<SlotRilis> by mutableStateOf(emptyList())
    var gagal: Boolean by mutableStateOf(false)
    var ketukAtas: Int by mutableStateOf(0)
    private var jalan = false
    private var terakhir = 0L

    suspend fun muat(paksa: Boolean = false) {
        if (jalan) return
        if (!paksa && slot.isNotEmpty() && System.currentTimeMillis() - terakhir < 30 * 60_000L) return
        jalan = true
        try {
            gagal = false
            val hasil = withContext(Dispatchers.IO) { ambil() }
            if (hasil != null) {
                slot = hasil
                terakhir = System.currentTimeMillis()
            } else if (slot.isEmpty()) {
                gagal = true
            }
        } finally {
            jalan = false
        }
    }

    private fun ambil(): List<SlotRilis>? {
        val awal = awalHariLokal(0) / 1000L
        val akhir = awalHariLokal(7) / 1000L
        val semua = ArrayList<SlotRilis>()
        var halaman = 1
        while (halaman <= 8) {
            val kueri =
                "query{Page(page:" + halaman + ",perPage:50){pageInfo{hasNextPage} " +
                    "airingSchedules(airingAt_greater:" + (awal - 1) + ",airingAt_lesser:" + akhir + ",sort:TIME){" +
                    "airingAt episode media{format countryOfOrigin isAdult title{romaji english} coverImage{large}}}}}"
            val badan = JSONObject().put("query", kueri).toString()
            var conn: HttpURLConnection? = null
            try {
                conn = URL("https://graphql.anilist.co").openConnection() as HttpURLConnection
                conn.requestMethod = "POST"
                conn.connectTimeout = 8000
                conn.readTimeout = 15000
                conn.doOutput = true
                conn.setRequestProperty("Content-Type", "application/json")
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty("User-Agent", UA_JARINGAN)
                conn.outputStream.use { it.write(badan.toByteArray()) }
                if (conn.responseCode !in 200..299) return if (halaman == 1) null else semua
                val teks = conn.inputStream.bufferedReader().readText()
                val page = JSONObject(teks).getJSONObject("data").getJSONObject("Page")
                val larik = page.getJSONArray("airingSchedules")
                for (i in 0 until larik.length()) {
                    val o = larik.getJSONObject(i)
                    val m = o.optJSONObject("media") ?: continue
                    if (m.optBoolean("isAdult")) continue
                    val negara = teksAmanJ(m, "countryOfOrigin")
                    if (negara != "JP" && negara != "CN") continue
                    val fmt = teksAmanJ(m, "format")
                    if (fmt == "MUSIC") continue
                    val t = m.optJSONObject("title")
                    val romaji = teksAmanJ(t, "romaji")
                    val inggris = teksAmanJ(t, "english")
                    val sampul = teksAmanJ(m.optJSONObject("coverImage"), "large")
                    val nama = romaji.ifBlank { inggris }
                    if (nama.isBlank()) continue
                    semua.add(
                        SlotRilis(
                            waktu = o.optLong("airingAt"),
                            judul = nama,
                            judul2 = inggris,
                            episode = o.optInt("episode"),
                            format =
                                when (fmt) {
                                    "TV", "TV_SHORT" -> "TV"
                                    "MOVIE" -> "Film"
                                    else -> fmt
                                },
                            sampul = sampul,
                        ),
                    )
                }
                if (!page.getJSONObject("pageInfo").optBoolean("hasNextPage")) break
            } catch (e: Exception) {
                return if (halaman == 1) null else semua
            } finally {
                conn?.disconnect()
            }
            halaman++
        }
        return semua
    }
}

@Composable
internal fun HariMinggu(
    label: String,
    tgl: Int,
    ada: Boolean,
    aktif: Boolean,
    modifier: Modifier,
    onKlik: () -> Unit,
) {
    val latar by animateColorAsState(if (aktif) Zamrud else Color.Transparent, label = "hari")
    Column(
        modifier
            .clip(RoundedCornerShape(20.dp))
            .background(latar)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onKlik() }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = if (aktif) DiAtasZamrud else Samar)
        Spacer(Modifier.height(2.dp))
        Text(tgl.toString(), fontSize = 17.sp, fontWeight = FontWeight.ExtraBold, color = if (aktif) DiAtasZamrud else Teks)
        Spacer(Modifier.height(4.dp))
        Box(Modifier.size(4.dp).clip(CircleShape).background(if (ada) (if (aktif) DiAtasZamrud else Zamrud) else Color.Transparent))
    }
}

// Garis vertikal garis waktu di sisi kiri; x = 24.dp sejajar dengan titik penanda jam.
internal fun Modifier.garisWaktu(dariTengah: Boolean = false): Modifier =
    drawBehind {
        val x = 24.dp.toPx()
        drawLine(
            color = Garis,
            start = Offset(x, if (dariTengah) size.height / 2f else 0f),
            end = Offset(x, size.height),
            strokeWidth = 2.dp.toPx(),
        )
    }

@Composable
internal fun PenandaJam(jam: String) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(Latar)
            .garisWaktu(dariTengah = true)
            .padding(start = 18.dp, top = 12.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(Latar)
                .border(2.dp, Zamrud, CircleShape),
        )
        Spacer(Modifier.width(10.dp))
        Text(jam, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Zamrud)
    }
}

@Composable
internal fun KartuBerikutnya(
    s: SlotRilis,
    j: Judul?,
    sekarang: Long,
    onKlik: () -> Unit,
) {
    val gambar = if (j != null) j.poster else s.sampul
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp)
            .clip(RoundedCornerShape(24.dp))
            .background(Zamrud)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onKlik() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(DiAtasZamrud).padding(horizontal = 10.dp, vertical = 3.dp)) {
                Text("Berikutnya", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Zamrud)
            }
            Spacer(Modifier.height(8.dp))
            Text(jamTayang(s.waktu), fontSize = 32.sp, fontWeight = FontWeight.ExtraBold, color = DiAtasZamrud)
            Spacer(Modifier.height(2.dp))
            Text(
                s.judul,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = DiAtasZamrud,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 19.sp,
            )
            Spacer(Modifier.height(3.dp))
            Text(
                "Episode " + s.episode + if (s.format.isNotBlank()) " · " + s.format else "",
                fontSize = 12.5.sp,
                color = DiAtasZamrud.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(6.dp))
            Text(hitungMundur(s.waktu, sekarang), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = DiAtasZamrud)
        }
        Spacer(Modifier.width(14.dp))
        Box(
            Modifier
                .width(84.dp)
                .height(118.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(Kartu)
                .border(2.dp, DiAtasZamrud, RoundedCornerShape(16.dp)),
        ) {
            if (gambar.isNotBlank()) Gambar(gambar, Modifier.fillMaxSize())
        }
    }
}

@Composable
internal fun KartuRilis(
    s: SlotRilis,
    j: Judul?,
    sekarang: Long,
    onKlik: () -> Unit,
) {
    val gambar = if (j != null) j.poster else s.sampul
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(Kartu)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onKlik() }
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(46.dp)
                .height(64.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Kartu2),
        ) {
            if (gambar.isNotBlank()) Gambar(gambar, Modifier.fillMaxSize())
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Latar.copy(alpha = 0.85f))
                    .padding(vertical = 1.dp),
                contentAlignment = Alignment.Center,
            ) { Text("EP " + s.episode, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Teks) }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                s.judul,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = Teks,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (s.format.isNotBlank()) {
                    Box(Modifier.clip(RoundedCornerShape(6.dp)).background(Garis).padding(horizontal = 6.dp, vertical = 2.dp)) {
                        Text(s.format, fontSize = 10.sp, fontWeight = FontWeight.Medium, color = Redup)
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Text(hitungMundur(s.waktu, sekarang), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Zamrud)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun LayarJadwal(onDetail: (Judul) -> Unit) {
    val lingkupJadwal = rememberCoroutineScope()
    LaunchedEffect(Unit) { JadwalRilis.muat() }
    var hari by rememberSaveable { mutableStateOf(0) }
    var hariTerakhir by rememberSaveable { mutableStateOf(0) }
    var sekarang by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(30_000L)
            sekarang = System.currentTimeMillis()
        }
    }
    val katalog = KatalogSumber.daftar
    val normKatalog = remember(katalog) { katalog.map { normalJudul(it.judul) to it } }
    val slot = JadwalRilis.slot
    val cocok = remember(slot, normKatalog) { slot.map { cariKatalog(it, normKatalog) } }
    val zona = remember { namaZona() }
    val batas = remember(sekarang / 3_600_000L) { List(8) { awalHariLokal(it) } }
    val tiapHari =
        remember(slot, batas) {
            List(7) { i -> slot.indices.filter { slot[it].waktu * 1000L >= batas[i] && slot[it].waktu * 1000L < batas[i + 1] } }
        }
    val singkat = listOf("Min", "Sen", "Sel", "Rab", "Kam", "Jum", "Sab")
    val lengkap = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
    val bulan =
        listOf(
            "Januari",
            "Februari",
            "Maret",
            "April",
            "Mei",
            "Juni",
            "Juli",
            "Agustus",
            "September",
            "Oktober",
            "November",
            "Desember",
        )
    val kalHari =
        remember(batas) {
            List(7) { i ->
                java.util.Calendar
                    .getInstance()
                    .apply { timeInMillis = batas[i] }
            }
        }

    // satu keadaan gulir: pindah hari = mulai dari atas; kembali dari detail / pindah tab = posisi tetap
    val daftar = rememberLazyListState()
    LaunchedEffect(hari) {
        if (hari != hariTerakhir) {
            hariTerakhir = hari
            daftar.scrollToItem(0)
        }
    }
    // ketuk ikon Jadwal saat sudah di halaman ini = gulir ke atas
    var ketukTerakhir by remember { mutableStateOf(JadwalRilis.ketukAtas) }
    LaunchedEffect(JadwalRilis.ketukAtas) {
        if (JadwalRilis.ketukAtas != ketukTerakhir) {
            ketukTerakhir = JadwalRilis.ketukAtas
            daftar.animateScrollToItem(0)
        }
    }
    val mengecil by remember(daftar) {
        derivedStateOf { daftar.firstVisibleItemIndex > 0 || daftar.firstVisibleItemScrollOffset > 80 }
    }
    val ukuranJudul by androidx.compose.animation.core
        .animateFloatAsState(if (mengecil) 20f else 30f, label = "judulJadwal")

    val cH = kalHari[hari]
    val tglH = cH.get(java.util.Calendar.DAY_OF_MONTH)
    val namaHari = lengkap[cH.get(java.util.Calendar.DAY_OF_WEEK) - 1] + ", " + tglH + " " + bulan[cH.get(java.util.Calendar.MONTH)]
    val tampil = tiapHari[hari]
    val akan = tampil.filter { slot[it].waktu * 1000L > sekarang }
    val utama = if (hari == 0) akan.firstOrNull() else null
    val sisa = if (hari == 0) akan.drop(if (utama != null) 1 else 0) else tampil
    val ringkas =
        when {
            slot.isEmpty() -> namaHari
            hari == 0 -> "${akan.size} akan tayang hari ini"
            else -> "${tampil.size} rilis"
        }

    Column(Modifier.fillMaxSize().background(Latar)) {
        // header menempel di atas; hanya daftar di bawahnya yang bergulir
        Column(Modifier.fillMaxWidth().background(Latar).statusBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(start = 18.dp, end = 18.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    androidx.compose.animation.AnimatedVisibility(visible = !mengecil) {
                        Text(namaHari, fontSize = 12.5.sp, color = Samar)
                    }
                    Text(
                        "Jadwal rilis",
                        fontSize = ukuranJudul.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.5).sp,
                        color = Teks,
                    )
                }
                Text(zona, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Samar)
            }
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .clip(RoundedCornerShape(26.dp))
                    .background(Kartu.copy(alpha = 0.85f))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                for (i in 0 until 7) {
                    val c = kalHari[i]
                    HariMinggu(
                        label = singkat[c.get(java.util.Calendar.DAY_OF_WEEK) - 1],
                        tgl = c.get(java.util.Calendar.DAY_OF_MONTH),
                        ada = tiapHari[i].isNotEmpty(),
                        aktif = hari == i,
                        modifier = Modifier.weight(1f),
                        onKlik = { hari = i },
                    )
                }
            }
            androidx.compose.animation.AnimatedVisibility(visible = !mengecil) {
                Text(ringkas, fontSize = 12.5.sp, color = Samar, modifier = Modifier.padding(start = 18.dp, top = 12.dp))
            }
            Spacer(Modifier.height(10.dp))
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (slot.isEmpty()) {
                KeadaanMuatAtauGagal(gagal = JadwalRilis.gagal) { lingkupJadwal.launch { JadwalRilis.muat(paksa = true) } }
            } else if (utama == null && sisa.isEmpty()) {
                Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.TopCenter) {
                    if (tampil.isNotEmpty()) {
                        KeadaanKosong("Rilis hari ini sudah selesai", "Pilih hari lain di atas untuk melihat jadwal berikutnya.")
                    } else {
                        KeadaanKosong("Belum ada rilis", "Tidak ada jadwal tayang hari ini.")
                    }
                }
            } else {
                val kelompok = sisa.groupBy { jamTayang(slot[it].waktu) }.toList()
                LazyColumn(state = daftar, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 6.dp, bottom = 132.dp)) {
                    if (utama != null) {
                        item(key = "utama") {
                            val j = cocok[utama]
                            Box(Modifier.padding(bottom = 4.dp)) {
                                KartuBerikutnya(slot[utama], j, sekarang) { if (j != null) onDetail(j) }
                            }
                        }
                    }
                    kelompok.forEach { (jam, isi) ->
                        stickyHeader(key = "jam-$jam") { PenandaJam(jam) }
                        items(isi, key = { it }, contentType = { "jadwal" }) { idx ->
                            val j = cocok[idx]
                            Box(Modifier.fillMaxWidth().garisWaktu().padding(start = 40.dp, end = 18.dp, bottom = 8.dp)) {
                                KartuRilis(slot[idx], j, sekarang) { if (j != null) onDetail(j) }
                            }
                        }
                    }
                }
                // pudar halus di bawah header, daftar tidak terpotong tajam
                Box(
                    Modifier
                        .align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(14.dp)
                        .background(Brush.verticalGradient(listOf(Latar, Color.Transparent))),
                )
            }
        }
    }
}
