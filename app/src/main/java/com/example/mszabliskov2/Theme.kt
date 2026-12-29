package com.example.mszabliskov2

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.max
import kotlin.math.min

/** Kolory aplikacji. Każda para tekst i tło ma kontrast co najmniej 7:1. */
@Immutable
class Palette(
    val isDark: Boolean,
    /** Granatowa rama: nagłówek i dolne zakładki. */
    val frame: Color,
    val onFrame: Color,
    /** Pola "Gdzie" i "Kiedy" w ramie. */
    val field: Color,
    val onField: Color,
    val onFieldSoft: Color,
    /** Zaznaczona opcja w ramie. */
    val picked: Color,
    val onPicked: Color,
    val background: Color,
    val card: Color,
    val text: Color,
    val textSoft: Color,
    val primary: Color,
    val onPrimary: Color,
    val line: Color,
    val chip: Color,
    val onChip: Color,
    val good: Color,
    val onGood: Color,
    val hurry: Color,
    val onHurry: Color,
    val gold: Color
)

private val LightPalette = Palette(
    isDark = false,
    frame = Color(0xFF12365F),
    onFrame = Color.White,
    field = Color.White,
    onField = Color(0xFF12467F),
    onFieldSoft = Color(0xFF3D4C5E),
    picked = Color.White,
    onPicked = Color(0xFF12467F),
    background = Color(0xFFEDF1F6),
    card = Color.White,
    text = Color(0xFF101C2A),
    textSoft = Color(0xFF3D4C5E),
    primary = Color(0xFF12467F),
    onPrimary = Color.White,
    line = Color(0xFF8A99AB),
    chip = Color(0xFFDCE8F5),
    onChip = Color(0xFF0C3057),
    good = Color(0xFFD6F0DD),
    onGood = Color(0xFF0B4722),
    hurry = Color(0xFFFFE3AE),
    onHurry = Color(0xFF553000),
    gold = Color(0xFFF2B01E)
)

private val DarkPalette = Palette(
    isDark = true,
    frame = Color(0xFF0B2444),
    onFrame = Color.White,
    field = Color(0xFF1F3F63),
    onField = Color.White,
    onFieldSoft = Color(0xFFD3E1F0),
    picked = Color(0xFFA9CDF7),
    onPicked = Color(0xFF06223F),
    background = Color(0xFF0A131E),
    card = Color(0xFF16222F),
    text = Color(0xFFF1F5FA),
    textSoft = Color(0xFFC2CEDB),
    primary = Color(0xFFA9CDF7),
    onPrimary = Color(0xFF06223F),
    line = Color(0xFF7E8FA3),
    chip = Color(0xFF24405F),
    onChip = Color(0xFFE6F0FB),
    good = Color(0xFF123A21),
    onGood = Color(0xFFC6F2D3),
    hurry = Color(0xFF4A3000),
    onHurry = Color(0xFFFFE0A6),
    gold = Color(0xFFF7C64B)
)

private val LocalPalette = staticCompositionLocalOf { LightPalette }

val palette: Palette
    @Composable get() = LocalPalette.current

/**
 * Style tekstu. Najmniejszy ma 17 sp.
 * Zwykły tekst rośnie w pełni razem z ustawieniem telefonu, a duże napisy wolniej, żeby mieściły się na ekranie.
 */
@Immutable
class TypeSet(private val density: Density) {
    val hero = style(68f, 1.06f, FontWeight.Bold, growth = 0.3f)
    val title = style(27f, 1.22f, FontWeight.Bold, growth = 0.5f)
    val time = style(29f, 1.18f, FontWeight.Bold, growth = 0.5f)
    val heading = style(21f, 1.28f, FontWeight.Bold, growth = 0.75f)
    val button = style(20f, 1.25f, FontWeight.Medium, growth = 0.85f)
    val body = style(19f, 1.37f, FontWeight.Normal, growth = 1f)
    val small = style(17f, 1.35f, FontWeight.Normal, growth = 1f)

    private fun style(size: Float, line: Float, weight: FontWeight, growth: Float): TextStyle {
        val wanted = size * (1f + (density.fontScale - 1f) * growth)
        // Android sam pomniejsza duże napisy przy powiększonych literach; toSp() to wyrównuje
        return with(density) {
            TextStyle(fontSize = wanted.dp.toSp(), lineHeight = (wanted * line).dp.toSp(), fontWeight = weight)
        }
    }
}

