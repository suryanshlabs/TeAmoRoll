package dev.teamoroll.android.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.teamoroll.android.core.model.ThemeMode

/** True when Data Saver is enabled. Used to reduce image load size and disable crossfades. */
val LocalDataSaverEnabled = compositionLocalOf { false }

object TeAmoSpacing {
    val xs = 4.dp
    val sm = 8.dp
    val md = 12.dp
    val lg = 16.dp
    val xl = 24.dp
    val xxl = 32.dp
    val screenHorizontal = 16.dp
}

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFF5C7A),
    onPrimary = Color(0xFF3B0515),
    primaryContainer = Color(0xFF52172A),
    onPrimaryContainer = Color(0xFFFFD9E0),
    secondary = Color(0xFF6FD6FF),
    onSecondary = Color(0xFF003345),
    secondaryContainer = Color(0xFF10364A),
    onSecondaryContainer = Color(0xFFCDEFFF),
    tertiary = Color(0xFFFFC46B),
    onTertiary = Color(0xFF3F2A00),
    background = Color(0xFF0B0D12),
    onBackground = Color(0xFFF2F4F8),
    surface = Color(0xFF11151E),
    onSurface = Color(0xFFF2F4F8),
    surfaceVariant = Color(0xFF1B2230),
    onSurfaceVariant = Color(0xFFB7C0CF),
    surfaceContainer = Color(0xFF141923),
    surfaceContainerHigh = Color(0xFF1A202C),
    surfaceContainerHighest = Color(0xFF202736),
    outline = Color(0xFF3B4455),
    outlineVariant = Color(0xFF262E3C),
    error = Color(0xFFFF6B6B),
    onError = Color(0xFF350000),
    errorContainer = Color(0xFF4E1414),
    onErrorContainer = Color(0xFFFFDAD6),
)

private val LightColors = lightColorScheme(
    primary = Color(0xFFC2184A),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFFFD9E0),
    onPrimaryContainer = Color(0xFF3F0015),
    secondary = Color(0xFF00658A),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFC4E7FF),
    onSecondaryContainer = Color(0xFF001E2B),
    tertiary = Color(0xFF7A5900),
    onTertiary = Color(0xFFFFFFFF),
    background = Color(0xFFFAF9FC),
    onBackground = Color(0xFF1A1B20),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1B20),
    surfaceVariant = Color(0xFFEDE8F0),
    onSurfaceVariant = Color(0xFF4A4652),
    surfaceContainer = Color(0xFFF4F1F7),
    surfaceContainerHigh = Color(0xFFEFEBF3),
    surfaceContainerHighest = Color(0xFFE8E3EC),
    outline = Color(0xFF7B7683),
    outlineVariant = Color(0xFFCDC6D3),
    error = Color(0xFFBA1A1A),
    onError = Color(0xFFFFFFFF),
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002),
)

private val TeAmoTypography = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 32.sp, lineHeight = 38.sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 26.sp, lineHeight = 32.sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 19.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 14.sp),
)

private val TeAmoShapes = Shapes(
    extraSmall = androidx.compose.foundation.shape.RoundedCornerShape(6.dp),
    small = androidx.compose.foundation.shape.RoundedCornerShape(10.dp),
    medium = androidx.compose.foundation.shape.RoundedCornerShape(14.dp),
    large = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
    extraLarge = androidx.compose.foundation.shape.RoundedCornerShape(28.dp),
)

@Composable
fun TeAmoTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    dataSaverEnabled: Boolean = false,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    CompositionLocalProvider(LocalDataSaverEnabled provides dataSaverEnabled) {
        MaterialTheme(
            colorScheme = if (dark) DarkColors else LightColors,
            typography = TeAmoTypography,
            shapes = TeAmoShapes,
            content = content,
        )
    }
}
