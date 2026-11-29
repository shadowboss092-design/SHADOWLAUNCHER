package com.shadowlauncher.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.shadowlauncher.R

val Bg = Color(0xFF080808)
val Red = Color(0xFFE50914)
val DarkRed = Color(0xFF8B0000)
val Grey = Color(0xFFB0B0B0)
val accents = listOf("Shadow Red" to Red, "Ember" to Color(0xFFFF4D1A), "Crimson" to Color(0xFFB00020), "Rose" to Color(0xFFFF2D6F))

@Composable
fun ShadowTheme(accent: Int, content: @Composable () -> Unit) {
    val primary = accents.getOrElse(accent) { accents[0] }.second
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = primary, onPrimary = Color.White, secondary = DarkRed, onSecondary = Color.White,
            background = Bg, onBackground = Color.White, surface = Color(0xFF111111), onSurface = Color.White,
            surfaceVariant = Color(0xFF1B1B1B), onSurfaceVariant = Grey, outline = DarkRed,
            primaryContainer = DarkRed, onPrimaryContainer = Color.White, error = Color(0xFFFF6B6B),
        ),
        content = content,
    )
}

/** Key-art background with a dark scrim so text/buttons stay readable. */
@Composable
fun ShadowBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Bg)) {
        Image(painterResource(R.drawable.shadow_bg), null, Modifier.fillMaxSize().alpha(0.9f), contentScale = ContentScale.Crop)
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x99080808), Color(0xD0080808), Color(0xF2080808)))))
        content()
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        color = Color(0xCC0C0C0C), border = BorderStroke(1.dp, DarkRed.copy(alpha = 0.7f)),
    ) { Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp), content = content) }
}

@Composable
fun Title(text: String) = Text(text.uppercase(), color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
