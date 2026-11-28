@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package com.animeid.app

import androidx.compose.foundation.background
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight

// ================= Palet Zamrud =================
val Latar = Color(0xFF0A140F)
val Kartu = Color(0xFF132219)
val Kartu2 = Color(0xFF1A2D21)
val Garis = Color(0xFF24402F)
val Zamrud = Color(0xFF2FBF8F)
internal val ZamrudGelap = Color(0xFF1E7A5A)
internal val ZamrudTerang = Color(0xFF4FD6AA) // tint lebih terang dari Zamrud, untuk gradien
internal val DiAtasZamrud = Color(0xFF06231A)
val Teks = Color(0xFFF2F7F4)
val Redup = Color(0xFFA7BFB2)
val Samar = Color(0xFF6E8A7B)
internal val BintangW = Color(0xFFFFC94D)
internal val MerahLembut = Color(0xFFE88A8A)

// ================= Tema (Material 3 Expressive + Inter) =================
// Khusus tulisan logo anime.id
internal val FontLogo =
    FontFamily(
        Font(R.font.manrope_extrabold, FontWeight.ExtraBold),
    )

internal val Inter =
    FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_medium, FontWeight.Medium),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
        Font(R.font.inter_bold, FontWeight.Bold),
        Font(R.font.inter_extrabold, FontWeight.ExtraBold),
    )

internal fun Typography.denganFont(f: FontFamily) =
    copy(
        displayLarge = displayLarge.copy(fontFamily = f),
        displayMedium = displayMedium.copy(fontFamily = f),
        displaySmall = displaySmall.copy(fontFamily = f),
        headlineLarge = headlineLarge.copy(fontFamily = f),
        headlineMedium = headlineMedium.copy(fontFamily = f),
        headlineSmall = headlineSmall.copy(fontFamily = f),
        titleLarge = titleLarge.copy(fontFamily = f),
        titleMedium = titleMedium.copy(fontFamily = f),
        titleSmall = titleSmall.copy(fontFamily = f),
        bodyLarge = bodyLarge.copy(fontFamily = f),
        bodyMedium = bodyMedium.copy(fontFamily = f),
        bodySmall = bodySmall.copy(fontFamily = f),
        labelLarge = labelLarge.copy(fontFamily = f),
        labelMedium = labelMedium.copy(fontFamily = f),
        labelSmall = labelSmall.copy(fontFamily = f),
    )

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TemaAnime(content: @Composable () -> Unit) {
    MaterialExpressiveTheme(
        colorScheme =
            darkColorScheme(
                primary = Zamrud,
                onPrimary = DiAtasZamrud,
                secondary = ZamrudGelap,
                background = Latar,
                onBackground = Teks,
                surface = Kartu,
                onSurface = Teks,
                surfaceVariant = Kartu2,
                outline = Garis,
                error = MerahLembut,
            ),
        motionScheme = MotionScheme.expressive(),
        typography = Typography().denganFont(Inter),
    ) {
        CompositionLocalProvider(
            LocalTextStyle provides LocalTextStyle.current.merge(TextStyle(fontFamily = Inter)),
        ) { content() }
    }
}
