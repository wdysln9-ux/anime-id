@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import org.json.JSONObject

// ================= Model =================
data class Episode(
    val number: Int,
    val playlist: String?,
)

data class Judul(
    val id: String,
    val judul: String,
    val poster: String,
    val banner: String,
    val sinopsis: String,
    val tahun: Int,
    val skor: Double,
    val status: String,
    val genres: List<String>,
    val repo: String?,
    val pin: String?,
    val episodes: List<Episode>,
    // asal karya: "" / "anime" untuk anime Jepang, "donghua" untuk animasi Tiongkok.
    // Diisi dari indeks katalog (bidang "jenis"); judul lama tanpa bidang itu = anime.
    val jenis: String = "",
    // tanggal judul ini (atau episode terbarunya) masuk katalog, format "yyyy-MM-dd",
    // dari bidang "segar" di indeks. Dipakai baris "Baru Ditambahkan": urutan segar
    // dan lencana BARU yang kedaluwarsa sesudah 14 hari (gaya aplikasi populer).
    val segar: String = "",
    // jumlah episode menurut indeks katalog (bidang "jumlahEpisode"). Entri indeks
    // tidak membawa daftar episode, jadi tanpa bidang ini seri terbaca 0 episode
    // sebelum halaman detailnya dibuka.
    val jumlahTercatat: Int = 0,
    // titik fokus mendatar banner: -1 = kiri penuh, 0 = tengah, 1 = kanan penuh
    // (bidang "fokus" di katalog). Banner yang tokohnya di pinggir wajib digeser
    // supaya potongannya rapi — tidak kosong dan tokohnya tidak kepotong.
    val fokus: Float = 0f,
    // penanda film EKSPLISIT dari katalog (bidang "film": true pada entri indeks /
    // berkas judul). Hanya film asli yang ditandai pabrik; bidang absen = BUKAN
    // film. Dulu label Film diturunkan dari jumlahEpisode <= 1 sehingga seri satu
    // episode ikut berlabel Film — penurunan itu dibuang 2026-11-25.
    val film: Boolean = false,
    // tipe tayang dari katalog (bidang "tipe" atau "format" pada entri indeks / berkas
    // judul): TV, ONA, OVA, Film, Special. Kosong = belum dicatat katalog; tampilan
    // memakai tipeJudul() yang punya cadangan.
    val tipe: String = "",
) {
    val jumlahEpisode: Int get() = if (episodes.isNotEmpty()) episodes.size else jumlahTercatat
}

// Judul katalog ada yang huruf besar semua — rapikan tampilannya kata per kata
fun rapikanJudul(s: String): String {
    val tetap = setOf("TV", "OVA", "ONA", "II", "III", "IV", "V", "VI", "VII", "VIII", "IX", "X")
    return s.split(" ").joinToString(" ") { kata ->
        val huruf = kata.filter { it.isLetter() }
        if (huruf.length >= 2 && huruf.all { it.isUpperCase() } && kata.uppercase() !in tetap) {
            kata.lowercase().replaceFirstChar { it.uppercase() }
        } else {
            kata
        }
    }
}

// Masih pantas menyandang lencana BARU: tanggal segar judul berjarak
// paling lama 14 hari dari hari ini (gaya aplikasi populer: lencana
// kesegaran kedaluwarsa, tidak menempel selamanya).
fun masihSegar(j: Judul): Boolean {
    if (j.segar.isBlank()) return false
    val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
    val tSegar =
        try {
            fmt.parse(j.segar)?.time
        } catch (e: Exception) {
            null
        } ?: return false
    val tKini = fmt.parse(fmt.format(java.util.Date()))?.time ?: return false
    val selisihHari = (tKini - tSegar) / 86_400_000L
    return selisihHari in 0..14
}

object KonfigPabrik {
    // Buku alamat hanya dari Cloudflare Pages — cermin lama dibersihkan
    // total dari aplikasi atas perintah pengguna 2026-11-23 23:14 WIB.
    val cerminPintu =
        listOf(
            "https://animeid-katalog.pages.dev/Etalase.json",
        )
    var siap: Boolean by mutableStateOf(false)
    var akar: JSONObject? = null

    // berkas cache Etalase.json di penyimpanan internal; diisi dari Aplikasi()
    var berkas: java.io.File? = null

