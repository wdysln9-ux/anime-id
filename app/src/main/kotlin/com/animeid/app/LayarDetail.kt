@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.content.Intent
import android.graphics.Bitmap
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

// ================= Detail =================
// Warna aksen per judul: dipakai ulang saat Detail dibuat ulang (mis. kembali dari Pemutar)
// supaya warna latar tidak beranimasi dari nol lagi.
private val cacheAksen = HashMap<String, Color>()

// Warna aksen halaman detail harus GELAP: Palette bisa mengembalikan warna dominan yang terang
// (banner bernuansa putih/salju), dan itu membuat latar gradien + bagian bawah banner
// berpendar putih saat warnanya beranimasi masuk.
internal fun gelapkanAksen(rgb: Int): Int {
    val hsl = FloatArray(3)
    androidx.core.graphics.ColorUtils
        .colorToHSL(rgb, hsl)
    hsl[1] = hsl[1].coerceAtMost(0.6f)
    hsl[2] = hsl[2].coerceAtMost(0.22f)
    return androidx.core.graphics.ColorUtils
        .HSLToColor(hsl)
}

@Composable
@UnstableApi
fun LayarDetail(
    j: Judul,
    favorit: Boolean,
    onToggleFav: () -> Unit,
    onKembali: () -> Unit,
    onPutar: (Int) -> Unit,
    // true selama berkas judul (daftar episode) sedang diambil dari jaringan
    memuatEpisode: Boolean = false,
    onCobaLagiEpisode: () -> Unit = {},
    // posisi gulir dipegang induk supaya tidak hilang saat Detail dibuang (mis. membuka Pemutar)
    statusGulir: LazyListState = rememberLazyListState(),
) {
    val ctx = LocalContext.current
    // keadaan per judul: tidak terbawa bila halaman detail berpindah ke judul lain
    var pesan by remember(j.id) { mutableStateOf<String?>(null) }
    var sinopsisPenuh by remember(j.id) { mutableStateOf(false) }
    var sinopsisTerpotong by remember(j.id) { mutableStateOf(false) }
    // pesan status hilang sendiri setelah beberapa detik
    LaunchedEffect(pesan) {
        if (pesan != null) {
            delay(3500)
            pesan = null
        }
    }
    // daftar unduhan dibaca sekali (bukan per baris episode), segar lagi tiap unduhan selesai
    val unduhanTersimpan = remember(Pengunduh.versi) { Pengunduh.daftar(ctx).map { it.kunci }.toSet() }
    // episode pertama yang punya sumber putar (lewati episode rusak)
    val idxMulai = remember(j.episodes) { j.episodes.indexOfFirst { it.playlist != null }.let { if (it < 0) 0 else it } }
    // Banner dikunci selama halaman ini terbuka. Saat berkas judul selesai dimuat, `j` diganti
    // dengan versi lengkap yang alamat banner/fokusnya bisa beda dari entri indeks; kalau
    // dipakai langsung, Gambar() mereset fade-nya (gambar hilang lalu muncul lagi) dan
    // gambar terang itu terlihat berkedip. Hanya diperbarui bila tadinya kosong.
    val bannerAsli = remember(j.id, j.banner.isBlank()) { j.banner }
    // Judul yang memang tak punya banner (setelah berkas judul selesai dimuat) memakai poster,
    // bukan placeholder berkilau selamanya. Selama masih memuat tetap kosong supaya tidak
    // berkedip dari poster ke banner.
    val bannerTampil = if (bannerAsli.isBlank() && !memuatEpisode) j.poster else bannerAsli
    val fokusTampil = remember(j.id, j.banner.isBlank()) { j.fokus }
    // Pemanasan awal: begitu halaman detail terbuka (Wi-Fi saja), playlist dan segmen pertama
    // episode yang akan diputar sudah masuk cache, jadi video mulai hampir instan saat diputar.
    LaunchedEffect(j.id, j.episodes.size, idxMulai) {
        val epMulai = j.episodes.getOrNull(idxMulai) ?: return@LaunchedEffect
        val url = epMulai.playlist ?: return@LaunchedEffect
        if (!url.startsWith("http")) return@LaunchedEffect
        if (Pengunduh.kunci(j.id, epMulai.number) in unduhanTersimpan) return@LaunchedEffect
        if (!Setelan.bolehPanaskan(ctx)) return@LaunchedEffect
        delay(800) // jangan bersaing dengan pemuatan banner
        withContext(Dispatchers.IO) { PemanasanVideo.panaskan(ctx, url) }
    }
    var pengingat by remember { mutableStateOf(bacaPengingat(ctx)) }
    val segeraTayang = j.episodes.isEmpty() && labelStatus(j.status) == "Segera Tayang"
    BackHandler { onKembali() }
    // Warna dinamis: ambil warna gelap dominan dari banner begitu gambarnya termuat
    var aksen by remember(j.id) { mutableStateOf<Color?>(cacheAksen[j.id]) }
    LaunchedEffect(bannerTampil) {
        if (bannerTampil.isBlank() || aksen != null) return@LaunchedEffect
        val hasil =
            SingletonImageLoader.get(ctx).execute(
                ImageRequest
                    .Builder(ctx)
                    .data(bannerTampil)
                    .size(400)
                    .denganHeaderAnime()
                    .build(),
            )
        val bmpMentah = (hasil as? SuccessResult)?.image?.toBitmap()
        // Palette tidak bisa membaca bitmap hardware — salin ke perangkat lunak dulu
        val bmp =
            if (bmpMentah != null && bmpMentah.config == Bitmap.Config.HARDWARE) {
                bmpMentah.copy(Bitmap.Config.ARGB_8888, false)
            } else {
                bmpMentah
            }
        if (bmp != null) {
            val rgb =
                withContext(Dispatchers.Default) {
                    try {
                        val pal =
                            androidx.palette.graphics.Palette
                                .from(bmp)
                                .maximumColorCount(16)
                                .generate()
                        (pal.darkVibrantSwatch ?: pal.darkMutedSwatch ?: pal.dominantSwatch)?.rgb
                    } catch (e: Exception) {
                        null
                    }
                }
            if (rgb != null) {
                val warna = Color(gelapkanAksen(rgb))
                aksen = warna
                cacheAksen[j.id] = warna
            }
        }
    }
    val aksenAnim by animateColorAsState(
        aksen ?: Latar,
        androidx.compose.animation.core
            .tween(700),
        label = "aksen",
    )
    Box(Modifier.fillMaxSize().background(Latar)) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(520.dp)
                .background(Brush.verticalGradient(listOf(aksenAnim.copy(alpha = 0.55f), Latar))),
        )
        LazyColumn(Modifier.fillMaxSize(), state = statusGulir) {
            item {
                Box(Modifier.fillMaxWidth().height(252.dp)) {
                    Gambar(bannerTampil, Modifier.fillMaxSize(), fokusX = fokusTampil)
                    // scrim atas: ikon status bar dan tombol tetap terbaca di atas poster terang
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .background(Brush.verticalGradient(listOf(Latar.copy(alpha = 0.7f), Color.Transparent))),
                    )
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(
                                listOf(
                                    Latar.copy(alpha = 0x59 / 255f),
                                    Color.Transparent,
                                    aksenAnim.copy(alpha = 0.283f).compositeOver(Latar),
                                ),
                                startY = 0f,
                            ),
                        ),
                    )
                    Row(Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
                        Box(
                            Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(Latar.copy(alpha = 0xB3 / 255f))
                                .clickable { onKembali() },
                            contentAlignment = Alignment.Center,
                        ) { Ikon("kembali", Modifier.size(20.dp), Teks) }
                        Spacer(Modifier.weight(1f))
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).background(Latar.copy(alpha = 0xB3 / 255f)).clickable {
                                val kirim =
                                    Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_TEXT, "Nonton ${j.judul} di Anime.id")
                                    }
                                ctx.startActivity(Intent.createChooser(kirim, "Bagikan"))
                            },
                            contentAlignment = Alignment.Center,
                        ) { Ikon("bagikan", Modifier.size(19.dp), Teks) }
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = 18.dp)) {
                    Text(j.judul, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Teks, lineHeight = 30.sp)
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Ikon("bintang", Modifier.size(16.dp), BintangW, terisi = true)
                        Spacer(Modifier.width(5.dp))
                        Text(fmtSkor(j.skor), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Teks)
                        Text(
                            "  •  ${if (j.tahun > 0) j.tahun.toString() else "–"}" +
                                (if (j.jumlahEpisode > 0) "  •  ${j.jumlahEpisode} Episode" else ""),
                            fontSize = 13.5.sp,
                            color = Redup,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Text("  •  ", fontSize = 13.5.sp, color = Redup)
                        Box(
                            Modifier
                                .clip(
                                    RoundedCornerShape(9.dp),
                                ).background(Zamrud.copy(alpha = 0.16f))
                                .padding(horizontal = 8.dp, vertical = 3.dp),
                        ) {
                            Text(labelStatus(j.status), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Zamrud)
                        }
                    }
                    if (j.genres.isNotEmpty()) {
                        Spacer(Modifier.height(14.dp))
                        // LazyRow dilebarkan ke tepi layar (keluar dari padding 18dp Column)
                        // supaya chip tidak terpotong sebelum tepi layar
                        LazyRow(
                            Modifier.layout { ukur, batas ->
                                val ekstra = 18.dp.roundToPx() * 2
                                val p = ukur.measure(batas.copy(maxWidth = batas.maxWidth + ekstra))
                                layout(batas.maxWidth, p.height) { p.place(-ekstra / 2, 0) }
                            },
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            items(j.genres, contentType = { "genre" }) { g ->
                                Box(
                                    Modifier
                                        .clip(
                                            RoundedCornerShape(16.dp),
                                        ).border(1.dp, ZamrudGelap, RoundedCornerShape(16.dp))
                                        .padding(horizontal = 13.dp, vertical = 7.dp),
                                ) { Text(g, fontSize = 12.5.sp, color = Zamrud) }
                            }
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(
                            Modifier
                                .weight(1f)
                                .shadow(8.dp, RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .background(Brush.horizontalGradient(listOf(Zamrud, ZamrudGelap)))
                                .clickable {
                                    if (segeraTayang) {
                                        pengingat = if (pengingat.contains(j.id)) pengingat - j.id else pengingat + j.id
                                        simpanPengingat(ctx, pengingat)
                                        pesan =
                                            if (pengingat.contains(j.id)) {
                                                "Pengingat dipasang — kamu akan dikabari begitu anime ini tayang."
                                            } else {
                                                "Pengingat dilepas."
                                            }
                                    } else if (j.episodes.isNotEmpty()) {
                                        onPutar(idxMulai)
                                    } else {
                                        pesan =
                                            if (memuatEpisode) {
                                                "Daftar episode masih dimuat…"
                                            } else {
                                                "Daftar episode belum tersedia. Coba lagi sebentar."
                                            }
                                    }
                                }.padding(vertical = 14.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (segeraTayang) {
                                Ikon("lonceng", Modifier.size(18.dp), DiAtasZamrud)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    if (pengingat.contains(j.id)) "Pengingat Terpasang" else "Ingatkan Saya",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DiAtasZamrud,
                                )
                            } else {
                                Ikon("putar", Modifier.size(18.dp), DiAtasZamrud, terisi = true)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Putar Episode ${j.episodes.getOrNull(idxMulai)?.number ?: 1}",
                                    fontSize = 15.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = DiAtasZamrud,
                                )
                            }
                        }
                        Spacer(Modifier.width(12.dp))
                        TombolIkonBulat("markah", aktif = favorit) { onToggleFav() }
                        Spacer(Modifier.width(10.dp))
                        TombolIkonBulat("unduhan") {
                            pesan =
                                if (j.episodes.isNotEmpty()) {
                                    "Ketuk ikon unduh di samping episode untuk mengunduhnya."
                                } else if (memuatEpisode) {
                                    "Daftar episode masih dimuat…"
                                } else {
                                    "Daftar episode belum tersedia. Coba lagi sebentar."
                                }
                        }
                    }
                    if (pesan != null) {
                        Spacer(Modifier.height(12.dp))
                        Text(pesan!!, fontSize = 12.5.sp, color = BintangW)
                    }
                    Spacer(Modifier.height(20.dp))
                    JudulBagian("Sinopsis")
                    Spacer(Modifier.height(8.dp))
                    Text(
                        j.sinopsis.ifBlank { "Belum ada sinopsis." },
                        fontSize = 13.5.sp,
                        color = Redup,
                        lineHeight = 20.sp,
                        maxLines = if (sinopsisPenuh) Int.MAX_VALUE else 4,
                        overflow = TextOverflow.Ellipsis,
                        onTextLayout = { if (!sinopsisPenuh) sinopsisTerpotong = it.hasVisualOverflow },
                    )
                    if (sinopsisTerpotong || sinopsisPenuh) {
                        Text(
                            if (sinopsisPenuh) "Tutup" else "Lihat selengkapnya",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Zamrud,
                            modifier = Modifier.clickable { sinopsisPenuh = !sinopsisPenuh }.padding(vertical = 6.dp),
                        )
                    }
                    Spacer(Modifier.height(16.dp))
                    JudulBagian("Daftar Episode")
                    Spacer(Modifier.height(6.dp))
                }
            }
            if (j.episodes.isEmpty() && memuatEpisode && !segeraTayang) {
                // kerangka berkilau: bentuk baris episode sudah terlihat selagi daftar diambil
                items(4, contentType = { "kerangka" }) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 18.dp, vertical = 5.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Kartu)
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Kerangka(Modifier.width(34.dp).height(24.dp).clip(RoundedCornerShape(8.dp)))
                        Spacer(Modifier.width(10.dp))
                        Kerangka(Modifier.width(86.dp).height(52.dp).clip(RoundedCornerShape(9.dp)))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Kerangka(Modifier.fillMaxWidth(0.5f).height(14.dp).clip(RoundedCornerShape(6.dp)))
                            Spacer(Modifier.height(8.dp))
                            Kerangka(Modifier.fillMaxWidth(0.8f).height(11.dp).clip(RoundedCornerShape(6.dp)))
                        }
                    }
                }
            } else if (j.episodes.isEmpty()) {
                item {
                    Column(Modifier.padding(horizontal = 18.dp, vertical = 6.dp)) {
                        Text(
                            when {
                                segeraTayang -> "Belum tayang. Pasang pengingat supaya tidak ketinggalan episode pertamanya."
                                memuatEpisode -> "Memuat daftar episode…"
                                else -> "Daftar episode belum tersedia. Periksa sambungan internetmu, lalu coba lagi."
                            },
                            fontSize = 13.sp,
                            color = Samar,
                        )
                        if (!segeraTayang && !memuatEpisode) {
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = onCobaLagiEpisode,
                                colors = ButtonDefaults.buttonColors(containerColor = Zamrud, contentColor = DiAtasZamrud),
                                shape = RoundedCornerShape(14.dp),
                            ) { Text("Coba Lagi", fontWeight = FontWeight.Bold) }
                        }
                    }
                }
            }
            items(j.episodes.indices.toList(), key = { it }, contentType = { "episode" }) { idx ->
                val ep = j.episodes[idx]
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 5.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Kartu)
                        .clickable { onPutar(idx) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // lebar tetap: angka berbeda lebar (E1 vs E2, E10) tak menggeser thumbnail dan teks
                    Box(
                        Modifier
                            .width(40.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Kartu2)
                            .padding(vertical = 5.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "E${ep.number}",
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = Redup,
                            maxLines = 1,
                            softWrap = false,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Box(Modifier.width(86.dp).height(52.dp).clip(RoundedCornerShape(9.dp))) {
                        Gambar(bannerTampil, Modifier.fillMaxSize(), fokusX = fokusTampil)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("Episode ${ep.number}", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Teks)
                        Spacer(Modifier.height(3.dp))
                        Text(j.judul, fontSize = 11.5.sp, color = Samar, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val persenUn = Pengunduh.aktif[Pengunduh.kunci(j.id, ep.number)]
                    val sudahUn = Pengunduh.kunci(j.id, ep.number) in unduhanTersimpan
                    Box(
                        Modifier
                            .height(36.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable {
                                // ketuk saat sedang mengunduh = batalkan
                                if (persenUn != null) {
                                    Pengunduh.batal(j.id, ep.number) { pesan = it }
                                } else {
                                    Pengunduh.mulai(ctx, j, idx) { pesan = it }
                                }
                            }.padding(horizontal = 8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (sudahUn) {
                            Ikon("centang", Modifier.size(18.dp), Zamrud)
                        } else if (persenUn != null) {
                            Text("$persenUn%", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Zamrud)
                        } else {
                            Ikon("unduhan", Modifier.size(18.dp), Redup)
                        }
                    }
                }
            }
            // ruang di bawah daftar: di atas bilah navigasi sistem (edge-to-edge)
            item { Spacer(Modifier.navigationBarsPadding().height(18.dp)) }
        }
    }
}
