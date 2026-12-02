@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class Nav(
    val putar: Pair<Judul, Int>?,
    val detail: Judul?,
)

internal fun Nav.jenis() =
    if (putar != null) {
        2
    } else if (detail != null) {
        1
    } else {
        0
    }

// ================= Akar aplikasi =================
@Composable
@UnstableApi
fun Aplikasi() {
    val ctx = LocalContext.current
    LaunchedEffect(Unit) {
        KonfigPabrik.berkas = java.io.File(ctx.applicationContext.filesDir, "pabrik_cache.json")
        KatalogSumber.muat()
    }
    // Kabar episode baru: tiap daftar katalog selesai dimuat atau diperbarui,
    // bandingkan jumlah episode seluruh judul dengan potret terakhir.
    // (Saat aplikasi tertutup, PemeriksaKabarWorker yang melakukan hal yang sama.)
    LaunchedEffect(KatalogSumber.daftar) {
        if (KatalogSumber.siap && KatalogSumber.daftar.isNotEmpty()) {
            withContext(Dispatchers.IO) { periksaKabarEpisode(ctx) }
        }
    }
    // Pramuat ke cache disk: banner hero + poster baris pertama diunduh begitu
    // daftar tersedia, jadi saat digulir/ditampilkan sudah ada di disk.
    LaunchedEffect(KatalogSumber.daftar) {
        val d = KatalogSumber.daftar
        if (d.isEmpty()) return@LaunchedEffect
        val muatan =
            d.filter { it.jumlahEpisode > 0 }.take(5).map { it.banner } +
                KatalogSumber.terbaru.take(12).map { it.poster }
        val pemuat = SingletonImageLoader.get(ctx)
        for (u in muatan) {
            if (u.isBlank()) continue
            pemuat.enqueue(
                ImageRequest
                    .Builder(ctx)
                    .data(u)
                    .denganHeaderAnime()
                    .build(),
            )
        }
    }
    // Pembaruan instan: daftar sumber diperiksa ulang tiap aplikasi kembali ke
    // depan (termasuk saat baru dibuka), BUKAN berkala 5 menit. Pemeriksaan
    // memakai ETag, jadi bila tidak ada perubahan cukup jawaban 304 tanpa unduh.
    // muat() sendiri menolak jalan ganda dan hanya menukar daftar bila berhasil.
    val lingkupSegar = rememberCoroutineScope()
    DisposableEffect(Unit) {
        val pemilik = ctx.cariPemilikSiklus()
        val pengamat =
            androidx.lifecycle.LifecycleEventObserver { _, kejadian ->
                if (kejadian == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    lingkupSegar.launch { KatalogSumber.muat() }
                }
            }
        pemilik?.lifecycle?.addObserver(pengamat)
        onDispose { pemilik?.lifecycle?.removeObserver(pengamat) }
    }
    var tab by rememberSaveable { mutableStateOf(0) }
    var halamanAkunBuka by remember { mutableStateOf(false) }
    var pencarianBuka by remember { mutableStateOf(false) }
    val penyimpanTab = rememberSaveableStateHolder()
    // posisi gulir Detail per judul: bertahan saat Detail dibuang demi Pemutar, dibuang saat Detail ditutup
    val gulirDetail = remember { HashMap<String, LazyListState>() }
    // Detail/pemutar disimpan sebagai id (objek Judul tidak bisa disimpan) supaya
    // pulih bila sistem mematikan proses saat aplikasi di latar.
    var detailId by rememberSaveable { mutableStateOf<String?>(null) }
    var putarId by rememberSaveable { mutableStateOf<String?>(null) }
    var putarIdx by rememberSaveable { mutableStateOf(0) }
    var pulih by remember { mutableStateOf(detailId == null && putarId == null) }
    var detail by remember { mutableStateOf<Judul?>(null) }
    var memuatEp by remember { mutableStateOf(false) }
    var putar by remember { mutableStateOf<Pair<Judul, Int>?>(null) }
    val lingkupAplikasi = rememberCoroutineScope()
    // bersihkan sisa berkas unduhan yang tidak selesai (.part) dari sesi sebelumnya
    LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Pengunduh.bersihkanSisa(ctx) } }
    var favorit by remember { mutableStateOf(bacaFavorit(ctx)) }
    var akun by remember {
        mutableStateOf(
            prefs(ctx).getString("akun_email", null)?.let { email ->
                AkunGoogle(
                    prefs(ctx).getString("akun_nama", "") ?: "",
                    email,
                    prefs(ctx).getString("akun_foto", "") ?: "",
                )
            },
        )
    }

    // Sinkron akun: tiap keadaan masuk berubah (termasuk pulih dari
    // penyimpanan saat aplikasi dibuka), gabung paket Firestore ke lokal
    // lalu segarkan keadaan favorit yang tampil.
    LaunchedEffect(akun) {
        if (akun != null) SinkronAkun.muatGabung(ctx) { favorit = bacaFavorit(ctx) }
    }

    val haptik = androidx.compose.ui.platform.LocalHapticFeedback.current
    val haze = remember { HazeState() }
    val hemat = rememberModeHemat()

    fun toggleFav(j: Judul) {
        haptik.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
        favorit = if (favorit.contains(j.id)) favorit - j.id else favorit + j.id
        simpanFavorit(ctx, favorit)
    }

    // Buka detail: halaman langsung terbuka dari data indeks, lalu daftar
    // episode diisi dari berkas judul di etalase pabrik (alamat putar HLS).
    // Bila berkas judul gagal diambil, halaman tetap tampil dengan data
    // indeks apa adanya.
    val tokenNav = remember { intArrayOf(0) }
    val sedangPramuat = remember { HashSet<String>() }
    androidx.compose.runtime.DisposableEffect(Unit) {
        PramuatDetail.aksi = aksi@{ j ->
            // Hemat data di data seluler: tanpa pramuat
            if (Setelan.hematAktif(ctx)) return@aksi
            if (j.banner.isNotBlank()) {
                SingletonImageLoader.get(ctx).enqueue(
                    ImageRequest
                        .Builder(ctx)
                        .data(j.banner)
                        .denganHeaderAnime()
                        .build(),
                )
            }
            if (j.episodes.isEmpty() && sedangPramuat.add(j.id)) {
                lingkupAplikasi.launch {
                    try {
                        KatalogSumber.muatDetail(j)
                    } finally {
                        sedangPramuat.remove(j.id)
                    }
                }
            }
        }
        onDispose { PramuatDetail.aksi = null }
    }

    fun bukaDetail(j0: Judul) {
        // bila pramuat sudah selesai, pakai versi katalog yang sudah memuat episode
        val j =
            (KatalogSumber.daftar + KatalogSumber.terbaru)
                .firstOrNull { it.id == j0.id && it.episodes.isNotEmpty() } ?: j0
        tokenNav[0]++
        pulih = true
        detail = j
        if (j.episodes.isEmpty()) {
            memuatEp = true
            lingkupAplikasi.launch {
                val lengkap = KatalogSumber.muatDetail(j)
                if (lengkap != null && detail?.id == j.id) {
                    detail = lengkap
                }
                // hanya permintaan terakhir yang boleh mematikan penanda muat
                if (detail?.id == j.id || detail == null) memuatEp = false
            }
        } else {
            memuatEp = false
        }
    }

    // Putar dari Beranda ("Lanjut Menonton", tombol Putar hero): entri indeks
    // belum membawa daftar episode, jadi muat berkas judulnya dulu. Bila gagal
    // diambil, buka halaman detail supaya pengguna tidak melihat layar kosong.
    fun mulaiPutar(
        j: Judul,
        idx: Int,
    ) {
        val token = ++tokenNav[0]
        pulih = true
        if (j.episodes.isNotEmpty()) {
            putar = j to idx
        } else {
            lingkupAplikasi.launch {
                val lengkap = KatalogSumber.muatDetail(j)
                // pengguna sudah pindah halaman selama memuat -> jangan paksa buka pemutar/detail
                if (tokenNav[0] != token) return@launch
                if (lengkap != null && lengkap.episodes.isNotEmpty()) {
                    putar = lengkap to idx
                } else {
                    bukaDetail(j)
                }
            }
        }
    }

    // Tujuan dari notifikasi: tunggu katalog siap, lalu buka Detail judulnya.
    LaunchedEffect(KeadaanBuka.id, KatalogSumber.daftar, KatalogSumber.terbaru) {
        val tujuan = KeadaanBuka.id
        if (tujuan != null && KatalogSumber.daftar.isNotEmpty()) {
            val j = (KatalogSumber.daftar + KatalogSumber.terbaru).firstOrNull { it.id == tujuan }
            KeadaanBuka.id = null
            if (j != null) {
                putar = null
                tab = 0
                bukaDetail(j)
            }
        }
    }
    LaunchedEffect(detail, pulih) { if (pulih) detailId = detail?.id }
    LaunchedEffect(putar, pulih) {
        if (pulih) {
            putarId = putar?.first?.id
            putarIdx = putar?.second ?: 0
        }
    }
    LaunchedEffect(KatalogSumber.daftar, KatalogSumber.terbaru) {
        if (!pulih && KatalogSumber.daftar.isNotEmpty()) {
            val semuaJudul = KatalogSumber.daftar + KatalogSumber.terbaru
            val dj = detailId?.let { id -> semuaJudul.firstOrNull { it.id == id } }
            val pj = putarId?.let { id -> semuaJudul.firstOrNull { it.id == id } }
            if (dj != null) bukaDetail(dj)
            if (pj != null) mulaiPutar(pj, putarIdx)
            pulih = true
        }
    }

    // Membuka pemutar penuh (dari mana pun) menutup mini pemutar; videonya pindah ke halaman penuh.
    LaunchedEffect(putar) { if (putar != null) KeadaanMini.tutup() }

    Box(Modifier.fillMaxSize().background(Latar)) {
        AnimatedContent(
            targetState = Nav(putar, detail),
            contentKey = { it.jenis() },
            transitionSpec = {
                val dari = initialState.jenis()
                val ke = targetState.jenis()
                if (ke == 2 || dari == 2) {
                    // Detail <-> Pemutar: pemutar membesar halus dari tengah / menyusut kembali.
                    if (ke == 2) {
                        ContentTransform(
                            targetContentEnter =
                                fadeIn(tween(300, easing = LinearOutSlowInEasing)) +
                                    scaleIn(initialScale = 0.94f, animationSpec = tween(360, easing = FastOutSlowInEasing)),
                            initialContentExit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                            targetContentZIndex = 1f,
                        )
                    } else {
                        ContentTransform(
                            targetContentEnter = fadeIn(tween(300, delayMillis = 60, easing = LinearOutSlowInEasing)),
                            initialContentExit =
                                fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                                    scaleOut(targetScale = 0.94f, animationSpec = tween(280, easing = FastOutSlowInEasing)),
                            targetContentZIndex = -1f,
                        )
                    }
                } else if (ke > dari) {
                    // Beranda -> Detail: tanpa geser. Detail muncul memudar sambil
                    // membesar tipis, Beranda memudar di bawahnya.
                    ContentTransform(
                        targetContentEnter =
                            fadeIn(tween(280, easing = LinearOutSlowInEasing)) +
                                scaleIn(initialScale = 0.96f, animationSpec = tween(320, easing = FastOutSlowInEasing)),
                        initialContentExit = fadeOut(tween(200, easing = FastOutSlowInEasing)),
                        targetContentZIndex = 1f,
                    )
                } else {
                    // Detail -> Beranda: kebalikannya; Detail memudar dan menyusut tipis.
                    ContentTransform(
                        targetContentEnter = fadeIn(tween(260, easing = LinearOutSlowInEasing)),
                        initialContentExit =
                            fadeOut(tween(220, easing = FastOutSlowInEasing)) +
                                scaleOut(targetScale = 0.96f, animationSpec = tween(260, easing = FastOutSlowInEasing)),
                        targetContentZIndex = -1f,
                    )
                }
            },
            label = "navigasi",
        ) { n ->
            val p = n.putar
            val d = n.detail
            Box(Modifier.fillMaxSize().background(Latar)) {
                // Selama transisi berjalan, halaman yang masuk maupun yang keluar tidak boleh diketuk
                // (mencegah ketukan ganda membuka detail lain di tengah animasi), dan halaman yang
                // sedang keluar ditandai supaya bisa menghentikan pemutar/penahan layar lebih dulu.
                val sibukNav = transition.isRunning
                val keluarNav = transition.targetState == EnterExitState.PostExit
                when {
                    p != null -> {
                        androidx.compose.runtime.key(p.first.id, p.second) {
                            LayarPutar(
                                j = p.first,
                                indeksEp = p.second,
                                favorit = favorit.contains(p.first.id),
                                akun = akun,
                                onToggleFav = { toggleFav(p.first) },
                                onKembali = { putar = null },
                                onPutarEp = { idx -> putar = p.first to idx },
                                keluar = keluarNav,
                            )
                        }
                    }
                    d != null -> {
                        val statusGulirDetail = remember(d.id) { gulirDetail.getOrPut(d.id) { LazyListState() } }
                        LayarDetail(
                            j = d,
                            statusGulir = statusGulirDetail,
                            favorit = favorit.contains(d.id),
                            onToggleFav = { toggleFav(d) },
                            onKembali = {
                                tokenNav[0]++
                                gulirDetail.remove(d.id)
                                detail = null
                            },
                            onPutar = { idx -> putar = d to idx },
                            memuatEpisode = memuatEp,
                            onCobaLagiEpisode = { bukaDetail(d) },
                        )
                    }
                    else -> {
                        // isi tab memenuhi layar; kapsul navbar melayang di atasnya dengan scrim pemudar
                        // Gaya aplikasi populer: kembali dari tab lain menuju Beranda dulu, baru keluar
                        // Tetap aktif selama transisi (ditelan saja): bila dimatikan, Kembali yang
                        // ditekan di tengah animasi jatuh ke bawaan sistem dan menutup aplikasi.
                        BackHandler(enabled = tab != 0) { if (!sibukNav) tab = 0 }
                        Box(Modifier.fillMaxSize()) {
                            Box(Modifier.fillMaxSize().then(if (hemat) Modifier else Modifier.hazeSource(haze))) {
                                // tiap tab menyimpan state-nya (posisi gulir, halaman penuh, pencarian)
                                // sehingga kembali dari Detail mendarat di tempat yang sama
                                AnimatedContent(
                                    targetState = tab,
                                    transitionSpec = {
                                        // pudar silang saja, tanpa geser
                                        fadeIn(tween(200, delayMillis = 40, easing = LinearOutSlowInEasing)) togetherWith
                                            fadeOut(tween(120, easing = FastOutSlowInEasing))
                                    },
                                    label = "tab",
                                ) { tabSasaran ->
                                    Box(Modifier.fillMaxSize().background(Latar)) {
                                        // tab yang sedang keluar tidak boleh menerima ketukan
                                        val tabKeluar = transition.targetState == EnterExitState.PostExit
                                        penyimpanTab.SaveableStateProvider(tabSasaran) {
                                            when (tabSasaran) {
                                                0 ->
                                                    LayarBeranda(
                                                        onDetail = { bukaDetail(it) },
                                                        onPutar = { j, i -> mulaiPutar(j, i) },
                                                        aktif = !tabKeluar,
                                                        favorit = favorit,
                                                        onToggleFav = { toggleFav(it) },
                                                        onPencarianBuka = { pencarianBuka = it },
                                                    )
                                                1 ->
                                                    LayarJadwal(
                                                        onDetail = { bukaDetail(it) },
                                                    )
                                                2 ->
                                                    LayarFavorit(favorit = favorit, onDetail = {
                                                        bukaDetail(
                                                            it,
                                                        )
                                                    }, onHapus = { toggleFav(it) }, onJelajah = {
                                                        tab =
                                                            0
                                                    })
                                                3 -> LayarUnduhan(onPutar = { j, i -> mulaiPutar(j, i) })
                                                else ->
                                                    LayarAkun(
                                                        akun = akun,
                                                        onHalamanBuka = { halamanAkunBuka = it },
                                                        onMasukBerhasil = { a ->
                                                            akun = a
                                                            prefs(ctx)
                                                                .edit()
                                                                .putString("akun_nama", a.nama)
                                                                .putString("akun_email", a.email)
                                                                .putString("akun_foto", a.foto)
                                                                .remove("masuk")
                                                                .apply()
                                                        },
                                                        onKeluar = {
                                                            akun = null
                                                            SinkronAkun.keluarFirebase()
                                                            prefs(ctx)
                                                                .edit()
                                                                .remove("akun_nama")
                                                                .remove("akun_email")
                                                                .remove("akun_foto")
                                                                .remove("masuk")
                                                                .apply()
                                                        },
                                                    )
                                            }
                                        }
                                        if (tabKeluar) {
                                            Box(
                                                Modifier.fillMaxSize().pointerInput(Unit) {
                                                    awaitPointerEventScope {
                                                        while (true) awaitPointerEvent().changes.forEach { it.consume() }
                                                    }
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                            // scrim: poster memudar ke warna latar, bukan terpotong lurus di atas navbar
                            val insetBawah = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                            // halaman turunan menu Akun memenuhi layar: navbar dan scrim disembunyikan
                            val sembunyiBar = (tab == 4 && halamanAkunBuka) || (tab == 0 && pencarianBuka)
                            if (!sembunyiBar) {
                                Box(
                                    Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .height(84.dp + insetBawah)
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Transparent, Latar.copy(alpha = 0.55f)),
                                            ),
                                        ),
                                )
                            }
                            if (!sembunyiBar) {
                                Box(Modifier.align(Alignment.BottomCenter)) {
                                    BilahBawah(tab, haze, hemat) {
                                        if (it !=
                                            tab
                                        ) {
                                            haptik.performHapticFeedback(
                                                androidx.compose.ui.hapticfeedback.HapticFeedbackType.TextHandleMove,
                                            )
                                        }
                                        tokenNav[0]++
                                        if (it == tab) {
                                            when (it) {
                                                0 -> GulirAtas.beranda++
                                                1 -> JadwalRilis.ketukAtas++
                                                2 -> GulirAtas.favorit++
                                            }
                                        }
                                        tab = it
                                    }
                                }
                            }
                        }
                    }
                }
                if (sibukNav) {
                    Box(
                        Modifier.fillMaxSize().pointerInput(Unit) {
                            awaitPointerEventScope {
                                while (true) awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        },
                    )
                }
            }
        }
        // Mini pemutar melayang di atas Beranda / Detail / tab mana pun
        if (putar == null && KeadaanMini.judul != null) {
            MiniPemutar(onBuka = { jd, i -> mulaiPutar(jd, i) })
        }
    }
}