    // Tahap 1 (cepat, hanya disk): pakai salinan terakhir Etalase.json bila ada,
    // jadi alamat indeks sudah diketahui tanpa menunggu jaringan.
    fun muatCache() {
        if (akar != null) return
        try {
            val teks = berkas?.takeIf { it.exists() }?.readText() ?: return
            akar = JSONObject(teks)
            siap = true
        } catch (e: Exception) {
            hapusSalinan(berkas)
        }
    }

    // Tahap 2 (jaringan, di latar): periksa pembaruan. Memakai ETag, jadi bila
    // tidak berubah server hanya menjawab 304 tanpa isi.
    suspend fun segarkan() {
        withContext(Dispatchers.IO) {
            val et = bacaEtag(berkas)
            val h =
                balapTeks(cerminPintu, et?.first, et?.second) {
                    it.contains("\"sumber\"") || it.contains("\"indeks\"")
                } ?: return@withContext
            if (h.teks == TIDAK_BERUBAH) return@withContext
            try {
                akar = JSONObject(h.teks)
                siap = true
                try {
                    tulisAtomik(berkas, h.teks)
                } catch (e: Exception) {
                }
                tulisEtag(berkas, h.url, h.etag)
            } catch (e: Exception) {
            }
        }
    }

    suspend fun muat() {
        withContext(Dispatchers.IO) { muatCache() }
        segarkan()
    }

    fun sumber(id: String): JSONObject? {
        val arr = akar?.optJSONArray("sumber") ?: return null
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("id") == id) return o
        }
        return null
    }

    fun baseUrl(
        id: String,
        bawaan: String,
    ): String = sumber(id)?.optString("baseUrl")?.ifBlank { null } ?: bawaan

    fun aturan(id: String): JSONObject? = akar?.optJSONObject("aturan")?.optJSONObject(id)

    // Etalase v4: daftar cermin berkas indeks katalog hasil pabrik.
    fun daftarIndeks(): List<String> {
        val arr = akar?.optJSONArray("indeks") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).ifBlank { null } }
    }

    // Etalase v4: daftar dasar alamat berkas judul; berkas satu judul =
    // dasar + <id> + ".json", dicoba berurutan sampai berhasil.
    fun daftarDasarJudul(): List<String> {
        val arr = akar?.optJSONArray("dasarJudul") ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).ifBlank { null } }
    }
}

// Kunci dedupe judul: bagian id sebelum "/" (sumber + nomor id anime,
// TANPA slug). Satu anime bisa muncul dengan beberapa slug berbeda
// (slug lama/baru, tautan sidebar) — nomornya tetap sama, jadi
// dedupe wajib memakai nomor, bukan id utuh, supaya tidak dobel.
fun kunciJudul(id: String): String = id.substringBefore('/')

// Lencana pembeda varian: satu seri di katalog sumber bisa punya beberapa
// entri berposter sama persis (Season 2, Dub ID, Dub JP — terverifikasi di
// situs untuk Arcane: 6 entri sah berbeda nomor). Tanpa lencana, kartu-kartu
// itu terlihat dobel karena judulnya terpotong sebelum bagian pembedanya.
fun lencanaVarian(judul: String): String? {
    val dub =
        Regex("""\(Dub\s*(ID|JP|EN)\)""", RegexOption.IGNORE_CASE)
            .find(judul)
            ?.groupValues
            ?.get(1)
            ?.uppercase()
    val musim =
        Regex("""Season\s*(\d+)""", RegexOption.IGNORE_CASE).find(judul)?.groupValues?.get(1)
            ?: Regex("""(\d+)(?:st|nd|rd|th)\s*Season""", RegexOption.IGNORE_CASE).find(judul)?.groupValues?.get(1)
    val bagian =
        listOfNotNull(
            musim?.let { "S$it" },
            dub?.let { "DUB $it" },
        )
    return if (bagian.isEmpty()) null else bagian.joinToString(" • ")
}

object KatalogSumber {
    var daftar: List<Judul> by mutableStateOf(emptyList())
    var terbaru: List<Judul> by mutableStateOf(emptyList())

    // Id judul yang sedang tren, berurutan dari peringkat 1 (dari bidang
    // "sedangTren" indeks katalog). Penentu isi + peringkat baris
    // "Sedang Trending".
    var idTren: List<String> by mutableStateOf(emptyList())
    var siap: Boolean by mutableStateOf(false)
    var gagal: Boolean by mutableStateOf(false)
    var mengisi: Boolean by mutableStateOf(false)
    private val jalan =
        java.util.concurrent.atomic
            .AtomicBoolean(false)

