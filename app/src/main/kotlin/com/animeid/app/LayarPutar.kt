@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class PeganganPosisi {
    var posisi: Int = 0
    var durasi: Int = 0
}

internal fun labelKecepatan(k: Float): String =
    when (k) {
        0.5f -> "0,5x"
        0.75f -> "0,75x"
        1f -> "1x"
        1.25f -> "1,25x"
        1.5f -> "1,5x"
        1.75f -> "1,75x"
        2f -> "2x"
        else -> "${k}x"
    }

@Composable
internal fun TombolAksi(
    ikon: String,
    label: String,
    aktif: Boolean,
    onKlik: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(if (aktif) Zamrud.copy(alpha = 0.16f) else Kartu)
            .clickable { onKlik() }
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Ikon(ikon, Modifier.size(20.dp), if (aktif) Zamrud else Teks, terisi = aktif)
        Spacer(Modifier.height(5.dp))
        Text(label, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = if (aktif) Zamrud else Redup)
    }
}

@Composable
internal fun ChipInfo(
    teks: String,
    warna: Color = Redup,
) {
    Box(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Kartu2)
            .padding(horizontal = 9.dp, vertical = 4.dp),
    ) { Text(teks, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = warna) }
}

@Composable
@UnstableApi
fun LayarPutar(
    j: Judul,
    indeksEp: Int,
    favorit: Boolean,
    akun: AkunGoogle?,
    onToggleFav: () -> Unit,
    onKembali: () -> Unit,
    onPutarEp: (Int) -> Unit,
    keluar: Boolean = false,
) {
    val ctx = LocalContext.current
    val aktivitas = ctx as? Activity
    val ep = j.episodes.getOrNull(indeksEp) ?: j.episodes.firstOrNull()
    // episode berikutnya yang bisa diputar: lewati episode rusak (tanpa sumber)
    val idxBerikut =
        remember(j.episodes, indeksEp) {
            ((indeksEp + 1)..j.episodes.lastIndex).firstOrNull { j.episodes[it].playlist != null }
        }
    // bila episode sudah diunduh, putar dari berkas lokal (tanpa internet)
    val berkasLokal = remember(j.id, indeksEp) { ep?.let { Pengunduh.berkas(ctx, j.id, it.number) } }
    val pegangan =
        remember(j.id, indeksEp) {
            PeganganPosisi().also { p ->
                try {
                    val pr = bacaProgres(ctx).firstOrNull { it.idJudul == j.id && it.indeksEpisode == indeksEp }
                    if (pr != null) {
                        // episode yang hampir/sudah tamat dimulai dari awal, bukan dari detik terakhir
                        p.posisi = if (pr.durasi > 0 && pr.posisi >= pr.durasi * 0.95) 0 else pr.posisi
                    }
                    // posisi per episode lebih akurat; mundur 3 detik supaya adegan terakhir terulang sedikit
                    val tersimpan = bacaPosisiEp(ctx, j.id, indeksEp)
                    if (tersimpan > 0) p.posisi = maxOf(0, tersimpan - 3000)
                } catch (e: Exception) {
                    // abaikan
                }
            }
        }
    var layarPenuh by remember { mutableStateOf(KeadaanPutar.penuhLanjut) }
    LaunchedEffect(Unit) { KeadaanPutar.penuhLanjut = false }
    var pesan by remember { mutableStateOf<String?>(null) }
    var komentar by remember(j.id, indeksEp) { mutableStateOf(bacaKomentar(ctx, j.id, indeksEp)) }
    var isiKomentar by remember(j.id, indeksEp) { mutableStateOf("") }
    var pesanKomentar by remember(j.id, indeksEp) { mutableStateOf<String?>(null) }
    // uid Firebase saya, dibaca segar tiap gambar ulang: tombol Hapus hanya
    // untuk komentar sendiri / warisan setempat — komentar penonton lain
    // tidak bisa (dan tidak boleh) dihapus dari sini.
    val uidKu = SinkronAkun.uidSaya()
    val daftarKomentar = rememberLazyListState()
    // daftar episode langsung membuka di dekat episode yang sedang diputar
    val daftarEpisode = rememberLazyListState(initialFirstVisibleItemIndex = maxOf(0, indeksEp - 2))
    // Komentar bersama: sesudah layar terbuka, ambil versi Firestore dan
    // gabungkan dengan salinan setempat (diam saja bila belum masuk Firebase —
    // daftar setempat tetap tampil apa adanya).
    LaunchedEffect(j.id, indeksEp) {
        KomentarBersama.muat(ctx, j.id, indeksEp, komentar) { gabungan ->
            if (gabungan != null) {
                val kunciAda = gabungan.map { "${it.waktuMs}|${it.uid}" }.toSet()
                val tambahan = komentar.filter { "${it.waktuMs}|${it.uid}" !in kunciAda }
                val akhir = (tambahan + gabungan).sortedByDescending { it.waktuMs }
                komentar = akhir
                simpanKomentar(ctx, j.id, indeksEp, akhir)
            }
        }
    }
    var sinopsisTerbuka by remember(j.id) { mutableStateOf(false) }
    var putarOtomatis by remember { mutableStateOf(prefs(ctx).getBoolean("putar_otomatis", true)) }
    val tampilKomentar = komentar
    val lingkup = rememberCoroutineScope()
    val fokus = LocalFocusManager.current
    val kirimKomentar = {
        val teksBaru = isiKomentar.trim()
        val a = akun
        if (teksBaru.isNotEmpty()) {
            if (a == null) {
                pesanKomentar = "Masuk dengan Google dulu untuk berkomentar."
            } else {
                pesanKomentar = null
                val sekarang = System.currentTimeMillis()
                val baru =
                    Komentar(
                        id = sekarang,
                        nama = a.nama.ifBlank { a.email.substringBefore('@') },
                        foto = a.foto,
                        teks = teksBaru,
                        waktuMs = sekarang,
                        uid = SinkronAkun.uidSaya() ?: "",
                    )
                komentar = listOf(baru) + komentar
                simpanKomentar(ctx, j.id, indeksEp, komentar)
                KomentarBersama.unggah(j.id, indeksEp, baru)
                isiKomentar = ""
                fokus.clearFocus()
                lingkup.launch { daftarKomentar.animateScrollToItem(1) }
            }
        }
    }
    val toggleSuka: (Komentar) -> Unit = { k ->
        komentar = komentar.map { if (it.id == k.id) it.copy(suka = !it.suka) else it }
        simpanKomentar(ctx, j.id, indeksEp, komentar)
        KomentarBersama.suka(j.id, indeksEp, k, menyukai = !k.suka)
    }
    val hapusKomentar: (Komentar) -> Unit = { k ->
        komentar = komentar.filter { it.id != k.id }
        simpanKomentar(ctx, j.id, indeksEp, komentar)
        KomentarBersama.hapus(j.id, indeksEp, k)
    }

    fun simpanSekarang() {
        try {
            if (pegangan.durasi > 0 && pegangan.posisi > 0) {
                simpanProgres(ctx, Progres(j.id, indeksEp, pegangan.posisi, pegangan.durasi))
                simpanPosisiEp(ctx, j.id, indeksEp, pegangan.posisi, pegangan.durasi)
            }
        } catch (e: Exception) {
            // abaikan
        }
    }
    // Simpan progres berkala dan saat aplikasi ke latar, supaya tidak hilang bila proses dimatikan sistem.
    LaunchedEffect(j.id, indeksEp) {
        while (true) {
            delay(5000)
            simpanSekarang()
        }
    }
    val sedangKeluar by rememberUpdatedState(keluar)
    DisposableEffect(aktivitas) {
        val pemilik = aktivitas as? androidx.lifecycle.LifecycleOwner
        val pengamat =
            androidx.lifecycle.LifecycleEventObserver { _, kejadian ->
                if (kejadian == androidx.lifecycle.Lifecycle.Event.ON_PAUSE || kejadian == androidx.lifecycle.Lifecycle.Event.ON_STOP) {
                    simpanSekarang()
                }
                if (kejadian == androidx.lifecycle.Lifecycle.Event.ON_RESUME && !sedangKeluar) {
                    KeadaanPip.halamanPutarAktif = true
                }
            }
        pemilik?.lifecycle?.addObserver(pengamat)
        onDispose {
            pemilik?.lifecycle?.removeObserver(pengamat)
        }
    }
    // Setelah keluar dari layar penuh, lepas kunci orientasi supaya rotasi otomatis aktif lagi.
    var pernahPenuh by remember { mutableStateOf(false) }
    LaunchedEffect(layarPenuh) {
        if (layarPenuh) {
            pernahPenuh = true
        } else if (pernahPenuh) {
            delay(1500)
            aktivitas?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    // Mode imersif: sembunyikan status bar dan navigation bar saat layar penuh / lanskap.
    val konfig = androidx.compose.ui.platform.LocalConfiguration.current
    val imersif = layarPenuh || konfig.screenWidthDp > konfig.screenHeightDp
    DisposableEffect(imersif) {
        val jendela = aktivitas?.window
        if (jendela != null) {
            try {
                val pengendali =
                    androidx.core.view.WindowCompat
                        .getInsetsController(jendela, jendela.decorView)
                if (imersif) {
                    pengendali.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                    pengendali.hide(
                        androidx.core.view.WindowInsetsCompat.Type
                            .systemBars(),
                    )
                } else {
                    pengendali.show(
                        androidx.core.view.WindowInsetsCompat.Type
                            .systemBars(),
                    )
                }
            } catch (e: Exception) {
                // abaikan
            }
        }
        onDispose {
            try {
                if (jendela != null) {
                    androidx.core.view.WindowCompat
                        .getInsetsController(jendela, jendela.decorView)
                        .show(
                            androidx.core.view.WindowInsetsCompat.Type
                                .systemBars(),
                        )
                }
            } catch (e: Exception) {
                // abaikan
            }
        }
    }
    // Selama halaman putar tampil, tandai supaya MainActivity bisa masuk
    // mode jendela kecil (PiP) saat pengguna menekan tombol Beranda.
    DisposableEffect(Unit) {
        KeadaanPip.halamanPutarAktif = true
        onDispose { KeadaanPip.halamanPutarAktif = false }
    }
    // Halaman ini sedang dianimasikan keluar (tombol Kembali sudah ditekan): composable-nya
    // masih hidup beberapa ratus milidetik, jadi simpan progres, matikan penanda PiP,
    // lepas penahan layar, dan tampilkan lagi bilah sistem SEKARANG, bukan menunggu animasi usai.
    // (pemutar dijeda lewat parameter `jeda` di PemutarExo)
    LaunchedEffect(keluar) {
        if (keluar) {
            simpanSekarang()
            KeadaanPip.halamanPutarAktif = false
            aktivitas?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            try {
                val jendela = aktivitas?.window
                if (jendela != null) {
                    androidx.core.view.WindowCompat
                        .getInsetsController(jendela, jendela.decorView)
                        .show(
                            androidx.core.view.WindowInsetsCompat.Type
                                .systemBars(),
                        )
                }
            } catch (e: Exception) {
                // abaikan
            }
            if (!KeadaanPutar.penuhLanjut) aktivitas?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    DisposableEffect(Unit) {
        aktivitas?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            aktivitas?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            try {
                if (pegangan.durasi > 0) {
                    simpanProgres(ctx, Progres(j.id, indeksEp, pegangan.posisi, pegangan.durasi))
                    simpanPosisiEp(ctx, j.id, indeksEp, pegangan.posisi, pegangan.durasi)
                }
            } catch (e: Exception) {
                // abaikan
            }
            if (!KeadaanPutar.penuhLanjut) aktivitas?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    // Kembali dari halaman putar: video mengecil jadi mini pemutar dan lanjut dari posisi terakhir.
    val kembaliKeMini: () -> Unit = kembali@{
        // halaman sedang dianimasikan keluar: tekanan Kembali kedua diabaikan supaya mini tidak dibuat ulang
        if (sedangKeluar) return@kembali
        val alamat =
            when {
                berkasLokal != null -> "lokal:" + berkasLokal.absolutePath
                ep?.playlist?.startsWith("http") == true -> ep.playlist
                else -> null
            }
        if (alamat != null && pegangan.durasi > 0 && pegangan.posisi < pegangan.durasi - 5000) {
            KeadaanMini.siapkan(j, indeksEp, alamat, pegangan.posisi)
        } else {
            KeadaanMini.tutup()
        }
        onKembali()
    }
    BackHandler {
        if (layarPenuh) {
            layarPenuh = false
            aktivitas?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        } else {
            kembaliKeMini()
        }
    }

    if (ep == null) {
        Box(Modifier.fillMaxSize().background(Latar), contentAlignment = Alignment.Center) {
            Text("Episode tidak tersedia.", color = Redup)
        }
        return
    }

    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize().background(Latar)) {
        val lanskap = maxWidth > maxHeight || layarPenuh
        Box(Modifier.fillMaxSize()) {
            if (!lanskap) {
                Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
                    Spacer(Modifier.fillMaxWidth().aspectRatio(16f / 9f))
                    // daftar mengalir sampai di belakang kolom komentar yang melayang
                    Box(Modifier.weight(1f)) {
                        LazyColumn(
                            Modifier.fillMaxSize(),
                            state = daftarKomentar,
                            contentPadding = PaddingValues(bottom = 96.dp),
                        ) {
                            item {
                                Column(Modifier.padding(horizontal = 18.dp)) {
                                    Spacer(Modifier.height(16.dp))
                                    Text(j.judul, fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Teks, lineHeight = 25.sp)
                                    Spacer(Modifier.height(4.dp))
                                    Text("Episode ${ep.number}", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Zamrud)
                                    Spacer(Modifier.height(12.dp))
                                    Row(
                                        Modifier.horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    ) {
                                        if (j.skor > 0.0) ChipInfo("★ ${fmtSkor(j.skor)}", BintangW)
                                        if (j.tahun > 0) ChipInfo("${j.tahun}")
                                        ChipInfo(labelStatus(j.status))
                                        j.genres.take(2).forEach { ChipInfo(it) }
                                    }
                                    Spacer(Modifier.height(18.dp))
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        TombolAksi("markah", "Favorit", favorit, { onToggleFav() }, Modifier.weight(1f))
                                        run {
                                            val persenUn = Pengunduh.aktif[Pengunduh.kunci(j.id, ep.number)]
                                            val sudahUn = Pengunduh.versi.let { Pengunduh.berkas(ctx, j.id, ep.number) != null }
                                            TombolAksi(
                                                "unduhan",
                                                if (sudahUn) {
                                                    "Terunduh"
                                                } else if (persenUn != null) {
                                                    "$persenUn%"
                                                } else {
                                                    "Unduh"
                                                },
                                                sudahUn,
                                                { Pengunduh.mulai(ctx, j, indeksEp) { pesan = it } },
                                                Modifier.weight(1f),
                                            )
                                        }
                                        TombolAksi("bagikan", "Bagikan", false, {
                                            val kirim =
                                                Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_TEXT, "Nonton ${j.judul} Episode ${ep.number} di Anime.id")
                                                }
                                            // onUserLeaveHint ikut terpanggil saat aplikasi membuka activity lain:
                                            // matikan penanda PiP dulu supaya video tidak mengecil di belakang chooser.
                                            // (dinyalakan lagi di ON_RESUME)
                                            KeadaanPip.halamanPutarAktif = false
                                            ctx.startActivity(Intent.createChooser(kirim, "Bagikan"))
                                        }, Modifier.weight(1f))
                                    }
                                    if (idxBerikut != null) {
                                        Spacer(Modifier.height(12.dp))
                                        Row(
                                            Modifier
                                                .fillMaxWidth()
                                                .clip(RoundedCornerShape(16.dp))
                                                .background(Zamrud)
                                                .clickable { onPutarEp(idxBerikut) }
                                                .padding(horizontal = 18.dp, vertical = 14.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Column(Modifier.weight(1f)) {
                                                Text("Berikutnya", fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = DiAtasZamrud)
                                                Text(
                                                    "Episode ${j.episodes[idxBerikut].number}",
                                                    fontSize = 15.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = DiAtasZamrud,
                                                )
                                            }
                                            Ikon("berikutnya", Modifier.size(22.dp), DiAtasZamrud, terisi = true)
                                        }
                                    }
                                    if (pesan != null) {
                                        Spacer(Modifier.height(10.dp))
                                        Text(pesan!!, fontSize = 12.5.sp, color = BintangW)
                                    }
                                    if (j.sinopsis.isNotBlank()) {
                                        Spacer(Modifier.height(18.dp))
                                        Text(
                                            j.sinopsis,
                                            fontSize = 13.5.sp,
                                            color = Redup,
                                            lineHeight = 20.sp,
                                            maxLines = if (sinopsisTerbuka) Int.MAX_VALUE else 3,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            if (sinopsisTerbuka) "Sembunyikan" else "Selengkapnya",
                                            fontSize = 12.5.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = Zamrud,
                                            modifier = Modifier.clickable { sinopsisTerbuka = !sinopsisTerbuka }.padding(vertical = 6.dp),
                                        )
                                    }
                                    if (j.episodes.size > 1) {
                                        Spacer(Modifier.height(16.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                "Episode",
                                                fontSize = 16.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = Teks,
                                                modifier = Modifier.weight(1f),
                                            )
                                            Text("Putar otomatis", fontSize = 12.sp, color = Samar)
                                            Spacer(Modifier.width(8.dp))
                                            Box(
                                                Modifier
                                                    .width(38.dp)
                                                    .height(22.dp)
                                                    .clip(CircleShape)
                                                    .background(if (putarOtomatis) Zamrud else Garis)
                                                    .clickable {
                                                        putarOtomatis = !putarOtomatis
                                                        prefs(ctx).edit().putBoolean("putar_otomatis", putarOtomatis).apply()
                                                    }.padding(2.dp),
                                                contentAlignment = if (putarOtomatis) Alignment.CenterEnd else Alignment.CenterStart,
                                            ) { Box(Modifier.size(18.dp).clip(CircleShape).background(Teks)) }
                                        }
                                        Spacer(Modifier.height(12.dp))
                                        androidx.compose.foundation.lazy.LazyRow(
                                            state = daftarEpisode,
                                            contentPadding = PaddingValues(horizontal = 18.dp),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            // lepas dari padding 16dp induk: baris menggulir sampai tepi layar,
                                            // chip tidak terpotong di pinggir
                                            modifier =
                                                Modifier.layout { ukur, batas ->
                                                    val tambah = 36.dp.roundToPx()
                                                    val pl = ukur.measure(batas.copy(maxWidth = batas.maxWidth + tambah))
                                                    layout(batas.maxWidth, pl.height) { pl.place(-tambah / 2, 0) }
                                                },
                                        ) {
                                            itemsIndexed(j.episodes, key = {
                                                i,
                                                _,
                                                ->
                                                i
                                            }, contentType = { _, _ -> "episodeSamping" }) { idx, e ->
                                                val aktif = idx == indeksEp
                                                Box(
                                                    Modifier
                                                        .width(56.dp)
                                                        .height(44.dp)
                                                        .clip(RoundedCornerShape(12.dp))
                                                        .background(if (aktif) Zamrud else Kartu)
                                                        .clickable { if (!aktif) onPutarEp(idx) },
                                                    contentAlignment = Alignment.Center,
                                                ) {
                                                    Text(
                                                        "${e.number}",
                                                        fontSize = 14.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (aktif) DiAtasZamrud else Redup,
                                                    )
                                                }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(24.dp))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text("Komentar", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Teks)
                                        Spacer(Modifier.width(6.dp))
                                        Text("${komentar.size}", fontSize = 14.sp, color = Samar, modifier = Modifier.weight(1f))
                                    }
                                    Spacer(Modifier.height(6.dp))
                                }
                            }
                            if (tampilKomentar.isEmpty()) {
                                item {
                                    KeadaanKosong("Belum ada komentar", modifier = Modifier.padding(vertical = 24.dp))
                                }
                            }
                            items(tampilKomentar, key = { it.id }, contentType = { "komentar" }) { k ->
                                Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 10.dp)) {
                                    if (k.foto.isNotBlank()) {
                                        Gambar(k.foto, Modifier.size(36.dp).clip(CircleShape))
                                    } else {
                                        Box(
                                            Modifier.size(36.dp).clip(CircleShape).background(warnaNama(k.nama)),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(k.nama.take(1).uppercase(), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Teks)
                                        }
                                    }
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(k.nama, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Teks)
                                            Spacer(Modifier.width(8.dp))
                                            Text(fmtRelatif(k.waktuMs), fontSize = 11.5.sp, color = Samar)
                                        }
                                        Spacer(Modifier.height(4.dp))
                                        Text(k.teks, fontSize = 13.5.sp, color = Redup, lineHeight = 20.sp)
                                        Spacer(Modifier.height(8.dp))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Row(
                                                Modifier
                                                    .clip(RoundedCornerShape(10.dp))
                                                    .clickable { toggleSuka(k) }
                                                    .padding(end = 10.dp, top = 2.dp, bottom = 2.dp),
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Ikon("hati", Modifier.size(16.dp), if (k.suka) MerahLembut else Samar, terisi = k.suka)
                                                if (k.suka) {
                                                    Spacer(Modifier.width(6.dp))
                                                    Text("1", fontSize = 12.sp, color = Samar)
                                                }
                                            }
                                            Spacer(Modifier.width(14.dp))
                                            Text(
                                                "Balas",
                                                fontSize = 12.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = Samar,
                                                modifier = Modifier.clickable { isiKomentar = k.nama + " " },
                                            )
                                            if (k.uid.isBlank() || k.uid == uidKu) {
                                                Spacer(Modifier.width(14.dp))
                                                Text(
                                                    "Hapus",
                                                    fontSize = 12.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = Samar,
                                                    modifier = Modifier.clickable { hapusKomentar(k) },
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item { Spacer(Modifier.height(16.dp)) }
                        }
                        // scrim: daftar memudar ke warna latar, sama seperti navbar bawah
                        val insetBawah = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        Box(
                            Modifier
                                .align(Alignment.BottomCenter)
                                .fillMaxWidth()
                                .height(110.dp + insetBawah)
                                .background(
                                    Brush.verticalGradient(
                                        listOf(Color.Transparent, Latar.copy(alpha = 0.9f), Latar),
                                    ),
                                ),
                        )
                        Column(Modifier.align(Alignment.BottomCenter)) {
                            val pk = pesanKomentar
                            if (pk != null) {
                                Text(
                                    pk,
                                    fontSize = 12.5.sp,
                                    color = MerahLembut,
                                    modifier = Modifier.padding(horizontal = 26.dp, vertical = 4.dp),
                                )
                            }
                            // kapsul melayang: gaya sama dengan BilahBawah (Kartu, garis tipis, bayangan)
                            Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .shadow(12.dp, RoundedCornerShape(28.dp))
                                        .clip(RoundedCornerShape(28.dp))
                                        .background(Kartu)
                                        .border(1.dp, Garis, RoundedCornerShape(28.dp))
                                        .padding(6.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    val aKu = akun
                                    if (aKu != null && aKu.foto.isNotBlank()) {
                                        Gambar(aKu.foto, Modifier.size(40.dp).clip(CircleShape))
                                    } else if (aKu != null) {
                                        Box(
                                            Modifier
                                                .size(
                                                    40.dp,
                                                ).clip(CircleShape)
                                                .background(Brush.linearGradient(listOf(Zamrud, ZamrudGelap))),
                                            contentAlignment = Alignment.Center,
                                        ) {
                                            Text(
                                                (aKu.nama.firstOrNull() ?: 'A').uppercase(),
                                                fontSize = 15.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = DiAtasZamrud,
                                            )
                                        }
                                    } else {
                                        Box(
                                            Modifier
                                                .size(40.dp)
                                                .clip(CircleShape)
                                                .background(Kartu2)
                                                .border(1.dp, Garis, CircleShape),
                                            contentAlignment = Alignment.Center,
                                        ) { Ikon("akun", Modifier.size(20.dp), Samar) }
                                    }
                                    Box(
                                        Modifier.weight(1f).padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.CenterStart,
                                    ) {
                                        if (isiKomentar.isEmpty()) Text("Tulis komentar...", fontSize = 14.sp, color = Samar)
                                        BasicTextField(
                                            value = isiKomentar,
                                            onValueChange = {
                                                isiKomentar = it
                                                pesanKomentar = null
                                            },
                                            textStyle = TextStyle(color = Teks, fontSize = 14.sp),
                                            cursorBrush = SolidColor(Zamrud),
                                            maxLines = 3,
                                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                            keyboardActions = KeyboardActions(onSend = { kirimKomentar() }),
                                            modifier = Modifier.fillMaxWidth(),
                                        )
                                    }
                                    // tombol kirim: pil hijau yang sama dengan tab aktif navbar
                                    Box(
                                        Modifier
                                            .size(40.dp)
                                            .clip(CircleShape)
                                            .then(
                                                if (isiKomentar.isNotBlank()) {
                                                    Modifier.background(Brush.linearGradient(listOf(ZamrudTerang, Zamrud)))
                                                } else {
                                                    Modifier.background(Kartu2)
                                                },
                                            ).clickable { kirimKomentar() },
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Ikon(
                                            "kirim",
                                            Modifier.size(19.dp),
                                            if (isiKomentar.isNotBlank()) DiAtasZamrud else Samar,
                                            terisi = true,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            // Kunci portrait hanya sementara; lepas lagi supaya rotasi otomatis tetap hidup
            // (termasuk saat lanskap berasal dari rotasi perangkat, bukan tombol layar penuh).
            val keluarLanskap: () -> Unit = {
                layarPenuh = false
                aktivitas?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                lingkup.launch {
                    delay(1500)
                    aktivitas?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                }
            }
            val aksiKembali: () -> Unit = {
                if (lanskap) keluarLanskap() else kembaliKeMini()
            }
            val aksiPenuh: () -> Unit = {
                if (lanskap) {
                    keluarLanskap()
                } else {
                    layarPenuh = true
                    aktivitas?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE
                }
            }
            val modPutar =
                if (lanskap) {
                    Modifier.fillMaxSize()
                } else {
                    Modifier.statusBarsPadding().fillMaxWidth().aspectRatio(16f / 9f)
                }
            val jalurPutar =
                when {
                    berkasLokal != null -> "lokal:" + berkasLokal.absolutePath
                    ep.playlist?.startsWith("http") == true -> ep.playlist
                    else -> null
                }
            if (jalurPutar != null) {
                PemutarExo(
                    jalurEp = jalurPutar,
                    jalurBerikut = idxBerikut?.let { j.episodes[it].playlist },
                    judulTeks = if (lanskap) "${j.judul} — Episode ${ep.number}" else j.judul,
                    posisiAwal = pegangan.posisi,
                    pegangan = pegangan,
                    onSelesai = {
                        if (putarOtomatis && idxBerikut != null) {
                            KeadaanPutar.penuhLanjut = layarPenuh
                            onPutarEp(idxBerikut)
                        }
                    },
                    onKembali = aksiKembali,
                    onTogglePenuh = aksiPenuh,
                    modifier = modPutar,
                    urlPoster = j.banner.ifBlank { j.poster },
                    jeda = keluar,
                )
            } else {
                Box(modPutar.background(Latar), contentAlignment = Alignment.Center) {
                    Text("Sumber tidak tersedia untuk judul ini.", color = Redup, fontSize = 13.5.sp)
                }
            }
        }
    }
}
