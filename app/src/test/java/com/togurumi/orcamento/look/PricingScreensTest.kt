package com.togurumi.orcamento.look

import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.togurumi.orcamento.MainActivity
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.costing.YarnRow
import com.togurumi.orcamento.estimate.JoinType
import com.togurumi.orcamento.estimate.PartSetup
import com.togurumi.orcamento.estimate.StitchSample
import com.togurumi.orcamento.library.Recipe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.math.BigDecimal

/**
 * A picture of every new pricing screen and state, in the t4-look style, to be judged by eye.
 * Pictures go to build/outputs/roborazzi/pricing-<prefix>.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class PricingScreensTest(private val prefix: String, private val fontScale: Float = 1f) {
    private val compose = createAndroidComposeRule<MainActivity>()

    @get:Rule
    val rules: RuleChain = RuleChain.outerRule(object : TestRule {
        override fun apply(base: Statement, description: Description) = object : Statement() {
            override fun evaluate() {
                RuntimeEnvironment.setFontScale(fontScale)
                base.evaluate()
            }
        }
    }).around(compose)

    private val app get() = compose.activity.application as TogurumiApplication

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun shot(state: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/pricing-$prefix/$state.png")
    }

    private fun scrollDown() {
        repeat(3) { compose.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() } }
    }

    private fun tap(text: String) {
        waitFor(text)
        val node = compose.onNodeWithText(text, substring = true)
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private fun atelier() = tap("Amostras, fios e ajustes")

    private val coelho = Recipe(
        name = "Coelho Bento",
        category = "Animais",
        pattern = "Cabeça\nR1: 6 sc in MR (6)\nR2: inc around (12)\nR3: (sc, inc) x6 (18)\nR4-R8: sc around (18)\nR9: (sc, dec) x6 (12)\nStuff firmly.\nR10: dec around (6)\n" +
            "Orelha x2\nR1: 6 sc in MR (6)\nR2-R6: sc around (6)\nCorpo\nR1: 6 sc in MR (6)\nR2: inc around (12)\nR3-R6: hdc around (12)",
    )

    /** Chenille priced, a beige yarn, samples for sc and hdc (old and new), and the bunny's setup. */
    private fun seed(complete: Boolean) = runBlocking {
        app.store.save(coelho)
        app.store.save(Recipe(name = "Abacate Feliz", category = "Comidas", pattern = "R1: 6 sc in MR (6)"))
        val chenille = app.costing.yarns.first().single()
        app.costing.saveYarn(chenille.copy(colour = "rosa", price = "24", packGrams = "100", packMeters = "100"))
        val bege = app.costing.saveYarn(YarnRow(name = "Chenille", colour = "bege", composition = "Chenille", price = "30", packGrams = "100", packMeters = "80"))
        val day = 86_400_000L
        val now = System.currentTimeMillis()
        listOf(
            StitchSample(stitch = "SINGLE_CROCHET", yarnId = chenille.id, seconds = BigDecimal("330"), grams = BigDecimal("2"), takenAt = now - 30 * day),
            StitchSample(stitch = "SINGLE_CROCHET", yarnId = chenille.id, seconds = BigDecimal("300"), grams = BigDecimal("2"), takenAt = now - day),
            StitchSample(stitch = "SINGLE_CROCHET", yarnId = bege, seconds = BigDecimal("320"), grams = BigDecimal("2.4"), takenAt = now - day),
        ).forEach { app.costing.addSample(it) }
        app.costing.setDefaultYarn(coelho.uid, chenille.id)
        if (complete) {
            app.costing.addSample(StitchSample(stitch = "HALF_DOUBLE_CROCHET", yarnId = chenille.id, seconds = BigDecimal("420"), grams = BigDecimal("3"), takenAt = now))
            app.costing.setLineChecked(coelho.uid, "Stuff firmly.", true)
            app.costing.savePartSetup(coelho.uid, "Orelha#0", PartSetup(yarnId = bege, join = JoinType.SEWN, joinStitches = 6))
        }
    }

    @Test fun `20 atelier samples empty`() {
        atelier()
        waitFor("Nova amostra")
        shot("20-samples-empty")
    }

    @Test fun `21 new sample form`() {
        atelier()
        tap("Nova amostra")
        waitFor("Minutos")
        compose.onNode(hasSetTextAction() and hasText("Minutos")).performTextInput("5")
        compose.onNode(hasSetTextAction() and hasText("Peso da amostra (g)")).performTextInput("2")
        shot("21-sample-form")
        scrollDown()
        shot("21b-sample-form-bottom")
    }

    @Test fun `22 samples with history`() {
        seed(complete = false)
        atelier()
        waitFor("Em uso")
        tap("no histórico")
        shot("22-samples-history")
    }

    @Test fun `23 yarns`() {
        seed(complete = false)
        atelier()
        tap("Fios")
        waitFor("bege")
        shot("23-yarns")
        tap("Chenille · bege")
        waitFor("Salvar fio")
        shot("24-yarn-form")
    }

    @Test fun `25 settings`() {
        atelier()
        tap("Ajustes")
        waitFor("Salvar ajustes")
        shot("25-settings")
        scrollDown()
        shot("25b-settings-bottom")
    }

    @Test fun `26 recipe picker`() {
        seed(complete = false)
        tap("🧶 Calcular pela receita")
        waitFor("Coelho Bento")
        shot("26-recipe-picker")
    }

    @Test fun `27 recipe with gaps`() {
        seed(complete = false)
        tap("🧶 Calcular pela receita")
        tap("Coelho Bento")
        waitFor("Falta conferir")
        shot("27-recipe-gaps")
        scrollDown()
        shot("27b-recipe-gaps-bottom")
    }

    @Test fun `28 recipe ready`() {
        seed(complete = true)
        tap("🧶 Calcular pela receita")
        tap("Coelho Bento")
        waitFor("Tempo total")
        shot("28-recipe-ready")
        scrollDown()
        shot("28b-recipe-ready-bottom")
    }

    @Test fun `29 quote from recipe`() {
        seed(complete = true)
        tap("🧶 Calcular pela receita")
        tap("Coelho Bento")
        tap("Usar no orçamento")
        waitFor("Receita: Coelho Bento")
        shot("29-quote-from-recipe")
        scrollDown()
        shot("29b-quote-from-recipe-bottom")
    }

    @Test fun `31 recipe with a sewn part missing its join stitches`() {
        seed(complete = true)
        runBlocking { app.costing.savePartSetup(coelho.uid, "Cabeça#0", PartSetup(join = JoinType.LOW_SEW)) }
        tap("🧶 Calcular pela receita")
        tap("Coelho Bento")
        waitFor("faltam os pontos da junção")
        shot("31-recipe-join-missing")
    }

    @Test fun `30 quote typed over`() {
        seed(complete = true)
        tap("🧶 Calcular pela receita")
        tap("Coelho Bento")
        tap("Usar no orçamento")
        waitFor("Receita: Coelho Bento")
        val hours = compose.onAllNodes(hasSetTextAction())[0]
        hours.performTextClearance()
        hours.performTextInput("2")
        waitFor("por você (a receita deu")
        shot("30-quote-typed-over")
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class PricingScreens360Test : PricingScreensTest("360dp")

/** Android's largest font, 200 %, on the narrow phone. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class PricingScreens360LargeFontTest : PricingScreensTest("360dp-font200", fontScale = 2f)
