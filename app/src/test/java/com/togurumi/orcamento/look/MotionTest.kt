package com.togurumi.orcamento.look

import android.provider.Settings
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.togurumi.orcamento.MainActivity
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.library.Recipe
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.annotation.Config

/** Screen changes move when animations are on, and jump straight to the end when the phone's setting removes them. */
abstract class MotionChecks(private val animationsOff: Boolean) {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : TestRule {
        override fun apply(base: Statement, description: Description) = object : Statement() {
            override fun evaluate() {
                if (animationsOff) {
                    val resolver = ApplicationProvider.getApplicationContext<TogurumiApplication>().contentResolver
                    Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
                    Settings.Global.putFloat(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 0f)
                }
                base.evaluate()
            }
        }
    }).around(compose)

    private fun count(text: String) = compose.onAllNodesWithText(text).fetchSemanticsNodes().size

    /** Taps a tab and counts the frames (16 ms each) until the old screen has gone. */
    private fun framesToSwitch(): Int {
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        compose.onNodeWithText("Receita").performClick()
        var frames = 0
        while (count("Horas") > 0 && frames < 120) {
            compose.mainClock.advanceTimeByFrame()
            frames++
        }
        compose.mainClock.autoAdvance = true
        compose.waitForIdle()
        println("Screen change took $frames frames with animations ${if (animationsOff) "removed" else "on"}")
        return frames
    }

    @Test
    fun `a screen change animates, and is instant when animations are removed`() {
        val frames = framesToSwitch()
        // A tap needs a few frames to reach the screen at all; the fade itself is 280 ms, about 17 frames.
        if (animationsOff) assertTrue("took $frames frames", frames <= 4) else assertTrue("took $frames frames", frames in 10..30)
        // Whatever the setting, the change ends on the new screen alone.
        assertEquals(0, count("Horas"))
        assertEquals(1, count("Cole a receita"))
    }

    @Test
    fun `turning the setting over while the app is open takes effect at once`() {
        val resolver = compose.activity.contentResolver
        val off = if (animationsOff) 1f else 0f
        compose.runOnUiThread {
            Settings.Global.putFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, off)
            Settings.Global.putFloat(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, off)
        }
        org.robolectric.shadows.ShadowLooper.idleMainLooper()
        compose.waitForIdle()
        val frames = framesToSwitch()
        if (animationsOff) assertTrue("took $frames frames", frames in 10..30) else assertTrue("took $frames frames", frames <= 4)
    }

    @Test
    fun `nothing breaks on the way through the library`() {
        runBlocking { (compose.activity.application as TogurumiApplication).store.save(Recipe(name = "Gato", category = "Animais")) }
        compose.onNodeWithText("Biblioteca").performClick()
        compose.waitUntil(5_000) { count("Gato") == 1 }
        compose.onNodeWithContentDescription("Marcar como favorita").performClick()
        compose.onNodeWithText("Gato").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Animais").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Editar receita").performClick()
        compose.waitUntil(5_000) { count("Salvar") == 1 }
        compose.onNodeWithText("Salvar").performClick()
        compose.waitUntil(5_000) { count("Salvar") == 0 }
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitUntil(5_000) { count("Gato") == 1 }
        assertTrue(count("Nova receita") == 0)
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MotionOnTest : MotionChecks(animationsOff = false)

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MotionOffTest : MotionChecks(animationsOff = true)