    suspend fun muat() {
        if (!jalan.compareAndSet(false, true)) return
        try {
            // Tahap 1 — CACHE DULU: bila daftar masih kosong (baru buka aplikasi),
            // isi dari salinan disk saat itu juga. Beranda langsung penuh tanpa
            // menunggu jaringan.
            if (daftar.isEmpty()) {
                val salinan =
                    withContext(Dispatchers.IO) {
                        KonfigPabrik.muatCache()
                        try {
                            berkasIndeks()?.takeIf { it.exists() }?.readText()
                        } catch (e: Exception) {
                            null
                        }
                    }
                if (salinan != null) {
                    val hasil = withContext(Dispatchers.Default) { uraiIndeks(salinan) }
                    if (hasil != null) {
                        terapkan(hasil)
                        teksTerakhir = salinan
                    } else {
                        hapusSalinan(berkasIndeks())
                    }
                }
            }
            // Tahap 2 — JARINGAN di latar: Etalase.json dan indeks diperiksa
            // BERSAMAAN (alamat indeks dari salinan lama), semua cermin indeks
            // dibalap paralel, dan ETag membuat "tidak berubah" cukup 304.
            // Daftar hanya ditukar bila indeks baru berhasil dibaca; bila gagal,
            // daftar lama dibiarkan (tidak ada judul karangan).
            val teksIndeks =
                coroutineScope {
                    val alamatLama = KonfigPabrik.daftarIndeks()
                    val etalase = async { KonfigPabrik.segarkan() }
                    var t = if (alamatLama.isNotEmpty()) ambilIndeks() else null
                    etalase.await()
                    // pemasangan baru (belum punya alamat) atau alamat lama gagal DAN
                    // Etalase membawa alamat baru: coba lagi dengan alamat yang baru.
                    if (t == null && KonfigPabrik.daftarIndeks() != alamatLama) t = ambilIndeks()
                    t
                }
            if (teksIndeks != null && teksIndeks != TIDAK_BERUBAH && teksIndeks == teksTerakhir) {
                // isi sama tapi server menjawab 200 (ETag berubah / belum tersimpan):
                // simpan ETag-nya supaya pemeriksaan berikutnya cukup 304 tanpa unduh ulang
                withContext(Dispatchers.IO) { tulisEtag(berkasIndeks(), etagBaru.first, etagBaru.second) }
            }
            if (teksIndeks != null && teksIndeks != TIDAK_BERUBAH && teksIndeks != teksTerakhir) {
                val hasil = withContext(Dispatchers.Default) { uraiIndeks(teksIndeks) }
                if (hasil != null) {
                    terapkan(hasil)
                    teksTerakhir = teksIndeks
                    withContext(Dispatchers.IO) {
                        try {
                            tulisAtomik(berkasIndeks(), teksIndeks)
                        } catch (e: Exception) {
                        }
                        tulisEtag(berkasIndeks(), etagBaru.first, etagBaru.second)
                    }
                }
            }
            gagal = daftar.isEmpty() && terbaru.isEmpty()
        } catch (e: kotlinx.coroutines.CancellationException) {
            // dibatalkan (mis. LaunchedEffect keluar dari komposisi) bukan berarti jaringan gagal
            throw e
        } catch (e: Exception) {
            gagal = daftar.isEmpty() && terbaru.isEmpty()
        } finally {
            jalan.set(false)
            mengisi = false
        }
    }

    // Berkas cache indeks, di samping berkas cache Etalase.json.
    private fun berkasIndeks(): java.io.File? = KonfigPabrik.berkas?.let { java.io.File(it.parentFile, "indeks_cache.json") }

    private fun terapkan(h: Triple<List<Judul>, List<Judul>, List<String>>) {
        daftar = h.first
        terbaru = h.second
        idTren = h.third
        siap = true
        gagal = false
    }

    private var teksTerakhir: String? = null

    // ETag (alamat, nilai) dari unduhan indeks terakhir yang berhasil
    private var etagBaru: Pair<String?, String?> = null to null

