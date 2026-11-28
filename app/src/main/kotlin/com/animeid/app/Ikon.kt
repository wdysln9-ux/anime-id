@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.cos
import kotlin.math.sin

// ================= Ikon gambar sendiri (Canvas) =================
@Composable
fun Ikon(
    nama: String,
    modifier: Modifier = Modifier,
    warna: Color = Redup,
    terisi: Boolean = false,
    tebal: Float = 0.085f,
    solid: Boolean = false,
    potong: Color = Kartu,
) {
    Canvas(modifier.size(24.dp)) {
        val w = size.width
        val h = size.height
        val s =
            Stroke(
                width = w * tebal,
                cap = androidx.compose.ui.graphics.StrokeCap.Round,
                join = androidx.compose.ui.graphics.StrokeJoin.Round,
            )

        fun titik(
            x: Float,
            y: Float,
        ) = Offset(w * x, h * y)
        // isi ikon: transparan (duotone) atau penuh (solid) untuk tab aktif
        val isi = warna.copy(alpha = if (solid) 1f else 0.30f)
        val warnaPotong = if (solid) potong else warna
        when (nama) {
            "putar" -> {
                val p = Path()
                p.moveTo(w * 0.34f, h * 0.24f)
                p.lineTo(w * 0.76f, h * 0.5f)
                p.lineTo(w * 0.34f, h * 0.76f)
                p.close()
                drawPath(p, warna, style = Fill)
            }
            "jeda" -> {
                drawRoundRect(
                    warna,
                    topLeft = titik(0.30f, 0.24f),
                    size = Size(w * 0.13f, h * 0.52f),
                    cornerRadius = CornerRadius(w * 0.05f),
                )
                drawRoundRect(
                    warna,
                    topLeft = titik(0.57f, 0.24f),
                    size = Size(w * 0.13f, h * 0.52f),
                    cornerRadius = CornerRadius(w * 0.05f),
                )
            }
            // Ikon navigasi gaya duotone: garis tipis + isi transparan saat aktif (terisi = true)
            "beranda" -> {
                fun X(v: Float) = w * v / 24f

                fun Y(v: Float) = h * v / 24f
                val rumah = Path()
                rumah.moveTo(X(4f), Y(10.6f))
                rumah.lineTo(X(10.5f), Y(4.7f))
                rumah.quadraticTo(X(12f), Y(3.4f), X(13.5f), Y(4.7f))
                rumah.lineTo(X(20f), Y(10.6f))
                rumah.lineTo(X(20f), Y(17.8f))
                rumah.quadraticTo(X(20f), Y(20.4f), X(17.4f), Y(20.4f))
                rumah.lineTo(X(6.6f), Y(20.4f))
                rumah.quadraticTo(X(4f), Y(20.4f), X(4f), Y(17.8f))
                rumah.close()
                if (terisi) drawPath(rumah, isi, style = Fill)
                drawPath(rumah, warna, style = s)
                val pintu = Path()
                pintu.moveTo(X(9.6f), Y(20.4f))
                pintu.lineTo(X(9.6f), Y(16.4f))
                pintu.quadraticTo(X(9.6f), Y(14.6f), X(12f), Y(14.6f))
                pintu.quadraticTo(X(14.4f), Y(14.6f), X(14.4f), Y(16.4f))
                pintu.lineTo(X(14.4f), Y(20.4f))
                drawPath(pintu, warnaPotong, style = s)
            }
            "jadwal" -> {
                fun X(v: Float) = w * v / 24f

                fun Y(v: Float) = h * v / 24f
                val tutup = androidx.compose.ui.graphics.StrokeCap.Round
                val kal = Path()
                kal.addRoundRect(RoundRect(X(4f), Y(5.2f), X(20f), Y(20.4f), CornerRadius(X(3.4f))))
                if (terisi) drawPath(kal, isi, style = Fill)
                drawPath(kal, warna, style = s)
                drawLine(warnaPotong, Offset(X(4f), Y(10f)), Offset(X(20f), Y(10f)), strokeWidth = s.width)
                drawLine(warna, Offset(X(8.2f), Y(2.9f)), Offset(X(8.2f), Y(6.6f)), strokeWidth = s.width, cap = tutup)
                drawLine(warna, Offset(X(15.8f), Y(2.9f)), Offset(X(15.8f), Y(6.6f)), strokeWidth = s.width, cap = tutup)
                for (tx in listOf(8.4f, 12f, 15.6f)) drawCircle(warnaPotong, radius = X(1f), center = Offset(X(tx), Y(14.8f)), style = Fill)
            }
            "markah" -> {
                fun X(v: Float) = w * v / 24f

                fun Y(v: Float) = h * v / 24f
                val p = Path()
                p.moveTo(X(7.2f), Y(3.6f))
                p.lineTo(X(16.8f), Y(3.6f))
                p.quadraticTo(X(18.4f), Y(3.6f), X(18.4f), Y(5.2f))
                p.lineTo(X(18.4f), Y(19.8f))
                p.quadraticTo(X(18.4f), Y(21f), X(17.4f), Y(20.3f))
                p.lineTo(X(12.7f), Y(16.9f))
                p.quadraticTo(X(12f), Y(16.4f), X(11.3f), Y(16.9f))
                p.lineTo(X(6.6f), Y(20.3f))
                p.quadraticTo(X(5.6f), Y(21f), X(5.6f), Y(19.8f))
                p.lineTo(X(5.6f), Y(5.2f))
                p.quadraticTo(X(5.6f), Y(3.6f), X(7.2f), Y(3.6f))
                p.close()
                if (terisi) drawPath(p, isi, style = Fill)
                drawPath(p, warna, style = s)
            }
            "unduhan" -> {
                fun X(v: Float) = w * v / 24f

                fun Y(v: Float) = h * v / 24f
                val tutup = androidx.compose.ui.graphics.StrokeCap.Round
                if (terisi) {
                    val wadah = Path()
                    wadah.moveTo(X(4.4f), Y(15.8f))
                    wadah.lineTo(X(4.4f), Y(17.6f))
                    wadah.quadraticTo(X(4.4f), Y(20.4f), X(7.2f), Y(20.4f))
                    wadah.lineTo(X(16.8f), Y(20.4f))
                    wadah.quadraticTo(X(19.6f), Y(20.4f), X(19.6f), Y(17.6f))
                    wadah.lineTo(X(19.6f), Y(15.8f))
                    wadah.close()
                    drawPath(wadah, isi, style = Fill)
                }
                val nampan = Path()
                nampan.moveTo(X(4.4f), Y(15.8f))
                nampan.lineTo(X(4.4f), Y(17.6f))
                nampan.quadraticTo(X(4.4f), Y(20.4f), X(7.2f), Y(20.4f))
                nampan.lineTo(X(16.8f), Y(20.4f))
                nampan.quadraticTo(X(19.6f), Y(20.4f), X(19.6f), Y(17.6f))
                nampan.lineTo(X(19.6f), Y(15.8f))
                drawPath(nampan, warna, style = s)
                drawLine(warna, Offset(X(12f), Y(3.8f)), Offset(X(12f), Y(14.2f)), strokeWidth = s.width, cap = tutup)
                drawLine(warna, Offset(X(7.9f), Y(10.2f)), Offset(X(12f), Y(14.3f)), strokeWidth = s.width, cap = tutup)
                drawLine(warna, Offset(X(16.1f), Y(10.2f)), Offset(X(12f), Y(14.3f)), strokeWidth = s.width, cap = tutup)
            }
            "akun" -> {
                fun X(v: Float) = w * v / 24f

                fun Y(v: Float) = h * v / 24f
                if (terisi) drawCircle(isi, radius = X(3.8f), center = Offset(X(12f), Y(7.8f)), style = Fill)
                drawCircle(warna, radius = X(3.8f), center = Offset(X(12f), Y(7.8f)), style = s)
                val p = Path()
                p.moveTo(X(4.8f), Y(19.4f))
                p.cubicTo(X(4.8f), Y(16.4f), X(7.8f), Y(14.8f), X(12f), Y(14.8f))
                p.cubicTo(X(16.2f), Y(14.8f), X(19.2f), Y(16.4f), X(19.2f), Y(19.4f))
                p.quadraticTo(X(19.2f), Y(20.6f), X(18f), Y(20.6f))
                p.lineTo(X(6f), Y(20.6f))
                p.quadraticTo(X(4.8f), Y(20.6f), X(4.8f), Y(19.4f))
                p.close()
                if (terisi) drawPath(p, isi, style = Fill)
                drawPath(p, warna, style = s)
            }
            "cari" -> {
                drawCircle(warna, radius = w * 0.26f, center = titik(0.44f, 0.44f), style = s)
                drawLine(
                    warna,
                    titik(0.63f, 0.63f),
                    titik(0.82f, 0.82f),
                    strokeWidth = w * 0.09f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
            "lonceng" -> {
                val p = Path()
                p.moveTo(w * 0.50f, h * 0.16f)
                p.quadraticTo(w * 0.72f, h * 0.20f, w * 0.72f, h * 0.46f)
                p.lineTo(w * 0.78f, h * 0.66f)
                p.lineTo(w * 0.22f, h * 0.66f)
                p.lineTo(w * 0.28f, h * 0.46f)
                p.quadraticTo(w * 0.28f, h * 0.20f, w * 0.50f, h * 0.16f)
                drawPath(p, warna, style = if (terisi) Fill else s)
                drawCircle(warna, radius = w * 0.06f, center = titik(0.50f, h * 0.76f), style = Fill)
            }
            "kembali" -> {
                drawLine(
                    warna,
                    titik(0.66f, 0.20f),
                    titik(0.36f, 0.50f),
                    strokeWidth = w * 0.10f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.36f, 0.50f),
                    titik(0.66f, 0.80f),
                    strokeWidth = w * 0.10f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
            "bintang" -> {
                val p = Path()
                val cx = w * 0.5f
                val cy = h * 0.52f
                val rLuar = w * 0.34f
                val rDalam = w * 0.15f
                for (i in 0 until 10) {
                    val r = if (i % 2 == 0) rLuar else rDalam
                    val sudut = Math.toRadians(-90.0 + i * 36.0)
                    val x = cx + (r * cos(sudut)).toFloat()
                    val y = cy + (r * sin(sudut)).toFloat()
                    if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
                }
                p.close()
                drawPath(p, warna, style = Fill)
            }
            "hati" -> {
                val p = Path()
                p.moveTo(w * 0.50f, h * 0.82f)
                p.cubicTo(w * 0.10f, h * 0.55f, w * 0.22f, h * 0.16f, w * 0.50f, h * 0.34f)
                p.cubicTo(w * 0.78f, h * 0.16f, w * 0.90f, h * 0.55f, w * 0.50f, h * 0.82f)
                drawPath(p, warna, style = if (terisi) Fill else s)
            }
            "bagikan" -> {
                drawCircle(warna, radius = w * 0.10f, center = titik(0.76f, 0.22f), style = s)
                drawCircle(warna, radius = w * 0.10f, center = titik(0.24f, 0.50f), style = s)
                drawCircle(warna, radius = w * 0.10f, center = titik(0.76f, 0.78f), style = s)
                drawLine(warna, titik(0.33f, 0.44f), titik(0.67f, 0.27f), strokeWidth = w * 0.07f)
                drawLine(warna, titik(0.33f, 0.56f), titik(0.67f, 0.73f), strokeWidth = w * 0.07f)
            }
            "kirim" -> {
                val p = Path()
                p.moveTo(w * 0.16f, h * 0.50f)
                p.lineTo(w * 0.86f, h * 0.20f)
                p.lineTo(w * 0.62f, h * 0.86f)
                p.lineTo(w * 0.48f, h * 0.60f)
                p.close()
                drawPath(p, warna, style = if (terisi) Fill else s)
            }
            "layarpenuh" -> {
                val c = w * 0.09f
                drawLine(
                    warna,
                    titik(0.16f, 0.34f),
                    titik(0.16f, 0.16f),
                    strokeWidth = c,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.16f, 0.16f),
                    titik(0.34f, 0.16f),
                    strokeWidth = c,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.66f, 0.16f),
                    titik(0.84f, 0.16f),
                    strokeWidth = c,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.84f, 0.16f),
                    titik(0.84f, 0.34f),
                    strokeWidth = c,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.84f, 0.66f),
                    titik(0.84f, 0.84f),
                    strokeWidth = c,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.84f, 0.84f),
                    titik(0.66f, 0.84f),
                    strokeWidth = c,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.34f, 0.84f),
                    titik(0.16f, 0.84f),
                    strokeWidth = c,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.16f, 0.84f),
                    titik(0.16f, 0.66f),
                    strokeWidth = c,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
            "tambah" -> {
                drawLine(
                    warna,
                    titik(0.50f, 0.22f),
                    titik(0.50f, 0.78f),
                    strokeWidth = w * 0.10f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.22f, 0.50f),
                    titik(0.78f, 0.50f),
                    strokeWidth = w * 0.10f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
            "centang" -> {
                drawLine(
                    warna,
                    titik(0.22f, 0.54f),
                    titik(0.44f, 0.74f),
                    strokeWidth = w * 0.11f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.44f, 0.74f),
                    titik(0.80f, 0.28f),
                    strokeWidth = w * 0.11f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
            "sampah" -> {
                drawLine(
                    warna,
                    titik(0.20f, 0.30f),
                    titik(0.80f, 0.30f),
                    strokeWidth = w * 0.08f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.40f, 0.30f),
                    titik(0.40f, 0.18f),
                    strokeWidth = w * 0.08f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.60f, 0.30f),
                    titik(0.60f, 0.18f),
                    strokeWidth = w * 0.08f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                val p = Path()
                p.moveTo(w * 0.28f, h * 0.30f)
                p.lineTo(w * 0.34f, h * 0.82f)
                p.lineTo(w * 0.66f, h * 0.82f)
                p.lineTo(w * 0.72f, h * 0.30f)
                drawPath(p, warna, style = s)
            }
            "mahkota" -> {
                val p = Path()
                p.moveTo(w * 0.16f, h * 0.72f)
                p.lineTo(w * 0.20f, h * 0.34f)
                p.lineTo(w * 0.38f, h * 0.54f)
                p.lineTo(w * 0.50f, h * 0.30f)
                p.lineTo(w * 0.62f, h * 0.54f)
                p.lineTo(w * 0.80f, h * 0.34f)
                p.lineTo(w * 0.84f, h * 0.72f)
                p.close()
                drawPath(p, warna, style = Fill)
            }
            "subtitle" -> {
                drawRoundRect(
                    warna,
                    topLeft = titik(0.08f, 0.22f),
                    size = Size(w * 0.84f, h * 0.56f),
                    cornerRadius = CornerRadius(w * 0.12f),
                    style = s,
                )
                drawLine(
                    warna,
                    titik(0.24f, 0.42f),
                    titik(0.58f, 0.42f),
                    strokeWidth = w * 0.08f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.24f, 0.60f),
                    titik(0.72f, 0.60f),
                    strokeWidth = w * 0.08f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
            "geser" -> {
                // ikon pengatur (sliders) untuk menu Pengaturan
                drawLine(
                    warna,
                    titik(0.18f, 0.32f),
                    titik(0.82f, 0.32f),
                    strokeWidth = w * 0.07f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.18f, 0.68f),
                    titik(0.82f, 0.68f),
                    strokeWidth = w * 0.07f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawCircle(warna, radius = w * 0.09f, center = titik(0.62f, 0.32f), style = Fill)
                drawCircle(warna, radius = w * 0.09f, center = titik(0.36f, 0.68f), style = Fill)
            }
            "keluar" -> {
                drawLine(
                    warna,
                    titik(0.30f, 0.20f),
                    titik(0.30f, 0.80f),
                    strokeWidth = w * 0.08f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.30f, 0.20f),
                    titik(0.62f, 0.20f),
                    strokeWidth = w * 0.08f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.30f, 0.80f),
                    titik(0.62f, 0.80f),
                    strokeWidth = w * 0.08f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.48f, 0.50f),
                    titik(0.84f, 0.50f),
                    strokeWidth = w * 0.09f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.70f, 0.36f),
                    titik(0.84f, 0.50f),
                    strokeWidth = w * 0.09f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawLine(
                    warna,
                    titik(0.70f, 0.64f),
                    titik(0.84f, 0.50f),
                    strokeWidth = w * 0.09f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
            "mundur10", "maju10" -> {
                // panah melingkar: mundur = berlawanan arah jarum jam, maju = searah jarum jam
                val maju = nama == "maju10"
                val c = Offset(w * 0.5f, h * 0.54f)
                val r = w * 0.32f
                val sudut = if (maju) -120f else -60f
                drawArc(
                    color = warna,
                    startAngle = sudut,
                    sweepAngle = if (maju) -300f else 300f,
                    useCenter = false,
                    topLeft = Offset(c.x - r, c.y - r),
                    size = Size(r * 2f, r * 2f),
                    style = s,
                )
                val rad = sudut * Math.PI.toFloat() / 180f
                val cx = cos(rad)
                val sy = sin(rad)
                val ujung = Offset(c.x + r * cx, c.y + r * sy)
                val tx = if (maju) -sy else sy
                val ty = if (maju) cx else -cx
                val l = w * 0.17f
                val kepala = Path()
                kepala.moveTo(ujung.x + tx * l, ujung.y + ty * l)
                kepala.lineTo(ujung.x + cx * l * 0.85f, ujung.y + sy * l * 0.85f)
                kepala.lineTo(ujung.x - cx * l * 0.85f, ujung.y - sy * l * 0.85f)
                kepala.close()
                drawPath(kepala, warna, style = Fill)
            }
            "surat" -> {
                drawRoundRect(
                    warna,
                    topLeft = titik(0.14f, 0.24f),
                    size = Size(w * 0.72f, h * 0.52f),
                    cornerRadius =
                        androidx.compose.ui.geometry
                            .CornerRadius(w * 0.08f, w * 0.08f),
                    style = s,
                )
                val v = Path()
                v.moveTo(w * 0.16f, h * 0.30f)
                v.lineTo(w * 0.50f, h * 0.56f)
                v.lineTo(w * 0.84f, h * 0.30f)
                drawPath(v, warna, style = s)
            }
            "peringatan" -> {
                val t = Path()
                t.moveTo(w * 0.50f, h * 0.16f)
                t.lineTo(w * 0.88f, h * 0.80f)
                t.lineTo(w * 0.12f, h * 0.80f)
                t.close()
                drawPath(t, warna, style = s)
                drawLine(
                    warna,
                    titik(0.50f, 0.40f),
                    titik(0.50f, 0.58f),
                    strokeWidth = w * 0.085f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
                drawCircle(warna, radius = w * 0.04f, center = titik(0.50f, 0.69f))
            }
            "panah_bawah" -> {
                val c = Path()
                c.moveTo(w * 0.30f, h * 0.40f)
                c.lineTo(w * 0.50f, h * 0.60f)
                c.lineTo(w * 0.70f, h * 0.40f)
                drawPath(c, warna, style = s)
            }
            "berikutnya" -> {
                val seg = Path()
                seg.moveTo(w * 0.26f, h * 0.24f)
                seg.lineTo(w * 0.68f, h * 0.5f)
                seg.lineTo(w * 0.26f, h * 0.76f)
                seg.close()
                drawPath(seg, warna, style = Fill)
                drawLine(
                    warna,
                    titik(0.78f, 0.26f),
                    titik(0.78f, 0.74f),
                    strokeWidth = w * 0.11f,
                    cap = androidx.compose.ui.graphics.StrokeCap.Round,
                )
            }
        }
    }
}
