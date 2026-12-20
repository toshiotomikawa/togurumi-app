package com.togurumi.orcamento.ui.theme

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.togurumi.orcamento.R

/*
 * The one place the look is defined: colours, type, spacing, sizes, shapes and motion.
 * No other file in the app writes a colour, a dp value or an animation duration.
 */

/** The Togurumi palette, as the shop's site defines it. */
@Immutable
object Palette {
    val olive = Color(0xFF5F6B3A)
    val oliveDark = Color(0xFF4F5B33)
    val oliveSoft = Color(0xFFE7E8D3)
    val onOlive = Color(0xFFFBF6EC)
    val cream = Color(0xFFFAF4EA)
    val cream2 = Color(0xFFF3E9DA)
    val card = Color(0xFFFFFCF7)
    val choc = Color(0xFF5B3A22)
    val choc2 = Color(0xFF7A5A40)
    val body = Color(0xFF6A5545)
    val leaf = Color(0xFF8F9A62)
    val brick = Color(0xFFC4642C)
    val line = Color(0xFFE6D8C4)
    val lineStrong = Color(0xFFC9B293)
    val gold = Color(0xFFB48A5A)
    val error = Color(0xFF922C39)

    /** A flagged round's ground: the cards' parchment with an eighth of the error red, so it reads pink beside the others. */
    val errorSoft = lerp(cream2, error, 0.12f)

    /** A line the reader could not read: parchment warmed with a fifth of gold, apart from both plain and wrong rounds. Error text on it is 5.6:1. */
    val noteSoft = lerp(cream2, gold, 0.20f)

    /** No colour: for a text field's underline, which this look leaves out. */
    val none = Color.Transparent

    /** Every colour above, for the test that keeps colours in this file. */
    val all = listOf(
        olive, oliveDark, oliveSoft, onOlive, cream, cream2, card, choc, choc2, body, leaf, brick, line, lineStrong, gold, error,
    )
}

private val scheme = lightColorScheme(
    primary = Palette.olive,
    onPrimary = Palette.onOlive,
    primaryContainer = Palette.oliveSoft,
    onPrimaryContainer = Palette.oliveDark,
    inversePrimary = Palette.oliveSoft,
    secondary = Palette.choc2,
    onSecondary = Palette.onOlive,
    secondaryContainer = Palette.oliveSoft,
    onSecondaryContainer = Palette.choc,
    tertiary = Palette.brick,
    onTertiary = Palette.card,
    tertiaryContainer = Palette.cream2,
    onTertiaryContainer = Palette.choc,
    background = Palette.cream,
    onBackground = Palette.choc,
    surface = Palette.cream,
    onSurface = Palette.choc,
    surfaceVariant = Palette.cream2,
    onSurfaceVariant = Palette.body,
    surfaceTint = Palette.olive,
    inverseSurface = Palette.choc,
    inverseOnSurface = Palette.cream,
    error = Palette.error,
    onError = Palette.card,
    errorContainer = Palette.errorSoft,
    onErrorContainer = Palette.error,
    outline = Palette.lineStrong,
    outlineVariant = Palette.line,
    scrim = Palette.choc,
    surfaceBright = Palette.card,
    surfaceDim = Palette.cream2,
    surfaceContainerLowest = Palette.card,
    surfaceContainerLow = Palette.card,
    surfaceContainer = Palette.card,
    surfaceContainerHigh = Palette.cream2,
    surfaceContainerHighest = Palette.cream2,
)

/** Spacing, on an 8 dp grid. Every padding, margin and gap in the app is one of these. */
object Space {
    val xs = 8.dp
    val s = 16.dp
    val m = 24.dp
    val l = 32.dp
    val xl = 48.dp
    val all = listOf(xs, s, m, l, xl)
}

/** Fixed sizes, also multiples of 8 dp. */
object Size {
    /** The smallest touch target. */
    val touch = 48.dp
    val iconSmall = 16.dp
    val icon = 24.dp
    val thumb = 56.dp
    val photoPick = 96.dp
    val illustration = 128.dp
    val photo = 240.dp
    /** Decode width for the big photo: twice its height, so a wide screen stays sharp. */
    val photoDecode = 480.dp
    /** The add button (56) with its margin (24) and a gap (24) above it, so the last row clears it. */
    val fabClearance = 104.dp
    /** How tall a stitch ornament is drawn. */
    val stitch = 8.dp
    val all = listOf(touch, iconSmall, icon, thumb, photoPick, illustration, photo, photoDecode, fabClearance, stitch)
}

/** Corner radii, multiples of 8 dp. */
object Corner {
    val small = 8.dp
    val medium = 16.dp
    val large = 24.dp
    val all = listOf(small, medium, large)
}

object Shape {
    val small = RoundedCornerShape(Corner.small)
    val medium = RoundedCornerShape(Corner.medium)
    val large = RoundedCornerShape(Corner.large)
    val pill = CircleShape
}

