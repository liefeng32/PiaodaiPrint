package com.piaodai.print.ui

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Palette sampled from the reference screenshots: warm rice paper, near-black ink,
// a cyan selection outline and a muted seal-red accent.
val Ink = Color(0xFF201E1A)
val InkSoft = Color(0xFF4B463E)
val InkMuted = Color(0xFF736D62)
val InkFaint = Color(0xFF9A9386)
val Paper = Color(0xFFE3DDD1)
val PaperLight = Color(0xFFF2EDE3)
val Panel = Color(0xFFFDFBF6)
val PanelWarm = Color(0xFFF7F2E8)
val TopBarTop = Color(0xFFEBE6DC)
val TopBarBottom = Color(0xFFD8D1C4)
val OutlineInk = Color(0xFF35312B)
val OutlineSoft = Color(0xFFBDB5A6)
val AccentCyan = Color(0xFF39CACA)
val AccentCyanDeep = Color(0xFF1E9F9F)
val SealRed = Color(0xFF9E3A30)
val SealRedSoft = Color(0xFFF0DDD8)
val OkGreen = Color(0xFF36724B)
val OkGreenSoft = Color(0xFFE0EDE3)
val WarnAmber = Color(0xFF96661E)
val WarnAmberSoft = Color(0xFFF4E8D2)
val ErrorRed = Color(0xFF9D3128)
val ErrorRedSoft = Color(0xFFF4DFDB)

private val PiaodaiColorScheme = lightColorScheme(
    primary = Ink,
    onPrimary = Color.White,
    primaryContainer = InkSoft,
    onPrimaryContainer = Color.White,
    secondary = AccentCyanDeep,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD5F1EF),
    onSecondaryContainer = Ink,
    tertiary = SealRed,
    onTertiary = Color.White,
    background = PaperLight,
    onBackground = Ink,
    surface = Panel,
    onSurface = Ink,
    surfaceVariant = PanelWarm,
    onSurfaceVariant = InkSoft,
    outline = OutlineSoft,
    outlineVariant = Color(0xFFD8D0C2),
    error = ErrorRed,
    onError = Color.White,
    errorContainer = ErrorRedSoft,
    onErrorContainer = Ink
)

private val PiaodaiShapes = Shapes(
    extraSmall = RoundedCornerShape(3.dp),
    small = RoundedCornerShape(5.dp),
    medium = RoundedCornerShape(7.dp),
    large = RoundedCornerShape(10.dp),
    extraLarge = RoundedCornerShape(14.dp)
)

private val PiaodaiTypography = Typography(
    headlineSmall = TextStyle(fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold, color = Ink),
    titleLarge = TextStyle(fontSize = 18.sp, lineHeight = 24.sp, fontWeight = FontWeight.SemiBold, color = Ink),
    titleMedium = TextStyle(fontSize = 16.sp, lineHeight = 22.sp, fontWeight = FontWeight.SemiBold, color = Ink),
    titleSmall = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = Ink),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp, color = Ink),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp, color = InkSoft),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp, color = InkMuted),
    labelLarge = TextStyle(fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, color = Ink),
    labelMedium = TextStyle(fontSize = 12.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = InkSoft),
    labelSmall = TextStyle(fontSize = 11.sp, lineHeight = 14.sp, color = InkMuted)
)

@Composable
fun PiaodaiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PiaodaiColorScheme,
        shapes = PiaodaiShapes,
        typography = PiaodaiTypography,
        content = content
    )
}
