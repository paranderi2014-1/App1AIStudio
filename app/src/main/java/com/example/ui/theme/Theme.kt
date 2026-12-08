package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val LightGoldColorScheme = lightColorScheme(
    primary = AntiqueGoldPrimaryLight,
    onPrimary = OnAntiqueGoldLight,
    primaryContainer = GoldContainerLight,
    onPrimaryContainer = OnGoldContainerLight,
    secondary = ObsidianSecondaryLight,
    onSecondary = OnObsidianLight,
    secondaryContainer = SecondaryContainerLight,
    onSecondaryContainer = OnSecondaryContainerLight,
    tertiary = SlateTealTertiaryLight,
    onTertiary = OnSlateTealLight,
    tertiaryContainer = SlateTealContainerLight,
    onTertiaryContainer = OnSlateTealContainerLight,
    background = IvoryPaperBackgroundLight,
    onBackground = ObsidianInkLight,
    surface = PureWhiteSurfaceLight,
    onSurface = ObsidianInkLight,
    surfaceVariant = WarmSandVariantLight,
    onSurfaceVariant = MutedCharcoalLight,
    outline = GoldHairlineOutlineLight,
    outlineVariant = GoldHairlineOutlineLight,
    error = ErrorCrimsonLight
)

private val DarkGoldColorScheme = darkColorScheme(
    primary = GoldPrimaryDark,
    onPrimary = OnGoldPrimaryDark,
    primaryContainer = GoldContainerDark,
    onPrimaryContainer = OnGoldContainerDark,
    secondary = LightGoldSecondaryDark,
    onSecondary = OnLightGoldSecondaryDark,
    secondaryContainer = SecondaryContainerDark,
    onSecondaryContainer = OnSecondaryContainerDark,
    tertiary = EmeraldStatusDark,
    onTertiary = OnEmeraldStatusDark,
    tertiaryContainer = EmeraldContainerDark,
    onTertiaryContainer = OnEmeraldContainerDark,
    background = AbsoluteBlack,
    onBackground = PremiumWhite,
    surface = DarkCardSurface,
    onSurface = PremiumWhite,
    surfaceVariant = DarkElevatedVariant,
    onSurfaceVariant = MutedSilverInk,
    outline = DeepGoldBorder,
    outlineVariant = DarkCharcoalSurface,
    error = ErrorCrimsonDark
)

val LexiaShapes = Shapes(
    small = RoundedCornerShape(8.dp),
    medium = RoundedCornerShape(12.dp),
    large = RoundedCornerShape(16.dp),
    extraLarge = RoundedCornerShape(22.dp)
)

@Composable
fun LexiaPyTheme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkGoldColorScheme else LightGoldColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LexiaTypography,
        shapes = LexiaShapes,
        content = content
    )
}