private val LocalType = staticCompositionLocalOf { TypeSet(Density(1f)) }

val fonts: TypeSet
    @Composable get() = LocalType.current

/** Szerokość ekranu liczona w literach: decyduje, czy elementy stoją obok siebie, czy pod sobą. */
private val LocalRoom = staticCompositionLocalOf { 360f }

val room: Float
    @Composable get() = LocalRoom.current

@Composable
fun MszaTheme(colors: Colors, textSize: TextSize, content: @Composable () -> Unit) {
    val dark = when (colors) {
        Colors.SYSTEM -> isSystemInDarkTheme()
        Colors.LIGHT -> false
        Colors.DARK -> true
    }
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) {
        darkColorScheme(
            primary = p.primary, onPrimary = p.onPrimary, background = p.background, onBackground = p.text,
            surface = p.card, onSurface = p.text, onSurfaceVariant = p.textSoft, outline = p.line
        )
    } else {
        lightColorScheme(
            primary = p.primary, onPrimary = p.onPrimary, background = p.background, onBackground = p.text,
            surface = p.card, onSurface = p.text, onSurfaceVariant = p.textSoft, outline = p.line
        )
    }
    // Wielkość z aplikacji mnoży się przez wielkość ustawioną w telefonie, ale z rozsądnym limitem
    val system = LocalDensity.current
    val fontScale = max(system.fontScale, min(system.fontScale * textSize.scale, 2f))
    val density = remember(system.density, fontScale) { Density(system.density, fontScale) }
    val types = remember(density) { TypeSet(density) }
    BoxWithConstraints {
        CompositionLocalProvider(
            LocalPalette provides p,
            LocalType provides types,
            LocalRoom provides maxWidth.value / fontScale,
            LocalDensity provides density
        ) {
            MaterialTheme(colorScheme = scheme, content = content)
        }
    }
}

