@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.graphics.ColorUtils

// ================= Pengaturan: penyimpanan nilai =================
// Semua pilihan disimpan di SharedPreferences "animeid" dan dibaca lewat objek ini,
// supaya mesin unduhan, pemanasan video, dan pemutar memakai sumber kebenaran yang sama.
object Setelan {
    // ---- Unduhan & data ----
    // bawaan true: unduhan satu episode bisa ratusan MB, jangan habiskan kuota tanpa sepengetahuan pengguna
    fun unduhHanyaWifi(c: Context) = prefs(c).getBoolean("unduh_wifi", true)

    fun setUnduhHanyaWifi(
        c: Context,
        v: Boolean,
    ) = prefs(c).edit().putBoolean("unduh_wifi", v).apply()

    // 0 = hemat ruang (~480p), 1 = seimbang (~720p, perilaku lama), 2 = terbaik
    fun kualitasUnduhan(c: Context) = prefs(c).getInt("kualitas_unduh", 1).coerceIn(0, 2)

    fun setKualitasUnduhan(
        c: Context,
        v: Int,
    ) = prefs(c).edit().putInt("kualitas_unduh", v).apply()

    // batas bitrate rendisi yang dipilih saat mengunduh
    fun batasBwUnduhan(c: Context): Long =
        when (kualitasUnduhan(c)) {
            0 -> 1_200_000L
            2 -> Long.MAX_VALUE
            else -> 3_000_000L
        }

    fun pemanasanHanyaWifi(c: Context) = prefs(c).getBoolean("panas_wifi", true)

    fun setPemanasanHanyaWifi(
        c: Context,
        v: Boolean,
    ) = prefs(c).edit().putBoolean("panas_wifi", v).apply()

    fun hematData(c: Context) = prefs(c).getBoolean("hemat_data", false)

    fun setHematData(
        c: Context,
        v: Boolean,
    ) = prefs(c).edit().putBoolean("hemat_data", v).apply()

    // Hemat data hanya berlaku saat TIDAK di Wi-Fi/jaringan tanpa kuota
    fun hematAktif(c: Context) = hematData(c) && !jaringanAman(c)