private val shapes = Shapes(
    extraSmall = Shape.small,
    small = Shape.small,
    medium = Shape.medium,
    large = Shape.large,
    extraLarge = Shape.large,
)

/*
 * Two families, as on the site: Fraunces (softened) for titles, Nunito Sans for everything else.
 * Four sizes only: 14, 16, 20 and 28 sp.
 */
@OptIn(ExperimentalTextApi::class)
private fun fraunces(weight: Int) = Font(
    R.font.fraunces,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(
        FontVariation.weight(weight),
        FontVariation.Setting("SOFT", 100f),
        FontVariation.Setting("opsz", 24f),
    ),
)

@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: Int) = Font(
    R.font.nunito_sans,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

val Fraunces = FontFamily(fraunces(500), fraunces(600))
val NunitoSans = FontFamily(nunito(400), nunito(600), nunito(700))

private val title28 = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight(600), fontSize = 28.sp, lineHeight = 36.sp)
private val title20 = TextStyle(fontFamily = Fraunces, fontWeight = FontWeight(600), fontSize = 20.sp, lineHeight = 28.sp)
private val body16 = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.Normal, fontSize = 16.sp, lineHeight = 24.sp)
private val body14 = TextStyle(fontFamily = NunitoSans, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 20.sp)
private val label16 = body16.copy(fontWeight = FontWeight(700))
private val label14 = body14.copy(fontWeight = FontWeight(700))

private val typography = Typography(
    displayLarge = title28,
    displayMedium = title28,
    displaySmall = title28,
    headlineLarge = title28,
    headlineMedium = title28,
    headlineSmall = title28,
    titleLarge = title20,
    titleMedium = title20,
    titleSmall = label16,
    bodyLarge = body16,
    bodyMedium = body16,
    bodySmall = body14,
    labelLarge = label14,
    labelMedium = label14,
    labelSmall = label14,
)

/**
 * The bottom bar's labels grow with the phone's font setting only up to 130 %, so a word like "Orçamento"
 * never breaks in two in its third of the screen. The icon beside each label stays as a second cue.
 */
const val NAV_LABEL_MAX_SCALE = 1.3f

@Composable
fun navLabelStyle(fontScale: Float): TextStyle {
    val style = MaterialTheme.typography.labelLarge
    return if (fontScale <= NAV_LABEL_MAX_SCALE) style else style.copy(fontSize = style.fontSize * (NAV_LABEL_MAX_SCALE / fontScale))
}

/**
 * Motion: one easing and two durations, for everything that moves.
 * The easing is the site's (cubic-bezier 0.22, 1, 0.36, 1): a quick start that settles softly.
 * When the phone's "remove animations" setting is on, every spec here jumps straight to its end.
 */
@Immutable
class Motion(val reduced: Boolean) {
    private val easing = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    /** Small things: a button pressed, a heart, a chip. */
    fun <T> quick(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(QUICK_MS, easing = easing)

    /** Bigger things: a screen, a list row, a card. */
    fun <T> standard(): FiniteAnimationSpec<T> = if (reduced) snap() else tween(STANDARD_MS, easing = easing)

    /** For list rows that move when the list changes; null turns the movement off. */
    fun placement(): FiniteAnimationSpec<IntOffset>? = if (reduced) null else tween(STANDARD_MS, easing = easing)

    /** How far a pressed button sinks. */
    val pressedScale = if (reduced) 1f else 0.96f

    /** How small a screen starts as it fades in. */
    val enterScale = if (reduced) 1f else 0.98f

    /** How far a toggled heart grows before it settles. */
    val popScale = if (reduced) 1f else 1.24f

    companion object {
        const val QUICK_MS = 160
        const val STANDARD_MS = 280

        /** Android's "remove animations" sets both scales to 0. */
        fun reducedFrom(animatorScale: Float, transitionScale: Float) = animatorScale == 0f || transitionScale == 0f
    }
}

val LocalMotion = staticCompositionLocalOf { Motion(reduced = false) }

/** The theme every screen sits in. */
@Composable
fun TogurumiTheme(content: @Composable () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    fun read() = Motion.reducedFrom(
        Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f),
        Settings.Global.getFloat(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f),
    )
    var reduced by remember(resolver) { mutableStateOf(read()) }
    // Follows the setting while the app is open, not only when it starts.
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { reduced = read() }
        }
        listOf(Settings.Global.ANIMATOR_DURATION_SCALE, Settings.Global.TRANSITION_ANIMATION_SCALE).forEach {
            resolver.registerContentObserver(Settings.Global.getUriFor(it), false, observer)
        }
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    val motion = remember(reduced) { Motion(reduced) }
    CompositionLocalProvider(LocalMotion provides motion) {
        MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
    }
}
