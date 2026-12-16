package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Palette principale ScolarID : Bleu Marine Académique & Or Institutionnel
val NavyPrimary = Color(0xFF0F2744)
val NavyLight = Color(0xFF1E3A5F)
val NavyContainer = Color(0xFFD6E3F7)
val OnNavyContainer = Color(0xFF091B33)

val GoldAccent = Color(0xFFD4AF37)
val GoldDark = Color(0xFFA68419)
val GoldContainer = Color(0xFFFAF0CE)
val OnGoldContainer = Color(0xFF332700)

val SlateSecondary = Color(0xFF475569)
val SurfaceCream = Color(0xFFF8F9FC)
val SurfaceCard = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEDF1F7)
val OutlineSubtle = Color(0xFFCBD5E1)

val DarkBackground = Color(0xFF0B1320)
val DarkSurface = Color(0xFF121D2F)
val DarkSurfaceVariant = Color(0xFF1D2B42)

val StatusSuccess = Color(0xFF15803D)
val StatusSuccessContainer = Color(0xFFDCFCE7)
val StatusWarning = Color(0xFFB45309)
val StatusWarningContainer = Color(0xFFFEF3C7)
val StatusError = Color(0xFFB91C1C)
val StatusErrorContainer = Color(0xFFFEE2E2)

data class CardColorPreset(
    val label: String,
    val primaryHex: String,
    val accentHex: String
)

val SchoolCardColorPresets = listOf(
    CardColorPreset("Bleu marine & Or", "#0F2744", "#D4AF37"),
    CardColorPreset("Bordeaux & Or", "#6B1D2F", "#D4AF37"),
    CardColorPreset("Vert émeraude & Or", "#0F4C3A", "#E0B43C"),
    CardColorPreset("Bleu roi & Argent", "#1D4ED8", "#94A3B8"),
    CardColorPreset("Anthracite & Cuivre", "#1E293B", "#D97706"),
    CardColorPreset("Indigo & Corail", "#312E81", "#F59E0B"),
)
