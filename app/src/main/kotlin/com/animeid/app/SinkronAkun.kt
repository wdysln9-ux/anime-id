@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.content.Context
import org.json.JSONObject

// ================= Sinkron akun (Firestore) =================
// Favorit, progres, posisi per episode, riwayat, dan pengingat disalin ke
// Firestore (proyek anime-id-login) supaya ganti HP tidak menghilangkan
// data penonton. Satu dokumen per pengguna: pengguna/{uid}, bidang
// "paket" berisi JSON kecil berbentuk sama dengan penyimpanan lokal.
// Gabung saat masuk: yang lebih baru menang per judul; favorit dan
// pengingat: pertama kali di perangkat ini digabung utuh, sesudahnya sisi yang
// terakhir diubah menang utuh (supaya yang sengaja dihapus tidak hidup lagi);
// posisi jauh hanya mengisi kunci yang belum ada setempat.
// Semua kegagalan jaringan diabaikan diam-diam — data
// lokal tetap raja dan aplikasi tidak pernah menunggu sinkron.
// Firebase biasanya sudah dimulai otomatis oleh plugin google-services
// (app/google-services.json). pastikanFirebase() hanya cadangan: bila belum
// ada FirebaseApp, ia dibuat dari konstanta di bawah.
internal object SinkronAkun {
    private const val APP_ID = "1:922679004228:android:1cec1f3495fa83ac17c011"
    private const val API_KEY = "AIzaSyBcGA4wx8ebOvHg05SRSI4tj0iw0EnoljM"
    private const val PROYEK = "anime-id-login"
    private val latar =
        java.util.concurrent.Executors
            .newSingleThreadExecutor()
    private val penunda = android.os.Handler(android.os.Looper.getMainLooper())
    private var tugasKirim: Runnable? = null

    @Volatile private var sibukMuat = false

    fun pastikanFirebase(ctx: Context) {
        try {
            val app = ctx.applicationContext
            if (com.google.firebase.FirebaseApp
                    .getApps(app)
                    .isEmpty()
            ) {
                val opsi =
                    com.google.firebase.FirebaseOptions
                        .Builder()
                        .setApplicationId(APP_ID)
                        .setApiKey(API_KEY)
                        .setProjectId(PROYEK)
                        .build()
                com.google.firebase.FirebaseApp
                    .initializeApp(app, opsi)
            }
        } catch (e: Exception) {
            android.util.Log.w("SinkronAkun", "Firebase gagal diinisialisasi", e)
        }
    }

    // uid pengguna ini di Firebase (dipakai juga KomentarBersama).
    fun uidSaya(): String? =
        try {
            com.google.firebase.auth.FirebaseAuth
                .getInstance()
                .currentUser
                ?.uid
        } catch (e: Exception) {
            null
        }

    // Dipanggil sesudah masuk Google berhasil: token id Google ditukar
    // menjadi sesi Firebase, lalu paket jauh digabung ke lokal.
    fun masukFirebase(
        ctx: Context,
        idToken: String,
    ) {
        pastikanFirebase(ctx)
        try {
            val kred =
                com.google.firebase.auth.GoogleAuthProvider
                    .getCredential(idToken, null)
            com.google.firebase.auth.FirebaseAuth
                .getInstance()
                .signInWithCredential(kred)
                .addOnSuccessListener { muatGabung(ctx) {} }
        } catch (e: Exception) {
        }
    }

    fun keluarFirebase() {
        try {
            com.google.firebase.auth.FirebaseAuth
                .getInstance()
                .signOut()
        } catch (e: Exception) {
        }
    }

