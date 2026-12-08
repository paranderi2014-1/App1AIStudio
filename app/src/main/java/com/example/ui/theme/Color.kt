package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Design System: Gold Legal Intelligence
// Tokens oficiales del documento maestro:
// Negro absoluto #050505 | Oro metalizado #D4AF37 | Oro claro #F2D675
// Gris oscuro #1A1A1A | Blanco premium #F8F8F8

val AbsoluteBlack = Color(0xFF050505)
val DarkCharcoalSurface = Color(0xFF121212)
val DarkCardSurface = Color(0xFF1A1A1A)
val DarkElevatedVariant = Color(0xFF24221C)
val MetallicGold = Color(0xFFD4AF37)
val LightGoldHighlight = Color(0xFFF2D675)
val DeepGoldBorder = Color(0xFF3E3419)
val PremiumWhite = Color(0xFFF8F8F8)
val MutedSilverInk = Color(0xFFB5B2A8)

// Modo Oscuro (Gold Legal Intelligence - predeterminado)
val GoldPrimaryDark = MetallicGold
val OnGoldPrimaryDark = AbsoluteBlack
val GoldContainerDark = Color(0xFF2C2410)
val OnGoldContainerDark = LightGoldHighlight

val LightGoldSecondaryDark = LightGoldHighlight
val OnLightGoldSecondaryDark = AbsoluteBlack
val SecondaryContainerDark = DarkElevatedVariant
val OnSecondaryContainerDark = PremiumWhite

val EmeraldStatusDark = Color(0xFF4CA87A)
val OnEmeraldStatusDark = Color(0xFF042214)
val EmeraldContainerDark = Color(0xFF132E21)
val OnEmeraldContainerDark = Color(0xFFAEE8C9)

val ErrorCrimsonDark = Color(0xFFE06D6D)

// Modo Claro (Gold Editorial Claro - alto contraste)
val AntiqueGoldPrimaryLight = Color(0xFF8C6B14)
val OnAntiqueGoldLight = Color(0xFFFFFFFF)
val GoldContainerLight = Color(0xFFF7ECC9)
val OnGoldContainerLight = Color(0xFF2C2004)

val ObsidianSecondaryLight = Color(0xFF1A1A1A)
val OnObsidianLight = PremiumWhite
val SecondaryContainerLight = Color(0xFFEAE6DA)
val OnSecondaryContainerLight = Color(0xFF1A1A1A)

val SlateTealTertiaryLight = Color(0xFF1D4F4A)
val OnSlateTealLight = Color(0xFFFFFFFF)
val SlateTealContainerLight = Color(0xFFD6ECE9)
val OnSlateTealContainerLight = Color(0xFF0A2623)

val IvoryPaperBackgroundLight = PremiumWhite
val PureWhiteSurfaceLight = Color(0xFFFFFFFF)
val WarmSandVariantLight = Color(0xFFEFECE3)
val ObsidianInkLight = Color(0xFF111111)
val MutedCharcoalLight = Color(0xFF57534A)
val GoldHairlineOutlineLight = Color(0xFFDCD3B8)
val ErrorCrimsonLight = Color(0xFF9E2A2B)

// Estados diferenciados de verificación documental (Sección 10)
val StatusVerifiedColor = Color(0xFF2E8B57)
val StatusPendingColor = Color(0xFFD4AF37)
val StatusEstimatedColor = Color(0xFF5A8BB0)
val StatusUnavailableColor = Color(0xFFC94A4A)
val StatusReviewRequiredColor = Color(0xFFD48837)
