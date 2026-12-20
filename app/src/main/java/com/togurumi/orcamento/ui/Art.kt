package com.togurumi.orcamento.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.togurumi.orcamento.ui.theme.Palette
import com.togurumi.orcamento.ui.theme.Size

/*
 * Small vector art drawn for this app: icons for the bottom bar and the little crochet friends on empty screens.
 * All shapes are circles, ellipses and simple curves; all colours come from the theme's palette.
 */

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) = ellipse(cx, cy, r, r)

private fun PathBuilder.ellipse(cx: Float, cy: Float, rx: Float, ry: Float) {
    moveTo(cx - rx, cy)
    arcTo(rx, ry, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = cx + rx, y1 = cy)
    arcTo(rx, ry, 0f, isMoreThanHalf = true, isPositiveArc = true, x1 = cx - rx, y1 = cy)
    close()
}

private fun ImageVector.Builder.shape(color: Color, block: PathBuilder.() -> Unit) =
    path(fill = SolidColor(color), pathFillType = PathFillType.EvenOdd, pathBuilder = block)

private fun ImageVector.Builder.line(color: Color, width: Float, block: PathBuilder.() -> Unit) =
    path(
        stroke = SolidColor(color),
        strokeLineWidth = width,
        strokeLineCap = StrokeCap.Round,
        strokeLineJoin = StrokeJoin.Round,
        pathBuilder = block,
    )

/** A ball of yarn with its wraps, at (cx, cy). */
private fun ImageVector.Builder.yarnBall(cx: Float, cy: Float, r: Float, ball: Color, wrap: Color) {
    shape(ball) { circle(cx, cy, r) }
    line(wrap, r / 8f) {
        moveTo(cx - r * 0.8f, cy - r * 0.45f); quadTo(cx, cy - r * 0.1f, cx + r * 0.55f, cy - r * 0.85f)
        moveTo(cx - r * 0.95f, cy + r * 0.05f); quadTo(cx + r * 0.1f, cy + r * 0.2f, cx + r * 0.9f, cy - r * 0.5f)
        moveTo(cx - r * 0.7f, cy + r * 0.65f); quadTo(cx + r * 0.2f, cy + r * 0.5f, cx + r * 0.95f, cy + r * 0.05f)
    }
}

// --- Bottom bar icons: one colour each, tinted by the bar. ---

private fun icon(name: String, block: ImageVector.Builder.() -> Unit) =
    ImageVector.Builder(name, Size.icon, Size.icon, 24f, 24f).apply(block).build()

/** A price tag with a little heart: the quote. */
val TagIcon: ImageVector = icon("tag") {
    shape(Palette.choc) {
        moveTo(3f, 4.5f); quadTo(3f, 3f, 4.5f, 3f); lineTo(11.4f, 3f); quadTo(12f, 3f, 12.5f, 3.5f)
        lineTo(20.6f, 11.6f); quadTo(21.5f, 12.5f, 20.6f, 13.4f); lineTo(13.4f, 20.6f); quadTo(12.5f, 21.5f, 11.6f, 20.6f)
        lineTo(3.5f, 12.5f); quadTo(3f, 12f, 3f, 11.4f); close()
        circle(7.5f, 7.5f, 1.6f)
        // A heart cut out of the tag.
        moveTo(13f, 16.6f); lineTo(9.9f, 13.5f); quadTo(8.9f, 12.4f, 9.9f, 11.4f); quadTo(10.9f, 10.5f, 12f, 11.5f)
        lineTo(12.5f, 12f); lineTo(13f, 11.5f); quadTo(14.1f, 10.5f, 15.1f, 11.4f); quadTo(16.1f, 12.4f, 15.1f, 13.5f); close()
    }
}