    // Semua cermin indeks diminta bersamaan; yang pertama berhasil menang.
    // null = semua gagal (tidak ada isi baru); TIDAK_BERUBAH = salinan masih mutakhir.
    private suspend fun ambilIndeks(): String? =
        withContext(Dispatchers.IO) {
            val berkasI = berkasIndeks()
            val et = bacaEtag(berkasI)
            val h =
                balapTeks(KonfigPabrik.daftarIndeks(), et?.first, et?.second) {
                    it.contains("\"judul\"")
                } ?: return@withContext null
            etagBaru = h.url to h.etag
            h.teks
        }

    private fun uraiGenres(o: JsonObject): List<String> = o.jLarik("genres")?.daftarTeks() ?: emptyList()

    private fun uraiIndeks(teks: String): Triple<List<Judul>, List<Judul>, List<String>>? {
        return try {
            val akarI = teks.keJsonObjek()
            val arr = akarI.jLarik("judul") ?: return null
            val semua = ArrayList<Judul>()
            for (el in arr) {
                val o = el as? JsonObject ?: continue
                val id = o.jTeks("id")
                if (id.isBlank()) continue
                semua.add(
                    Judul(
                        id = id,
                        judul = rapikanJudul(o.jTeks("judul", id)),
                        poster = o.jTeks("poster"),
                        banner = o.jTeks("banner"),
                        sinopsis = o.jTeks("sinopsis"),
                        tahun = o.jInt("tahun"),
                        skor = o.jDesimal("skor", 0.0),
                        status = o.jTeks("status"),
                        genres = uraiGenres(o),
                        repo = null,
                        pin = null,
                        episodes = emptyList(),
                        jenis = o.jTeks("jenis"),
                        segar = o.jTeks("segar"),
                        jumlahTercatat = o.jInt("jumlahEpisode"),
                        fokus = o.jDesimal("fokus", 0.0).toFloat(),
                        film = o.jBenar("film", false),
                        tipe = o.jTeks("tipe").ifBlank { o.jTeks("format") },
                    ),
                )
            }
            // terbaru: yang sedang tren didahulukan (urut sesuai indeks),
            // lalu sisanya dari yang paling akhir masuk indeks.
            val idTren = (akarI.jLarik("sedangTren")?.daftarTeks() ?: emptyList()).distinct()
            val depan = idTren.mapNotNull { idt -> semua.firstOrNull { it.id == idt } }
            val terbaruList = (depan + semua.asReversed()).distinctBy { it.id }
            // id ganda di indeks membuat key LazyColumn/LazyRow kembar -> aplikasi crash
            Triple(semua.distinctBy { it.id }, terbaruList, idTren)
        } catch (e: Exception) {
            null
        }
    }

    // Ambil berkas satu judul dari etalase (daftar episode + alamat putar),
    // lalu tukar entri ringkasnya di katalog dengan yang lengkap.
    private fun berkasDetail(id: String): java.io.File? =
        KonfigPabrik.berkas?.parentFile?.let { induk ->
            val dir = java.io.File(induk, "detail_cache")
            dir.mkdirs()
            java.io.File(dir, id.replace(Regex("[^A-Za-z0-9._-]"), "_") + ".json")
        }

    private fun bacaDetailDisk(
        f: java.io.File?,
        j: Judul,
    ): Judul? =
        try {
            if (f != null && f.exists()) uraiJudul(f.readText(), j) else null
        } catch (e: Exception) {
            null
        }

    // Urutan: (1) salinan disk yang masih segar (< 3 menit) langsung dipakai; (2) semua
    // cermin dibalap paralel dengan ETag (304 = salinan disk masih mutakhir); (3) bila
    // jaringan gagal, salinan disk berapa pun umurnya dipakai, jadi judul yang pernah
    // dibuka tetap bisa dibuka tanpa koneksi.
    suspend fun muatDetail(j: Judul): Judul? =
        withContext(Dispatchers.IO) {
            val berkasD = berkasDetail(j.id)
            if (berkasD != null && berkasD.exists() &&
                System.currentTimeMillis() - berkasD.lastModified() < 3 * 60_000L
            ) {
                bacaDetailDisk(berkasD, j)?.let {
                    ganti(it)
                    return@withContext it
                }
            }
            val urls = KonfigPabrik.daftarDasarJudul().map { it + j.id + ".json" }
            val et = bacaEtag(berkasD)
            var h = balapTeks(urls, et?.first, et?.second) { it.trimStart().startsWith("{") }
            if (h == null && !(berkasD?.exists() ?: false)) {
                // belum punya salinan: satu kali coba lagi (paket hilang sesaat)
                kotlinx.coroutines.delay(700)
                h = balapTeks(urls, null, null) { it.trimStart().startsWith("{") }
            }
            var lengkap: Judul? = null
            if (h != null) {
                if (h.teks == TIDAK_BERUBAH) {
                    lengkap = bacaDetailDisk(berkasD, j)
                    if (lengkap != null) {
                        try {
                            berkasD?.setLastModified(System.currentTimeMillis())
                        } catch (e: Exception) {
                        }
                    }
                } else {
                    lengkap = uraiJudul(h.teks, j)
                    if (lengkap != null) {
                        tulisAtomik(berkasD, h.teks)
                        tulisEtag(berkasD, h.url, h.etag)
                    }
                }
            }
            if (lengkap == null) lengkap = bacaDetailDisk(berkasD, j)
            lengkap?.let { ganti(it) }
            lengkap
        }

