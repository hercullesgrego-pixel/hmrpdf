/*
 * Projeto: HMRreader PDF
 * Criador / Autor: Horus Tecnologia | CNPJ: 44.771.640/0001-95 | Goiânia/GO
 * Copyright (c) 2026 Horus Tecnologia. Todos os direitos reservados.
 */
package com.horustecnologia.pdfsigner.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.horustecnologia.pdfsigner.data.local.AppThemeMode

// Paleta Contemporânea HMRreader PDF
private val SlateInk = Color(0xFF0F172A)
private val ElectricCyan = Color(0xFF0284C7)
private val ElectricCyanLight = Color(0xFF38BDF8)
private val ModernCoral = Color(0xFFF43F5E)

private val LightBg = Color(0xFFF8FAFC)
private val LightSurface = Color(0xFFFFFFFF)
private val LightSurfaceVariant = Color(0xFFF1F5F9)
private val LightOutline = Color(0xFFE2E8F0)

private val DarkBg = Color(0xFF090D16)
private val DarkSurface = Color(0xFF111827)
private val DarkSurfaceVariant = Color(0xFF1E293B)
private val DarkOutline = Color(0xFF334155)

// Tokens semânticos compartilhados alinhados à paleta HMRreader PDF
val HorusNavy = SlateInk
val HorusNavyElevated = Color(0xFF1E293B)
val HorusBlueAccent = ElectricCyan
val HorusPdfRed = ModernCoral
val HorusEmeraldSave = Color(0xFF16A34A)
val HorusAmberStar = Color(0xFFF59E0B)
val HmrPromoProStart = Color(0xFF0F172A)
val HmrPromoProEnd = Color(0xFF0284C7)
val HmrPromoAiStart = Color(0xFF1E1B4B)
val HmrPromoAiEnd = Color(0xFFE11D48)

private val HmrLightColors = lightColorScheme(
    primary = SlateInk,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFE0F2FE),
    onPrimaryContainer = SlateInk,
    secondary = ElectricCyan,
    onSecondary = Color.White,
    tertiary = ModernCoral,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE4E6),
    onTertiaryContainer = Color(0xFF9F1239),
    background = LightBg,
    onBackground = SlateInk,
    surface = LightSurface,
    onSurface = SlateInk,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = Color(0xFF475569),
    outline = Color(0xFFCBD5E1),
    outlineVariant = LightOutline
)

private val HmrDarkColors = darkColorScheme(
    primary = ElectricCyanLight,
    onPrimary = SlateInk,
    primaryContainer = Color(0xFF0C4A6E),
    onPrimaryContainer = Color(0xFFE0F2FE),
    secondary = Color(0xFF7DD3FC),
    onSecondary = SlateInk,
    tertiary = Color(0xFFFB7185),
    onTertiary = Color(0xFF4C0519),
    tertiaryContainer = Color(0xFF881337),
    onTertiaryContainer = Color(0xFFFFE4E6),
    background = DarkBg,
    onBackground = Color(0xFFF8FAFC),
    surface = DarkSurface,
    onSurface = Color(0xFFF8FAFC),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFF94A3B8),
    outline = Color(0xFF475569),
    outlineVariant = DarkOutline
)

private val HmrTypography = Typography(
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp, letterSpacing = (-0.4).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = (-0.2).sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.2.sp)
)

private val HmrShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun HmrReaderTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) {
    val useDark = when (themeMode) {
        AppThemeMode.SYSTEM -> isSystemInDarkTheme()
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }

    MaterialTheme(
        colorScheme = if (useDark) HmrDarkColors else HmrLightColors,
        typography = HmrTypography,
        shapes = HmrShapes,
        content = content
    )
}

@Composable
fun PdfReaderProTheme(
    themeMode: AppThemeMode,
    content: @Composable () -> Unit
) = HmrReaderTheme(themeMode = themeMode, content = content)

/**
 * Logotipo Vetorial Contemporâneo "HMRreader PDF"
 */
@Composable
fun HmrBrandHeader(modifier: Modifier = Modifier) {
    val primaryColor = MaterialTheme.colorScheme.primary
    val accentColor = MaterialTheme.colorScheme.secondary
    val coralColor = MaterialTheme.colorScheme.tertiary

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
    ) {
        Canvas(modifier = Modifier.size(30.dp)) {
            val w = size.width
            val h = size.height

            // Corpo geométrico da página
            drawRoundRect(
                color = primaryColor,
                topLeft = Offset(w * 0.14f, h * 0.08f),
                size = Size(w * 0.68f, h * 0.84f),
                cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx())
            )

            // Detalhe diagonal ciano
            val foldPath = Path().apply {
                moveTo(w * 0.56f, h * 0.08f)
                lineTo(w * 0.82f, h * 0.34f)
                lineTo(w * 0.56f, h * 0.34f)
                close()
            }
            drawPath(path = foldPath, color = accentColor)

            // Feixe óptico coral
            drawRoundRect(
                color = coralColor,
                topLeft = Offset(w * 0.06f, h * 0.62f),
                size = Size(w * 0.88f, h * 0.11f),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )
        }

        Spacer(modifier = Modifier.width(10.dp))

        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.ExtraBold, color = MaterialTheme.colorScheme.onSurface)) {
                    append("HMR")
                }
                withStyle(SpanStyle(fontWeight = FontWeight.Normal, color = MaterialTheme.colorScheme.onSurfaceVariant)) {
                    append("reader ")
                }
                withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.secondary)) {
                    append("PDF")
                }
            },
            fontSize = 18.sp,
            letterSpacing = (-0.5).sp
        )
    }
}