    private fun adaInternet(c: Context): Boolean =
        try {
            val cm = c.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
            val cap = cm.getNetworkCapabilities(cm.activeNetwork ?: return false) ?: return false
            cap.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (e: Exception) {
            false
        }

    // Boleh memanaskan video (playlist + segmen pertama) sekarang?
    fun bolehPanaskan(c: Context): Boolean {
        if (jaringanAman(c)) return true
        if (hematData(c)) return false
        return !pemanasanHanyaWifi(c) && adaInternet(c)
    }

    // ---- Tema ----
    fun idAksen(c: Context): String = prefs(c).getString("tema_aksen", "zamrud") ?: "zamrud"

    fun gayaLatar(c: Context): Int = prefs(c).getInt("tema_gaya", 0).coerceIn(0, 2)

    fun muatTema(c: Context) {
        PaletAktif.p = buatPaletDari(c, idAksen(c), gayaLatar(c))
    }

    fun terapkanTema(
        c: Context,
        id: String,
        gaya: Int,
    ) {
        prefs(c)
            .edit()
            .putString("tema_aksen", id)
            .putInt("tema_gaya", gaya)
            .apply()
        PaletAktif.p = buatPaletDari(c, id, gaya)
    }
}

// ================= Pengaturan: palet tema =================
internal class PilihanAksen(
    val id: String,
    val nama: String,
    val rgb: Int,
)

internal val DaftarAksen =
    listOf(
        PilihanAksen("zamrud", "Zamrud", 0xFF2FBF8F.toInt()),
        PilihanAksen("langit", "Langit", 0xFF4DA3FF.toInt()),
        PilihanAksen("ungu", "Ungu", 0xFF9B7BFF.toInt()),
        PilihanAksen("sakura", "Sakura", 0xFFFF7AB6.toInt()),
        PilihanAksen("jingga", "Jingga", 0xFFFF9A3D.toInt()),
        PilihanAksen("merah", "Merah", 0xFFFF5A5F.toInt()),
        PilihanAksen("emas", "Emas", 0xFFF5C542.toInt()),
        PilihanAksen("sian", "Sian", 0xFF2EC8D8.toInt()),
        PilihanAksen("lime", "Lime", 0xFF8BD450.toInt()),
    )

internal val NamaGaya = listOf("Nuansa", "Arang", "AMOLED")

private fun buatPaletDari(
    c: Context,
    id: String,
    gaya: Int,
): PaletWarna {
    if (id == "dinamis" && Build.VERSION.SDK_INT >= 31) {
        return try {
            buatPalet(dynamicDarkColorScheme(c).primary.toArgb(), gaya, bawaan = false)
        } catch (e: Exception) {
            PaletBawaan
        }
    }
    val a = DaftarAksen.firstOrNull { it.id == id } ?: DaftarAksen[0]
    return buatPalet(a.rgb, gaya, bawaan = a.id == "zamrud")
}

// Palet dibuat dari satu warna aksen: semua warna permukaan memakai rona yang sama.
// gaya 0 = Nuansa (permukaan berona aksen), 1 = Arang (abu netral), 2 = AMOLED (hitam pekat).
internal fun buatPalet(
    aksenRgb: Int,
    gaya: Int,
    bawaan: Boolean,
): PaletWarna {
    if (bawaan && gaya == 0) return PaletBawaan
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(aksenRgb, hsl)
    val h = hsl[0]

    fun w(
        s: Float,
        l: Float,
    ) = Color(ColorUtils.HSLToColor(floatArrayOf(h, s, l)))
    val aksen = Color(aksenRgb)
    val gelap = Color(ColorUtils.blendARGB(aksenRgb, 0xFF000000.toInt(), 0.36f))
    val terang = Color(ColorUtils.blendARGB(aksenRgb, 0xFFFFFFFF.toInt(), 0.2f))
    val diAtas = w(0.7f, 0.08f)
    return when (gaya) {
        1 ->
            PaletWarna(
                w(0.06f, 0.07f),
                w(0.06f, 0.12f),
                w(0.06f, 0.16f),
                w(0.06f, 0.23f),
                aksen,
                gelap,
                terang,
                diAtas,
                w(0.08f, 0.96f),
                w(0.07f, 0.72f),
                w(0.05f, 0.52f),
            )
        2 ->
            PaletWarna(
                Color.Black,
                w(0.12f, 0.07f),
                w(0.12f, 0.10f),
                w(0.14f, 0.17f),
                aksen,
                gelap,
                terang,
                diAtas,
                w(0.08f, 0.96f),
                w(0.07f, 0.72f),
                w(0.05f, 0.50f),
            )
        else ->
            PaletWarna(
                w(0.32f, 0.06f),
                w(0.28f, 0.11f),
                w(0.27f, 0.14f),
                w(0.30f, 0.20f),
                aksen,
                gelap,
                terang,
                diAtas,
                w(0.25f, 0.96f),
                w(0.16f, 0.72f),
                w(0.12f, 0.52f),
            )
    }
}

// ================= Pengaturan: izin =================
// Aktif hanya bila sakelar aplikasi menyala DAN channel "Rilis Baru" tidak dimatikan.
internal fun izinNotifAktif(ctx: Context): Boolean =
    try {
        val appOk =
            androidx.core.app.NotificationManagerCompat
                .from(ctx)
                .areNotificationsEnabled()
        val kanal =
            (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as android.app.NotificationManager)
                .getNotificationChannel(CHANNEL_KABAR)
        appOk && (kanal == null || kanal.importance != android.app.NotificationManager.IMPORTANCE_NONE)
    } catch (e: Exception) {
        true
    }

// Cari LifecycleOwner dari Context Compose, termasuk bila dibungkus ContextWrapper
// (cast langsung ke Activity diam-diam gagal pada pembungkus, lalu pengamat tak pernah terpasang).
internal tailrec fun Context.cariPemilikSiklus(): androidx.lifecycle.LifecycleOwner? =
    when (this) {
        is androidx.lifecycle.LifecycleOwner -> this
        is android.content.ContextWrapper -> baseContext.cariPemilikSiklus()
        else -> null
    }

internal fun pipTersedia(ctx: Context): Boolean =
    Build.VERSION.SDK_INT >= 26 && ctx.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)

internal fun pipDiizinkan(ctx: Context): Boolean {
    if (!pipTersedia(ctx)) return false
    return try {
        val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode =
            if (Build.VERSION.SDK_INT >= 29) {
                ops.unsafeCheckOpNoThrow("android:picture_in_picture", Process.myUid(), ctx.packageName)
            } else {
                @Suppress("DEPRECATION")
                ops.checkOpNoThrow("android:picture_in_picture", Process.myUid(), ctx.packageName)
            }
        mode == AppOpsManager.MODE_ALLOWED
    } catch (e: Exception) {
        true
    }
}

private fun bukaLayarSistem(
    ctx: Context,
    utama: Intent,
) {
    utama.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(utama)
    } catch (e: Exception) {
        try {
            ctx.startActivity(
                Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        } catch (x: Exception) {
            android.widget.Toast
                .makeText(ctx, "Tidak bisa membuka pengaturan sistem.", android.widget.Toast.LENGTH_SHORT)
                .show()
        }
    }
}

