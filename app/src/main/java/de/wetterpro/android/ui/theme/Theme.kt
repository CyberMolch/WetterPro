package de.wetterpro.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import de.wetterpro.android.R
import de.wetterpro.android.data.model.PollenLevel
import de.wetterpro.android.data.settings.ThemeMode

val Figtree = FontFamily(Font(R.font.figtree_regular, FontWeight.Normal), Font(R.font.figtree_medium, FontWeight.Medium), Font(R.font.figtree_semibold, FontWeight.SemiBold), Font(R.font.figtree_bold, FontWeight.Bold))

@Immutable
data class WpColors(
    val light: Boolean, val bg: Color, val bgGlow: Color, val card: Brush, val cardSolid: Color, val border: Brush, val text: Color, val sub: Color, val divider: Color,
    val blue: Color, val green: Color, val cyan: Color, val field: Color, val navBar: Brush, val amber: Color = Color(0xFFFFB81C), val red: Color = Color(0xFFFF4B3E),
)

private val Dark = WpColors(false, Color(0xFF050F20), Color(0xFF0E3A73),
    Brush.verticalGradient(listOf(Color(0xE0254264), Color(0xE0122844), Color(0xE00C1C33))), Color(0xFF12263F), Brush.verticalGradient(listOf(Color(0x80A9CBF2), Color(0x2E7FA5D2), Color(0x405C86B8))),
    Color.White, Color(0xFFB5C6DD), Color(0x2EB4D0F0), Color(0xFF1FA2FF), Color(0xFF9BE22D), Color(0xFF6FE0FF), Color(0x66142A47),
    Brush.verticalGradient(listOf(Color(0xFF14294A), Color(0xFF0A1830))))

private val Light = WpColors(true, Color(0xFFE6EEF8), Color(0xFFBBD8F7),
    Brush.verticalGradient(listOf(Color(0xF7FFFFFF), Color(0xF2F5F9FE))), Color.White, Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFC6D6E8))),
    Color(0xFF0F2138), Color(0xFF4A607C), Color(0x24325680), Color(0xFF0A78D6), Color(0xFF4B8F0A), Color(0xFF0086B3), Color(0xFFEAF1F9),
    Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF1F6FC))), amber = Color(0xFFD98600), red = Color(0xFFD32F22))

val LocalWp = staticCompositionLocalOf { Dark }
/** Auf Bildflächen (Kopfbereich) sind Texte immer hell. */
val OnScene = Color.White
val OnSceneSub = Color(0xFFDCE6F4)

val PollenLevel.color: Color get() = when (this) { PollenLevel.NONE -> Color(0xFF3FC23A); PollenLevel.LOW -> Color(0xFF9BDD1E); PollenLevel.MODERATE -> Color(0xFFFFD60A); PollenLevel.HIGH -> Color(0xFFFF8A1E); PollenLevel.VERY_HIGH -> Color(0xFFFF3B30) }
fun alertColor(level: Int) = when (level) { 1 -> Color(0xFFFFD21E); 2 -> Color(0xFFFF9500); 3 -> Color(0xFFF0342C); else -> Color(0xFFB02AD8) }
fun tempColor(t: Double): Color { val s = listOf(-15.0 to Color(0xFF5A6BE8), -5.0 to Color(0xFF3F9CF5), 4.0 to Color(0xFF3CC4E8), 11.0 to Color(0xFF58D08A), 17.0 to Color(0xFFF2D04A), 23.0 to Color(0xFFFFA22E), 31.0 to Color(0xFFFF5232), 38.0 to Color(0xFFC9205A))
    if (t <= s.first().first) return s.first().second; if (t >= s.last().first) return s.last().second; val i = s.indexOfLast { it.first <= t }; val (a, c) = s[i]; val (b, d) = s[i + 1]; return androidx.compose.ui.graphics.lerp(c, d, ((t - a) / (b - a)).toFloat()) }

private fun st(size: Int, w: FontWeight, lh: Int = (size * 1.28).toInt()) = TextStyle(fontFamily = Figtree, fontSize = size.sp, fontWeight = w, lineHeight = lh.sp)
private val Type = Typography(
    displayLarge = st(84, FontWeight.Medium, 84), headlineMedium = st(26, FontWeight.SemiBold), headlineSmall = st(21, FontWeight.SemiBold), titleLarge = st(19, FontWeight.SemiBold), titleMedium = st(16, FontWeight.SemiBold), titleSmall = st(14, FontWeight.SemiBold),
    bodyLarge = st(16, FontWeight.Normal), bodyMedium = st(14, FontWeight.Normal, 20), bodySmall = st(12, FontWeight.Normal, 16), labelLarge = st(14, FontWeight.Medium), labelMedium = st(12, FontWeight.Medium, 15), labelSmall = st(11, FontWeight.Medium, 14))

@Composable
fun isLight(mode: ThemeMode) = mode == ThemeMode.LIGHT || mode == ThemeMode.AUTO && !isSystemInDarkTheme()

@Composable
fun WetterProTheme(mode: ThemeMode = ThemeMode.DARK, content: @Composable () -> Unit) {
    val light = isLight(mode); val c = if (light) Light else Dark
    val scheme = if (light) lightColorScheme(primary = c.blue, background = c.bg, surface = c.cardSolid, onSurface = c.text, onBackground = c.text, surfaceContainer = c.cardSolid, surfaceContainerHigh = c.cardSolid, surfaceContainerLow = c.cardSolid, secondary = c.cyan)
    else darkColorScheme(primary = c.blue, onPrimary = Color.White, background = c.bg, surface = c.cardSolid, onSurface = c.text, onBackground = c.text, surfaceContainer = c.cardSolid, surfaceContainerHigh = c.cardSolid, surfaceContainerLow = c.cardSolid, secondary = c.cyan)
    CompositionLocalProvider(LocalWp provides c) { MaterialTheme(colorScheme = scheme, typography = Type, content = content) }
}
