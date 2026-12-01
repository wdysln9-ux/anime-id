@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.app.Activity
import android.content.Context
import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animate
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
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

@Composable
fun LayarBeranda(
    onDetail: (Judul) -> Unit,
    onPutar: (Judul, Int) -> Unit,
    // false saat tab ini sedang dianimasikan keluar: tombol Kembali tidak boleh lagi
    // diurus oleh pencarian/halaman penuh Beranda yang sebentar lagi hilang.
    aktif: Boolean = true,
    // Tombol simpan di banner hero: ikut daftar Favorit milik aplikasi.
    favorit: Set<String> = emptySet(),
    onToggleFav: (Judul) -> Unit = {},
) {
    val ctx = LocalContext.current
    val daftar = KatalogSumber.daftar
    if (daftar.isEmpty()) {
        if (KatalogSumber.gagal) KeadaanMuatAtauGagal(gagal = true) { KatalogSumber.muatLatar() } else KerangkaBeranda()
        return
    }
    // Unggulan memakai urutan populer dari situs sumber itu sendiri.
    // Hero hanya memuat judul yang sudah bisa ditonton — judul Segera
    // Tayang (belum ada episode) tidak masuk hero.
    val unggulan = remember(daftar) { daftar.filter { it.jumlahEpisode > 0 }.take(5) }
    val idUnggulan = remember(unggulan) { unggulan.map { it.id }.toSet() }
    // "Sedang Trending" cara aplikasi populer (keputusan pengguna
    // 2026-11-23 20:32 WIB): semua judul tren tampil berurutan mengikuti
    // peringkat aslinya di indeks katalog ("sedangTren"), TERMASUK yang
    // jadi hero — nomor peringkat di kartu adalah nomor aslinya.
    val trending =
        remember(daftar, KatalogSumber.idTren) {
            KatalogSumber.idTren.mapNotNull { idt -> daftar.firstOrNull { it.id == idt } }.take(14)
        }
    // Judul yang SUDAH tayang (punya episode). Aturan pengguna 2026-11-23
    // 21:53 WIB: judul belum tayang HANYA boleh tampil di baris
    // "Segera Tayang" — tidak di baris lain, tidak di "Semua Anime",
    // tidak di baris genre halaman Cari.
    val sudahTayang = remember(daftar) { daftar.filter { it.jumlahEpisode > 0 } }
    val semua = remember(sudahTayang) { sudahTayang.sortedBy { rapikanJudul(it.judul).lowercase() } }
    // Genre asli saja untuk Jelajahi Genre di halaman Cari — data katalog penuh
    // label bukan-genre (Earth, Japan, Present, ...) yang harus disaring.
    val genreBersih =
        remember(daftar) {
            val sah =
                listOf(
                    "Action",
                    "Comedy",
                    "Drama",
                    "Fantasy",
                    "Adventure",
                    "Romance",
                    "Slice of Life",
                    "Science Fiction",
                    "Supernatural",
                    "Mystery",
                    "Horror",
                    "Psychological",
                    "Thriller",
                    "Super Power",
                    "Martial Arts",
                    "Historical",
                    "School Life",
                    "Sports",
                    "Music",
                    "Mecha",
                    "Isekai",
                )
            val hitung = daftar.flatMap { it.genres }.groupingBy { it }.eachCount()
            sah.filter { (hitung[it] ?: 0) > 0 }.sortedByDescending { hitung[it] ?: 0 }
        }
    var modeCari by rememberSaveable { mutableStateOf(false) }
    var kueri by rememberSaveable { mutableStateOf("") }
    var penuh by rememberSaveable { mutableStateOf<String?>(null) }
    // true bila halaman penuh dibuka dari halaman Pencarian (chip/baris genre): Kembali ke sana, bukan ke Beranda
    var asalCari by rememberSaveable { mutableStateOf(false) }
    // true sesaat setelah kembali ke Pencarian dari halaman penuh: papan ketik tidak dibuka lagi
    var pulihCari by remember { mutableStateOf(false) }

    fun tutupPenuh() {
        penuh = null
        if (asalCari) {
            asalCari = false
            pulihCari = true
            modeCari = true
        }
    }
    // Saringan halaman "Semua Anime" (gaya aplikasi populer): saring genre
    // + pilihan urutan. Setelan disetel ulang tiap halaman penuh berganti.
    var saringGenre by rememberSaveable { mutableStateOf<String?>(null) }
    var urutanSemua by rememberSaveable { mutableStateOf("A–Z") }
    LaunchedEffect(penuh) {
        if (penuh != "Semua Anime") {
            saringGenre = null
            urutanSemua = "A–Z"
        }
    }
    val hasilCari =
        remember(kueri, daftar) {
            if (kueri.isBlank()) {
                emptyList()
            } else {
                daftar.filter { it.judul.contains(kueri.trim(), ignoreCase = true) }.take(60)
            }
        }
    val fokusCari = remember { FocusRequester() }
    // papan ketik hanya dibuka saat pencarian baru dimulai, bukan saat kembali dari Detail
    LaunchedEffect(modeCari) {
        if (modeCari && kueri.isBlank() && !pulihCari) fokusCari.requestFocus()
        pulihCari = false
    }
    var kotakNotif by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = aktif && (penuh != null || modeCari || kotakNotif)) {
        if (kotakNotif) {
            kotakNotif = false
        } else if (penuh != null) {
            tutupPenuh()
        } else {
            modeCari = false
            kueri = ""
        }
    }
    // Baca SharedPreferences + parse di thread IO (bukan saat komposisi di thread utama).
    // Nilai awal diambil dari salinan terakhir supaya Beranda yang dibuka ulang tidak berkedip.
    var progres by remember { mutableStateOf(CacheBeranda.progres) }
    var riwayat by remember { mutableStateOf(CacheBeranda.riwayat) }
    LaunchedEffect(daftar) {
        val (p, r) = withContext(Dispatchers.IO) { bacaProgres(ctx) to bacaRiwayat(ctx) }
        CacheBeranda.progres = p
        CacheBeranda.riwayat = r
        progres = p
        riwayat = r
    }
    val lanjut =
        remember(daftar, progres) {
            progres.mapNotNull { p -> daftar.firstOrNull { it.id == p.idJudul }?.let { it to p } }
        }
    // Rekomendasi belajar dari genre tontonan terakhir (bukan acak).
    val rekomendasiFull =
        remember(daftar, lanjut) {
            val selera = lanjut.flatMap { it.first.genres }.groupingBy { it }.eachCount()
            val sudah = lanjut.map { it.first.id }.toSet()
            val kandidat = sudahTayang.filter { it.id !in idUnggulan && it.id !in sudah }
            if (selera.isEmpty()) {
                kandidat.sortedByDescending { it.skor }
            } else {
                kandidat.sortedWith(
                    compareByDescending<Judul> { j -> j.genres.sumOf { g -> selera[g] ?: 0 } }
                        .thenByDescending { it.skor },
                )
            }
        }
    // "Baru Ditambahkan" = daftar "terbaru" dari situs sumber (yang paling
    // baru diperbarui di situsnya), tanpa judul unggulan hero. Dulu bagian ini
    // memakai selisih id terhadap kunjungan sebelumnya; cara itu rusak oleh
    // pengisian katalog halaman-demi-halaman (tiap halaman dianggap "baru"
    // dan isinya berganti terus). Daftar terbaru situs memang data aslinya.
    // Tahun berjalan — penentu "benar-benar baru" untuk baris
    // "Anime Baru Rilis" (aturan pengguna 2026-11-23 20:23 WIB: anime lama
    // tidak tampil di baris rilis baru; cukup di "Semua Anime").
    val tahunIni =
        remember {
            java.text
                .SimpleDateFormat("yyyy", java.util.Locale.US)
                .format(java.util.Date())
                .toIntOrNull() ?: 0
        }
    // "Baru Ditambahkan" diurutkan dari tanggal segar paling baru (judul yang
    // dapat episode baru ikut naik lagi ke depan lewat tanggal segarnya);
    // urutan "terbaru" katalog tetap jadi penentu bila tanggalnya sama/kosong.
    // Baris ini mengikuti cara aplikasi populer (keputusan pengguna
    // 2026-11-23 20:26 WIB): patokannya tanggal masuk katalog, BUKAN tahun
    // rilis — anime lama yang baru ditambahkan tetap tampil di sini.
    val baru =
        remember(KatalogSumber.terbaru, idUnggulan) {
            KatalogSumber.terbaru
                .filter { it.id !in idUnggulan && it.jumlahEpisode > 0 }
                .sortedByDescending { it.segar }
        }
    // "Anime Baru Rilis" = hanya judul rilis tahun berjalan, diurutkan dari
    // tahun rilis paling baru (tahun sama: yang skornya lebih tinggi dulu).
    // Judul tahun lama tidak ikut — cukup tampil di "Semua Anime".
    val baruRilis =
        remember(sudahTayang, tahunIni) {
            sudahTayang
                .filter { it.tahun >= tahunIni }
                .sortedWith(compareByDescending<Judul> { it.tahun }.thenByDescending { it.skor })
        }
    // "Donghua" = hanya judul berjenis donghua dari indeks katalog.
    // Katalog belum berisi donghua -> barisnya tidak ditampilkan sama sekali
    // (tidak ada baris kosong); muncul sendiri begitu ada donghua masuk.
    val donghua =
        remember(sudahTayang) {
            sudahTayang.filter { it.jenis.equals("donghua", ignoreCase = true) }
        }
    // "Segera Tayang" = judul yang belum rilis (status NOT_YET_RELEASED).
    // Barisnya hanya tampil bila katalog memuat judul semacam itu;
    // pengingat loncengnya ada di halaman detail judul itu.
    val segeraTayang =
        remember(daftar) {
            daftar.filter { labelStatus(it.status) == "Segera Tayang" }
        }
    // Riwayat tontonan: gabungan catatan riwayat + progres yang sedang
    // berjalan, yang paling akhir ditonton di depan.
    val riwayatJudul =
        remember(daftar, riwayat, progres) {
            val gabung = LinkedHashMap<String, Long>()
            for ((id, w) in riwayat) gabung[id] = maxOf(gabung[id] ?: 0L, w)
            for (pr in progres) gabung[pr.idJudul] = maxOf(gabung[pr.idJudul] ?: 0L, pr.waktu)
            gabung.entries
                .sortedByDescending { it.value }
                .mapNotNull { (id, w) -> daftar.firstOrNull { it.id == id }?.let { j -> j to w } }
        }
    val atas = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    val barisHasilCari = remember(hasilCari) { hasilCari.chunked(3) }
    val pen = penuh
    // Daftar halaman penuh dihitung dari keadaan TERKINI (bukan salinan saat
    // tombol diketuk) — katalog yang masih terisi di latar ikut tampil.
    val daftarPen: List<Judul> =
        when (pen) {
            null -> emptyList()
            "Sedang Trending" -> trending
            "Baru Ditambahkan" -> baru
            "Rekomendasi Untukmu" -> rekomendasiFull.take(60)
            "Anime Baru Rilis" -> baruRilis
            "Donghua" -> donghua
            "Segera Tayang" -> segeraTayang
            "Riwayat Tontonan" -> emptyList()
            "Semua Anime" ->
                semua
                    .filter { saringGenre == null || saringGenre in it.genres }
                    .let { l ->
                        when (urutanSemua) {
                            "Nilai Tertinggi" -> l.sortedByDescending { it.skor }
                            "Tahun Terbaru" -> l.sortedByDescending { it.tahun }
                            "Baru Masuk" -> l.sortedByDescending { it.segar }
                            else -> l // "A–Z": daftar `semua` memang sudah urut abjad
                        }
                    }
            else -> sudahTayang.filter { x -> pen in x.genres }.sortedByDescending { x -> x.skor }
        }
    val barisDaftarPen = remember(daftarPen) { daftarPen.chunked(3) }
    val normal = !modeCari && pen == null
    // Beranda punya state gulir sendiri (posisinya utuh saat halaman penuh/pencarian dibuka);
    // halaman penuh & pencarian memakai state baru tiap dibuka, jadi mulai dari atas tanpa
    // kedip lompatan posisi (dulu scrollToItem jalan sesudah frame pertama digambar).
    val daftarBeranda = rememberLazyListState()
    val daftarLain = remember(pen, modeCari) { LazyListState() }
    val statusDaftar = if (pen != null || modeCari) daftarLain else daftarBeranda
    // ketuk ikon Beranda saat sudah di halaman ini = gulir ke atas
    val statusSaatIni by androidx.compose.runtime.rememberUpdatedState(statusDaftar)
    var ketukTerakhir by remember { mutableStateOf(GulirAtas.beranda) }
    LaunchedEffect(GulirAtas.beranda) {
        if (GulirAtas.beranda != ketukTerakhir) {
            ketukTerakhir = GulirAtas.beranda
            statusSaatIni.animateScrollToItem(0)
        }
    }
    // Fade-in 200 ms tiap berganti Beranda <-> halaman penuh/pencarian. Animatable baru dibuat
    // SINKRON saat pen/modeCari berubah (alfa 0 sejak frame pertama), kecuali komposisi awal
    // supaya tidak dobel dengan transisi tab/Detail.
    val sudahMasuk = remember { booleanArrayOf(false) }
    val alfaHalaman = remember(pen, modeCari) { Animatable(if (sudahMasuk[0]) 0f else 1f) }
    SideEffect { sudahMasuk[0] = true }
    LaunchedEffect(alfaHalaman) {
        if (alfaHalaman.value < 1f) alfaHalaman.animateTo(1f, tween(200, easing = LinearOutSlowInEasing))
    }
    val kabar = remember(versiKabar) { bacaKabar(ctx) }
    val adaBaru = kabar.any { !it.dibaca }
    // Bilah atas "masuk-lagi-langsung": sembunyi saat gulir ke bawah, langsung tampil saat gulir ke atas
    val density = LocalDensity.current
    var tinggiBilah by remember { mutableIntStateOf(with(density) { 72.dp.roundToPx() }) }
    var geserBilah by remember { mutableFloatStateOf(0f) }
    val koneksiGulir =
        remember {
            object : NestedScrollConnection {
                override fun onPreScroll(
                    available: Offset,
                    source: NestedScrollSource,
                ): Offset {
                    geserBilah = (geserBilah + available.y).coerceIn(-tinggiBilah.toFloat(), 0f)
                    return Offset.Zero
                }
            }
        }
    LaunchedEffect(normal) { geserBilah = 0f }
    LaunchedEffect(daftarBeranda) {
        // sampai di paling atas (mis. ketuk ikon Beranda) = bilah pasti tampil penuh
        snapshotFlow { daftarBeranda.canScrollBackward }.collect { if (!it) geserBilah = 0f }
    }
    LaunchedEffect(daftarBeranda) {
        // Snap: begitu gulir berhenti, bilah tidak boleh menggantung setengah jalan;
        // lebih dari separuh tersembunyi = sembunyi penuh, selain itu = tampil penuh
        snapshotFlow { daftarBeranda.isScrollInProgress }.collectLatest { sedangGulir ->
            val tinggi = tinggiBilah.toFloat()
            if (!sedangGulir && geserBilah < 0f && geserBilah > -tinggi) {
                val tujuan = if (geserBilah < -tinggi / 2f) -tinggi else 0f
                animate(geserBilah, tujuan, animationSpec = tween(150, easing = LinearOutSlowInEasing)) { nilai, _ ->
                    geserBilah = nilai
                }
            }
        }
    }

    // Cahaya zamrud lembut di pojok atas (latar bilah atas + banner)
    Column(
        Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(Zamrud.copy(alpha = 0.16f), Color.Transparent),
                    center = Offset(180f, 0f),
                    radius = 1100f,
                ),
            ),
    ) {
        // Box: menumpuk bilah atas (Anime.id, cari, lonceng) dan halaman Notifikasi di atas daftar.
        // Bilah atas sembunyi saat gulir ke bawah dan langsung tampil lagi saat gulir ke atas.
        Box(Modifier.fillMaxSize().nestedScroll(koneksiGulir)) {
            if (normal) {
                // Bilah atas melayang di atas daftar; dipotong di bawah status bar saat tersembunyi
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .zIndex(1f)
                        .fillMaxWidth()
                        .padding(top = atas)
                        .clipToBounds(),
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .onSizeChanged { if (it.height > 0) tinggiBilah = it.height }
                            .offset { IntOffset(0, geserBilah.roundToInt()) }
                            .background(Latar.copy(alpha = 0.94f)),
                    ) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, start = 18.dp, end = 18.dp, bottom = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // Wordmark polos (tanpa kapsul) supaya tidak terlihat seperti tombol
                            Row(Modifier.weight(1f)) {
                                Text(
                                    "anime",
                                    modifier = Modifier.alignByBaseline(),
                                    fontFamily = FontLogo,
                                    fontSize = 27.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    letterSpacing = (-1).sp,
                                    color = Teks,
                                )
                                Text(
                                    ".id",
                                    modifier = Modifier.alignByBaseline(),
                                    style =
                                        TextStyle(
                                            brush = Brush.horizontalGradient(listOf(ZamrudTerang, Zamrud)),
                                            fontFamily = FontLogo,
                                            fontSize = 27.sp,
                                            fontWeight = FontWeight.ExtraBold,
                                            letterSpacing = (-1).sp,
                                        ),
                                )
                            }
                            // Cari + lonceng disatukan dalam satu kapsul kaca
                            Row(
                                Modifier
                                    .clip(CircleShape)
                                    .background(Color(0x14FFFFFF))
                                    .border(
                                        1.dp,
                                        Brush.horizontalGradient(listOf(Color(0x1FFFFFFF), ZamrudTerang.copy(alpha = 0.40f))),
                                        CircleShape,
                                    ).padding(2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .clickable { modeCari = true }
                                        .semantics { contentDescription = "Cari" },
                                    contentAlignment = Alignment.Center,
                                ) { Ikon("cari", Modifier.size(22.dp), Teks) }
                                Box(Modifier.width(1.dp).height(18.dp).background(Color(0x29FFFFFF)))
                                Box(
                                    Modifier
                                        .size(44.dp)
                                        .clip(CircleShape)
                                        .clickable {
                                            kotakNotif = true
                                            tandaiKabarDibaca(ctx)
                                        }.semantics { contentDescription = if (adaBaru) "Notifikasi, ada yang baru" else "Notifikasi" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Ikon("lonceng", Modifier.size(22.dp), Teks)
                                    if (adaBaru) {
                                        Box(
                                            Modifier
                                                .align(Alignment.TopEnd)
                                                .padding(top = 10.dp, end = 10.dp)
                                                .size(9.dp)
                                                .background(Latar, CircleShape)
                                                .padding(1.5.dp)
                                                .background(ZamrudTerang, CircleShape),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            LazyColumn(
                // Normal: daftar dipotong tepat di bawah status bar.
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = alfaHalaman.value }
                    .then(if (normal) Modifier.padding(top = atas) else Modifier),
                state = statusDaftar,
                contentPadding = PaddingValues(top = if (normal) 0.dp else atas, bottom = 118.dp),
            ) {
                if (normal) {
                    // Ruang kosong setinggi bilah atas (bilahnya sendiri melayang di atas daftar)
                    item { Spacer(Modifier.height(with(density) { tinggiBilah.toDp() })) }
                }
                if (pen != null) {
                    item {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).clickable { tutupPenuh() },
                                contentAlignment = Alignment.Center,
                            ) { Ikon("kembali", Modifier.size(21.dp), Redup) }
                            Spacer(Modifier.width(6.dp))
                            Text(pen, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Teks)
                        }
                        Spacer(Modifier.height(10.dp))
                    }
                    if (pen == "Riwayat Tontonan") {
                        if (riwayatJudul.isEmpty()) {
                            item {
                                KeadaanKosong(
                                    "Belum ada riwayat",
                                    "Judul yang kamu tonton akan tercatat di sini.",
                                    Modifier.padding(vertical = 24.dp),
                                )
                            }
                        } else {
                            item {
                                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 2.dp)) {
                                    Spacer(Modifier.weight(1f))
                                    Text(
                                        "Hapus Semua",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MerahLembut,
                                        modifier =
                                            Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable {
                                                    hapusSemuaRiwayat(ctx)
                                                    riwayat = emptyList()
                                                    progres = emptyList()
                                                }.padding(horizontal = 8.dp, vertical = 4.dp),
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                            }
                            items(riwayatJudul, key = { it.first.id }, contentType = { "riwayat" }) { (j, w) ->
                                val p = progres.firstOrNull { it.idJudul == j.id }
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 5.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Kartu)
                                        .clickable { onDetail(j) }
                                        .padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.width(52.dp).aspectRatio(0.70f).clip(RoundedCornerShape(9.dp))) {
                                        Gambar(j.poster, Modifier.fillMaxSize())
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            rapikanJudul(j.judul),
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Teks,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Spacer(Modifier.height(2.dp))
                                        val tgl =
                                            java.text
                                                .SimpleDateFormat(
                                                    "d MMM yyyy",
                                                    java.util.Locale("id", "ID"),
                                                ).format(java.util.Date(w))
                                        Text(
                                            if (p != null) "Episode ${p.indeksEpisode + 1} • $tgl" else tgl,
                                            fontSize = 12.sp,
                                            color = Redup,
                                        )
                                    }
                                    Box(
                                        Modifier.size(36.dp).clip(CircleShape).clickable {
                                            hapusRiwayat(ctx, j.id)
                                            riwayat = bacaRiwayat(ctx)
                                            progres = bacaProgres(ctx)
                                        },
                                        contentAlignment = Alignment.Center,
                                    ) { Ikon("sampah", Modifier.size(17.dp), Redup) }
                                }
                            }
                        }
                    }
                    if (pen == "Semua Anime") {
                        item {
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(listOf("Semua Genre") + genreBersih, key = { it }, contentType = { "chipGenre" }) { g ->
                                    val aktif = (g == "Semua Genre" && saringGenre == null) || g == saringGenre
                                    Text(
                                        g,
                                        modifier =
                                            Modifier
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(if (aktif) Zamrud else Kartu)
                                                .border(1.dp, if (aktif) Zamrud else Garis, RoundedCornerShape(20.dp))
                                                .clickable { saringGenre = if (g == "Semua Genre") null else g }
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (aktif) DiAtasZamrud else Teks,
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(
                                    listOf("A–Z", "Nilai Tertinggi", "Tahun Terbaru", "Baru Masuk"),
                                    key = { it },
                                    contentType = { "chipUrutan" },
                                ) { u ->
                                    val aktif = u == urutanSemua
                                    Text(
                                        u,
                                        modifier =
                                            Modifier
                                                .clip(RoundedCornerShape(20.dp))
                                                .background(if (aktif) Zamrud else Kartu)
                                                .border(1.dp, if (aktif) Zamrud else Garis, RoundedCornerShape(20.dp))
                                                .clickable { urutanSemua = u }
                                                .padding(horizontal = 14.dp, vertical = 8.dp),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = if (aktif) DiAtasZamrud else Teks,
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                        }
                    }
                    items(barisDaftarPen, key = { baris -> baris.first().id }, contentType = { "barisPoster" }) { baris ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            baris.forEach { j ->
                                KartuPoster(j, onKlik = { onDetail(j) }, modifier = Modifier.weight(1f))
                            }
                            repeat(3 - baris.size) { Spacer(Modifier.weight(1f)) }
                        }
                        Spacer(Modifier.height(14.dp))
                    }
                    if (pen == "Semua Anime" && KatalogSumber.mengisi) {
                        item {
                            Text(
                                "Masih memuat katalog… ${daftarPen.size} judul sejauh ini",
                                fontSize = 12.5.sp,
                                color = Samar,
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
                                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                            )
                        }
                    }
                }
                if (modeCari) {
                    item {
                        val bentukCari = RoundedCornerShape(22.dp)
                        Row(
                            Modifier.fillMaxWidth().padding(start = 8.dp, end = 18.dp, top = 2.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                Modifier.size(40.dp).clip(CircleShape).clickable {
                                    modeCari = false
                                    kueri = ""
                                },
                                contentAlignment = Alignment.Center,
                            ) { Ikon("kembali", Modifier.size(21.dp), Redup) }
                            Row(
                                Modifier
                                    .weight(1f)
                                    .height(42.dp)
                                    .clip(bentukCari)
                                    .background(Kartu)
                                    .border(1.dp, if (kueri.isNotEmpty()) Zamrud.copy(alpha = 0.55f) else Garis, bentukCari)
                                    .padding(start = 14.dp, end = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Ikon("cari", Modifier.size(18.dp), if (kueri.isNotEmpty()) Zamrud else Samar)
                                Spacer(Modifier.width(9.dp))
                                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                                    if (kueri.isEmpty()) Text("Cari anime\u2026", fontSize = 14.sp, color = Samar)
                                    BasicTextField(
                                        value = kueri,
                                        onValueChange = { kueri = it },
                                        singleLine = true,
                                        textStyle = TextStyle(color = Teks, fontSize = 14.sp),
                                        cursorBrush = SolidColor(Zamrud),
                                        modifier = Modifier.fillMaxWidth().focusRequester(fokusCari),
                                    )
                                }
                                if (kueri.isNotEmpty()) {
                                    Box(
                                        Modifier.size(32.dp).clip(CircleShape).clickable { kueri = "" },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        // tombol hapus: ikon "tambah" diputar 45 derajat
                                        Ikon("tambah", Modifier.size(18.dp).graphicsLayer { rotationZ = 45f }, Redup)
                                    }
                                }
                            }
                        }
                    }
                    if (kueri.isBlank()) {
                        // chip genre ringkas tepat di bawah kolom cari
                        item {
                            Spacer(Modifier.height(10.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                items(listOf("Donghua") + genreBersih, key = { it }, contentType = { "chipGenre" }) { g ->
                                    Text(
                                        g,
                                        modifier =
                                            Modifier
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(Zamrud.copy(alpha = 0.10f))
                                                .border(1.dp, Zamrud.copy(alpha = 0.28f), RoundedCornerShape(16.dp))
                                                .clickable {
                                                    asalCari = true
                                                    penuh = g
                                                    modeCari = false
                                                    kueri = ""
                                                }.padding(horizontal = 14.dp, vertical = 7.dp),
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = Teks,
                                    )
                                }
                            }
                        }
                        // Pencarian Populer: kisi 2 kolom ringkas, 8 judul berperingkat
                        if (trending.isNotEmpty()) {
                            item {
                                Spacer(Modifier.height(16.dp))
                                JudulBagian("Pencarian Populer", Modifier.padding(horizontal = 18.dp))
                                Spacer(Modifier.height(10.dp))
                            }
                            val bentukTile = RoundedCornerShape(14.dp)
                            items(
                                trending
                                    .take(8)
                                    .withIndex()
                                    .toList()
                                    .chunked(2),
                                key = { it.first().value.id },
                                contentType = { "trendingTile" },
                            ) { pasang ->
                                Row(
                                    Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    pasang.forEach { (i, j) ->
                                        Row(
                                            Modifier
                                                .weight(1f)
                                                .height(66.dp)
                                                .clip(bentukTile)
                                                .background(Kartu)
                                                .clickable { onDetail(j) }
                                                .padding(6.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Box(Modifier.width(40.dp).fillMaxHeight().clip(RoundedCornerShape(9.dp))) {
                                                Gambar(j.poster, Modifier.fillMaxSize())
                                                Text(
                                                    "${i + 1}",
                                                    modifier =
                                                        Modifier
                                                            .align(Alignment.TopStart)
                                                            .clip(RoundedCornerShape(bottomEnd = 8.dp))
                                                            .background(Zamrud)
                                                            .padding(horizontal = 6.dp, vertical = 1.dp),
                                                    fontSize = 10.5.sp,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    color = DiAtasZamrud,
                                                )
                                            }
                                            Spacer(Modifier.width(9.dp))
                                            Column(Modifier.weight(1f)) {
                                                Text(
                                                    rapikanJudul(j.judul),
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Teks,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis,
                                                    lineHeight = 15.sp,
                                                )
                                                Spacer(Modifier.height(3.dp))
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    if (j.skor > 0.0) {
                                                        Ikon("bintang", Modifier.size(10.dp), BintangW, terisi = true)
                                                        Spacer(Modifier.width(3.dp))
                                                        Text(fmtSkor(j.skor), fontSize = 11.sp, color = Redup)
                                                        Text("  \u2022  ", fontSize = 11.sp, color = Samar)
                                                    }
                                                    Text(tipeJudul(j), fontSize = 11.sp, color = Redup, maxLines = 1)
                                                }
                                            }
                                        }
                                    }
                                    repeat(2 - pasang.size) { Spacer(Modifier.weight(1f)) }
                                }
                                Spacer(Modifier.height(10.dp))
                            }
                        }
                        // Baris poster per genre (gaya aplikasi populer) — ditempatkan di
                        // halaman pencarian atas perintah pengguna 2026-11-23, bukan di beranda.
                        items(genreBersih.take(4), key = { "baris-$it" }, contentType = { "barisGenre" }) { g ->
                            Column {
                                Spacer(Modifier.height(18.dp))
                                JudulBagian(
                                    g,
                                    Modifier.padding(horizontal = 18.dp),
                                    onLihatSemua = {
                                        asalCari = true
                                        penuh = g
                                        modeCari = false
                                        kueri = ""
                                    },
                                )
                                Spacer(Modifier.height(12.dp))
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 18.dp),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    val isiGenre =
                                        sudahTayang
                                            .filter { g in it.genres }
                                            .sortedByDescending { it.skor }
                                            .take(10)
                                    items(isiGenre, key = { it.id }, contentType = { "posterGenre" }) { j ->
                                        KartuPoster(j, onKlik = { onDetail(j) }, modifier = Modifier.width(104.dp))
                                    }
                                }
                            }
                        }
                    } else if (hasilCari.isEmpty()) {
                        item {
                            KeadaanKosong(
                                "Tidak ada hasil",
                                "Tidak ada judul yang cocok dengan \u201C$kueri\u201D.",
                                Modifier.padding(vertical = 24.dp),
                            )
                        }
                    } else {
                        item {
                            Spacer(Modifier.height(8.dp))
                            JudulBagian("Hasil (${hasilCari.size})", Modifier.padding(horizontal = 18.dp))
                            Spacer(Modifier.height(12.dp))
                        }
                        items(barisHasilCari, key = { baris -> baris.first().id }, contentType = { "barisHasil" }) { baris ->
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                baris.forEach { j ->
                                    KartuPoster(j, onKlik = { onDetail(j) }, modifier = Modifier.weight(1f))
                                }
                                repeat(3 - baris.size) { Spacer(Modifier.weight(1f)) }
                            }
                            Spacer(Modifier.height(14.dp))
                        }
                    }
                }
                if (normal && unggulan.isNotEmpty()) {
                    item {
                        val n = unggulan.size
                        val pager =
                            androidx.compose.foundation.pager
                                .rememberPagerState(pageCount = { n })
                        // Efek dimulai ulang tiap halaman berhenti di posisi baru (termasuk setelah
                        // pengguna menggeser sendiri), jadi hitungan 5,5 dtk selalu dari awal.
                        LaunchedEffect(n, pager.settledPage) {
                            if (n > 1) {
                                while (true) {
                                    delay(5500)
                                    // jangan menimpa geseran jari
                                    while (pager.isScrollInProgress) delay(150)
                                    try {
                                        pager.animateScrollToPage((pager.currentPage + 1) % n)
                                    } catch (e: kotlinx.coroutines.CancellationException) {
                                        // diambil alih jari: lanjut hanya bila efek ini sendiri masih aktif
                                        if (coroutineContext[kotlinx.coroutines.Job]?.isActive != true) throw e
                                    }
                                }
                            }
                        }
                        // Kartu poster portrait (2:3) di tengah; poster kiri-kanan mengintip.
                        val lebarLayar = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp
                        val lebarKartu = (lebarLayar * 0.68f).coerceIn(220.dp, 300.dp)
                        val tinggiKartu = lebarKartu * 1.5f
                        androidx.compose.foundation.pager.HorizontalPager(
                            state = pager,
                            modifier = Modifier.fillMaxWidth(),
                            contentPadding = PaddingValues(horizontal = (lebarLayar - lebarKartu) / 2),
                            pageSize =
                                androidx.compose.foundation.pager.PageSize
                                    .Fixed(lebarKartu),
                            pageSpacing = 12.dp,
                        ) { halaman ->
                            val u = unggulan[halaman]
                            val meta =
                                listOfNotNull(
                                    u.genres
                                        .take(2)
                                        .joinToString(", ")
                                        .ifBlank { null },
                                    if (u.tahun > 0) "${u.tahun}" else null,
                                    if (u.film) "Film" else "${u.jumlahEpisode} episode",
                                ).joinToString(" \u2022 ")
                            val kaca = Latar.copy(alpha = 0x66 / 255f)
                            val garisKaca = Color(0x29FFFFFF)
                            val disimpan = favorit.contains(u.id)
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(tinggiKartu)
                                    .graphicsLayer {
                                        val o =
                                            kotlin.math
                                                .abs(
                                                    (pager.currentPage - halaman) + pager.currentPageOffsetFraction,
                                                ).coerceIn(0f, 1f)
                                        val sk = 1f - 0.08f * o
                                        scaleX = sk
                                        scaleY = sk
                                        alpha = 1f - 0.55f * o
                                    }.clip(RoundedCornerShape(30.dp))
                                    .border(1.dp, Color(0x1FFFFFFF), RoundedCornerShape(30.dp))
                                    .clickable { onDetail(u) },
                            ) {
                                Gambar(
                                    u.poster.ifBlank { u.banner },
                                    Modifier.fillMaxSize(),
                                    fokusX = if (u.poster.isBlank()) u.fokus else 0f,
                                )
                                Box(
                                    Modifier.fillMaxSize().background(
                                        Brush.verticalGradient(
                                            0.0f to Latar.copy(alpha = 0x4D / 255f),
                                            0.2f to Color.Transparent,
                                            0.5f to Latar.copy(alpha = 0x40 / 255f),
                                            0.72f to Latar.copy(alpha = 0xB0 / 255f),
                                            1.0f to Latar.copy(alpha = 0xF2 / 255f),
                                        ),
                                    ),
                                )
                                // Label "Unggulan" (kiri atas)
                                Row(
                                    Modifier
                                        .align(Alignment.TopStart)
                                        .padding(16.dp)
                                        .clip(CircleShape)
                                        .background(kaca)
                                        .border(1.dp, garisKaca, CircleShape)
                                        .padding(horizontal = 11.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Box(Modifier.size(7.dp).background(Zamrud, CircleShape))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Unggulan", fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Teks)
                                }
                                // Skor (kanan atas), hanya bila datanya ada
                                if (u.skor > 0.0) {
                                    Row(
                                        Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(16.dp)
                                            .clip(CircleShape)
                                            .background(kaca)
                                            .border(1.dp, garisKaca, CircleShape)
                                            .padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Ikon("bintang", Modifier.size(13.dp), BintangW, terisi = true)
                                        Spacer(Modifier.width(4.dp))
                                        Text(fmtSkor(u.skor), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Teks)
                                    }
                                }
                                Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp)) {
                                    Text(
                                        rapikanJudul(u.judul),
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        letterSpacing = (-0.7).sp,
                                        color = Teks,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        lineHeight = 29.sp,
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        meta,
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Teks.copy(alpha = 0.85f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Spacer(Modifier.height(14.dp))
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Row(
                                            Modifier
                                                .weight(1f)
                                                .shadow(10.dp, RoundedCornerShape(22.dp), ambientColor = Zamrud, spotColor = Zamrud)
                                                .clip(RoundedCornerShape(22.dp))
                                                .background(Brush.horizontalGradient(listOf(ZamrudTerang, Zamrud, ZamrudGelap)))
                                                .clickable { onPutar(u, 0) }
                                                .height(46.dp),
                                            horizontalArrangement = Arrangement.Center,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Ikon("putar", Modifier.size(18.dp), DiAtasZamrud, terisi = true)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Putar", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = DiAtasZamrud)
                                        }
                                        Spacer(Modifier.width(10.dp))
                                        // Simpan ke Favorit
                                        Box(
                                            Modifier
                                                .size(46.dp)
                                                .clip(CircleShape)
                                                .background(kaca)
                                                .border(1.dp, garisKaca, CircleShape)
                                                .clickable { onToggleFav(u) }
                                                .semantics {
                                                    contentDescription =
                                                        if (disimpan) "Hapus dari favorit" else "Simpan ke favorit"
                                                },
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Ikon("markah", Modifier.size(22.dp), if (disimpan) Zamrud else Teks, terisi = disimpan)
                                        }
                                    }
                                }
                            }
                        }
                        if (n > 1) {
                            Spacer(Modifier.height(12.dp))
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                for (i in 0 until n) {
                                    val lebar by androidx.compose.animation.core.animateDpAsState(
                                        if (pager.currentPage == i) 22.dp else 6.dp,
                                        label = "titik",
                                    )
                                    Box(
                                        Modifier
                                            .padding(horizontal = 2.5.dp)
                                            .height(6.dp)
                                            .width(lebar)
                                            .clip(CircleShape)
                                            .background(if (pager.currentPage == i) Zamrud else Color(0x38FFFFFF)),
                                    )
                                }
                            }
                        }
                    }
                }
                if (normal && lanjut.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(24.dp))
                        JudulBagian(
                            "Lanjut Menonton",
                            Modifier.padding(horizontal = 18.dp),
                            onLihatSemua = { penuh = "Riwayat Tontonan" },
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    items(lanjut.take(3), key = { it.first.id }, contentType = { "lanjut" }) { (j, p) ->
                        val ep = j.episodes.getOrNull(p.indeksEpisode)
                        val frac = if (p.durasi > 0) p.posisi.toFloat() / p.durasi else 0f
                        val persen = if (p.durasi > 0) (p.posisi * 100 / p.durasi) else 0
                        val sisaMenit = ((p.durasi - p.posisi) / 60000).coerceAtLeast(0)
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 5.dp)
                                .clip(RoundedCornerShape(18.dp))
                                .background(Kartu)
                                .clickable { onPutar(j, p.indeksEpisode) }
                                .padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(Modifier.width(128.dp).height(76.dp).clip(RoundedCornerShape(12.dp))) {
                                Gambar(j.banner, Modifier.fillMaxSize(), fokusX = j.fokus)
                                Box(Modifier.fillMaxSize().background(Latar.copy(alpha = 0x40 / 255f)))
                                Box(
                                    Modifier
                                        .align(Alignment.Center)
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(Latar.copy(alpha = 0xB3 / 255f)),
                                    contentAlignment = Alignment.Center,
                                ) { Ikon("putar", Modifier.size(16.dp), Teks, terisi = true) }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    rapikanJudul(j.judul),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = Teks,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Spacer(Modifier.height(3.dp))
                                Text(
                                    "Episode ${ep?.number ?: (p.indeksEpisode + 1)} \u2022 " +
                                        if (sisaMenit >= 1) "sisa $sisaMenit menit" else "hampir selesai",
                                    fontSize = 12.sp,
                                    color = Redup,
                                )
                                Spacer(Modifier.height(9.dp))
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        Modifier
                                            .weight(1f)
                                            .height(5.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(Garis),
                                    ) {
                                        Box(
                                            Modifier
                                                .fillMaxWidth(
                                                    frac.coerceIn(0f, 1f),
                                                ).height(5.dp)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(Zamrud),
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Text("$persen%", fontSize = 12.sp, color = Zamrud, fontWeight = FontWeight.SemiBold)
                                }
                            }
                        }
                    }
                }
                // "Segera Tayang" duduk tepat di atas "Sedang Trending"
                // (perintah pengguna 2026-11-23 21:16 WIB).
                if (normal && segeraTayang.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(26.dp))
                        JudulBagian(
                            "Segera Tayang",
                            Modifier.padding(horizontal = 18.dp),
                            onLihatSemua = {
                                penuh = "Segera Tayang"
                            },
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(segeraTayang.take(14), key = { it.id }, contentType = { "segera" }) { j ->
                                KartuPoster(j, onKlik = { onDetail(j) }, modifier = Modifier.width(118.dp))
                            }
                        }
                    }
                }
                if (normal && trending.isNotEmpty()) {
                    item {
                        Spacer(Modifier.height(26.dp))
                        JudulBagian(
                            "Sedang Trending",
                            Modifier.padding(horizontal = 18.dp),
                            onLihatSemua = {
                                penuh = "Sedang Trending"
                            },
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            itemsIndexed(trending, key = { _, j -> j.id }, contentType = { _, _ -> "trending" }) { idx, j ->
                                KartuPoster(
                                    j,
                                    onKlik = { onDetail(j) },
                                    modifier = Modifier.width(118.dp),
                                    peringkat = idx + 1,
                                    urutan = idx,
                                )
                            }
                        }
                    }
                    if (baru.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(26.dp))
                            JudulBagian(
                                "Baru Ditambahkan",
                                Modifier.padding(horizontal = 18.dp),
                                onLihatSemua = {
                                    penuh = "Baru Ditambahkan"
                                },
                            )
                            Spacer(Modifier.height(12.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(baru.take(14), key = { _, j -> j.id }, contentType = { _, _ -> "baru" }) { idx, j ->
                                    KartuPoster(
                                        j,
                                        onKlik = { onDetail(j) },
                                        modifier = Modifier.width(118.dp),
                                        lencana = if (masihSegar(j)) "BARU" else null,
                                        urutan = idx,
                                    )
                                }
                            }
                        }
                    }
                    if (rekomendasiFull.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(26.dp))
                            JudulBagian(
                                "Rekomendasi Untukmu",
                                Modifier.padding(horizontal = 18.dp),
                                onLihatSemua = {
                                    penuh = "Rekomendasi Untukmu"
                                },
                            )
                            Spacer(Modifier.height(12.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                itemsIndexed(rekomendasiFull.take(14), key = {
                                    _,
                                    j,
                                    ->
                                    j.id
                                }, contentType = { _, _ -> "rekomendasi" }) { idx, j ->
                                    KartuPoster(j, onKlik = { onDetail(j) }, modifier = Modifier.width(118.dp), urutan = idx)
                                }
                            }
                        }
                    }
                    if (baruRilis.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(26.dp))
                            JudulBagian(
                                "Anime Baru Rilis",
                                Modifier.padding(horizontal = 18.dp),
                                onLihatSemua = {
                                    penuh = "Anime Baru Rilis"
                                },
                            )
                            Spacer(Modifier.height(12.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(baruRilis.take(14), key = { it.id }, contentType = { "baruRilis" }) { j ->
                                    KartuPoster(j, onKlik = { onDetail(j) }, modifier = Modifier.width(118.dp))
                                }
                            }
                        }
                    }
                    if (donghua.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(26.dp))
                            JudulBagian(
                                "Donghua",
                                Modifier.padding(horizontal = 18.dp),
                                onLihatSemua = {
                                    penuh = "Donghua"
                                },
                            )
                            Spacer(Modifier.height(12.dp))
                            LazyRow(
                                contentPadding = PaddingValues(horizontal = 18.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                items(donghua.take(14), key = { it.id }, contentType = { "donghua" }) { j ->
                                    KartuPoster(j, onKlik = { onDetail(j) }, modifier = Modifier.width(118.dp))
                                }
                            }
                        }
                    }
                    item {
                        Spacer(Modifier.height(26.dp))
                        JudulBagian(
                            "Semua Anime",
                            Modifier.padding(horizontal = 18.dp),
                            onLihatSemua = {
                                penuh = "Semua Anime"
                            },
                        )
                        Spacer(Modifier.height(12.dp))
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 18.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            items(semua.take(20), key = { it.id }, contentType = { "semua" }) { j ->
                                KartuPoster(j, onKlik = { onDetail(j) }, modifier = Modifier.width(118.dp))
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                    }
                }
            }
            if (kotakNotif) {
                // izin/pengaturan notifikasi dicek tiap halaman dibuka dan tiap kembali dari Pengaturan
                var notifAktif by remember { mutableStateOf(true) }
                DisposableEffect(Unit) {
                    fun cek() {
                        notifAktif = izinNotifAktif(ctx)
                    }
                    cek()
                    val pemilik = (ctx as? android.app.Activity) as? androidx.lifecycle.LifecycleOwner
                    val pengamat =
                        androidx.lifecycle.LifecycleEventObserver { _, kejadian ->
                            if (kejadian == androidx.lifecycle.Lifecycle.Event.ON_RESUME) cek()
                        }
                    pemilik?.lifecycle?.addObserver(pengamat)
                    onDispose { pemilik?.lifecycle?.removeObserver(pengamat) }
                }
                Column(
                    Modifier
                        .fillMaxSize()
                        .zIndex(2f)
                        .background(Latar)
                        .statusBarsPadding(),
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier.size(40.dp).clip(CircleShape).clickable { kotakNotif = false },
                            contentAlignment = Alignment.Center,
                        ) { Ikon("kembali", Modifier.size(21.dp), Redup) }
                        Spacer(Modifier.width(6.dp))
                        Text("Notifikasi", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Teks)
                    }
                    if (!notifAktif) {
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp, vertical = 6.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(Kartu)
                                .clickable {
                                    try {
                                        ctx.startActivity(
                                            Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                                .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName),
                                        )
                                    } catch (e: Exception) {
                                    }
                                }.padding(14.dp),
                        ) {
                            Text("Notifikasi dimatikan", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Teks)
                            Spacer(Modifier.height(3.dp))
                            Text(
                                "Kabar episode baru tidak akan muncul di bilah notifikasi. Ketuk untuk mengaktifkannya.",
                                fontSize = 13.sp,
                                color = Redup,
                            )
                        }
                    }
                    if (kabar.isEmpty()) {
                        KeadaanKosong(
                            "Belum ada notifikasi",
                            "Kabar judul dan episode baru akan muncul di sini.",
                            Modifier.padding(vertical = 40.dp),
                        )
                    } else {
                        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 118.dp)) {
                            items(kabar.size, contentType = { "kabar" }) { n ->
                                val k = kabar[n]
                                Column(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 18.dp, vertical = 5.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(Kartu)
                                        .clickable {
                                            val j = k.idJudul?.let { id -> daftar.firstOrNull { it.id == id } }
                                            if (j != null) {
                                                kotakNotif = false
                                                onDetail(j)
                                            }
                                        }.padding(14.dp),
                                ) {
                                    Text(k.judul, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Teks)
                                    Spacer(Modifier.height(3.dp))
                                    Text(k.isi, fontSize = 13.sp, color = Redup)
                                    Spacer(Modifier.height(6.dp))
                                    Text(waktuRelatif(k.waktu), fontSize = 11.5.sp, color = Samar)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
