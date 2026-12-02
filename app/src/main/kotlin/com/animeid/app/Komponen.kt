@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.content.Context
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import coil3.compose.AsyncImagePainter
import coil3.network.NetworkHeaders
import coil3.network.httpHeaders
import coil3.request.ImageRequest
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.hazeEffect
import kotlinx.coroutines.delay

@Composable
internal fun Kerangka(modifier: Modifier = Modifier) {
    val t =
        androidx.compose.animation.core
            .rememberInfiniteTransition(label = "kerangka")
    val geser by t.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec =
            androidx.compose.animation.core.infiniteRepeatable(
                androidx.compose.animation.core
                    .tween(1300, easing = androidx.compose.animation.core.LinearEasing),
            ),
        label = "geser",
    )
    // geser dibaca DI DALAM drawBehind (fase gambar): shimmer berjalan tanpa merekomposisi
    // Box ini di setiap frame, jadi puluhan placeholder poster tidak membebani thread utama.
    val warnaKerangka = remember(Kartu, Kartu2) { listOf(Kartu, Kartu2, Kartu) }
    Box(
        modifier.drawBehind {
            drawRect(
                Brush.horizontalGradient(
                    colors = warnaKerangka,
                    startX = -400f + 1200f * geser,
                    endX = 200f + 1200f * geser,
                ),
            )
        },
    )
}

// Header yang sama untuk semua permintaan gambar (satu definisi, bukan disalin di tiap pemanggil).
internal fun ImageRequest.Builder.denganHeaderAnime(): ImageRequest.Builder =
    httpHeaders(NetworkHeaders.Builder().add("User-Agent", "Anime.id Android").build())

@Composable
fun Gambar(
    url: String,
    modifier: Modifier = Modifier,
    fokusX: Float = 0f,
) {
    val ctx = LocalContext.current
    var ulangKe by remember(url) { mutableStateOf(0) }
    var berhasil by remember(url) { mutableStateOf(false) }
    var gagalGambar by remember(url) { mutableStateOf(false) }
    // Coil mengurus cache memori + disk, pembatalan saat keluar layar, dan
    // downsampling sesuai ukuran tampilan. ulangKe mengganti permintaan supaya
    // ketukan coba-lagi memuat ulang dari jaringan (hasil gagal tidak disimpan Coil).
    val req =
        remember(url, ulangKe) {
            ImageRequest
                .Builder(ctx)
                .data(url.ifBlank { null })
                .denganHeaderAnime()
                .build()
        }
    // Gambar yang sudah ada di cache (mis. banner hasil pramuat) tiba dalam hitungan frame.
    // Kalau dipaksa fade dari placeholder berwarna, yang terlihat adalah kilatan: warna acak
    // lalu gambar terang "meletup". Jadi: tiba cepat -> langsung tampil (snap); placeholder
    // berwarna baru muncul bila gambar memang belum datang setelah jeda singkat.
    val waktuMulai = remember(url, ulangKe) { System.nanoTime() }
    var langsungTampil by remember(url, ulangKe) { mutableStateOf(false) }
    var placeholderSiap by remember(url, ulangKe) { mutableStateOf(false) }
    LaunchedEffect(url, ulangKe) {
        delay(140)
        placeholderSiap = true
    }
    // clipToBounds: zoom awal 1,06x tidak boleh meluber keluar kotak (garis terang di atas judul)
    Box(modifier.clipToBounds().background(Kartu)) {
        val alfa by androidx.compose.animation.core.animateFloatAsState(
            if (berhasil) 1f else 0f,
            if (langsungTampil) {
                androidx.compose.animation.core
                    .snap()
            } else {
                androidx.compose.animation.core
                    .tween(380)
            },
            label = "muncul",
        )
        if (alfa < 1f && placeholderSiap) {
            // placeholder warna: rona tetap per gambar (dari url), shimmer tipis di atasnya
            val hue = (url.hashCode() and 0x7fffffff) % 360
            Box(
                Modifier.fillMaxSize().background(
                    Brush.linearGradient(
                        listOf(Color.hsv(hue.toFloat(), 0.38f, 0.28f), Color.hsv(((hue + 35) % 360).toFloat(), 0.42f, 0.12f)),
                    ),
                ),
            )
            Kerangka(Modifier.fillMaxSize().graphicsLayer { alpha = 0.3f * (1f - alfa) })
            if (gagalGambar) {
                // gagal: ketuk untuk mencoba lagi
                Box(
                    Modifier.fillMaxSize().clickable {
                        gagalGambar = false
                        ulangKe++
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("↻", color = Color.White.copy(alpha = 0.55f), fontSize = 22.sp)
                }
            }
        }
        AsyncImage(
            model = req,
            contentDescription = null,
            modifier =
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = alfa
                    val sk = 1.06f - 0.06f * alfa
                    scaleX = sk
                    scaleY = sk
                },
            contentScale = ContentScale.Crop,
            alignment = androidx.compose.ui.BiasAlignment(fokusX, 0f),
            onState = { st ->
                val sukses = st is AsyncImagePainter.State.Success
                if (sukses && !berhasil) {
                    langsungTampil = System.nanoTime() - waktuMulai < 140_000_000L
                }
                berhasil = sukses
                gagalGambar = st is AsyncImagePainter.State.Error
            },
        )
    }
}