/** Kształty ikon: Material Icons (Google), licencja Apache 2.0. */
object AppIcons {
    val Back = icon("Back", "M20,11H7.83l5.59,-5.59L12,4l-8,8 8,8 1.41,-1.41L7.83,13H20v-2z")
    val Next = icon("Next", "M10,6L8.59,7.41 13.17,12l-4.58,4.59L10,18l6,-6z")
    val Pin = icon(
        "Pin",
        "M12,2C8.13,2 5,5.13 5,9c0,5.25 7,13 7,13s7,-7.75 7,-13c0,-3.87 -3.13,-7 -7,-7zM12,11.5c-1.38,0 -2.5,-1.12 " +
            "-2.5,-2.5s1.12,-2.5 2.5,-2.5 2.5,1.12 2.5,2.5 -1.12,2.5 -2.5,2.5z"
    )
    val Clock = icon(
        "Clock",
        "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2zM12,20c-4.42,0 -8,-3.58 " +
            "-8,-8s3.58,-8 8,-8 8,3.58 8,8 -3.58,8 -8,8zM12.5,7H11v6l5.25,3.15 0.75,-1.23 -4.5,-2.67z"
    )
    val Walk = icon(
        "Walk",
        "M13.5,5.5c1.1,0 2,-0.9 2,-2s-0.9,-2 -2,-2 -2,0.9 -2,2 0.9,2 2,2zM9.8,8.9L7,23h2.1l1.8,-8 2.1,2v6h2v-7.5l" +
            "-2.1,-2 0.6,-3C14.8,12 16.8,13 19,13v-2c-1.9,0 -3.5,-1 -4.3,-2.4l-1,-1.6c-0.4,-0.6 -1,-1 -1.7,-1 -0.3,0 " +
            "-0.5,0.1 -0.8,0.1L6,8.3V13h2V9.6l1.8,-0.7z"
    )
    val Car = icon(
        "Car",
        "M18.92,6.01C18.72,5.42 18.16,5 17.5,5h-11c-0.66,0 -1.21,0.42 -1.42,1.01L3,12v8c0,0.55 0.45,1 1,1h1c0.55,0 " +
            "1,-0.45 1,-1v-1h12v1c0,0.55 0.45,1 1,1h1c0.55,0 1,-0.45 1,-1v-8l-2.08,-5.99zM6.5,16c-0.83,0 -1.5,-0.67 " +
            "-1.5,-1.5S5.67,13 6.5,13s1.5,0.67 1.5,1.5S7.33,16 6.5,16zM17.5,16c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 " +
            "1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5zM5,11l1.5,-4.5h11L19,11H5z"
    )
    val Bus = icon(
        "Bus",
        "M4,16c0,0.88 0.39,1.67 1,2.22V20c0,0.55 0.45,1 1,1h1c0.55,0 1,-0.45 1,-1v-1h8v1c0,0.55 0.45,1 1,1h1c0.55,0 " +
            "1,-0.45 1,-1v-1.78c0.61,-0.55 1,-1.34 1,-2.22V6c0,-3.5 -3.58,-4 -8,-4s-8,0.5 -8,4v10zM7.5,17c-0.83,0 " +
            "-1.5,-0.67 -1.5,-1.5S6.67,14 7.5,14s1.5,0.67 1.5,1.5S8.33,17 7.5,17zM16.5,17c-0.83,0 -1.5,-0.67 " +
            "-1.5,-1.5s0.67,-1.5 1.5,-1.5 1.5,0.67 1.5,1.5 -0.67,1.5 -1.5,1.5zM18,11H6V6h12v5z"
    )
    val Phone = icon(
        "Phone",
        "M20.01,15.38c-1.23,0 -2.42,-0.2 -3.53,-0.56 -0.35,-0.12 -0.74,-0.03 -1.01,0.24l-1.57,1.97c-2.83,-1.35 " +
            "-5.48,-3.9 -6.89,-6.83l1.95,-1.66c0.27,-0.28 0.35,-0.67 0.24,-1.02 -0.37,-1.11 -0.56,-2.3 -0.56,-3.53 " +
            "0,-0.54 -0.45,-0.99 -0.99,-0.99H4.19C3.65,3 3,3.24 3,3.99 3,13.28 10.73,21 20.01,21c0.71,0 0.99,-0.63 " +
            "0.99,-1.18v-3.45c0,-0.54 -0.45,-0.99 -0.99,-0.99z"
    )
    val Bell = icon(
        "Bell",
        "M22,5.72l-4.6,-3.86 -1.29,1.53 4.6,3.86L22,5.72zM7.88,3.39L6.6,1.86 2,5.71l1.29,1.53 4.59,-3.85zM12.5,8H11v6" +
            "l4.75,2.85 0.75,-1.23 -4,-2.37V8zM12,4c-4.97,0 -9,4.03 -9,9s4.02,9 9,9c4.97,0 9,-4.03 9,-9s-4.03,-9 " +
            "-9,-9zM12,20c-3.87,0 -7,-3.13 -7,-7s3.13,-7 7,-7 7,3.13 7,7 -3.13,7 -7,7z"
    )
    val Star = icon("Star", "M12,17.27L18.18,21l-1.64,-7.03L22,9.24l-7.19,-0.61L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21z")
    val StarEmpty = icon(
        "StarEmpty",
        "M22,9.24l-7.19,-0.62L12,2 9.19,8.63 2,9.24l5.46,4.73L5.82,21 12,17.27 18.18,21l-1.63,-7.03L22,9.24zM12,15.4l" +
            "-3.76,2.27 1,-4.28 -3.32,-2.88 4.38,-0.38L12,6.1l1.71,4.04 4.38,0.38 -3.32,2.88 1,4.28L12,15.4z"
    )
    val Check = icon("Check", "M9,16.17L4.83,12l-1.42,1.41L9,19 21,7l-1.41,-1.41z")
    val Close = icon(
        "Close", "M19,6.41L17.59,5 12,10.59 6.41,5 5,6.41 10.59,12 5,17.59 6.41,19 12,13.41 17.59,19 19,17.59 13.41,12z"
    )
    val Plus = icon("Plus", "M19,13h-6v6h-2v-6H5v-2h6V5h2v6h6v2z")
    val Search = icon(
        "Search",
        "M15.5,14h-0.79l-0.28,-0.27C15.41,12.59 16,11.11 16,9.5 16,5.91 13.09,3 9.5,3S3,5.91 3,9.5 5.91,16 9.5,16c1.61,0 " +
            "3.09,-0.59 4.23,-1.57l0.27,0.28v0.79l5,4.99L20.49,19l-4.99,-5zM9.5,14C7.01,14 5,11.99 5,9.5S7.01,5 9.5,5 " +
            "14,7.01 14,9.5 11.99,14 9.5,14z"
    )
    val Tv = icon(
        "Tv",
        "M21,3H3c-1.1,0 -2,0.9 -2,2v12c0,1.1 0.9,2 2,2h5v2h8v-2h5c1.1,0 1.99,-0.9 1.99,-2L23,5c0,-1.1 -0.9,-2 -2,-2z" +
            "M21,17H3V5h18v12z"
    )
    val Share = icon(
        "Share",
        "M18,16.08c-0.76,0 -1.44,0.3 -1.96,0.77L8.91,12.7c0.05,-0.23 0.09,-0.46 0.09,-0.7s-0.04,-0.47 -0.09,-0.7l7.05," +
            "-4.11c0.54,0.5 1.25,0.81 2.04,0.81 1.66,0 3,-1.34 3,-3s-1.34,-3 -3,-3 -3,1.34 -3,3c0,0.24 0.04,0.47 0.09," +
            "0.7L8.04,9.81C7.5,9.31 6.79,9 6,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3c0.79,0 1.5,-0.31 2.04,-0.81l7.12,4.16" +
            "c-0.05,0.21 -0.08,0.43 -0.08,0.65 0,1.61 1.31,2.92 2.92,2.92 1.61,0 2.92,-1.31 2.92,-2.92s-1.31,-2.92 " +
            "-2.92,-2.92z"
    )
    val Globe = icon(
        "Globe",
        "M11.99,2C6.47,2 2,6.48 2,12s4.47,10 9.99,10C17.52,22 22,17.52 22,12S17.52,2 11.99,2zM18.92,8h-2.95c-0.32," +
            "-1.25 -0.78,-2.45 -1.38,-3.56 1.84,0.63 3.37,1.91 4.33,3.56zM12,4.04c0.83,1.2 1.48,2.53 1.91,3.96h-3.82" +
            "c0.43,-1.43 1.08,-2.76 1.91,-3.96zM4.26,14C4.1,13.36 4,12.69 4,12s0.1,-1.36 0.26,-2h3.38c-0.08,0.66 " +
            "-0.14,1.32 -0.14,2 0,0.68 0.06,1.34 0.14,2L4.26,14zM5.08,16h2.95c0.32,1.25 0.78,2.45 1.38,3.56 -1.84," +
            "-0.63 -3.37,-1.9 -4.33,-3.56zM8.03,8L5.08,8c0.96,-1.66 2.49,-2.93 4.33,-3.56C8.81,5.55 8.35,6.75 8.03,8z" +
            "M12,19.96c-0.83,-1.2 -1.48,-2.53 -1.91,-3.96h3.82c-0.43,1.43 -1.08,2.76 -1.91,3.96zM14.34,14L9.66,14" +
            "c-0.09,-0.66 -0.16,-1.32 -0.16,-2 0,-0.68 0.07,-1.35 0.16,-2h4.68c0.09,0.65 0.16,1.32 0.16,2 0,0.68 " +
            "-0.07,1.34 -0.16,2zM14.59,19.56c0.6,-1.11 1.06,-2.31 1.38,-3.56h2.95c-0.96,1.65 -2.49,2.93 -4.33,3.56z" +
            "M16.36,14c0.08,-0.66 0.14,-1.32 0.14,-2 0,-0.68 -0.06,-1.34 -0.14,-2h3.38c0.16,0.64 0.26,1.31 0.26,2" +
            "s-0.1,1.36 -0.26,2h-3.38z"
    )
    val Wheelchair = icon(
        "Wheelchair",
        "M10,4a2,2 0,1 1,4 0a2,2 0,1 1,-4 0z" +
            "M19,13v-2c-1.54,0.02 -3.09,-0.75 -4.07,-1.83l-1.29,-1.43c-0.17,-0.19 -0.38,-0.34 -0.61,-0.45 -0.01,0 " +
            "-0.01,-0.01 -0.02,-0.01H13c-0.35,-0.2 -0.75,-0.3 -1.19,-0.26C10.76,7.11 10,8.04 10,9.09V15c0,1.1 0.9,2 2,2h5" +
            "v5h2v-5.5c0,-1.1 -0.9,-2 -2,-2h-3v-3.45c1.29,1.07 3.25,1.94 5,1.95zM12.83,18c-0.41,1.16 -1.52,2 -2.83,2 " +
            "-1.66,0 -3,-1.34 -3,-3 0,-1.31 0.84,-2.41 2,-2.83V12.1c-2.28,0.46 -4,2.48 -4,4.9 0,2.76 2.24,5 5,5 2.42,0 " +
            "4.44,-1.72 4.9,-4h-2.07z"
    )
    val Edit = icon(
        "Edit",
        "M3,17.25V21h3.75L17.81,9.94l-3.75,-3.75L3,17.25zM20.71,7.04c0.39,-0.39 0.39,-1.02 0,-1.41l-2.34,-2.34" +
            "c-0.39,-0.39 -1.02,-0.39 -1.41,0l-1.83,1.83 3.75,3.75 1.83,-1.83z"
    )
    val Map = icon(
        "Map",
        "M20.5,3l-0.16,0.03L15,5.1 9,3 3.36,4.9c-0.21,0.07 -0.36,0.25 -0.36,0.48V20.5c0,0.28 0.22,0.5 0.5,0.5l0.16,-0.03" +
            "L9,18.9l6,2.1 5.64,-1.9c0.21,-0.07 0.36,-0.25 0.36,-0.48V3.5c0,-0.28 -0.22,-0.5 -0.5,-0.5zM15,19l-6,-2.11V5" +
            "l6,2.11V19z"
    )
    val Gear = icon(
        "Gear",
        "M19.14,12.94c0.04,-0.3 0.06,-0.61 0.06,-0.94c0,-0.32 -0.02,-0.64 -0.07,-0.94l2.03,-1.58c0.18,-0.14 0.23,-0.41 " +
            "0.12,-0.61l-1.92,-3.32c-0.12,-0.22 -0.37,-0.29 -0.59,-0.22l-2.39,0.96c-0.5,-0.38 -1.03,-0.7 -1.62,-0.94" +
            "L14.4,2.81c-0.04,-0.24 -0.24,-0.41 -0.48,-0.41h-3.84c-0.24,0 -0.43,0.17 -0.47,0.41L9.25,5.35C8.66,5.59 " +
            "8.12,5.92 7.63,6.29L5.24,5.33c-0.22,-0.08 -0.47,0 -0.59,0.22L2.74,8.87C2.62,9.08 2.66,9.34 2.86,9.48l2.03," +
            "1.58C4.84,11.36 4.8,11.69 4.8,12s0.02,0.64 0.07,0.94l-2.03,1.58c-0.18,0.14 -0.23,0.41 -0.12,0.61l1.92,3.32" +
            "c0.12,0.22 0.37,0.29 0.59,0.22l2.39,-0.96c0.5,0.38 1.03,0.7 1.62,0.94l0.36,2.54c0.05,0.24 0.24,0.41 0.48," +
            "0.41h3.84c0.24,0 0.44,-0.17 0.47,-0.41l0.36,-2.54c0.59,-0.24 1.13,-0.56 1.62,-0.94l2.39,0.96c0.22,0.08 " +
            "0.47,0 0.59,-0.22l1.92,-3.32c0.12,-0.22 0.07,-0.47 -0.12,-0.61L19.14,12.94zM12,15.6c-1.98,0 -3.6,-1.62 " +
            "-3.6,-3.6s1.62,-3.6 3.6,-3.6s3.6,1.62 3.6,3.6S13.98,15.6 12,15.6z"
    )
    val Church = icon(
        "Church",
        "M18,12.22V9l-5,-2.5V5h2V3h-2V1h-2v2H9v2h2v1.5L6,9v3.22L2,14v8h9v-4c0,-0.55 0.45,-1 1,-1s1,0.45 1,1v4h9v-8" +
            "L18,12.22zM12,13.5c-0.83,0 -1.5,-0.67 -1.5,-1.5s0.67,-1.5 1.5,-1.5s1.5,0.67 1.5,1.5S12.83,13.5 12,13.5z"
    )

    private fun icon(name: String, path: String): ImageVector =
        ImageVector.Builder(
            name = name, defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
        ).addPath(pathData = addPathNodes(path), fill = SolidColor(Color.Black)).build()
}
