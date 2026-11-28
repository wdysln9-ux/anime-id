@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import android.content.Context
import androidx.compose.foundation.layout.size
import androidx.compose.ui.graphics.Color
import org.json.JSONObject

// Komentar ASLI: ditulis pengguna yang masuk dengan Google. Salinan kerja
// tersimpan di HP per judul+episode (prefs); sesudah paket komentar bersama
// (2026-11-25) komentar juga dibagikan lewat Firestore — lihat KomentarBersama.
// Tidak ada komentar contoh/palsu.
data class Komentar(
    val id: Long,
    val nama: String,
    val foto: String,
    val teks: String,
    val waktuMs: Long,
    val suka: Boolean = false,
    // uid penulis di Firebase. Kosong = komentar setempat warisan (ditulis
    // sebelum paket komentar bersama, atau saat sesi Firebase belum ada);
    // komentar seperti itu dianggap milik pengguna perangkat ini.
    val uid: String = "",
)

internal fun kunciKomentar(
    idJudul: String,
    indeksEp: Int,
) = "komentar_${idJudul}_$indeksEp"

internal fun bacaKomentar(
    ctx: Context,
    idJudul: String,
    indeksEp: Int,
): List<Komentar> {
    val mentah = prefs(ctx).getString(kunciKomentar(idJudul, indeksEp), null) ?: return emptyList()
    return try {
        val arr = org.json.JSONArray(mentah)
        val hasil = ArrayList<Komentar>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            hasil.add(
                Komentar(
                    o.getLong("id"),
                    o.getString("nama"),
                    o.optString("foto"),
                    o.getString("teks"),
                    o.getLong("waktu"),
                    o.optBoolean("suka"),
                    o.optString("uid"),
                ),
            )
        }
        hasil
    } catch (e: Exception) {
        emptyList()
    }
}

internal fun simpanKomentar(
    ctx: Context,
    idJudul: String,
    indeksEp: Int,
    daftar: List<Komentar>,
) {
    val arr = org.json.JSONArray()
    for (k in daftar) {
        arr.put(
            org.json
                .JSONObject()
                .put("id", k.id)
                .put("nama", k.nama)
                .put("foto", k.foto)
                .put("teks", k.teks)
                .put("waktu", k.waktuMs)
                .put("suka", k.suka)
                .put("uid", k.uid),
        )
    }
    prefs(ctx).edit().putString(kunciKomentar(idJudul, indeksEp), arr.toString()).apply()
}

// ================= Komentar Bersama (Firestore) =================
// Paket komentar bersama (perintah pengguna 2026-11-25, "terapkan semua"):
// komentar per judul+episode juga disimpan di Firestore proyek
// anime-id-login — koleksi komentar/{idJudul}/episode/{indeksEp}/isi/{idKomentar} —
// supaya penonton yang masuk Google membaca tulisan yang sama di semua
// perangkat. Bentuk dokumen mengikuti firestore.rules yang sudah terbit:
// uid, nama, foto, teks, waktu, suka (JUMLAH suka bersama; aturan mengizinkan
// pengguna masuk mana pun mengubah bidang "suka" saja). Bidang suka setempat
// di Komentar tetap penanda "saya menyukai ini" di perangkat ini; jumlah
// bersama digeser +1/-1 mengikuti penanda itu.
// Pengguna yang belum masuk Firebase: semua jalan di sini diam saja dan
// komentar setempat (prefs) berlaku persis seperti sebelumnya — sama seperti
// filosofi SinkronAkun, kegagalan jaringan/aturan tidak pernah mengganggu.
internal object KomentarBersama {
    private fun koleksiIsi(
        idJudul: String,
        indeksEp: Int,
    ) = com.google.firebase.firestore.FirebaseFirestore
        .getInstance()
        .collection("komentar")
        .document(idJudul)
        .collection("episode")
        .document(indeksEp.toString())
        .collection("isi")

    // Id dokumen ditentukan dari waktu tulis + uid penulis: unik per penulis
    // dan bisa dibangun ulang dari Komentar mana pun yang sudah bersama.
    private fun idDokumen(k: Komentar) = "${k.waktuMs}_${k.uid}"

    private fun dariDokumen(d: com.google.firebase.firestore.DocumentSnapshot): Komentar? {
        val waktu = d.getLong("waktu") ?: return null
        return Komentar(
            id = waktu,
            nama = d.getString("nama") ?: "",
            foto = d.getString("foto") ?: "",
            teks = d.getString("teks") ?: "",
            waktuMs = waktu,
            suka = false,
            uid = d.getString("uid") ?: "",
        )
    }

