package com.example.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = ForestTeal,
    onPrimary = Color.White,
    primaryContainer = MintContainer,
    onPrimaryContainer = OnMintContainer,
    secondary = TerracottaCoral,
    onSecondary = Color.White,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = OnTerracottaContainer,
    tertiary = EmeraldSuccess,
    onTertiary = Color.White,
    tertiaryContainer = EmeraldContainer,
    onTertiaryContainer = Color(0xFF083921),
    background = AlabasterBg,
    onBackground = InkCharcoal,
    surface = IvorySurface,
    onSurface = InkCharcoal,
    surfaceVariant = WarmSandSurface,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLow = Color(0xFFF6F3EE),
    surfaceContainer = WarmSandSurface,
    surfaceContainerHigh = WarmStoneVariant,
    outline = SoftOutline,
    outlineVariant = Color(0xFFEBE6DD),
    error = DangerRed,
    onError = Color.White,
    errorContainer = DangerContainer,
    onErrorContainer = Color(0xFF410002)
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkMintTeal,
    onPrimary = DarkOnTeal,
    primaryContainer = DarkTealContainer,
    onPrimaryContainer = DarkMintOnContainer,
    secondary = DarkCoral,
    onSecondary = DarkOnCoral,
    secondaryContainer = DarkCoralContainer,
    onSecondaryContainer = Color(0xFFFFDBD0),
    tertiary = DarkEmerald,
    onTertiary = Color(0xFF003821),
    tertiaryContainer = Color(0xFF0D4E32),
    onTertiaryContainer = Color(0xFFA6F5CD),
    background = ObsidianBg,
    onBackground = ParchmentText,
    surface = CharcoalSurface,
    onSurface = ParchmentText,
    surfaceVariant = PineSurfaceVariant,
    onSurfaceVariant = MutedPineText,
    surfaceContainerLow = Color(0xFF131A18),
    surfaceContainer = PineSurfaceVariant,
    surfaceContainerHigh = ElevatedPine,
    outline = PineOutline,
    outlineVariant = Color(0xFF283330),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

val DayFlowShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun DayFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit,
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }
        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = DayFlowTypography,
        shapes = DayFlowShapes,
        content = content
    )
}
