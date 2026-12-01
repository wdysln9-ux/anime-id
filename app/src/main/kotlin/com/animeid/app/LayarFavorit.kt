@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

internal val HatiFavorit: androidx.compose.ui.graphics.Color get() = Zamrud

@Composable
internal fun KartuFavorit(
    j: Judul,
    urutan: Int,
    onKlik: () -> Unit,
    onHapus: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sumber =
        remember {
            androidx.compose.foundation.interaction
                .MutableInteractionSource()
        }
    val ditekan by sumber.collectIsPressedAsState()
    val skala by androidx.compose.animation.core
        .animateFloatAsState(if (ditekan) 0.97f else 1f, label = "tekanFav")
    Box(
        modifier
            .munculBertahap(j.id, urutan)
            .graphicsLayer {
                scaleX = skala
                scaleY = skala
            }.aspectRatio(0.74f)
            .clip(RoundedCornerShape(20.dp))
            .background(Kartu)
            .clickable(interactionSource = sumber, indication = null) { onKlik() },
    ) {
        Gambar(j.poster, Modifier.fillMaxSize())
        // scrim bawah supaya judul selalu terbaca di poster terang maupun gelap
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.55f)
                .background(Brush.verticalGradient(listOf(Color.Transparent, Latar.copy(alpha = 0.92f)))),
        )
        Column(Modifier.align(Alignment.BottomStart).padding(12.dp)) {
            Text(
                rapikanJudul(j.judul),
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = Teks,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                lineHeight = 18.sp,
            )
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Ikon("bintang", Modifier.size(12.dp), BintangW, terisi = true)
                Spacer(Modifier.width(3.dp))
                Text(fmtSkor(j.skor), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Teks)
                Text("  •  ", fontSize = 12.sp, color = Redup)
                Text(
                    if (j.film) "Film" else "${j.jumlahEpisode} eps",
                    fontSize = 12.sp,
                    color = Redup,
                )
            }
        }
        Box(
            Modifier
                .align(Alignment.TopEnd)
                .padding(8.dp)
                .size(34.dp)
                .clip(CircleShape)
                .semantics { contentDescription = "Hapus dari favorit" }
                .clickable { onHapus() },
            contentAlignment = Alignment.Center,
        ) {
            Ikon("markah", Modifier.size(22.dp), Zamrud, terisi = true)
        }
    }
}