    private fun paketLokal(ctx: Context): org.json.JSONObject {
        val p = prefs(ctx)
        val o = org.json.JSONObject()
        o.put("versi", 1)
        o.put("diperbarui", System.currentTimeMillis())
        o.put("favorit", org.json.JSONArray(bacaFavorit(ctx).toList()))
        o.put("pengingat", org.json.JSONArray(bacaPengingat(ctx).toList()))
        o.put("lanjut", org.json.JSONArray(p.getStringSet("lanjut", emptySet())?.toList() ?: emptyList<String>()))
        o.put("riwayat", org.json.JSONArray(p.getStringSet("riwayat", emptySet())?.toList() ?: emptyList<String>()))
        val posisi = org.json.JSONObject()
        for ((k, v) in p.all) {
            if (k.startsWith("pos_") && v is Int) posisi.put(k.removePrefix("pos_"), v)
        }
        o.put("posisi", posisi)
        o.put("favoritTs", p.getLong("favorit_ts", 0L))
        o.put("pengingatTs", p.getLong("pengingat_ts", 0L))
        return o
    }

    private fun gabungPaket(
        ctx: Context,
        jauh: org.json.JSONObject,
        uid: String,
    ) {
        val p = prefs(ctx)
        val e = p.edit()
        // Pertama kali akun ini bertemu perangkat ini: gabung utuh (tidak ada yang hilang).
        // Sesudahnya, bila kedua sisi punya stempel waktu, sisi yang terakhir diubah menang
        // utuh — jadi favorit/pengingat yang sengaja dihapus tidak hidup lagi dari cloud.
        val pernahSinkron = p.getString("sinkron_uid", null) == uid

        fun gabungHimpunan(
            kunciJson: String,
            kunciTsJson: String,
            kunciPrefs: String,
            kunciTsPrefs: String,
            lokal: Set<String>,
        ) {
            val arr = jauh.optJSONArray(kunciJson) ?: return
            val dariJauh = HashSet<String>()
            for (i in 0 until arr.length()) dariJauh.add(arr.optString(i))
            val tsLokal = p.getLong(kunciTsPrefs, 0L)
            val tsJauh = jauh.optLong(kunciTsJson, 0L)
            val hasil =
                if (pernahSinkron && tsLokal > 0L && tsJauh > 0L) {
                    if (tsJauh > tsLokal) dariJauh else lokal
                } else {
                    lokal + dariJauh
                }
            e.putStringSet(kunciPrefs, hasil)
            val tsBaru = maxOf(tsLokal, tsJauh)
            if (tsBaru > 0L) e.putLong(kunciTsPrefs, tsBaru)
        }
        gabungHimpunan("favorit", "favoritTs", "favorit", "favorit_ts", bacaFavorit(ctx))
        gabungHimpunan("pengingat", "pengingatTs", "pengingat", "pengingat_ts", bacaPengingat(ctx))

        fun petaLanjut(set: Set<String>): HashMap<String, String> {
            val m = HashMap<String, String>()
            for (s in set) {
                val b = s.split("|")
                val id = b.getOrNull(0) ?: continue
                val wBaru = b.getOrNull(4)?.toLongOrNull() ?: 0L
                val wLama = m[id]?.split("|")?.getOrNull(4)?.toLongOrNull() ?: -1L
                if (wBaru > wLama) m[id] = s
            }
            return m
        }
        val lanjut = petaLanjut(p.getStringSet("lanjut", emptySet())?.toSet() ?: emptySet())
        val arrL = jauh.optJSONArray("lanjut")
        if (arrL != null) {
            val setJauh = HashSet<String>()
            for (i in 0 until arrL.length()) setJauh.add(arrL.optString(i))
            for ((id, s) in petaLanjut(setJauh)) {
                val wLama = lanjut[id]?.split("|")?.getOrNull(4)?.toLongOrNull() ?: -1L
                val wBaru = s.split("|").getOrNull(4)?.toLongOrNull() ?: 0L
                if (wBaru > wLama) lanjut[id] = s
            }
        }
        e.putStringSet("lanjut", lanjut.values.toSet())

        fun petaRiwayat(set: Set<String>): HashMap<String, Long> {
            val m = HashMap<String, Long>()
            for (s in set) {
                val b = s.split("|")
                val id = b.getOrNull(0) ?: continue
                val w = b.getOrNull(1)?.toLongOrNull() ?: 0L
                if (w > (m[id] ?: -1L)) m[id] = w
            }
            return m
        }
        val riw = petaRiwayat(p.getStringSet("riwayat", emptySet())?.toSet() ?: emptySet())
        val arrR = jauh.optJSONArray("riwayat")
        if (arrR != null) {
            val setJauh = HashSet<String>()
            for (i in 0 until arrR.length()) setJauh.add(arrR.optString(i))
            for ((id, w) in petaRiwayat(setJauh)) if (w > (riw[id] ?: -1L)) riw[id] = w
        }
        e.putStringSet(
            "riwayat",
            riw.entries
                .sortedByDescending { it.value }
                .take(100)
                .map { "${it.key}|${it.value}" }
                .toSet(),
        )
        val posJauh = jauh.optJSONObject("posisi")
        if (posJauh != null) {
            val kunci = posJauh.keys()
            while (kunci.hasNext()) {
                val k = kunci.next()
                val penuh = "pos_$k"
                if (!p.contains(penuh)) e.putInt(penuh, posJauh.optInt(k))
            }
        }
        e.putString("sinkron_uid", uid)
        e.apply()
    }

