package com.github.rtgitsrc.reminder.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import com.github.rtgitsrc.reminder.domain.settings.ThemeColour

data class Palette(
    val seed: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
)

data class ReminderColors(
    val background: Color,
    val text: Color,
    val textDim: Color,
    val urgent: Color,
    val accent: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val error: Color,
    val warning: Color,
    val glassFill: Color,
    val glassBorderTop: Color,
    val glassBorderBottom: Color,
    val glassShineTop: Color,
    val glassShineBottom: Color,
    val blobPrimary: Color,
    val blobSecondary: Color,
)

private val LightLavender = ReminderColors(
    background = Color(0xFFF2EFF6),
    text = Color(0xFF292338),
    textDim = Color(0xFF655C75),
    urgent = Color(0xFFAC4736),
    accent = Color(0xFF654792),
    accentSoft = Color(0xFFE6DCF5),
    onAccent = Color.White,
    error = Color(0xFFAC4736),
    warning = Color(0xFF8A6D1C),
    glassFill = Color.White.copy(alpha = 0.64f),
    glassBorderTop = Color.White.copy(alpha = 0.95f),
    glassBorderBottom = Color.White.copy(alpha = 0.06f),
    glassShineTop = Color.White.copy(alpha = 0.22f),
    glassShineBottom = Color.White.copy(alpha = 0f),
    blobPrimary = Color(0xB8A9E3).copy(alpha = 0.85f),
    blobSecondary = Color(0xC9D8F0).copy(alpha = 0.75f),
)

private val DarkLavender = ReminderColors(
    background = Color(0xFF0B090F),
    text = Color(0xFFF4F1FA),
    textDim = Color(0xFFA79FC0),
    urgent = Color(0xFFE58B7A),
    accent = Color(0xFFC9B9F3),
    accentSoft = Color(0xFF3A2F55),
    onAccent = Color(0xFF1C1430),
    error = Color(0xFFE58B7A),
    warning = Color(0xFFD9B45C),
    glassFill = Color.White.copy(alpha = 0.08f),
    glassBorderTop = Color.White.copy(alpha = 0.28f),
    glassBorderBottom = Color.White.copy(alpha = 0.03f),
    glassShineTop = Color.White.copy(alpha = 0.10f),
    glassShineBottom = Color.White.copy(alpha = 0f),
    blobPrimary = Color(0x5B4C86).copy(alpha = 0.45f),
    blobSecondary = Color(0x2E3D5C).copy(alpha = 0.45f),
)

/** Pastel seeds and light/dark companion tokens per preset (SPEC §11.3). */
private val lightPalettes: Map<ThemeColour, Palette> = mapOf(
    ThemeColour.LAVENDER to Palette(Color(0xFFB8A9E3), Color(0xFF654792), Color(0xFFE6DCF5), Color.White),
    ThemeColour.SKY to Palette(Color(0xFF9CC9E8), Color(0xFF2E6284), Color(0xFFD6E8F4), Color.White),
    ThemeColour.MINT to Palette(Color(0xFFA4D6BE), Color(0xFF2F6B50), Color(0xFFD9EFE3), Color.White),
    ThemeColour.PEACH to Palette(Color(0xFFE8B79C), Color(0xFF8C4A26), Color(0xFFF7E1D4), Color.White),
    ThemeColour.ROSE to Palette(Color(0xFFDFA8BC), Color(0xFF8C3B58), Color(0xFFF6DDE7), Color.White),
    ThemeColour.SAND to Palette(Color(0xFFD8C69B), Color(0xFF6F5B22), Color(0xFFF0E7CC), Color.White),
)

private val darkPalettes: Map<ThemeColour, Palette> = mapOf(
    ThemeColour.LAVENDER to Palette(Color(0xFFB8A9E3), Color(0xFFC9B9F3), Color(0xFF3A2F55), Color(0xFF1C1430)),
    ThemeColour.SKY to Palette(Color(0xFF9CC9E8), Color(0xFFA8CFEA), Color(0xFF243A4C), Color(0xFF0F1D28)),
    ThemeColour.MINT to Palette(Color(0xFFA4D6BE), Color(0xFFA9D9C2), Color(0xFF24402F), Color(0xFF0F1E15)),
    ThemeColour.PEACH to Palette(Color(0xFFE8B79C), Color(0xFFEDC0A8), Color(0xFF4A3226), Color(0xFF241510)),
    ThemeColour.ROSE to Palette(Color(0xFFDFA8BC), Color(0xFFE5B4C7), Color(0xFF4A2B37), Color(0xFF251118)),
    ThemeColour.SAND to Palette(Color(0xFFD8C69B), Color(0xFFDED0A8), Color(0xFF443B26), Color(0xFF211C10)),
)

fun seedColour(preset: ThemeColour): Color = lightPalettes.getValue(preset).seed

fun lightColors(preset: ThemeColour): ReminderColors {
    val palette = lightPalettes.getValue(preset)
    return LightLavender.copy(
        accent = palette.accent,
        accentSoft = palette.accentSoft,
        blobPrimary = palette.seed.copy(alpha = 0.85f),
        blobSecondary = palette.seed.copy(alpha = 0.35f),
    )
}

fun darkColors(preset: ThemeColour): ReminderColors {
    val palette = darkPalettes.getValue(preset)
    return DarkLavender.copy(
        accent = palette.accent,
        accentSoft = palette.accentSoft,
        onAccent = palette.onAccent,
        blobPrimary = palette.seed.copy(alpha = 0.13f),
        blobSecondary = palette.seed.copy(alpha = 0.08f),
    )
}

val LocalReminderColors = staticCompositionLocalOf { lightColors(ThemeColour.LAVENDER) }

private fun lightScheme(colors: ReminderColors): ColorScheme = lightColorScheme(
    primary = colors.accent,
    onPrimary = colors.onAccent,
    secondary = colors.textDim,
    background = colors.background,
    onBackground = colors.text,
    surface = colors.background,
    onSurface = colors.text,
    surfaceVariant = colors.accentSoft,
    onSurfaceVariant = colors.textDim,
    error = colors.error,
    outline = colors.textDim.copy(alpha = 0.4f),
)

private fun darkScheme(colors: ReminderColors): ColorScheme = darkColorScheme(
    primary = colors.accent,
    onPrimary = colors.onAccent,
    secondary = colors.textDim,
    background = colors.background,
    onBackground = colors.text,
    surface = colors.background,
    onSurface = colors.text,
    surfaceVariant = colors.accentSoft,
    onSurfaceVariant = colors.textDim,
    error = colors.error,
    outline = colors.textDim.copy(alpha = 0.4f),
)

@Composable
fun ReminderTheme(
    preset: ThemeColour,
    content: @Composable () -> Unit,
) {
    val dark = isSystemInDarkTheme()
    val colors = if (dark) darkColors(preset) else lightColors(preset)
    androidx.compose.runtime.CompositionLocalProvider(LocalReminderColors provides colors) {
        MaterialTheme(
            colorScheme = if (dark) darkScheme(colors) else lightScheme(colors),
            content = content,
        )
    }
}