internal fun fmtSkor(s: Double): String = if (s <= 0.0) "–" else "%.1f".format(java.util.Locale.US, s).replace('.', ',')

// ================= Komponen bersama =================
internal val sudahMuncul = java.util.Collections.synchronizedSet(HashSet<String>())

// Kartu naik 28dp sambil memudar masuk, berjeda 45 ms per urutan; sekali per judul per sesi.
@Composable
fun Modifier.munculBertahap(
    kunci: String,
    urutan: Int,
): Modifier {
    val a =
        remember(kunci) {
            androidx.compose.animation.core
                .Animatable(if (sudahMuncul.contains(kunci)) 1f else 0f)
        }
    LaunchedEffect(kunci) {
        if (a.value < 1f) {
            delay(urutan.coerceIn(0, 8) * 45L)
            a.animateTo(
                1f,
                androidx.compose.animation.core
                    .tween(420, easing = androidx.compose.animation.core.FastOutSlowInEasing),
            )
            sudahMuncul.add(kunci)
        }
    }
    return this.graphicsLayer {
        alpha = a.value
        translationY = (1f - a.value) * 28.dp.toPx()
    }
}

@Composable
fun ChipSkor(
    skor: Double,
    modifier: Modifier = Modifier,
) {
    // belum ada nilai (mis. Segera Tayang): jangan tampilkan chip "★ –"
    if (skor <= 0.0) return
    Row(
        modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Latar.copy(alpha = 0xCC / 255f))
            .padding(horizontal = 6.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Ikon("bintang", Modifier.size(11.dp), BintangW, terisi = true)
        Spacer(Modifier.width(3.dp))
        Text(fmtSkor(skor), fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Teks)
    }
}

