package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Majhuwa Mart Signature Palette: Emerald Green, Crisp White, Warm Gold
val EmeraldPrimary = Color(0xFF0B5D42)
val EmeraldDark = Color(0xFF08422F)
val EmeraldContainer = Color(0xFFD5F2E4)
val OnEmeraldContainer = Color(0xFF04291C)

val GoldAccent = Color(0xFFC8920B)
val GoldContainer = Color(0xFFFBEEBF)
val OnGoldContainer = Color(0xFF3E2C00)

val SageSecondary = Color(0xFF3C6857)
val SageContainer = Color(0xFFCEEBD9)
val OnSageContainer = Color(0xFF0D2D21)

val SurfaceLight = Color(0xFFF7FAF7)
val SurfaceCardLight = Color(0xFFFFFFFF)
val SurfaceVariantLight = Color(0xFFEAF1EC)
val OutlineLight = Color(0xFFC6D4CA)
val TextPrimaryLight = Color(0xFF102019)
val TextSecondaryLight = Color(0xFF475C51)

// Dark Theme Tokens
val EmeraldPrimaryDark = Color(0xFF5CE0AC)
val OnEmeraldPrimaryDark = Color(0xFF003825)
val EmeraldContainerDark = Color(0xFF0E4D37)
val OnEmeraldContainerDark = Color(0xFFB4F6D6)

val GoldAccentDark = Color(0xFFF3C64F)
val GoldContainerDark = Color(0xFF564000)
val OnGoldContainerDark = Color(0xFFFFE08D)

val SurfaceDark = Color(0xFF0B1410)
val SurfaceCardDark = Color(0xFF13201A)
val SurfaceVariantDark = Color(0xFF1E3028)
val OutlineDark = Color(0xFF344D41)
val TextPrimaryDark = Color(0xFFEBF4EE)
val TextSecondaryDark = Color(0xFFA7BEB2)

val StatusSuccess = Color(0xFF15803D)
val StatusWarning = Color(0xFFD97706)
val StatusError = Color(0xFFDC2626)
val StatusInfo = Color(0xFF0284C7)

fun parseHexColor(hex: String?, fallback: Color = EmeraldPrimary): Color {
    if (hex.isNullOrBlank()) return fallback
    return try {
        val cleaned = hex.trim().removePrefix("#")
        val colorInt = when (cleaned.length) {
            6 -> (0xFF000000L or cleaned.toLong(16)).toInt()
            8 -> cleaned.toLong(16).toInt()
            else -> return fallback
        }
        Color(colorInt)
    } catch (_: Exception) {
        fallback
    }
}
