package com.qalam.core.eink.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.qalam.core.eink.R

@Immutable
data class EInkColors(
    val paper: Color,
    val surfaceAlt: Color,
    val ink: Color,
    val inkSecondary: Color,
    val inkMuted: Color,
    val invertedBg: Color,
    val invertedText: Color,
    val borderStrong: Color,
    val borderSubtle: Color,
    val isDark: Boolean
)

val PaperEInkColors = EInkColors(
    paper = Color(0xFFFFFFFF),
    surfaceAlt = Color(0xFFF3F3F3),
    ink = Color(0xFF000000),
    inkSecondary = Color(0xFF1F1F1F),
    inkMuted = Color(0xFF4D4D4D),
    invertedBg = Color(0xFF000000),
    invertedText = Color(0xFFFFFFFF),
    borderStrong = Color(0xFF000000),
    borderSubtle = Color(0xFF888888),
    isDark = false
)

val WarmAmberEInkColors = EInkColors(
    paper = Color(0xFFF4EBD0),
    surfaceAlt = Color(0xFFEADFB9),
    ink = Color(0xFF1A160E),
    inkSecondary = Color(0xFF312A1C),
    inkMuted = Color(0xFF61553D),
    invertedBg = Color(0xFF1A160E),
    invertedText = Color(0xFFF4EBD0),
    borderStrong = Color(0xFF262014),
    borderSubtle = Color(0xFF9C8C69),
    isDark = false
)

val ObsidianEInkColors = EInkColors(
    paper = Color(0xFF000000),
    surfaceAlt = Color(0xFF161616),
    ink = Color(0xFFFFFFFF),
    inkSecondary = Color(0xFFE5E5E5),
    inkMuted = Color(0xFFB3B3B3),
    invertedBg = Color(0xFFFFFFFF),
    invertedText = Color(0xFF000000),
    borderStrong = Color(0xFFFFFFFF),
    borderSubtle = Color(0xFF777777),
    isDark = true
)

val LocalEInkColors = staticCompositionLocalOf { PaperEInkColors }

/**
 * Bundled SIL-OFL Amiri scholarly Arabic typeface for 300ppi Carta E-Ink display.
 */
val AmiriFontFamily: FontFamily = FontFamily(
    Font(R.font.amiri_regular, FontWeight.Normal),
    Font(R.font.amiri_bold, FontWeight.Bold)
)

/**
 * Bundled SIL-OFL Noto Nastaliq Urdu typeface for crisp Urdu Qur'an & Tafsir typography.
 */
val UrduNastaliqFontFamily: FontFamily = FontFamily(
    Font(R.font.noto_nastaliq_urdu_regular, FontWeight.Normal),
    Font(R.font.noto_nastaliq_urdu_regular, FontWeight.Bold)
)

/**
 * Zero-ripple tap indication to eliminate E-Ink gray ghost rings on Carta panels.
 */
object NoRippleIndication : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode {
        return object : Modifier.Node(), DrawModifierNode {
            override fun ContentDrawScope.draw() {
                drawContent()
            }
        }
    }

    override fun equals(other: Any?): Boolean = other === this
    override fun hashCode(): Int = 0
}

private val SharpEInkShapes = Shapes(
    extraSmall = RoundedCornerShape(0.dp),
    small = RoundedCornerShape(0.dp),
    medium = RoundedCornerShape(0.dp),
    large = RoundedCornerShape(0.dp),
    extraLarge = RoundedCornerShape(0.dp)
)

@Composable
fun QalamEInkTheme(
    darkInk: Boolean = false,
    warmAmber: Boolean = false,
    content: @Composable () -> Unit
) {
    val palette = when {
        darkInk -> ObsidianEInkColors
        warmAmber -> WarmAmberEInkColors
        else -> PaperEInkColors
    }
    val m3Scheme = if (darkInk) {
        darkColorScheme(
            primary = palette.ink,
            onPrimary = palette.paper,
            secondary = palette.inkSecondary,
            onSecondary = palette.paper,
            background = palette.paper,
            onBackground = palette.ink,
            surface = palette.paper,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceAlt,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.borderStrong
        )
    } else {
        lightColorScheme(
            primary = palette.ink,
            onPrimary = palette.paper,
            secondary = palette.inkSecondary,
            onSecondary = palette.paper,
            background = palette.paper,
            onBackground = palette.ink,
            surface = palette.paper,
            onSurface = palette.ink,
            surfaceVariant = palette.surfaceAlt,
            onSurfaceVariant = palette.inkSecondary,
            outline = palette.borderStrong
        )
    }

    CompositionLocalProvider(
        LocalEInkColors provides palette,
        LocalIndication provides NoRippleIndication
    ) {
        MaterialTheme(
            colorScheme = m3Scheme,
            shapes = SharpEInkShapes,
            content = content
        )
    }
}