/** A ball of yarn with a hook through it: the pattern reader. Drawn as lines, since the bar tints it one colour. */
val YarnIcon: ImageVector = icon("yarn") {
    line(Palette.choc, 1.8f) {
        circle(10f, 13f, 7.5f)
        moveTo(3.6f, 10.4f); quadTo(10f, 12.4f, 14.8f, 7.2f)
        moveTo(2.8f, 14.4f); quadTo(10f, 15.6f, 17.2f, 11f)
        moveTo(5.2f, 18.8f); quadTo(11f, 18.4f, 17f, 15.6f)
        moveTo(13.5f, 12f); lineTo(21f, 3.4f); quadTo(22.4f, 3.8f, 21.4f, 5.2f)
    }
}

/** A little amigurumi bunny: the library. */
val BunnyIcon: ImageVector = icon("bunny") {
    shape(Palette.choc) {
        ellipse(8.5f, 6f, 2.2f, 4.6f)
        ellipse(15.5f, 6f, 2.2f, 4.6f)
        ellipse(12f, 15f, 8f, 7f)
        // Eyes and nose cut out.
        circle(9f, 14.5f, 1.1f)
        circle(15f, 14.5f, 1.1f)
        ellipse(12f, 17f, 1.2f, 0.8f)
    }
}

// --- Illustrations: several colours, about 128 dp. ---

private fun art(name: String, block: ImageVector.Builder.() -> Unit) =
    ImageVector.Builder(name, Size.illustration, Size.illustration, 128f, 128f).apply(block).build()

/** A bunny sitting by a ball of yarn. For the empty library. */
val BunnyWithYarn: ImageVector = art("bunny-with-yarn") {
    shape(Palette.oliveSoft) { ellipse(64f, 112f, 56f, 8f) }
    yarnBall(98f, 92f, 18f, Palette.brick, Palette.cream)
    line(Palette.brick, 2.5f) { moveTo(84f, 104f); quadTo(70f, 114f, 52f, 110f) }
    // Ears, then body and head.
    shape(Palette.cream2) { ellipse(40f, 30f, 8f, 20f); ellipse(64f, 30f, 8f, 20f) }
    shape(Palette.gold) { ellipse(40f, 32f, 4f, 13f); ellipse(64f, 32f, 4f, 13f) }
    shape(Palette.cream2) { ellipse(52f, 92f, 26f, 22f) }
    shape(Palette.cream2) { ellipse(52f, 60f, 24f, 20f) }
    shape(Palette.choc) { circle(44f, 58f, 3f); circle(60f, 58f, 3f) }
    shape(Palette.brick) { ellipse(52f, 66f, 3f, 2f) }
    shape(Palette.gold) { ellipse(36f, 66f, 4f, 2.5f); ellipse(68f, 66f, 4f, 2.5f) }
    // A little olive scarf.
    shape(Palette.olive) { ellipse(52f, 79f, 18f, 4f) }
    shape(Palette.olive) { moveTo(62f, 80f); lineTo(68f, 96f); lineTo(60f, 96f); close() }
}

/** A cat peeking from behind a ball of yarn. For a search with no results. */
val PeekingCat: ImageVector = art("peeking-cat") {
    shape(Palette.oliveSoft) { ellipse(64f, 112f, 56f, 8f) }
    // Head with ears.
    shape(Palette.choc2) {
        moveTo(38f, 52f); lineTo(42f, 26f); lineTo(56f, 42f); lineTo(72f, 42f); lineTo(86f, 26f); lineTo(90f, 52f); close()
        ellipse(64f, 62f, 28f, 22f)
    }
    shape(Palette.cream2) { ellipse(64f, 70f, 14f, 9f) }
    shape(Palette.choc) { circle(53f, 60f, 3f); circle(75f, 60f, 3f) }
    shape(Palette.brick) { ellipse(64f, 67f, 2.5f, 2f) }
    line(Palette.choc, 1.5f) {
        moveTo(40f, 66f); lineTo(52f, 68f); moveTo(40f, 72f); lineTo(52f, 71f)
        moveTo(88f, 66f); lineTo(76f, 68f); moveTo(88f, 72f); lineTo(76f, 71f)
    }
    yarnBall(64f, 96f, 22f, Palette.leaf, Palette.cream)
    // Paws over the ball.
    shape(Palette.choc2) { ellipse(48f, 78f, 7f, 5f); ellipse(80f, 78f, 7f, 5f) }
}