    fun muatGabung(
        ctx: Context,
        selesai: () -> Unit,
    ) {
        pastikanFirebase(ctx)
        if (sibukMuat) {
            selesai()
            return
        }
        val app = ctx.applicationContext
        latar.execute {
            val auth =
                try {
                    com.google.firebase.auth.FirebaseAuth
                        .getInstance()
                } catch (e: Exception) {
                    null
                }
            if (auth == null) {
                selesai()
                return@execute
            }
            if (auth.currentUser == null) {
                // Sesi Firebase mungkin masih dipulihkan atau token Google
                // baru saja ditukar; tunggu sekali keadaan masuk berubah.
                val latch = java.util.concurrent.CountDownLatch(1)
                val dengar =
                    com.google.firebase.auth.FirebaseAuth.AuthStateListener { a ->
                        if (a.currentUser != null) latch.countDown()
                    }
                auth.addAuthStateListener(dengar)
                try {
                    latch.await(15, java.util.concurrent.TimeUnit.SECONDS)
                } catch (e: Exception) {
                }
                auth.removeAuthStateListener(dengar)
            }
            val uid = auth.currentUser?.uid
            if (uid == null) {
                selesai()
                return@execute
            }
            sibukMuat = true
            try {
                com.google.firebase.firestore.FirebaseFirestore
                    .getInstance()
                    .collection("pengguna")
                    .document(uid)
                    .get()
                    .addOnSuccessListener { dok ->
                        try {
                            val teks = dok.getString("paket")
                            if (teks != null) gabungPaket(app, org.json.JSONObject(teks), uid)
                        } catch (e: Exception) {
                        }
                        sibukMuat = false
                        selesai()
                        jadwalkan(app)
                    }.addOnFailureListener {
                        sibukMuat = false
                        selesai()
                    }
            } catch (e: Exception) {
                sibukMuat = false
                selesai()
            }
        }
    }

    // Unggah paket terbaru, dijeda 5 detik dari perubahan terakhir.
    fun jadwalkan(ctx: Context) {
        val app = ctx.applicationContext
        // Dipanggil juga dari Worker (thread latar): `tugasKirim` hanya disentuh di thread utama.
        penunda.post {
            tugasKirim?.let { penunda.removeCallbacks(it) }
            val t = Runnable { kirim(app) }
            tugasKirim = t
            penunda.postDelayed(t, 5000)
        }
    }

    private fun kirim(ctx: Context) {
        pastikanFirebase(ctx)
        val uid = uidSaya() ?: return
        latar.execute {
            try {
                val paket = paketLokal(ctx)
                val data =
                    hashMapOf<String, Any>(
                        "paket" to paket.toString(),
                        "diperbarui" to paket.optLong("diperbarui"),
                    )
                com.google.firebase.firestore.FirebaseFirestore
                    .getInstance()
                    .collection("pengguna")
                    .document(uid)
                    .set(data)
            } catch (e: Exception) {
            }
        }
    }
}
