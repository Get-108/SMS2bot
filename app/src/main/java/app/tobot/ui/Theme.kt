package app.tobot.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.tobot.R

/** Лайм означает одно: пересылка работает. Больше нигде крупным пятном он не используется. */
val Lime = Color(0xFFC6F24E)
val Pine = Color(0xFF0B3B2E)

private val light = lightColorScheme(
    primary = Pine, onPrimary = Color.White,
    primaryContainer = Lime, onPrimaryContainer = Color(0xFF0A2A20),
    secondaryContainer = Color(0xFFDDE8DC), onSecondaryContainer = Color(0xFF12291F),
    tertiaryContainer = Color(0xFFDDE8DC), onTertiaryContainer = Color(0xFF12291F),
    background = Color(0xFFF3F6F1), onBackground = Color(0xFF10201A),
    surface = Color(0xFFF3F6F1), onSurface = Color(0xFF10201A),
    surfaceVariant = Color(0xFFE3EAE1), onSurfaceVariant = Color(0xFF4B5C53),
    surfaceContainerLowest = Color.White, surfaceContainer = Color(0xFFE9EEE7),
    surfaceContainerHigh = Color(0xFFFFFFFF), surfaceContainerHighest = Color(0xFFE3EAE1),
    outline = Color(0xFF72837A), outlineVariant = Color(0xFFD5DED3),
    error = Color(0xFFB3261E), errorContainer = Color(0xFFFFDAD4), onErrorContainer = Color(0xFF410E0B),
)

private val dark = darkColorScheme(
    primary = Lime, onPrimary = Color(0xFF14240A),
    primaryContainer = Lime, onPrimaryContainer = Color(0xFF0A2A20),
    secondaryContainer = Color(0xFF24382F), onSecondaryContainer = Color(0xFFDDE8DC),
    tertiaryContainer = Color(0xFF24382F), onTertiaryContainer = Color(0xFFDDE8DC),
    background = Color(0xFF0A1511), onBackground = Color(0xFFE4EBE3),
    surface = Color(0xFF0A1511), onSurface = Color(0xFFE4EBE3),
    surfaceVariant = Color(0xFF24322B), onSurfaceVariant = Color(0xFFA9B9AF),
    surfaceContainerLowest = Color(0xFF13211B), surfaceContainer = Color(0xFF101C17),
    surfaceContainerHigh = Color(0xFF1A2A23), surfaceContainerHighest = Color(0xFF2B3B33),
    outline = Color(0xFF84958B), outlineVariant = Color(0xFF293A32),
    error = Color(0xFFFFB4AB), errorContainer = Color(0xFF5C1A15), onErrorContainer = Color(0xFFFFDAD4),
)

private val Onest = FontFamily(
    Font(R.font.onest_regular, FontWeight.Normal), Font(R.font.onest_medium, FontWeight.Medium),
    Font(R.font.onest_semibold, FontWeight.SemiBold), Font(R.font.onest_extrabold, FontWeight.ExtraBold),
)

private val type = Typography().run {
    Typography(
        headlineMedium = headlineMedium.copy(fontFamily = Onest, fontWeight = FontWeight.ExtraBold, fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = (-0.4).sp),
        headlineSmall = headlineSmall.copy(fontFamily = Onest, fontWeight = FontWeight.ExtraBold, fontSize = 24.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp),
        titleLarge = titleLarge.copy(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 25.sp),
        titleMedium = titleMedium.copy(fontFamily = Onest, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        titleSmall = titleSmall.copy(fontFamily = Onest, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
        bodyLarge = bodyLarge.copy(fontFamily = Onest, letterSpacing = 0.sp, lineHeight = 22.sp),
        bodyMedium = bodyMedium.copy(fontFamily = Onest, letterSpacing = 0.sp, lineHeight = 20.sp),
        bodySmall = bodySmall.copy(fontFamily = Onest, fontSize = 13.sp, letterSpacing = 0.sp, lineHeight = 18.sp),
        labelLarge = labelLarge.copy(fontFamily = Onest, fontWeight = FontWeight.SemiBold, fontSize = 15.sp, letterSpacing = 0.sp),
        labelMedium = labelMedium.copy(fontFamily = Onest, letterSpacing = 0.sp),
        labelSmall = labelSmall.copy(fontFamily = Onest, letterSpacing = 0.sp),
    )
}

@Composable
fun ToBotTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = if (isSystemInDarkTheme()) dark else light,
    typography = type,
    shapes = Shapes(medium = RoundedCornerShape(16.dp), large = RoundedCornerShape(20.dp)),
    content = content,
)
