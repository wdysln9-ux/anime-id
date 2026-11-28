@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.os.StatFs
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// ================= Unduhan =================
@Composable
fun LayarUnduhan(onPutar: (Judul, Int) -> Unit = { _, _ -> }) {
    val ctx = LocalContext.current
    var segarUn by remember { mutableStateOf(0) }
    var hapusU by remember { mutableStateOf<Unduhan?>(null) }
    val daftarUn = remember(segarUn) { Pengunduh.daftar(ctx) }
    val info =
        remember(segarUn) {
            try {
                val sf =
                    StatFs(
                        android.os.Environment
                            .getExternalStorageDirectory()
                            .path,
                    )
                val total = sf.totalBytes
                val bebas = sf.availableBytes
                val terpakai = total - bebas

                fun gb(b: Long) = "%.1f".format(b / 1_000_000_000.0).replace('.', ',')
                Triple(
                    "${gb(terpakai)} GB dari ${gb(total)} GB",
                    if (total >
                        0
                    ) {
                        terpakai.toFloat() / total
                    } else {
                        0f
                    },
                    "Penyimpanan perangkat",
                )
            } catch (e: Exception) {
                Triple("–", 0f, "Penyimpanan perangkat")
            }
        }
    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 100.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            Text("Unduhan", fontSize = 27.sp, fontWeight = FontWeight.Bold, color = Teks, modifier = Modifier.weight(1f))
            if (daftarUn.isNotEmpty()) {
                Text(
                    "${daftarUn.size} episode",
                    fontSize = 13.sp,
                    color = Samar,
                    modifier = Modifier.padding(bottom = 4.dp),
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Kartu)
                .padding(18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(46.dp).clip(CircleShape).background(Zamrud),
                    contentAlignment = Alignment.Center,
                ) { Ikon("unduhan", Modifier.size(22.dp), DiAtasZamrud) }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(info.first, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Teks)
                    Text(info.third, fontSize = 12.sp, color = Samar)
                }
            }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(3.dp))
                    .background(Garis),
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(info.second.coerceIn(0f, 1f))
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(Zamrud),
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        if (daftarUn.isNotEmpty()) {
            Text("Sudah diunduh", fontSize = 13.sp, color = Redup, modifier = Modifier.padding(start = 20.dp, end = 18.dp, bottom = 6.dp))
            daftarUn.forEach { u ->
                val jj =
                    (KatalogSumber.daftar + KatalogSumber.terbaru)
                        .firstOrNull { it.id == u.idJudul }
                        ?.let { if (it.episodes.isEmpty()) it.copy(episodes = listOf(Episode(u.nomorEp, null))) else it }
                        ?: Judul(
                            u.idJudul,
                            rapikanJudul(u.judul),
                            u.poster,
                            u.poster,
                            "",
                            0,
                            0.0,
                            "",
                            emptyList(),
                            null,
                            null,
                            listOf(Episode(u.nomorEp, null)),
                        )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 18.dp, vertical = 5.dp)
                        .clip(RoundedCornerShape(18.dp))
                        .background(Kartu)
                        .clickable { onPutar(jj, u.indeksEp) }
                        .padding(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.width(52.dp).height(72.dp).clip(RoundedCornerShape(10.dp))) {
                        Gambar(u.poster, Modifier.fillMaxSize())
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            rapikanJudul(u.judul),
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Teks,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Spacer(Modifier.height(3.dp))
                        Text("Episode ${u.nomorEp} • ${fmtUkuran(u.ukuran)}", fontSize = 12.sp, color = Samar)
                    }
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .border(1.dp, Garis, CircleShape)
                            .clickable { hapusU = u },
                        contentAlignment = Alignment.Center,
                    ) { Ikon("sampah", Modifier.size(18.dp), MerahLembut) }
                }
            }
        } else {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(
                        Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(Kartu)
                            .border(1.dp, Garis, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) { Ikon("unduhan", Modifier.size(32.dp), Samar) }
                    Spacer(Modifier.height(16.dp))
                    Text("Belum ada unduhan", fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = Teks)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Episode yang kamu unduh akan muncul di sini dan bisa ditonton tanpa internet.",
                        fontSize = 12.5.sp,
                        color = Samar,
                        lineHeight = 18.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
        Spacer(Modifier.height(118.dp))
        // Konfirmasi hapus: satu ketukan tidak lagi langsung menghapus berkas
        hapusU?.let { u ->
            androidx.compose.ui.window.Dialog(onDismissRequest = { hapusU = null }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(28.dp))
                        .background(Kartu)
                        .border(1.dp, Garis, RoundedCornerShape(28.dp))
                        .padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        Modifier.size(54.dp).clip(CircleShape).background(MerahLembut.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center,
                    ) { Ikon("sampah", Modifier.size(26.dp), MerahLembut) }
                    Spacer(Modifier.height(14.dp))
                    Text("Hapus Episode ${u.nomorEp}?", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Teks)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Berkas akan dihapus dari perangkat. Kamu bisa mengunduhnya lagi nanti.",
                        fontSize = 13.5.sp,
                        lineHeight = 20.sp,
                        color = Redup,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(Kartu2)
                            .padding(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(Modifier.width(36.dp).height(50.dp).clip(RoundedCornerShape(8.dp))) {
                            Gambar(u.poster, Modifier.fillMaxSize())
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                rapikanJudul(u.judul),
                                fontSize = 13.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = Teks,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Spacer(Modifier.height(3.dp))
                            Text("Episode ${u.nomorEp} • ${fmtUkuran(u.ukuran)}", fontSize = 12.sp, color = Samar)
                        }
                    }
                    Spacer(Modifier.height(18.dp))
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(Kartu2)
                                .border(1.dp, Garis, CircleShape)
                                .clickable { hapusU = null }
                                .padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Batal", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = Teks) }
                        Box(
                            Modifier
                                .weight(1f)
                                .clip(CircleShape)
                                .background(MerahLembut)
                                .clickable {
                                    Pengunduh.hapus(ctx, u)
                                    hapusU = null
                                    segarUn++
                                }.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text("Hapus", fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF2A0F0F)) }
                    }
                }
            }
        }
    }
}
