@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.credentials.ClearCredentialStateRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.credentials.exceptions.GetCredentialException
import androidx.credentials.exceptions.NoCredentialException
import androidx.media3.common.util.UnstableApi
import coil3.SingletonImageLoader
import com.google.android.libraries.identity.googleid.GetSignInWithGoogleOption
import com.google.android.libraries.identity.googleid.GoogleIdTokenCredential
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ================= Akun =================
@Composable
@UnstableApi
fun LayarAkun(
    akun: AkunGoogle?,
    onMasukBerhasil: (AkunGoogle) -> Unit,
    onKeluar: () -> Unit,
    onHalamanBuka: (Boolean) -> Unit = {},
) {
    val ctx = LocalContext.current
    val lingkup = rememberCoroutineScope()
    var sibuk by remember { mutableStateOf(false) }
    var pesan by remember { mutableStateOf<String?>(null) }
    val masuk = akun != null

    fun mulaiMasuk() {
        if (sibuk) return
        sibuk = true
        pesan = null
        lingkup.launch {
            try {
                val cm = CredentialManager.create(ctx)
                // Opsi "Masuk dengan Google" khusus untuk tombol: tetap berjalan walau belum ada akun
                // Google yang pernah dipakai di HP ini (pengguna bisa menambah akun dari sheet-nya).
                val opsi = GetSignInWithGoogleOption.Builder(ID_KLIEN_WEB).build()
                val req = GetCredentialRequest.Builder().addCredentialOption(opsi).build()
                val hasil = cm.getCredential(ctx, req)
                val k = GoogleIdTokenCredential.createFrom(hasil.credential.data)
                onMasukBerhasil(AkunGoogle(k.displayName ?: "", k.id, k.profilePictureUri?.toString() ?: ""))
                SinkronAkun.masukFirebase(ctx, k.idToken)
            } catch (e: GetCredentialCancellationException) {
                // pengguna membatalkan pilihan akun — tidak perlu pesan
            } catch (e: NoCredentialException) {
                pesan = "Tidak ada akun Google yang bisa dipakai di HP ini."
            } catch (e: GetCredentialException) {
                pesan = "Gagal masuk. Coba lagi ya."
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                pesan = "Gagal masuk. Coba lagi ya."
            } finally {
                sibuk = false
            }
        }
    }

    fun keluar() {
        lingkup.launch {
            try {
                CredentialManager.create(ctx).clearCredentialState(ClearCredentialStateRequest())
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                // abaikan — data lokal tetap dihapus oleh pemanggil
            }
            onKeluar()
        }
    }

    // Bersihkan cache gambar + cache video sementara. Unduhan offline TIDAK ikut terhapus.
    fun bersihkanCache() {
        lingkup.launch {
            val terhapus =
                withContext(Dispatchers.IO) {
                    var total = 0L
                    try {
                        val pemuat = SingletonImageLoader.get(ctx)
                        total += pemuat.diskCache?.size ?: 0L
                        pemuat.memoryCache?.clear()
                        pemuat.diskCache?.clear()
                    } catch (e: Exception) {
                    }
                    try {
                        val video = CachePemutar.ambil(ctx)
                        total += video.cacheSpace
                        for (k in video.keys.toList()) video.removeResource(k)
                    } catch (e: Exception) {
                    }
                    total
                }
            val mb = terhapus / (1024.0 * 1024.0)
            android.widget.Toast
                .makeText(
                    ctx,
                    "Cache dibersihkan (" + String.format(java.util.Locale.US, "%.1f", mb) + " MB)",
                    android.widget.Toast.LENGTH_SHORT,
                ).show()
        }
    }

    // Halaman turunan menu Akun (Bantuan, Pengaturan). Pengaturan masih halaman
    // kosong; isinya menyusul.
    var halaman by rememberSaveable { mutableStateOf<String?>(null) }
    // Beri tahu induk supaya navbar bawah disembunyikan selama halaman terbuka
    LaunchedEffect(halaman) { onHalamanBuka(halaman != null) }
    DisposableEffect(Unit) { onDispose { onHalamanBuka(false) } }

    val a = akun
    Box(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 100.dp),
        ) {
            Text(
                "Akun",
                fontSize = 27.sp,
                fontWeight = FontWeight.Bold,
                color = Teks,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 12.dp),
            )
            Spacer(Modifier.height(8.dp))
            // Kartu profil: susunan yang sama untuk kondisi masuk maupun belum masuk
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .background(Kartu)
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (masuk && a != null && a.foto.isNotBlank()) {
                    Gambar(a.foto, Modifier.size(56.dp).clip(CircleShape))
                } else if (masuk && a != null) {
                    Box(
                        Modifier.size(56.dp).clip(CircleShape).background(Zamrud),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            (a.nama.firstOrNull() ?: a.email.firstOrNull() ?: 'A').uppercase(),
                            fontSize = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = DiAtasZamrud,
                        )
                    }
                } else {
                    Box(
                        Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .background(Kartu2)
                            .border(1.dp, Garis, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Ikon("akun", Modifier.size(27.dp), Samar) }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    if (masuk && a != null) {
                        Text(
                            a.nama.ifBlank { a.email.substringBefore('@') },
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Teks,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            a.email,
                            fontSize = 13.sp,
                            color = Redup,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Text("Belum masuk", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Teks)
                    }
                }
                if (masuk) {
                    Spacer(Modifier.width(10.dp))
                    Row(
                        Modifier
                            .clip(RoundedCornerShape(12.dp))
                            .border(1.dp, Garis, RoundedCornerShape(12.dp))
                            .clickable { keluar() }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Ikon("keluar", Modifier.size(16.dp), Redup)
                        Spacer(Modifier.width(6.dp))
                        Text("Keluar", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Redup, maxLines = 1)
                    }
                }
            }
            if (!masuk) {
                Spacer(Modifier.height(12.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                        .height(52.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White)
                        .clickable(enabled = !sibuk) { mulaiMasuk() }
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (sibuk) {
                        androidx.compose.material3.LoadingIndicator(color = Zamrud, modifier = Modifier.size(26.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Menghubungi Google…", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F1F1F))
                    } else {
                        LogoGoogle(Modifier.size(20.dp))
                        Spacer(Modifier.width(12.dp))
                        Text("Masuk dengan Google", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF1F1F1F))
                    }
                }
                val p = pesan
                if (p != null) {
                    Spacer(Modifier.height(10.dp))
                    Text(
                        p,
                        fontSize = 13.sp,
                        color = MerahLembut,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
            // Statistik hanya tampil setelah masuk
            if (masuk) {
                Spacer(Modifier.height(14.dp))
                KartuStatistik(
                    ringkasan = remember { StatistikTonton.ringkasan(ctx) },
                    disimpan = remember { bacaFavorit(ctx).size },
                    diunduh = remember { Pengunduh.daftar(ctx).size },
                )
            }
            // Pengaturan selalu paling bawah
            Spacer(Modifier.height(14.dp))
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Kartu),
            ) {
                BarisMenu("sampah", "Cache") { bersihkanCache() }
                GarisMenu()
                BarisMenu("kirim", "Bantuan") { halaman = "Bantuan" }
                GarisMenu()
                BarisMenu("geser", "Pengaturan") { halaman = "Pengaturan" }
            }
        }
        val h = halaman
        if (h != null) {
            when (h) {
                "Bantuan" -> HalamanBantuan(onKembali = { halaman = null })
                "Pengaturan" -> HalamanPengaturan(onKembali = { halaman = null })
                else -> HalamanKosong(h, onKembali = { halaman = null })
            }
        }
    }
}

// Kartu statistik di layar Akun: waktu menonton 7 hari + tiga ringkasan.
@Composable
internal fun KartuStatistik(
    ringkasan: RingkasanStatistik,
    disimpan: Int,
    diunduh: Int,
) {
    val (angka, satuan) = StatistikTonton.fmtDurasi(ringkasan.msMinggu)
    val puncak = (ringkasan.perHari.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val tinggiMaks = 48.dp
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(Kartu)
            .border(1.dp, Garis, RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text("Waktu menonton", fontSize = 13.sp, color = Redup)
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(angka, fontSize = 32.sp, fontWeight = FontWeight.Bold, color = Teks)
                    Spacer(Modifier.width(6.dp))
                    Text(satuan, fontSize = 14.sp, color = Redup, modifier = Modifier.padding(bottom = 6.dp))
                }
            }
            val persen = ringkasan.perubahanPersen
            if (persen != null) {
                val naik = persen >= 0
                val warna = if (naik) Zamrud else MerahLembut
                Text(
                    (if (naik) "+" else "") + persen + "%",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = warna,
                    modifier =
                        Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(warna.copy(alpha = 0.14f))
                            .padding(horizontal = 9.dp, vertical = 5.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            Modifier.fillMaxWidth().height(tinggiMaks),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            ringkasan.perHari.forEachIndexed { i, ms ->
                val hariIni = i == ringkasan.perHari.lastIndex
                val tinggi = (tinggiMaks * (ms.toFloat() / puncak)).coerceAtLeast(6.dp)
                Box(
                    Modifier
                        .weight(1f)
                        .height(tinggi)
                        .clip(RoundedCornerShape(6.dp))
                        .background(
                            when {
                                hariIni -> Zamrud
                                ms > 0L -> Zamrud.copy(alpha = 0.35f)
                                else -> Zamrud.copy(alpha = 0.12f)
                            },
                        ),
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ringkasan.labelHari.forEachIndexed { i, h ->
                val hariIni = i == ringkasan.labelHari.lastIndex
                Text(
                    h,
                    fontSize = 11.sp,
                    fontWeight = if (hariIni) FontWeight.Bold else FontWeight.Normal,
                    color = if (hariIni) Zamrud else Samar,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UbinStatistik(ringkasan.episode, "Episode", Modifier.weight(1f))
            UbinStatistik(disimpan, "Disimpan", Modifier.weight(1f))
            UbinStatistik(diunduh, "Unduhan", Modifier.weight(1f))
        }
    }
}

@Composable
internal fun UbinStatistik(
    nilai: Int,
    label: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(Latar)
            .padding(vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(nilai.toString(), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = Zamrud, maxLines = 1)
        Text(label, fontSize = 12.sp, color = Redup, maxLines = 1)
    }
}

// Bilah atas halaman turunan menu Akun: tombol kembali + judul.
@Composable
fun BilahHalaman(
    judul: String,
    onKembali: () -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).clickable { onKembali() },
            contentAlignment = Alignment.Center,
        ) { Ikon("kembali", Modifier.size(21.dp), Redup) }
        Spacer(Modifier.width(6.dp))
        Text(judul, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Teks)
    }
}

// Halaman kosong untuk menu Akun yang isinya belum dibuat (Notifikasi, Pengaturan).
@Composable
internal fun HalamanKosong(
    judul: String,
    onKembali: () -> Unit,
) {
    BackHandler { onKembali() }
    Column(
        Modifier
            .fillMaxSize()
            .zIndex(2f)
            .background(Latar)
            .statusBarsPadding(),
    ) {
        BilahHalaman(judul, onKembali)
        Box(Modifier.fillMaxSize())
    }
}

// ================= Bantuan =================
// Isi alamat kontak di sini. Baris yang alamatnya masih kosong menampilkan "Segera hadir".
internal const val EMAIL_BANTUAN = ""
internal const val LINK_TELEGRAM = ""

internal val DaftarFaq =
    listOf(
        "Video tidak mau diputar" to
            "Periksa koneksi internetmu, lalu tutup dan buka lagi episodenya. Jika masih gagal, coba lagi beberapa menit kemudian karena sumber video kadang sedang gangguan.",
        "Notifikasi tidak masuk" to
            "Pastikan izin notifikasi untuk Anime.id aktif di pengaturan HP, dan aplikasi tidak dibatasi oleh mode hemat baterai.",
        "Cara mengunduh episode" to
            "Buka halaman detail anime, lalu ketuk ikon unduh pada episode yang diinginkan. Hasilnya muncul di tab Unduhan.",
    )

@Composable
internal fun HalamanBantuan(onKembali: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler { onKembali() }
    var terbuka by rememberSaveable { mutableStateOf(-1) }

    fun segera() {
        android.widget.Toast
            .makeText(ctx, "Segera hadir", android.widget.Toast.LENGTH_SHORT)
            .show()
    }

    fun bukaEmail(
        subjek: String,
        isi: String,
    ) {
        if (EMAIL_BANTUAN.isBlank()) {
            segera()
            return
        }
        try {
            val i =
                android.content.Intent(android.content.Intent.ACTION_SENDTO).apply {
                    data = android.net.Uri.parse("mailto:")
                    putExtra(android.content.Intent.EXTRA_EMAIL, arrayOf(EMAIL_BANTUAN))
                    putExtra(android.content.Intent.EXTRA_SUBJECT, subjek)
                    putExtra(android.content.Intent.EXTRA_TEXT, isi)
                }
            ctx.startActivity(i)
        } catch (e: Exception) {
            android.widget.Toast
                .makeText(ctx, "Tidak ada aplikasi email di HP ini.", android.widget.Toast.LENGTH_SHORT)
                .show()
        }
    }

    fun bukaTelegram() {
        if (LINK_TELEGRAM.isBlank()) {
            segera()
            return
        }
        try {
            ctx.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(LINK_TELEGRAM)))
        } catch (e: Exception) {
            segera()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .zIndex(2f)
            .background(Latar)
            .statusBarsPadding(),
    ) {
        BilahHalaman("Bantuan", onKembali)
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = 32.dp)) {
            Spacer(Modifier.height(8.dp))
            JudulMenu("Pertanyaan umum")
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Kartu),
            ) {
                DaftarFaq.forEachIndexed { idx, (tanya, jawab) ->
                    if (idx > 0) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 18.dp)
                                .height(1.dp)
                                .background(Garis),
                        )
                    }
                    val buka = terbuka == idx
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .clickable { terbuka = if (buka) -1 else idx }
                            .padding(horizontal = 18.dp, vertical = 16.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(tanya, fontSize = 15.sp, color = Teks, modifier = Modifier.weight(1f))
                            Spacer(Modifier.width(12.dp))
                            Ikon("panah_bawah", Modifier.size(22.dp).rotate(if (buka) 180f else 0f), Redup)
                        }
                        if (buka) {
                            Spacer(Modifier.height(8.dp))
                            Text(jawab, fontSize = 13.sp, lineHeight = 20.sp, color = Redup)
                        }
                    }
                }
            }
            Spacer(Modifier.height(22.dp))
            JudulMenu("Hubungi kami")
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Kartu),
            ) {
                BarisMenu("surat", "Email") { bukaEmail("Bantuan Anime.id", "") }
                GarisMenu()
                BarisMenu("kirim", "Telegram") { bukaTelegram() }
                GarisMenu()
                BarisMenu("peringatan", "Laporkan masalah") {
                    val versi =
                        try {
                            ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "-"
                        } catch (
                            e: Exception,
                        ) {
                            "-"
                        }
                    bukaEmail(
                        "Laporan masalah Anime.id",
                        "\n\n---\nVersi aplikasi: $versi\nAndroid: ${android.os.Build.VERSION.RELEASE}\nPerangkat: ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}",
                    )
                }
            }
        }
    }
}