private fun bukaPengaturanNotifikasi(ctx: Context) =
    bukaLayarSistem(
        ctx,
        Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName),
    )

private fun bukaPengaturanPip(ctx: Context) =
    bukaLayarSistem(ctx, Intent("android.settings.PICTURE_IN_PICTURE_SETTINGS", Uri.parse("package:" + ctx.packageName)))

// ================= Pengaturan: halaman =================
@Composable
internal fun HalamanPengaturan(onKembali: () -> Unit) {
    val ctx = LocalContext.current
    BackHandler { onKembali() }

    var unduhWifi by remember { mutableStateOf(Setelan.unduhHanyaWifi(ctx)) }
    var kualitasUn by remember { mutableStateOf(Setelan.kualitasUnduhan(ctx)) }
    var panasWifi by remember { mutableStateOf(Setelan.pemanasanHanyaWifi(ctx)) }
    var hemat by remember { mutableStateOf(Setelan.hematData(ctx)) }
    var aksenId by remember { mutableStateOf(Setelan.idAksen(ctx)) }
    var gaya by remember { mutableStateOf(Setelan.gayaLatar(ctx)) }

    // status izin dibaca ulang tiap kembali dari layar pengaturan sistem
    var versiIzin by remember { mutableStateOf(0) }
    DisposableEffect(ctx) {
        val pemilik = ctx as? androidx.lifecycle.LifecycleOwner
        val pengamat =
            androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) versiIzin++
            }
        pemilik?.lifecycle?.addObserver(pengamat)
        onDispose { pemilik?.lifecycle?.removeObserver(pengamat) }
    }
    val notifAktif = remember(versiIzin) { izinNotifAktif(ctx) }
    val pipOk = remember(versiIzin) { pipDiizinkan(ctx) }
    val pipAda = remember { pipTersedia(ctx) }

    val peminta =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { diberi ->
            versiIzin++
            // sudah ditolak dua kali: sistem tidak menampilkan dialog lagi, jadi arahkan ke pengaturan HP
            if (!diberi) bukaPengaturanNotifikasi(ctx)
        }

    val daftarWarna =
        DaftarAksen.map { Triple(it.id, it.nama, Color(it.rgb)) } +
            (if (Build.VERSION.SDK_INT >= 31) listOf(Triple("dinamis", "Dinamis", null as Color?)) else emptyList())
    val namaAksen = daftarWarna.firstOrNull { it.first == aksenId }?.second ?: "Zamrud"

    Column(
        Modifier
            .fillMaxSize()
            .zIndex(2f)
            .background(Latar)
            .statusBarsPadding(),
    ) {
        BilahHalaman("Pengaturan", onKembali)
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 28.dp),
        ) {
            // ---------- Tampilan ----------
            JudulMenu("Tampilan")
            KartuBagian {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 14.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Warna", fontSize = 15.sp, color = Teks, modifier = Modifier.weight(1f))
                        Text(namaAksen, fontSize = 13.sp, color = Zamrud, fontWeight = FontWeight.SemiBold)
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth()) {
                        daftarWarna.forEach { (id, nama, warna) ->
                            ButirWarna(warna, aksenId == id) {
                                aksenId = id
                                Setelan.terapkanTema(ctx, aksenId, gaya)
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    PilihSegmen(NamaGaya, gaya) {
                        gaya = it
                        Setelan.terapkanTema(ctx, aksenId, gaya)
                    }
                }
            }

            // ---------- Unduhan & data ----------
            Spacer(Modifier.height(18.dp))
            JudulMenu("Unduhan & data")
            KartuBagian {
                BarisSaklar("unduhan", "Unduh hanya lewat Wi-Fi", "Hemat kuota seluler", unduhWifi) {
                    unduhWifi = it
                    Setelan.setUnduhHanyaWifi(ctx, it)
                }
                GarisMenu()
                Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        UbinIkon("bintang")
                        Spacer(Modifier.width(12.dp))
                        Text("Kualitas unduhan", fontSize = 15.sp, color = Teks)
                    }
                    Spacer(Modifier.height(10.dp))
                    PilihSegmen(listOf("480p", "720p", "Terbaik"), kualitasUn) {
                        kualitasUn = it
                        Setelan.setKualitasUnduhan(ctx, it)
                    }
                }
                GarisMenu()
                BarisSaklar("putar", "Pemanasan hanya di Wi-Fi", "Video siap lebih cepat", panasWifi) {
                    panasWifi = it
                    Setelan.setPemanasanHanyaWifi(ctx, it)
                }
                GarisMenu()
                BarisSaklar("geser", "Hemat data", "Video 480p di data seluler", hemat) {
                    hemat = it
                    Setelan.setHematData(ctx, it)
                }
            }

            // ---------- Izin ----------
            Spacer(Modifier.height(18.dp))
            JudulMenu("Izin")
            KartuBagian {
                BarisIzin(
                    "lonceng",
                    "Notifikasi",
                    "Episode baru & pengingat",
                    notifAktif,
                    if (notifAktif) "Aktif" else "Mati",
                ) {
                    if (notifAktif || Build.VERSION.SDK_INT < 33) {
                        bukaPengaturanNotifikasi(ctx)
                    } else {
                        try {
                            peminta.launch("android.permission.POST_NOTIFICATIONS")
                        } catch (e: Exception) {
                            bukaPengaturanNotifikasi(ctx)
                        }
                    }
                }
                GarisMenu()
                BarisIzin(
                    "layarpenuh",
                    "Picture in picture",
                    if (pipAda) "Jendela kecil saat keluar" else "Tidak didukung HP ini",
                    pipOk,
                    if (!pipAda) {
                        "Mati"
                    } else if (pipOk) {
                        "Aktif"
                    } else {
                        "Mati"
                    },
                ) {
                    if (pipAda) bukaPengaturanPip(ctx)
                }
            }
        }
    }
}