    private fun uraiJudul(
        teks: String,
        dasarJ: Judul,
    ): Judul? =
        try {
            val o = teks.keJsonObjek()
            val eps = ArrayList<Episode>()
            // Nomor episode harus unik di seluruh judul: musim berikutnya yang nomornya mulai
            // dari 1 lagi disambung (S2 E1 -> E13 bila S1 punya 12 episode). Tanpa ini kunci
            // unduhan dan penanda "sudah terunduh" bentrok antar musim.
            var maksSebelumnya = 0
            for (musimEl in o.jLarik("musim") ?: emptyList<kotlinx.serialization.json.JsonElement>()) {
                val mo = musimEl as? JsonObject ?: continue
                val earr = mo.jLarik("episode") ?: continue
                var geser = 0
                var geserDitentukan = false
                var maksMusim = 0
                for (epEl in earr) {
                    val eo = epEl as? JsonObject ?: continue
                    val rusak = eo.jBenar("rusak", false)
                    val mentah = eo.jInt("nomor", 0)
                    if (!geserDitentukan && mentah > 0) {
                        geser = if (mentah <= maksSebelumnya) maksSebelumnya else 0
                        geserDitentukan = true
                    }
                    val nomorEp = if (mentah > 0) mentah + geser else eps.size + 1
                    if (nomorEp > maksMusim) maksMusim = nomorEp
                    eps.add(
                        Episode(
                            number = nomorEp,
                            playlist = if (rusak) null else eo.jTeks("putar").ifBlank { null },
                        ),
                    )
                }
                if (maksMusim > maksSebelumnya) maksSebelumnya = maksMusim
            }
            dasarJ.copy(
                judul = rapikanJudul(o.jTeks("judul", dasarJ.judul)),
                poster = o.jTeks("poster", dasarJ.poster),
                banner = o.jTeks("banner", dasarJ.banner),
                fokus = if (o.containsKey("fokus")) o.jDesimal("fokus").toFloat() else dasarJ.fokus,
                film = if (o.containsKey("film")) o.jBenar("film", false) else dasarJ.film,
                tipe = o.jTeks("tipe").ifBlank { o.jTeks("format") }.ifBlank { dasarJ.tipe },
                sinopsis = o.jTeks("sinopsis", dasarJ.sinopsis),
                tahun = if (o.containsKey("tahun")) o.jInt("tahun") else dasarJ.tahun,
                skor = if (o.containsKey("skor")) o.jDesimal("skor") else dasarJ.skor,
                status = o.jTeks("status", dasarJ.status),
                genres = uraiGenres(o).ifEmpty { dasarJ.genres },
                episodes = eps,
            )
        } catch (e: Exception) {
            null
        }

    fun ganti(j: Judul) {
        daftar = daftar.map { if (it.id == j.id) j else it }
        terbaru = terbaru.map { if (it.id == j.id) j else it }
    }

    private val lingkup = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    fun muatLatar() {
        // Ketukan "Coba Lagi": bila daftar masih kosong, matikan status gagal lebih dulu
        // supaya layar kembali ke kerangka pemuatan. Tanpa ini layar galat tetap tampil
        // selama jaringan dicoba ulang, jadi tombolnya terasa tidak bekerja.
        if (!jalan.get() && daftar.isEmpty()) gagal = false
        lingkup.launch { muat() }
    }
}