// Logo "G" Google asli (4 warna) digambar dengan Canvas, bukan huruf biasa.
@Composable
internal fun LogoGoogle(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val tebal = size.width * 0.22f
        val pad = tebal / 2f
        val ukuran = Size(size.width - tebal, size.height - tebal)
        val awal = Offset(pad, pad)
        val st = Stroke(width = tebal)
        drawArc(Color(0xFFEA4335), 215f, 100f, false, awal, ukuran, style = st)
        drawArc(Color(0xFFFBBC05), 135f, 80f, false, awal, ukuran, style = st)
        drawArc(Color(0xFF34A853), 45f, 90f, false, awal, ukuran, style = st)
        drawArc(Color(0xFF4285F4), 0f, 45f, false, awal, ukuran, style = st)
        drawRect(
            Color(0xFF4285F4),
            topLeft = Offset(size.width * 0.5f, size.height / 2f - tebal / 2f),
            size = Size(size.width * 0.5f - pad + tebal / 2f, tebal),
        )
    }
}

@Composable
fun JudulMenu(teks: String) {
    Text(
        teks,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = Samar,
        modifier = Modifier.padding(start = 26.dp, bottom = 8.dp),
    )
}

@Composable
internal fun BarisMenu(
    ikon: String,
    teks: String,
    onKlik: () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().clickable { onKlik() }.padding(horizontal = 18.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ikon(ikon, Modifier.size(21.dp), Redup)
        Spacer(Modifier.width(16.dp))
        Text(teks, fontSize = 15.sp, color = Teks, modifier = Modifier.weight(1f))
        Text("›", fontSize = 22.sp, color = Samar)
    }
}

@Composable
internal fun GarisMenu() {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(start = 55.dp, end = 18.dp)
            .height(1.dp)
            .background(Garis),
    )
}
