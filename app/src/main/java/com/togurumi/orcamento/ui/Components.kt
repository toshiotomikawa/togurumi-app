package com.togurumi.orcamento.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import com.togurumi.orcamento.ui.theme.LocalMotion
import com.togurumi.orcamento.ui.theme.Palette
import com.togurumi.orcamento.ui.theme.Shape
import com.togurumi.orcamento.ui.theme.Size
import com.togurumi.orcamento.ui.theme.Space

/** Shows a short, friendly confirmation at the top of the screen. */
val LocalToast = staticCompositionLocalOf<(String) -> Unit> { {} }

/** True when the person reads at a large font size, so side-by-side fields stack instead. */
@Composable
internal fun largeText(): Boolean = LocalDensity.current.fontScale > 1.3f

/** The little toast itself: a chocolate pill with cream text. */
@Composable
internal fun ToastPill(message: String) {
    Surface(color = Palette.choc, contentColor = Palette.cream, shape = Shape.pill) {
        Text(
            message,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = Space.m, vertical = Space.s),
        )
    }
}

/**
 * Shows [target], moving between states with [transition]. When the phone's "remove animations" setting is on,
 * it swaps straight to the new state with no transition at all. [content] learns whether its state has settled,
 * so work like moving focus can wait for the movement to end.
 */
@Composable
internal fun <T> Swap(
    target: T,
    key: (T) -> Any?,
    label: String,
    transition: AnimatedContentTransitionScope<T>.() -> ContentTransform,
    content: @Composable (shown: T, settled: Boolean) -> Unit,
) {
    if (LocalMotion.current.reduced) {
        key(key(target)) { content(target, true) }
    } else {
        AnimatedContent(targetState = target, transitionSpec = transition, contentKey = key, label = label) { shown ->
            val settled = this.transition.currentState == EnterExitState.Visible && this.transition.targetState == EnterExitState.Visible
            content(shown, settled)
        }
    }
}

/** Sinks a little while it is pressed. Drawn in the layer only, so pressing never re-lays out the screen. */
@Composable
internal fun Modifier.pressScale(source: InteractionSource): Modifier {
    val pressed by source.collectIsPressedAsState()
    val motion = LocalMotion.current
    val scale by animateFloatAsState(if (pressed) motion.pressedScale else 1f, motion.quick(), label = "press")
    return graphicsLayer { scaleX = scale; scaleY = scale }
}

/** A text field on paper-white, with no outline: the label sits inside and turns olive while typing. */
@Composable
internal fun TogurumiField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    multiline: Boolean = false,
    minLines: Int = if (multiline) 3 else 1,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    leadingIcon: (@Composable () -> Unit)? = null,
    isError: Boolean = false,
) {
    TextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        enabled = enabled,
        singleLine = !multiline,
        minLines = minLines,
        keyboardOptions = keyboardOptions,
        leadingIcon = leadingIcon,
        isError = isError,
        shape = Shape.medium,
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Palette.card,
            unfocusedContainerColor = Palette.card,
            disabledContainerColor = Palette.cream2,
            focusedIndicatorColor = Palette.none,
            unfocusedIndicatorColor = Palette.none,
            disabledIndicatorColor = Palette.none,
            focusedLabelColor = Palette.olive,
            unfocusedLabelColor = Palette.body,
            cursorColor = Palette.olive,
            focusedTextColor = Palette.choc,
            unfocusedTextColor = Palette.choc,
            errorContainerColor = Palette.errorSoft,
            errorIndicatorColor = Palette.none,
            errorLabelColor = Palette.error,
            errorCursorColor = Palette.error,
            errorTextColor = Palette.choc,
            focusedLeadingIconColor = Palette.olive,
            unfocusedLeadingIconColor = Palette.body,
        ),
        modifier = modifier,
    )
}

/** An empty screen: a small drawing and one kind line under it. */
@Composable
internal fun EmptyState(art: ImageVector, artDescription: String, line: String, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxWidth().padding(Space.m),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Image(art, contentDescription = artDescription, modifier = Modifier.size(Size.illustration))
        Text(line, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** A section title in Fraunces. */
@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleMedium, color = Palette.choc, modifier = modifier)
}

/** A soft, borderless block of paper: the one kind of card in the app. */
@Composable
internal fun Paper(
    modifier: Modifier = Modifier,
    color: Color = Palette.cream2,
    contentColor: Color = Palette.choc,
    padding: androidx.compose.ui.unit.Dp = Space.m,
    content: @Composable () -> Unit,
) {
    Surface(modifier = modifier.fillMaxWidth(), color = color, contentColor = contentColor, shape = Shape.medium) {
        Box(Modifier.padding(padding)) { content() }
    }
}

/** A short emoji for each of the maker's categories, shown beside the name. */
internal fun categoryEmoji(category: String): String = when (category.trim()) {
    "Almofadas" -> "☁️"
    "Animais" -> "🐰"
    "Chapéus e acessórios" -> "🎀"
    "Chaveiros" -> "🔑"
    "Comidas" -> "🍓"
    "Personagens" -> "🧸"
    else -> "🧶"
}
