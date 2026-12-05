package app.swirvo.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

// The website's palette (website/src/styles/tokens.css).
val Ember1 = Color(0xFFF79A45)
val Ember = Color(0xFFEE6A34)
val Ember2 = Color(0xFFD9482B)
val OnEmber = Color(0xFF1A0D07)
val EmberGradient = Brush.linearGradient(listOf(Ember1, Ember2))

private val Light = lightColorScheme(
    primary = Color(0xFFC2471D),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE2D3),
    onPrimaryContainer = Color(0xFF3A1406),
    secondary = Color(0xFF6B5B52),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF0E4DA),
    onSecondaryContainer = Color(0xFF2A1E18),
    background = Color(0xFFF7F1E9),
    onBackground = Color(0xFF1D1410),
    surface = Color(0xFFF7F1E9),
    onSurface = Color(0xFF1D1410),
    surfaceVariant = Color(0xFFEDE3D8),
    onSurfaceVariant = Color(0xFF5A4D45),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFFFCF8),
    surfaceContainer = Color(0xFFF3EBE1),
    surfaceContainerHigh = Color(0xFFEEE5DA),
    surfaceContainerHighest = Color(0xFFE8DED2),
    outline = Color(0xFFA69A90),
    outlineVariant = Color(0xFFE2D7CB),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFF9DEDC),
    onErrorContainer = Color(0xFF410E0B),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFFF8F5A),
    onPrimary = OnEmber,
    primaryContainer = Color(0xFF4A2414),
    onPrimaryContainer = Color(0xFFFFDCCB),
    secondary = Color(0xFFD8C6BA),
    onSecondary = Color(0xFF2A1E18),
    secondaryContainer = Color(0xFF3A3036),
    onSecondaryContainer = Color(0xFFF2E4DA),
    background = Color(0xFF0C0A0E),
    onBackground = Color(0xFFF6EFE7),
    surface = Color(0xFF0C0A0E),
    onSurface = Color(0xFFF6EFE7),
    surfaceVariant = Color(0xFF27212D),
    onSurfaceVariant = Color(0xFFC2B7AD),
    surfaceContainerLowest = Color(0xFF09070A),
    surfaceContainerLow = Color(0xFF17131B),
    surfaceContainer = Color(0xFF1B161F),
    surfaceContainerHigh = Color(0xFF1E1923),
    surfaceContainerHighest = Color(0xFF27212D),
    outline = Color(0xFF8F857E),
    outlineVariant = Color(0xFF332B38),
    error = Color(0xFFF2B8B5),
    onError = Color(0xFF601410),
    errorContainer = Color(0xFF8C1D18),
    onErrorContainer = Color(0xFFF9DEDC),
)

private val Base = Typography()

// The system font (so every script renders); only weights and spacing are tuned.
private val SwirvoType = Base.copy(
    headlineSmall = Base.headlineSmall.copy(fontWeight = FontWeight.SemiBold),
    titleLarge = Base.titleLarge.copy(fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontWeight = FontWeight.SemiBold),
    labelLarge = Base.labelLarge.copy(fontWeight = FontWeight.SemiBold),
)

private val SwirvoShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun SwirvoTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (dark) Dark else Light,
        typography = SwirvoType,
        shapes = SwirvoShapes,
        content = content,
    )
}