// ---------- komponen kecil halaman Pengaturan ----------
@Composable
private fun KartuBagian(isi: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(Kartu),
        content = isi,
    )
}

// ikon dalam kotak bulat tipis berwarna aksen
@Composable
private fun UbinIkon(ikon: String) {
    Box(
        Modifier
            .size(34.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Zamrud.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) { Ikon(ikon, Modifier.size(18.dp), Zamrud) }
}

@Composable
private fun RowScope.ButirWarna(
    warna: Color?,
    dipilih: Boolean,
    onKlik: () -> Unit,
) {
    val isi =
        if (warna != null) {
            Modifier.background(warna)
        } else {
            Modifier.background(
                Brush.sweepGradient(
                    listOf(
                        Color(0xFFFF5A5F),
                        Color(0xFFF5C542),
                        Color(0xFF8BD450),
                        Color(0xFF2EC8D8),
                        Color(0xFF9B7BFF),
                        Color(0xFFFF5A5F),
                    ),
                ),
            )
        }
    Box(
        Modifier
            .weight(1f)
            .height(38.dp)
            .clickable { onKlik() },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(if (dipilih) 28.dp else 24.dp)
                .clip(CircleShape)
                .then(isi)
                .border(if (dipilih) 2.dp else 0.dp, Teks, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (dipilih) Ikon("centang", Modifier.size(15.dp), Color(0xFF06231A))
        }
    }
}

@Composable
private fun PilihSegmen(
    pilihan: List<String>,
    terpilih: Int,
    onPilih: (Int) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Latar)
            .padding(3.dp),
    ) {
        pilihan.forEachIndexed { i, t ->
            val aktif = i == terpilih
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .background(if (aktif) Zamrud else Color.Transparent)
                    .clickable { onPilih(i) }
                    .padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    t,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (aktif) DiAtasZamrud else Redup,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun BarisSaklar(
    ikon: String,
    judul: String,
    ket: String,
    nilai: Boolean,
    onUbah: (Boolean) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onUbah(!nilai) }
            .padding(start = 16.dp, end = 10.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UbinIkon(ikon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(judul, fontSize = 15.sp, color = Teks, maxLines = 1)
            Text(ket, fontSize = 12.sp, color = Samar, maxLines = 1)
        }
        Switch(
            checked = nilai,
            onCheckedChange = onUbah,
            modifier = Modifier.scale(0.85f),
            colors =
                SwitchDefaults.colors(
                    checkedThumbColor = DiAtasZamrud,
                    checkedTrackColor = Zamrud,
                    checkedBorderColor = Zamrud,
                    uncheckedThumbColor = Samar,
                    uncheckedTrackColor = Kartu2,
                    uncheckedBorderColor = Garis,
                ),
        )
    }
}

@Composable
private fun BarisIzin(
    ikon: String,
    judul: String,
    ket: String,
    aktif: Boolean,
    label: String,
    onKlik: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { onKlik() }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        UbinIkon(ikon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(judul, fontSize = 15.sp, color = Teks, maxLines = 1)
            Text(ket, fontSize = 12.sp, color = Samar, maxLines = 1)
        }
        Spacer(Modifier.width(10.dp))
        val warna = if (aktif) Zamrud else MerahLembut
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            color = warna,
            maxLines = 1,
            modifier =
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(warna.copy(alpha = 0.14f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}
