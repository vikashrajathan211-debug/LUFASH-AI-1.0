package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Pure White & Soft Pearl Atmospheric Canvas
val GlassPureWhite = Color(0xFFFFFFFF)
val GlassPearlBase = Color(0xFFF8F9FE)
val GlassPearlCool = Color(0xFFF0F4FF)
val GlassMistLavender = Color(0xFFEEE9FF)
val GlassMistSky = Color(0xFFE6F3FF)
val GlassMistRose = Color(0xFFFCEEF7)

// Frosted & Raised 3D Crystal-Glass Surfaces
val GlassSurfaceStrong = Color(0xEBFFFFFF) // ~92% crystal white for primary raised cards
val GlassSurface = Color(0xCCFFFFFF)       // ~80% crystal white for secondary panels
val GlassSurfaceSoft = Color(0xA8FFFFFF)   // ~66% crystal white for recessed inputs
val GlassSurfaceSubtle = Color(0x80FFFFFF) // ~50% white for soft halos
val GlassBorder = Color(0xF5FFFFFF)        // Bright specular crystal rim
val GlassBorderCool = Color(0x306366F1)    // Refined cool-indigo bevel edge
val GlassBorderSubtle = Color(0x1F475569)  // Hairline glass divider

// Multi-Layer Physical 3D Shadow & Caustic Tokens
val GlassShadowAmbient = Color(0x16312E81)    // Wide atmospheric lift shadow
val GlassShadowSpot = Color(0x226366F1)       // Soft cool-indigo contact shadow
val CrystalShadowDeep = Color(0x1C1E1B4B)     // Deep tight contact shadow directly under raised glass
val CrystalShadowCausticBlue = Color(0x1F3B82F6)
val CrystalShadowCausticViolet = Color(0x247C3AED)
val CrystalShadowCausticPink = Color(0x1CD96CB8)
val CrystalInnerShadow = Color(0x14334155)    // Subtle lower-edge inset thickness shade
val CrystalTopHighlight = Color(0xFFFFFFFF)   // Specular top bevel sheen

// Refined Luxury Electric & Pastel Accents
val AccentBlue = Color(0xFF2F7CF6)
val AccentBlueSoft = Color(0xFF60A5FA)
val AccentViolet = Color(0xFF7C3AED)
val AccentLavender = Color(0xFFA78BFA)
val AccentPink = Color(0xFFD96CB8)
val AccentPinkSoft = Color(0xFFF5B6E2)
val AccentCyan = Color(0xFF06B6D4)
val AccentIndigoDeep = Color(0xFF1E1B4B)
val AccentIndigoAdmin = Color(0xFF3730A3)
val AccentContainer = Color(0xFFEDE9FE)
val OnAccentContainer = Color(0xFF2E1065)

// High-Contrast Typography Tokens (WCAG AA+ on crystal glass)
val TextPrimary = Color(0xFF0F172A)
val TextSecondary = Color(0xFF475569)
val TextMuted = Color(0xFF64748B)
val TextOnGradient = Color(0xFFFFFFFF)

// Semantic Status Tokens (light crystal calibrated)
val StatusSuccess = Color(0xFF059669)
val StatusSuccessContainer = Color(0xEBE6FBF2)
val StatusWarning = Color(0xFFB45309)
val StatusWarningContainer = Color(0xEBFEF4E4)
val StatusError = Color(0xFFDC2626)
val StatusErrorContainer = Color(0xEBFEECEC)

// Theme Compatibility Aliases mapped cleanly to White Liquid Glass palette
val StudioBlack = GlassPearlBase
val StudioCharcoal = GlassSurfaceStrong
val StudioPanel = GlassSurface
val StudioPanelElevated = GlassPureWhite
val StudioBorder = GlassBorderCool
val StudioBorderSubtle = GlassBorderSubtle

val GoldPrimary = AccentViolet
val GoldBright = AccentBlue
val GoldDeep = AccentIndigoAdmin
val GoldContainer = AccentContainer
val OnGoldContainer = OnAccentContainer

val VioletPrimary = AccentViolet
val VioletBright = AccentBlue
val VioletDeep = AccentIndigoDeep
val VioletContainer = AccentContainer
val OnVioletContainer = OnAccentContainer
val AmberRim = AccentPink
val AmberContainer = GlassMistRose

// Dedicated cinema stage surface (keeps video preview frame crisp)
val VideoStageBlack = Color(0xFF0A0D14)