@Composable
fun LayarFavorit(
    favorit: Set<String>,
    onDetail: (Judul) -> Unit,
    onHapus: (Judul) -> Unit,
    onJelajah: () -> Unit = {},
) {
    val daftar = (KatalogSumber.daftar + KatalogSumber.terbaru).distinctBy { kunciJudul(it.id) }
    var segmen by rememberSaveable { mutableStateOf(0) }
    var urut by rememberSaveable { mutableStateOf(0) }
    var menuUrut by remember { mutableStateOf(false) }
    val statusList = rememberLazyListState()
    val segmenNama = listOf("Semua", "Serial", "Film")
    val urutNama = listOf("Urutan katalog", "Rating tertinggi", "Judul A–Z")
    val milik = remember(daftar, favorit) { daftar.filter { favorit.contains(it.id) } }
    val jumlah = remember(milik) { listOf(milik.size, milik.count { !it.film }, milik.count { it.film }) }
    val hasil =
        remember(milik, segmen, urut) {
            val disaring =
                when (segmen) {
                    1 -> milik.filter { !it.film }
                    2 -> milik.filter { it.film }
                    else -> milik
                }
            when (urut) {
                1 -> disaring.sortedByDescending { it.skor }
                2 -> disaring.sortedBy { it.judul.lowercase() }
                else -> disaring
            }
        }
    // ke atas hanya saat segmen/urutan benar-benar berubah, bukan tiap layar ini masuk lagi
    var kunciTerakhir by rememberSaveable { mutableStateOf(segmen * 10 + urut) }
    LaunchedEffect(segmen, urut) {
        if (kunciTerakhir != segmen * 10 + urut) {
            kunciTerakhir = segmen * 10 + urut
            statusList.scrollToItem(0)
        }
    }
    // ketuk ikon Favorit saat sudah di halaman ini = gulir ke atas
    var ketukTerakhir by remember { mutableStateOf(GulirAtas.favorit) }
    LaunchedEffect(GulirAtas.favorit) {
        if (GulirAtas.favorit != ketukTerakhir) {
            ketukTerakhir = GulirAtas.favorit
            statusList.animateScrollToItem(0)
        }
    }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 14.dp)) {
            Text("Daftar Favorit", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Teks, letterSpacing = (-0.5).sp)
            if (milik.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text("${milik.size} judul tersimpan", fontSize = 13.sp, color = Redup)
            }
        }
        if (favorit.isNotEmpty() && daftar.isEmpty()) {
            KeadaanMuatAtauGagal(gagal = KatalogSumber.gagal) { KatalogSumber.muatLatar() }
        } else if (milik.isEmpty()) {
            Box(Modifier.fillMaxSize().padding(bottom = 118.dp), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 40.dp)) {
                    Box(
                        Modifier.size(84.dp).clip(CircleShape).background(HatiFavorit.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) { Ikon("markah", Modifier.size(38.dp), HatiFavorit) }
                    Spacer(Modifier.height(20.dp))
                    Text("Belum ada favorit", color = Teks, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Ketuk Favorit di halaman detail untuk menyimpannya di sini.",
                        color = Samar,
                        fontSize = 12.5.sp,
                        lineHeight = 18.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Spacer(Modifier.height(22.dp))
                    Button(
                        onClick = onJelajah,
                        colors = ButtonDefaults.buttonColors(containerColor = Zamrud, contentColor = DiAtasZamrud),
                        shape = RoundedCornerShape(14.dp),
                    ) { Text("Jelajahi anime", fontWeight = FontWeight.Bold) }
                }
            }
        } else {
            // kontrol segmen: satu kapsul, segmen aktif berwarna penuh
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Kartu)
                    .border(1.dp, Garis, RoundedCornerShape(16.dp))
                    .padding(4.dp),
            ) {
                segmenNama.forEachIndexed { i, nama ->
                    val aktif = segmen == i
                    val latar by animateColorAsState(
                        if (aktif) Zamrud else Color.Transparent,
                        androidx.compose.animation.core
                            .tween(200),
                        label = "segLatar",
                    )
                    Box(
                        Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(12.dp))
                            .background(latar)
                            .selectable(selected = aktif, role = Role.Tab) { segmen = i }
                            .padding(vertical = 9.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "$nama  ${jumlah[i]}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (aktif) DiAtasZamrud else Redup,
                        )
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().padding(horizontal = 20.dp), contentAlignment = Alignment.CenterEnd) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable { menuUrut = true }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Urut: ", fontSize = 12.5.sp, color = Redup)
                    Text(urutNama[urut], fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Zamrud)
                    Text("  ▾", fontSize = 12.sp, color = Zamrud)
                }
                androidx.compose.material3.DropdownMenu(
                    expanded = menuUrut,
                    onDismissRequest = { menuUrut = false },
                    containerColor = Kartu2,
                ) {
                    urutNama.forEachIndexed { i, nama ->
                        androidx.compose.material3.DropdownMenuItem(
                            text = {
                                Text(
                                    nama,
                                    fontSize = 14.sp,
                                    color = if (i == urut) Zamrud else Teks,
                                    fontWeight = if (i == urut) FontWeight.SemiBold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                urut = i
                                menuUrut = false
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            if (hasil.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(bottom = 118.dp), contentAlignment = Alignment.Center) {
                    KeadaanKosong(
                        if (segmen == 1) "Belum ada serial" else "Belum ada film",
                        "Ketuk Favorit di halaman detail untuk menyimpannya di sini.",
                    )
                }
            } else {
                LazyColumn(
                    Modifier.fillMaxSize(),
                    state = statusList,
                    contentPadding =
                        androidx.compose.foundation.layout.PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            top = 6.dp,
                            bottom = 130.dp,
                        ),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    items(hasil.chunked(2), key = { baris ->
                        baris.joinToString(",") { it.id }
                    }, contentType = { "barisFavorit" }) { baris ->
                        Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            baris.forEachIndexed { k, j ->
                                KartuFavorit(
                                    j,
                                    urutan = k,
                                    onKlik = { onDetail(j) },
                                    onHapus = { onHapus(j) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (baris.size < 2) Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}
