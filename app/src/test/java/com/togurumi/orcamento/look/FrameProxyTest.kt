package com.togurumi.orcamento.look

import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.togurumi.orcamento.MainActivity
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.library.Recipe
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * Not a frame-timing measurement: a rough stand-in, run on the JVM with no phone and no GPU.
 * It times how long composing and laying out takes when a screen opens and when a 100-recipe list moves
 * one row at a time, and writes the numbers to build/outputs/frame-proxy.txt.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FrameProxyTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private fun ms(block: () -> Unit): Double {
        val start = System.nanoTime()
        block()
        compose.waitForIdle()
        return (System.nanoTime() - start) / 1e6
    }

    private fun summary(name: String, times: List<Double>): String {
        val s = times.sorted()
        fun p(q: Double) = s[((s.size - 1) * q).toInt()]
        return "%-28s n=%3d  median %6.2f ms  p95 %6.2f ms  max %6.2f ms".format(name, s.size, p(0.5), p(0.95), s.last())
    }

    @Test
    fun `time opening each screen and scrolling 100 recipes`() {
        runBlocking {
            val store = (compose.activity.application as TogurumiApplication).store
            repeat(100) { store.save(Recipe(name = "Peça %03d".format(it + 1), category = "Animais", favorite = it % 5 == 0)) }
        }
        compose.waitForIdle()
        val lines = mutableListOf<String>()
        // Warm up once, as a phone would after the first open.
        listOf("Receita", "Biblioteca", "Orçamento").forEach { compose.onNodeWithText(it).performClick(); compose.waitForIdle() }
        compose.waitUntil(5_000) { true }
        for (tab in listOf("Receita", "Biblioteca", "Orçamento")) {
            val times = List(10) {
                val t = ms { compose.onNodeWithText(tab).performClick() }
                compose.onNodeWithText(if (tab == "Orçamento") "Receita" else "Orçamento").performClick()
                compose.waitForIdle()
                t
            }
            lines += summary("open $tab", times)
        }
        compose.onNodeWithText("Biblioteca").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Peça 001").fetchSemanticsNodes().isNotEmpty() }
        val list = compose.onNode(hasScrollToIndexAction())
        val scroll = (1 until 100).map { i -> ms { list.performScrollToIndex(i) } }
        lines += summary("scroll 100 list, 1 row/step", scroll)
        val out = File("build/outputs/frame-proxy.txt")
        out.parentFile.mkdirs()
        out.writeText(lines.joinToString("\n") + "\n")
        println(lines.joinToString("\n"))
    }
}
