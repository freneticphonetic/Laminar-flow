package com.example.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.example.engine.ProjectLens

private val WorkshopDarkScheme =
  darkColorScheme(
    primary = WorkshopViolet,
    onPrimary = Color(0xFF180C2E),
    primaryContainer = WorkshopVioletDeep,
    onPrimaryContainer = Color(0xFFECDFFF),
    secondary = WorkshopCyan,
    onSecondary = Color(0xFF062530),
    secondaryContainer = WorkshopCyanDeep,
    onSecondaryContainer = Color(0xFFD5F9FF),
    tertiary = WorkshopMint,
    onTertiary = Color(0xFF062815),
    tertiaryContainer = WorkshopMintDeep,
    onTertiaryContainer = Color(0xFFD1FAE5),
    background = WorkshopBg,
    onBackground = WorkshopTextPrimary,
    surface = WorkshopSurface,
    onSurface = WorkshopTextPrimary,
    surfaceVariant = WorkshopCard,
    onSurfaceVariant = WorkshopTextSecondary,
    surfaceContainer = WorkshopCard,
    surfaceContainerHigh = WorkshopCardElevated,
    outline = WorkshopBorder,
    outlineVariant = Color(0xFF241F36),
    error = WorkshopCoral,
    onError = Color(0xFF2B0810),
  )

@Composable
fun WorkshopTheme(content: @Composable () -> Unit) {
  MaterialTheme(
    colorScheme = WorkshopDarkScheme,
    typography = WorkshopTypography,
    content = content,
  )
}

fun accentColorForToken(token: String): Color =
  when (token.lowercase()) {
    "violet" -> WorkshopViolet
    "cyan" -> WorkshopCyan
    "mint" -> WorkshopMint
    "amber" -> WorkshopAmber
    "coral" -> WorkshopCoral
    else -> WorkshopSlate
  }

fun accentColorForLens(lens: ProjectLens): Color =
  when (lens) {
    ProjectLens.APPLICATION -> WorkshopViolet
    ProjectLens.DATABASE -> WorkshopCyan
    ProjectLens.GAME -> WorkshopMint
    ProjectLens.DOCUMENT -> WorkshopAmber
  }