@Composable
fun KartuPoster(
    j: Judul,
    onKlik: () -> Unit,
    modifier: Modifier = Modifier,
    peringkat: Int? = null,
    lencana: String? = null,
    urutan: Int = 0,
) {
    val sumber =
        remember {
            androidx.compose.foundation.interaction
                .MutableInteractionSource()
        }
    val ditekan by sumber.collectIsPressedAsState()
    val skala by androidx.compose.animation.core
        .animateFloatAsState(if (ditekan) 0.96f else 1f, label = "tekan")
    LaunchedEffect(ditekan) { if (ditekan) PramuatDetail.aksi?.invoke(j) }
    Column(
        modifier
            .munculBertahap(j.id, urutan)
            .graphicsLayer {
                scaleX = skala
                scaleY = skala
            }.clickable(interactionSource = sumber, indication = null) { onKlik() },
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.70f)
                .clip(RoundedCornerShape(14.dp)),
        ) {
            Gambar(j.poster, Modifier.fillMaxSize())
            ChipSkor(j.skor, Modifier.align(Alignment.TopEnd).padding(6.dp))
            if (lencana != null) {
                Text(
                    lencana,
                    modifier =
                        Modifier
                            .align(Alignment.TopStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Zamrud)
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = DiAtasZamrud,
                )
            }
            // lencana tipe tayang (TV / ONA / OVA / Film): selalu di bawah kanan poster
            Text(
                tipeJudul(j),
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Latar.copy(alpha = 0xCC / 255f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold,
                color = Teks,
            )
            val varian = lencanaVarian(j.judul)
            if (varian != null && peringkat == null) {
                Text(
                    varian,
                    modifier =
                        Modifier
                            .align(Alignment.BottomStart)
                            .padding(6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Latar.copy(alpha = 0xCC / 255f))
                            .padding(horizontal = 6.dp, vertical = 3.dp),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = Zamrud,
                )
            }
            if (peringkat != null) {
                Box(
                    Modifier
                        .align(Alignment.BottomStart)
                        .fillMaxWidth()
                        .height(56.dp)
                        .background(Brush.verticalGradient(listOf(Color.Transparent, Latar.copy(alpha = 0xE6 / 255f)))),
                )
                Text(
                    "$peringkat",
                    modifier = Modifier.align(Alignment.BottomStart).padding(start = 8.dp, bottom = 2.dp),
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = (-1).sp,
                    color = Teks,
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            rapikanJudul(j.judul),
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            color = Teks,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            lineHeight = 16.sp,
        )
        val ketEp = keteranganEpisode(j)
        if (ketEp != null) {
            Spacer(Modifier.height(2.dp))
            Text(
                ketEp,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = Zamrud,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun JudulBagian(
    teks: String,
    modifier: Modifier = Modifier,
    onLihatSemua: (() -> Unit)? = null,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            teks,
            modifier = Modifier.weight(1f),
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.2).sp,
            color = Teks,
        )
        if (onLihatSemua != null) {
            Text(
                "Lihat semua",
                modifier =
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onLihatSemua() }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = Zamrud,
            )
        }
    }
}

@Composable
fun TombolIkonBulat(
    nama: String,
    aktif: Boolean = false,
    onKlik: () -> Unit,
) {
    Box(
        Modifier
            .size(46.dp)
            .clip(CircleShape)
            .background(if (aktif) Zamrud.copy(alpha = 0.18f) else Kartu)
            .border(1.dp, if (aktif) Zamrud else Garis, CircleShape)
            .clickable { onKlik() },
        contentAlignment = Alignment.Center,
    ) {
        Ikon(nama, Modifier.size(21.dp), if (aktif) Zamrud else Redup, terisi = aktif)
    }
}

// Blur kaca (haze) butuh RenderEffect (Android 12+) dan mahal bagi GPU kecil.
// Perangkat RAM rendah atau Android < 12 memakai latar hampir solid sebagai gantinya.
@Composable
fun rememberModeHemat(): Boolean {
    val ctx = LocalContext.current
    return remember {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager
        android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S || am?.isLowRamDevice == true
    }
}

@Composable
fun BilahBawah(
    tab: Int,
    haze: HazeState,
    hemat: Boolean = false,
    onTab: (Int) -> Unit,
) {
    val item =
        listOf(
            "beranda" to "Beranda",
            "jadwal" to "Jadwal",
            "markah" to "Favorit",
            "unduhan" to "Unduhan",
            "akun" to "Akun",
        )
    // navigationBarsPadding: navbar naik di atas gesture bar / tombol navigasi sistem
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 14.dp, vertical = 8.dp)) {
        // kapsul penuh, ikon garis tipis, tab aktif = pil lebar yang membungkus ikon + label
        Row(
            Modifier
                .fillMaxWidth()
                .clip(CircleShape)
                .then(if (hemat) Modifier else Modifier.hazeEffect(haze) { blurRadius = 24.dp })
                // seragam dengan kapsul cari/lonceng di bilah atas: latar gelap hampir solid + tepi zamrud
                .background(Latar.copy(alpha = 0.94f))
                .border(
                    1.dp,
                    Brush.horizontalGradient(listOf(Color(0x40FFFFFF), ZamrudTerang.copy(alpha = 0.70f))),
                    CircleShape,
                ).padding(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            item.forEachIndexed { i, (ikon, label) ->
                val aktif = tab == i
                val pil by androidx.compose.animation.core.animateFloatAsState(
                    if (aktif) 1f else 0f,
                    androidx.compose.animation.core
                        .tween(220),
                    label = "pilTab",
                )
                val warna by animateColorAsState(
                    if (aktif) DiAtasZamrud else Color.White,
                    androidx.compose.animation.core
                        .tween(220),
                    label = "warnaTab",
                )
                val skala by androidx.compose.animation.core.animateFloatAsState(
                    if (aktif) 1.08f else 1f,
                    androidx.compose.animation.core
                        .spring(dampingRatio = 0.5f, stiffness = 420f),
                    label = "skalaTab",
                )
                // tanpa teks: label hanya untuk pembaca layar (TalkBack)
                Box(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .then(
                            if (aktif) {
                                Modifier.shadow(8.dp, CircleShape, ambientColor = Zamrud, spotColor = Zamrud)
                            } else {
                                Modifier
                            },
                        ).clip(CircleShape)
                        .background(
                            Brush.linearGradient(listOf(ZamrudTerang, Zamrud)),
                            alpha = pil,
                        ).selectable(selected = aktif, role = Role.Tab) { onTab(i) }
                        .semantics { contentDescription = label },
                    contentAlignment = Alignment.Center,
                ) {
                    Ikon(
                        ikon,
                        Modifier.size(26.dp).graphicsLayer {
                            scaleX = skala
                            scaleY = skala
                        },
                        warna,
                        terisi = aktif,
                        tebal = 0.07f,
                        solid = aktif,
                        potong = Zamrud,
                    )
                }
            }
        }
    }
}