/** A ball of yarn with a hook, and a little chain of stitches. For the empty pattern reader. */
val YarnAndHook: ImageVector = art("yarn-and-hook") {
    shape(Palette.oliveSoft) { ellipse(64f, 112f, 56f, 8f) }
    yarnBall(56f, 78f, 30f, Palette.olive, Palette.oliveSoft)
    // The hook: a gold shaft with a little head.
    line(Palette.gold, 6f) { moveTo(66f, 76f); lineTo(108f, 20f) }
    line(Palette.gold, 3f) { moveTo(108f, 20f); quadTo(114f, 18f, 112f, 26f) }
    // A short chain of stitches running off the ball.
    line(Palette.brick, 2.5f) {
        moveTo(84f, 96f)
        quadTo(90f, 90f, 96f, 96f); quadTo(102f, 102f, 108f, 96f); quadTo(114f, 90f, 120f, 96f)
    }
}

/** A little bear holding a coin. For a quote not filled in yet. */
val BearWithCoin: ImageVector = art("bear-with-coin") {
    shape(Palette.oliveSoft) { ellipse(64f, 112f, 56f, 8f) }
    shape(Palette.choc2) { circle(44f, 34f, 10f); circle(84f, 34f, 10f) }
    shape(Palette.cream2) { circle(44f, 34f, 5f); circle(84f, 34f, 5f) }
    shape(Palette.choc2) { ellipse(64f, 92f, 28f, 22f) }
    shape(Palette.choc2) { ellipse(64f, 54f, 26f, 22f) }
    shape(Palette.cream2) { ellipse(64f, 62f, 11f, 8f) }
    shape(Palette.choc) { circle(54f, 50f, 3f); circle(74f, 50f, 3f); ellipse(64f, 59f, 3f, 2f) }
    shape(Palette.gold) { circle(64f, 92f, 13f) }
    shape(Palette.cream) { circle(64f, 92f, 8f) }
    shape(Palette.gold) { circle(64f, 92f, 5f) }
    shape(Palette.choc2) { ellipse(48f, 90f, 7f, 5f); ellipse(80f, 90f, 7f, 5f) }
}

/** A bear's face in soft tones, for a recipe without a photo: there, but quieter than a real photo. */
val BearFace: ImageVector = art("bear-face") {
    shape(Palette.oliveSoft) { moveTo(0f, 0f); lineTo(128f, 0f); lineTo(128f, 128f); lineTo(0f, 128f); close() }
    shape(Palette.lineStrong) { circle(36f, 42f, 15f); circle(92f, 42f, 15f) }
    shape(Palette.cream2) { circle(36f, 42f, 7f); circle(92f, 42f, 7f) }
    shape(Palette.lineStrong) { ellipse(64f, 74f, 38f, 32f) }
    shape(Palette.cream2) { ellipse(64f, 86f, 15f, 11f) }
    shape(Palette.choc2) { circle(51f, 68f, 4.5f); circle(77f, 68f, 4.5f); ellipse(64f, 82f, 4.5f, 3f) }
}

/**
 * A row of little V stitches, the way a crochet chain looks, used between sections in place of a plain line.
 * It is decoration only, so screen readers skip it.
 */
@Composable
fun StitchRow(modifier: Modifier = Modifier, color: Color = Palette.gold) {
    val path = remember { Path() }
    Canvas(modifier.fillMaxWidth().height(Size.stitch).clearAndSetSemantics { }) {
        val h = size.height
        val step = h * 1.5f
        val stroke = h / 4f
        path.reset()
        var x = step / 2f
        while (x + step / 2f <= size.width) {
            path.moveTo(x - h / 2f, stroke / 2f)
            path.lineTo(x, h - stroke / 2f)
            path.lineTo(x + h / 2f, stroke / 2f)
            x += step
        }
        drawPath(path, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
