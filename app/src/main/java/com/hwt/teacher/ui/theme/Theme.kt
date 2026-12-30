package com.hwt.teacher.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class HwtExtraColors(
    val card: Color,
    val navBar: Color,
    val isDark: Boolean,
    val ok: Color,
    val okBg: Color,
    val miss: Color,
    val missBg: Color,
    val part: Color,
    val partBg: Color,
    val pend: Color,
    val pendBg: Color,
    val none: Color,
    val noneBg: Color
)

val LocalHwtColors = staticCompositionLocalOf {
    HwtExtraColors(
        card = LCard, navBar = LCard, isDark = false,
        ok = OkLight, okBg = OkBgLight, miss = MissLight, missBg = MissBgLight,
        part = PartLight, partBg = PartBgLight, pend = PendLight, pendBg = PendBgLight,
        none = LOnSurfaceVariant, noneBg = LSurfaceContainerHigh
    )
}

private val LightColors = lightColorScheme(
    primary = LPrimary,
    onPrimary = LOnPrimary,
    primaryContainer = LPrimaryContainer,
    onPrimaryContainer = LOnPrimaryContainer,
    secondaryContainer = LSecondaryContainer,
    onSecondaryContainer = LOnSecondaryContainer,
    tertiaryContainer = LTertiaryContainer,
    // scaffold 背景直接用低饱和灰底 pageColor
    background = LPage,
    surface = LPage,
    onBackground = LOnSurface,
    onSurface = LOnSurface,
    onSurfaceVariant = LOnSurfaceVariant,
    outline = LOutline,
    outlineVariant = LOutlineVariant,
    surfaceContainerLowest = LSurfaceContainerLowest,
    surfaceContainerLow = LSurfaceContainerLow,
    surfaceContainer = LPage,
    surfaceContainerHigh = LSurfaceContainerHigh,
    surfaceContainerHighest = LSurfaceContainerHighest
)

private val DarkColors = darkColorScheme(
    primary = DPrimary,
    onPrimary = DOnPrimary,
    primaryContainer = DPrimaryContainer,
    onPrimaryContainer = DOnPrimaryContainer,
    secondaryContainer = DSecondaryContainer,
    onSecondaryContainer = DOnSecondaryContainer,
    tertiaryContainer = DTertiaryContainer,
    background = DPage,
    surface = DPage,
    onBackground = DOnSurface,
    onSurface = DOnSurface,
    onSurfaceVariant = DOnSurfaceVariant,
    outline = DOutline,
    outlineVariant = DOutlineVariant,
    surfaceContainerLowest = DSurfaceContainerLowest,
    surfaceContainerLow = DSurfaceContainerLow,
    surfaceContainer = DPage,
    surfaceContainerHigh = DSurfaceContainerHigh,
    surfaceContainerHighest = DSurfaceContainerHighest
)

@Composable
fun HomeworkTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val extra = if (darkTheme) {
        HwtExtraColors(
            card = DCard, navBar = DCard, isDark = true,
            ok = OkDark, okBg = OkBgDark, miss = MissDark, missBg = MissBgDark,
            part = PartDark, partBg = PartBgDark, pend = PendDark, pendBg = PendBgDark,
            none = DOnSurfaceVariant, noneBg = DSurfaceContainerHighest
        )
    } else {
        HwtExtraColors(
            card = LCard, navBar = LCard, isDark = false,
            ok = OkLight, okBg = OkBgLight, miss = MissLight, missBg = MissBgLight,
            part = PartLight, partBg = PartBgLight, pend = PendLight, pendBg = PendBgLight,
            none = LOnSurfaceVariant, noneBg = LSurfaceContainerHigh
        )
    }
    CompositionLocalProvider(LocalHwtColors provides extra) {
        MaterialTheme(
            colorScheme = if (darkTheme) DarkColors else LightColors,
            typography = Typography(),
            content = content
        )
    }
}
