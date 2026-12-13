@file:OptIn(ExperimentalTextApi::class)

package com.deskling.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.deskling.R
import com.deskling.core.AmbientMode

enum class ClockStyle { THIN, GRADIENT, FLIP, NEON, SERIF, TERMINAL }
enum class Backdrop { AURORA, PLAIN, FLIP, NEON_GRID, PAPER, TERMINAL }

@Immutable
data class Palette(
    val bg1: Color,
    val bg2: Color,
    val card: Color,
    val text: Color,
    val subtext: Color,
    val accent: Color,
    val accent2: Color,
    val glow: Color = Color.Transparent,
    val isLight: Boolean = false,
)

@Immutable
data class DeskTheme(
    val id: String,
    val name: String,
    val tagline: String,
    val clockFont: FontFamily,
    val uiFont: FontFamily,
    val clockWeight: FontWeight,
    val clockStyle: ClockStyle,
    val backdrop: Backdrop,
    val day: Palette,
    val evening: Palette,
) {
    /** Dimmed palette for night mode when the user prefers the theme over the red clock. */
    val night: Palette
        get() = evening.copy(
            bg1 = Color.Black, bg2 = lerp(Color.Black, evening.bg2, 0.25f),
            card = evening.card.copy(alpha = 0.25f),
            text = lerp(Color.Black, evening.text, 0.55f),
            subtext = lerp(Color.Black, evening.subtext, 0.5f),
            accent = lerp(Color.Black, evening.accent, 0.55f),
            accent2 = lerp(Color.Black, evening.accent2, 0.55f),
            glow = evening.glow.copy(alpha = evening.glow.alpha * 0.4f),
            isLight = false,
        )

    fun palette(mode: AmbientMode): Palette = when (mode) {
        AmbientMode.DAY -> day
        AmbientMode.EVENING -> evening
        AmbientMode.NIGHT -> night
    }
}

private fun variable(res: Int, vararg weights: Int): FontFamily = FontFamily(
    weights.map { w -> Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w))) },
)

object Fonts {
    val inter = variable(R.font.inter, 200, 300, 400, 500, 600, 700)
    val spaceGrotesk = variable(R.font.space_grotesk, 300, 400, 500, 600, 700)
    val bebas = FontFamily(Font(R.font.bebas_neue, FontWeight.Normal))
    val orbitron = variable(R.font.orbitron, 400, 500, 600, 700, 800)
    val fraunces = variable(R.font.fraunces, 300, 400, 500, 600, 700)
    val mono = variable(R.font.jetbrains_mono, 300, 400, 500, 700)
}