    // Ambil komentar bersama, gabung dengan daftar setempat, serahkan hasil
    // gabungan lewat selesai (utas utama). Gabung: komentar setempat yang
    // milik pengguna ini (uid kosong = warisan, atau uid saya) diunggah dulu
    // dengan gabung-tulis yang TIDAK menyentuh jumlah suka, supaya komentar
    // yang ditulis saat luring ikut tersinkron; penanda suka setempat
    // dipertahankan per komentar; urutan terbaru di depan. Bila belum masuk
    // atau gagal: selesai(null) dan pemanggil membiarkan daftar setempat.
    fun muat(
        ctx: Context,
        idJudul: String,
        indeksEp: Int,
        setempat: List<Komentar>,
        selesai: (List<Komentar>?) -> Unit,
    ) {
        SinkronAkun.pastikanFirebase(ctx)
        val uid = SinkronAkun.uidSaya()
        if (uid == null) {
            selesai(null)
            return
        }
        try {
            for (k in setempat) {
                if (k.uid.isBlank() || k.uid == uid) {
                    unggah(idJudul, indeksEp, if (k.uid.isBlank()) k.copy(uid = uid) else k, adopsi = true)
                }
            }
            koleksiIsi(idJudul, indeksEp)
                .orderBy("waktu", com.google.firebase.firestore.Query.Direction.DESCENDING)
                .limit(100)
                .get()
                .addOnSuccessListener { hasil ->
                    try {
                        val sukaSetempat = HashMap<String, Boolean>()
                        for (k in setempat) {
                            val u = if (k.uid.isBlank()) uid else k.uid
                            sukaSetempat["${k.waktuMs}|$u"] = k.suka
                        }
                        val gabung = LinkedHashMap<String, Komentar>()
                        for (d in hasil.documents) {
                            val k = dariDokumen(d) ?: continue
                            val kunci = "${k.waktuMs}|${k.uid}"
                            gabung[kunci] = k.copy(suka = sukaSetempat[kunci] ?: false)
                        }
                        for (k in setempat) {
                            val kk = if (k.uid.isBlank()) k.copy(uid = uid) else k
                            val kunci = "${kk.waktuMs}|${kk.uid}"
                            if (!gabung.containsKey(kunci)) gabung[kunci] = kk
                        }
                        selesai(gabung.values.sortedByDescending { it.waktuMs })
                    } catch (e: Exception) {
                        selesai(null)
                    }
                }.addOnFailureListener { selesai(null) }
        } catch (e: Exception) {
            selesai(null)
        }
    }

    // Tulis satu komentar ke Firestore (diam bila uid kosong / gagal).
    // adopsi=true: gabung-tulis tanpa bidang suka — mengunggah komentar lama
    // atau yang sempat luring tanpa menghapus jumlah suka yang sudah terkumpul.
    fun unggah(
        idJudul: String,
        indeksEp: Int,
        k: Komentar,
        adopsi: Boolean = false,
    ) {
        if (k.uid.isBlank()) return
        try {
            val data =
                hashMapOf<String, Any>(
                    "uid" to k.uid,
                    "nama" to k.nama,
                    "foto" to k.foto,
                    "teks" to k.teks,
                    "waktu" to k.waktuMs,
                )
            val dok = koleksiIsi(idJudul, indeksEp).document(idDokumen(k))
            if (adopsi) {
                dok.set(
                    data,
                    com.google.firebase.firestore.SetOptions
                        .merge(),
                )
            } else {
                data["suka"] = 0L
                dok.set(data)
            }
        } catch (e: Exception) {
        }
    }

    // Hapus komentar bersama (aturan Firestore hanya mengizinkan penulisnya).
    fun hapus(
        idJudul: String,
        indeksEp: Int,
        k: Komentar,
    ) {
        if (k.uid.isBlank()) return
        try {
            koleksiIsi(idJudul, indeksEp).document(idDokumen(k)).delete()
        } catch (e: Exception) {
        }
    }

    // Geser jumlah suka bersama mengikuti penanda suka setempat yang baru.
    fun suka(
        idJudul: String,
        indeksEp: Int,
        k: Komentar,
        menyukai: Boolean,
    ) {
        if (k.uid.isBlank()) return
        try {
            koleksiIsi(idJudul, indeksEp)
                .document(idDokumen(k))
                .update(
                    "suka",
                    com.google.firebase.firestore.FieldValue
                        .increment(if (menyukai) 1L else -1L),
                )
        } catch (e: Exception) {
        }
    }
}

internal fun fmtRelatif(ms: Long): String {
    val selisih = System.currentTimeMillis() - ms
    val menit = selisih / 60000
    val jam = menit / 60
    val hari = jam / 24
    return when {
        selisih < 60000 -> "Baru saja"
        menit < 60 -> "$menit menit lalu"
        jam < 24 -> "$jam jam lalu"
        hari == 1L -> "Kemarin"
        hari < 30 -> "$hari hari lalu"
        else -> java.text.SimpleDateFormat("d MMM yyyy", java.util.Locale("id", "ID")).format(java.util.Date(ms))
    }
}

internal fun warnaNama(nama: String): Color {
    val pilihan = listOf(0xFF7A5C3E, 0xFF3E4A7A, 0xFF3E7A5C, 0xFF6B3E7A, 0xFF7A3E4E, 0xFF3E6B7A)
    return Color(pilihan[nama.hashCode().mod(pilihan.size)])
}