// Keadaan kosong seragam di seluruh aplikasi: judul singkat tanpa titik + satu baris bantu
// (opsional, diakhiri titik). Dipakai Riwayat, Notifikasi, Jadwal, Favorit per segmen,
// Pencarian, dan Komentar.
@Composable
fun KeadaanKosong(
    judul: String,
    bantu: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            judul,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
            color = Teks,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (bantu != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                bantu,
                fontSize = 12.5.sp,
                color = Samar,
                lineHeight = 18.sp,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
        }
    }
}

@Composable
fun KeadaanMuatAtauGagal(
    gagal: Boolean = false,
    onCobaLagi: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (gagal) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Daftar tidak bisa dimuat.", color = Redup, fontSize = 14.sp)
                Spacer(Modifier.height(6.dp))
                Text("Periksa sambungan internetmu.", color = Samar, fontSize = 12.5.sp)
                Spacer(Modifier.height(14.dp))
                Button(
                    onClick = onCobaLagi,
                    colors = ButtonDefaults.buttonColors(containerColor = Zamrud, contentColor = DiAtasZamrud),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Coba Lagi", fontWeight = FontWeight.Bold) }
            }
        } else {
            KerangkaDaftar(Modifier.fillMaxSize())
        }
    }
}

// Kerangka halaman daftar: kisi poster 3 kolom, bentuknya sama dengan kartu aslinya
@Composable
fun KerangkaDaftar(modifier: Modifier = Modifier) {
    Column(modifier.padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        repeat(3) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) {
                    Column(Modifier.weight(1f)) {
                        Kerangka(Modifier.fillMaxWidth().aspectRatio(0.70f).clip(RoundedCornerShape(14.dp)))
                        Spacer(Modifier.height(8.dp))
                        Kerangka(Modifier.fillMaxWidth(0.85f).height(11.dp).clip(RoundedCornerShape(5.dp)))
                        Spacer(Modifier.height(5.dp))
                        Kerangka(Modifier.fillMaxWidth(0.55f).height(11.dp).clip(RoundedCornerShape(5.dp)))
                    }
                }
            }
        }
    }
}

// ================= Beranda =================
// Kerangka beranda: bentuknya sama dengan isi aslinya (header, banner, dua baris poster)
@Composable
fun KerangkaBeranda() {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(top = 14.dp)) {
        Kerangka(
            Modifier
                .padding(horizontal = 18.dp)
                .width(130.dp)
                .height(30.dp)
                .clip(RoundedCornerShape(10.dp)),
        )
        Spacer(Modifier.height(18.dp))
        Kerangka(
            Modifier
                .padding(horizontal = 20.dp)
                .fillMaxWidth()
                .height(262.dp)
                .clip(RoundedCornerShape(30.dp)),
        )
        Spacer(Modifier.height(26.dp))
        repeat(2) {
            Kerangka(
                Modifier
                    .padding(horizontal = 18.dp)
                    .width(160.dp)
                    .height(20.dp)
                    .clip(RoundedCornerShape(8.dp)),
            )
            Spacer(Modifier.height(12.dp))
            Row(
                Modifier.padding(horizontal = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                repeat(3) {
                    Column(Modifier.width(118.dp)) {
                        Kerangka(Modifier.fillMaxWidth().aspectRatio(0.70f).clip(RoundedCornerShape(14.dp)))
                        Spacer(Modifier.height(8.dp))
                        Kerangka(Modifier.fillMaxWidth(0.85f).height(11.dp).clip(RoundedCornerShape(5.dp)))
                        Spacer(Modifier.height(5.dp))
                        Kerangka(Modifier.fillMaxWidth(0.55f).height(11.dp).clip(RoundedCornerShape(5.dp)))
                    }
                }
            }
            Spacer(Modifier.height(26.dp))
        }
    }
}
