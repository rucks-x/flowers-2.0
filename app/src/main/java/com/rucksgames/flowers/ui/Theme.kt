package com.rucksgames.flowers.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.rucksgames.flowers.R
import com.rucksgames.flowers.storage.ThemeMode

/** Paleta Flowers: preto #0B0B0B, vermelho carmim #8B0D1A (+ tom claro #C41E2E), branco gelo #F5F2ED. */
object FlowersColors {
    val Black = Color(0xFF0B0B0B)
    val Crimson = Color(0xFF8B0D1A)
    val CrimsonLight = Color(0xFFC41E2E)
    val OffWhite = Color(0xFFF5F2ED)
}

private val Dark = darkColorScheme(
    primary = FlowersColors.Crimson,
    onPrimary = FlowersColors.OffWhite,
    primaryContainer = Color(0xFF3A0A10),
    onPrimaryContainer = FlowersColors.OffWhite,
    secondary = FlowersColors.CrimsonLight,
    onSecondary = FlowersColors.OffWhite,
    background = FlowersColors.Black,
    onBackground = FlowersColors.OffWhite,
    surface = Color(0xFF121214),
    onSurface = FlowersColors.OffWhite,
    surfaceVariant = Color(0xFF1E1A1B),
    onSurfaceVariant = Color(0xFFBDB6B0),
    surfaceContainerLowest = Color(0xFF070707),
    surfaceContainerLow = Color(0xFF0F0F11),
    surfaceContainer = Color(0xFF151517),
    surfaceContainerHigh = Color(0xFF1B1B1E),
    outline = Color(0xFF4A2A2E),
    error = Color(0xFFFF6B6B),
)

private val Light = lightColorScheme(
    primary = FlowersColors.Crimson,
    onPrimary = FlowersColors.OffWhite,
    primaryContainer = Color(0xFFF3D9DC),
    secondary = FlowersColors.CrimsonLight,
    background = FlowersColors.OffWhite,
    onBackground = Color(0xFF1A1416),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1A1416),
    surfaceContainerLowest = Color(0xFFEAE6E0),
)

val LocalDarkTheme = compositionLocalOf { true }

private val FlowersType = Typography().let { t ->
    t.copy(
        headlineLarge = TextStyle(fontFamily = FontFamily.Serif, fontWeight = FontWeight.Medium, fontSize = 34.sp),
        headlineSmall = t.headlineSmall.copy(fontFamily = FontFamily.Serif),
        titleLarge = t.titleLarge.copy(fontFamily = FontFamily.Serif),
    )
}

@Composable
fun EditorTheme(mode: ThemeMode, content: @Composable () -> Unit) {
    val dark = when (mode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    androidx.compose.runtime.CompositionLocalProvider(LocalDarkTheme provides dark) {
        MaterialTheme(colorScheme = if (dark) Dark else Light, typography = FlowersType, content = content)
    }
}

/** Plano de fundo de flores, atrás de tudo e bem apagado (só no tema escuro). */
@Composable
fun FlowersBackground(alpha: Float = 0.22f) {
    if (!LocalDarkTheme.current) return
    Image(
        painterResource(R.drawable.bg_flowers),
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = Modifier.fillMaxSize().alpha(alpha),
    )
}

/** Transição de tela: os pontos vermelhos acendem do centro e se apagam. */
@Composable
fun HalftoneTransition(key: Any) {
    val anim = remember { Animatable(0f) }
    LaunchedEffect(key) {
        anim.snapTo(1f)
        anim.animateTo(0f, tween(650))
    }
    val v = anim.value
    if (v <= 0.01f) return
    Box(Modifier.fillMaxSize()) {
        Image(
            painterResource(R.drawable.halftone),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize().scale(0.6f + (1f - v) * 1.6f).alpha(v * 0.75f),
        )
    }
}
