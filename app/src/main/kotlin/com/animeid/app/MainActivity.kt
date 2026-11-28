@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.media3.common.util.UnstableApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest

class MainActivity : ComponentActivity() {
    @UnstableApi
    override fun onCreate(savedInstanceState: Bundle?) {
        // Layar pembuka gelap: ditahan sampai katalog siap (maks. 1 detik) lalu
        // dilepas tanpa animasi keluar bawaan sistem -> tidak ada kilatan putih.
        val splash = installSplashScreen()
        val mulai = android.os.SystemClock.uptimeMillis()
        splash.setKeepOnScreenCondition {
            !KatalogSumber.siap && android.os.SystemClock.uptimeMillis() - mulai < 1000L
        }
        splash.setOnExitAnimationListener { it.remove() }
        super.onCreate(savedInstanceState)
        // tema pilihan pengguna dimuat SEBELUM tampilan apa pun digambar
        Setelan.muatTema(this)
        // latar jendela disamakan dengan latar aplikasi sejak awal — membunuh kedip putih saat mulai
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Latar.toArgb()))
        // ikon status bar & nav bar terang di atas latar gelap
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        // Mulai muat katalog SEKARANG (sebelum Compose tampil): isi dari cache disk
        // langsung, jaringan jalan di latar. Aplikasi() memanggil muat() lagi,
        // tapi dijaga flag `jalan` jadi tidak dobel.
        KonfigPabrik.berkas = java.io.File(applicationContext.filesDir, "pabrik_cache.json")
        KatalogSumber.muatLatar()
        // izin pemberitahuan (Android 13+): untuk kabar episode baru judul favorit
        if (android.os.Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission("android.permission.POST_NOTIFICATIONS") != android.content.pm.PackageManager.PERMISSION_GRANTED &&
            !prefs(this).getBoolean("izin_notif_ditanya", false)
        ) {
            // ditanya sekali saja: tanpa penanda ini dialog muncul lagi di tiap pembukaan aplikasi
            prefs(this).edit().putBoolean("izin_notif_ditanya", true).apply()
            try {
                requestPermissions(arrayOf("android.permission.POST_NOTIFICATIONS"), 7101)
            } catch (e: Exception) {
                // abaikan
            }
        }
        // pemeriksa latar: kabar rilis tetap datang walau aplikasi tertutup
        jadwalkanPemeriksaanKabar(applicationContext)
        // dibuka dari notifikasi (bukan pemulihan setelah proses dimatikan/diputar ulang)
        if (savedInstanceState == null) KeadaanBuka.id = intent?.getStringExtra(KeadaanBuka.EKSTRA)
        setContent {
            // perbarui parameter PiP (masuk otomatis, area video, ikon putar/jeda) saat berubah
            LaunchedEffect(Unit) {
                androidx.compose.runtime
                    .snapshotFlow {
                        listOf<Any?>(layakPip(), KeadaanPip.rect, KeadaanPip.sedangMain)
                    }.collectLatest {
                        delay(150)
                        perbaruiPip()
                    }
            }
            // latar jendela ikut berganti saat tema diubah dari Pengaturan
            LaunchedEffect(Latar) {
                if (!KeadaanPip.sedangPip) {
                    window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Latar.toArgb()))
                }
            }
            TemaAnime { Aplikasi() }
        }
    }

    // Notifikasi diketuk saat aplikasi sudah terbuka (SINGLE_TOP): Activity dipakai ulang.
    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        intent.getStringExtra(KeadaanBuka.EKSTRA)?.let { KeadaanBuka.id = it }
    }

    // Nonton jendela kecil (PiP): meninggalkan aplikasi saat halaman putar atau mini pemutar
    // tampil -> video mengecil jadi jendela melayang 16:9 dan tetap jalan. Tampilan di dalam
    // jendela dibuat sama dengan kartu mini: video 16:9 penuh tanpa kontrol, garis progres 2dp,
    // latar hitam. Ukuran, sudut, dan bayangan jendela diatur sistem Android (bisa dicubit pengguna).
    private val aksiPip = "com.animeid.app.PIP_PUTAR_JEDA"
    private var penerimaAktif = false
    private val penerimaPip =
        object : android.content.BroadcastReceiver() {
            override fun onReceive(
                context: android.content.Context?,
                intent: android.content.Intent?,
            ) {
                if (intent?.action != aksiPip) return
                KeadaanPip.pemutar?.let { if (it.playWhenReady) it.pause() else it.play() }
                perbaruiPip()
            }
        }

    private fun layakPip() = KeadaanPip.halamanPutarAktif || KeadaanMini.judul != null

    private fun paramPip(): android.app.PictureInPictureParams {
        val b =
            android.app.PictureInPictureParams
                .Builder()
                .setAspectRatio(android.util.Rational(16, 9))
        KeadaanPip.rect?.let { if (!it.isEmpty) b.setSourceRectHint(it) }
        val main = KeadaanPip.pemutar?.playWhenReady ?: KeadaanPip.sedangMain
        val label = if (main) "Jeda" else "Putar"
        val ikon =
            android.graphics.drawable.Icon.createWithResource(
                this,
                if (main) R.drawable.ic_pip_jeda else R.drawable.ic_pip_putar,
            )
        val aksi =
            android.app.PendingIntent.getBroadcast(
                this,
                0,
                android.content.Intent(aksiPip).setPackage(packageName),
                android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
            )
        b.setActions(listOf(android.app.RemoteAction(ikon, label, label, aksi)))
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            // masuk PiP mulus saat geser Beranda (gestur), hanya bila ada video yang diputar
            b.setAutoEnterEnabled(layakPip())
            b.setSeamlessResizeEnabled(true)
        }
        return b.build()
    }

    private fun perbaruiPip() {
        try {
            setPictureInPictureParams(paramPip())
        } catch (e: Exception) {
            // abaikan
        }
    }

    private fun lepasPenerimaPip() {
        if (penerimaAktif) {
            try {
                unregisterReceiver(penerimaPip)
            } catch (e: Exception) {
                // abaikan
            }
            penerimaAktif = false
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: android.content.res.Configuration,
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        KeadaanPip.sedangPip = isInPictureInPictureMode
        if (isInPictureInPictureMode) {
            // tanpa celah warna di tepi jendela kecil: latar hitam seperti kartu mini
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(android.graphics.Color.BLACK))
            if (!penerimaAktif) {
                androidx.core.content.ContextCompat.registerReceiver(
                    this,
                    penerimaPip,
                    android.content.IntentFilter(aksiPip),
                    androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED,
                )
                penerimaAktif = true
            }
            perbaruiPip()
        } else {
            window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Latar.toArgb()))
            lepasPenerimaPip()
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (layakPip() && !isInPictureInPictureMode) {
            try {
                enterPictureInPictureMode(paramPip())
            } catch (e: Exception) {
                // abaikan
            }
        }
    }

    override fun onDestroy() {
        lepasPenerimaPip()
        super.onDestroy()
    }
}