object Themes {
    val aurora = DeskTheme(
        id = "aurora", name = "Aurora", tagline = "Drifting northern lights",
        clockFont = Fonts.spaceGrotesk, uiFont = Fonts.spaceGrotesk, clockWeight = FontWeight(300),
        clockStyle = ClockStyle.GRADIENT, backdrop = Backdrop.AURORA,
        day = Palette(Color(0xFFE6EEFF), Color(0xFFF7EAFE), Color(0x99FFFFFF), Color(0xFF1D1B33), Color(0xFF5E5B7E), Color(0xFF6A5AE0), Color(0xFF00A99A), isLight = true),
        evening = Palette(Color(0xFF070B1F), Color(0xFF181040), Color(0x1FFFFFFF), Color(0xFFEDEBFF), Color(0xFFA7A4D4), Color(0xFF9B8BFF), Color(0xFF3CE0C6)),
    )
    val minimal = DeskTheme(
        id = "minimal", name = "Minimal", tagline = "Quiet type, lots of space",
        clockFont = Fonts.inter, uiFont = Fonts.inter, clockWeight = FontWeight(200),
        clockStyle = ClockStyle.THIN, backdrop = Backdrop.PLAIN,
        day = Palette(Color(0xFFF5F2EC), Color(0xFFEAE5DD), Color(0x0F000000), Color(0xFF141414), Color(0xFF6E6A64), Color(0xFFE4572E), Color(0xFF2E86AB), isLight = true),
        evening = Palette(Color(0xFF111111), Color(0xFF0A0A0A), Color(0x14FFFFFF), Color(0xFFF2F2F2), Color(0xFF8F8F8F), Color(0xFFFF7A50), Color(0xFF59B4D9)),
    )
    val flip = DeskTheme(
        id = "flip", name = "Flip", tagline = "Mechanical split-flap cards",
        clockFont = Fonts.bebas, uiFont = Fonts.inter, clockWeight = FontWeight.Normal,
        clockStyle = ClockStyle.FLIP, backdrop = Backdrop.FLIP,
        day = Palette(Color(0xFFD8D2C8), Color(0xFFC4BCB0), Color(0x14000000), Color(0xFF1C1C1C), Color(0xFF5F5850), Color(0xFFE8962E), Color(0xFF3D7A6E), isLight = true),
        evening = Palette(Color(0xFF151517), Color(0xFF0C0C0D), Color(0x14FFFFFF), Color(0xFFEDEDED), Color(0xFF8C8C90), Color(0xFFF2A93B), Color(0xFF6CC3A9)),
    )
    val neon = DeskTheme(
        id = "neon", name = "Neon", tagline = "Glow tubes on a retro grid",
        clockFont = Fonts.orbitron, uiFont = Fonts.spaceGrotesk, clockWeight = FontWeight(500),
        clockStyle = ClockStyle.NEON, backdrop = Backdrop.NEON_GRID,
        day = Palette(Color(0xFF1A1033), Color(0xFF2B1248), Color(0x1FFFFFFF), Color(0xFFFFF4FF), Color(0xFFC9A8E8), Color(0xFF00E5FF), Color(0xFFFF2BD6), glow = Color(0xFFFF2BD6)),
        evening = Palette(Color(0xFF0B0718), Color(0xFF1A0B2E), Color(0x17FFFFFF), Color(0xFFFFF0FE), Color(0xFFB596D8), Color(0xFF00E5FF), Color(0xFFFF2BD6), glow = Color(0xFFFF2BD6)),
    )
    val paper = DeskTheme(
        id = "paper", name = "Paper", tagline = "Ink on warm paper",
        clockFont = Fonts.fraunces, uiFont = Fonts.fraunces, clockWeight = FontWeight(400),
        clockStyle = ClockStyle.SERIF, backdrop = Backdrop.PAPER,
        day = Palette(Color(0xFFF4ECDD), Color(0xFFE9DDC8), Color(0x12000000), Color(0xFF2A2017), Color(0xFF7B6A55), Color(0xFFB4462A), Color(0xFF2F5D50), isLight = true),
        evening = Palette(Color(0xFF29221B), Color(0xFF1C1813), Color(0x14FFFFFF), Color(0xFFEFE3CE), Color(0xFFB09C82), Color(0xFFE07A55), Color(0xFF7FB3A2)),
    )
    val terminal = DeskTheme(
        id = "terminal", name = "Terminal", tagline = "Green phosphor and scanlines",
        clockFont = Fonts.mono, uiFont = Fonts.mono, clockWeight = FontWeight(300),
        clockStyle = ClockStyle.TERMINAL, backdrop = Backdrop.TERMINAL,
        day = Palette(Color(0xFF040A05), Color(0xFF071209), Color(0x1A39FF6A), Color(0xFF45FF77), Color(0xFF22A84A), Color(0xFFB6FF3B), Color(0xFF3BE8FF), glow = Color(0xFF39FF6A)),
        evening = Palette(Color(0xFF020603), Color(0xFF040C05), Color(0x1439FF6A), Color(0xFF39E86A), Color(0xFF1C8C3D), Color(0xFFA6EE36), Color(0xFF34CFE3), glow = Color(0xFF2FD45C)),
    )

    val all = listOf(aurora, minimal, flip, neon, paper, terminal)
    fun byId(id: String): DeskTheme = all.firstOrNull { it.id == id } ?: aurora
}

@Immutable
data class DeskLook(
    val theme: DeskTheme,
    val mode: AmbientMode,
    val palette: Palette,
    val use24h: Boolean,
    val showSeconds: Boolean,
    val fahrenheit: Boolean,
)

val LocalLook = staticCompositionLocalOf {
    DeskLook(Themes.aurora, AmbientMode.EVENING, Themes.aurora.evening, true, false, false)
}

fun Palette.materialScheme(): ColorScheme = if (isLight) lightColorScheme(
    primary = accent, secondary = accent2, background = bg1, surface = bg2, onSurface = text, onBackground = text,
    surfaceVariant = lerp(bg2, text, 0.08f), onSurfaceVariant = subtext, surfaceContainerHigh = lerp(bg1, Color.White, 0.6f),
    surfaceContainer = lerp(bg1, Color.White, 0.5f), outline = subtext.copy(alpha = 0.5f),
) else darkColorScheme(
    primary = accent, secondary = accent2, background = bg1, surface = bg2, onSurface = text, onBackground = text,
    surfaceVariant = lerp(bg2, text, 0.12f), onSurfaceVariant = subtext, surfaceContainerHigh = lerp(bg2, Color.White, 0.1f),
    surfaceContainer = lerp(bg2, Color.White, 0.07f), outline = subtext.copy(alpha = 0.5f),
    onPrimary = if (accent.luminanceApprox() > 0.5f) Color.Black else Color.White,
)

private fun Color.luminanceApprox(): Float = 0.2126f * red + 0.7152f * green + 0.0722f * blue
