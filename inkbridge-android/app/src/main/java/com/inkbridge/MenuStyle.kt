package com.inkbridge

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties

// The look shared by the menu and its dialogs, built around the wordmark.

fun inkBridgeColors(isDark: Boolean) = if (isDark) {
    darkColorScheme(
        primary = Color(0xFF38C6FF), onPrimary = Color(0xFF00202E),
        background = Color(0xFF121212), onBackground = Color(0xFFE6E8EC),
        surface = Color(0xFF191C22), onSurface = Color(0xFFE6E8EC),
        surfaceVariant = Color(0xFF242932), onSurfaceVariant = Color(0xFFA9B0BC),
        outline = Color(0xFF4A5261), outlineVariant = Color(0xFF2E343F)
    )
} else {
    lightColorScheme(
        primary = Color(0xFF1D63E0), onPrimary = Color.White,
        background = Color(0xFFF5F5F5), onBackground = Color(0xFF1A1C20),
        surface = Color.White, onSurface = Color(0xFF1A1C20),
        surfaceVariant = Color(0xFFEFF3F9), onSurfaceVariant = Color(0xFF59616E),
        outline = Color(0xFFB4BCC9), outlineVariant = Color(0xFFDDE2EA)
    )
}

private val isDarkTheme: Boolean
    @Composable get() = MaterialTheme.colorScheme.background.luminance() < 0.5f

/** The wordmark's gradient. Darker on light backgrounds, where cyan is hard to see. */
@Composable
fun wordmarkGradient(alpha: Float = 1f): Brush {
    val colors = if (isDarkTheme) listOf(Color(0xFF00FBFF), Color(0xFF3D7BFF)) else listOf(Color(0xFF0097C4), Color(0xFF3D4DFF))
    return Brush.linearGradient(colors.map { it.copy(alpha = alpha) })
}

/** Decorative: the text next to it has to say what it stands for. */
@Composable
fun GradientIcon(icon: ImageVector, size: Dp) {
    val gradient = wordmarkGradient()
    Icon(
        imageVector = icon,
        contentDescription = null,
        modifier = Modifier
            .size(size)
            .graphicsLayer(alpha = 0.99f) // Own layer, so that only the icon's shape is filled
            .drawWithCache {
                onDrawWithContent {
                    drawContent()
                    drawRect(gradient, blendMode = BlendMode.SrcAtop)
                }
            }
    )
}

/** Something the user should act on. */
@Composable
fun Notice(text: String, modifier: Modifier = Modifier) {
    val color = if (isDarkTheme) Color(0xFFFFC46B) else Color(0xFF8A4B00)
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = color.copy(alpha = 0.1f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.4f)),
        modifier = modifier
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = color,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
        )
    }
}

@Composable
fun DialogCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, wordmarkGradient(alpha = 0.45f)),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(24.dp), content = content)
    }
}

@Composable
fun DialogTitle(icon: ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        GradientIcon(icon, 28.dp)
        Spacer(modifier = Modifier.width(14.dp))
        Text(text, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
    }
}

/** Title and buttons stay in place, the content between them scrolls if it has to. */
@Composable
fun MenuDialog(
    icon: ImageVector,
    title: String,
    onDismiss: () -> Unit,
    dismissOnClickOutside: Boolean = true,
    buttons: @Composable RowScope.() -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(dismissOnClickOutside = dismissOnClickOutside, usePlatformDefaultWidth = false)
    ) {
        DialogCard(modifier = Modifier.padding(16.dp).widthIn(max = 540.dp).fillMaxWidth()) {
            DialogTitle(icon, title)
            Column(
                modifier = Modifier
                    .padding(vertical = 20.dp)
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                content = content
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                content = buttons
            )
        }
    }
}
