package com.togurumi.orcamento.look

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import com.togurumi.orcamento.estimate.StitchSample
import kotlinx.coroutines.flow.first
import java.math.BigDecimal
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.togurumi.orcamento.MainActivity
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.library.Recipe
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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

/** The same touch target and cut text checks, on every new pricing screen. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class PricingAccessibilityChecks(private val fontScale: Float) {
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

    private val store get() = (compose.activity.application as TogurumiApplication).store
    private val costing get() = (compose.activity.application as TogurumiApplication).costing

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun nodes(): List<SemanticsNode> = compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()

    private fun tap(text: String) {
        waitFor(text)
        val node = compose.onNodeWithText(text, substring = true)
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    /** Each new screen in turn, with a check run on each, scrolled to the top and to the bottom. */
    private fun everyScreen(check: (String) -> Unit) {
        val bunny = Recipe(name = "Coelho Bento", category = "Animais", pattern = "Cabeça\nR1: 6 sc in MR (6)\nR2: inc around (12)\nStuff firmly.\nOrelha x2\nR1: 6 hdc in MR (6)")
        runBlocking {
            store.save(bunny)
            val chenille = costing.yarns.first().single()
            costing.saveYarn(chenille.copy(colour = "rosa", price = "24", packGrams = "100", packMeters = "100"))
            costing.addSample(StitchSample(stitch = "SINGLE_CROCHET", yarnId = chenille.id, seconds = BigDecimal("300"), grams = BigDecimal("2"), takenAt = 1))
            costing.addSample(StitchSample(stitch = "SINGLE_CROCHET", yarnId = chenille.id, seconds = BigDecimal("280"), grams = BigDecimal("2"), takenAt = 2))
        }
        fun both(name: String) {
            check(name)
            compose.onAllNodes(hasScrollAction()).fetchSemanticsNodes().takeIf { it.isNotEmpty() }?.let {
                repeat(4) { compose.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() } }
                check("$name (fim)")
            }
        }
        tap("Amostras, fios e ajustes")
        tap("no histórico")
        both("amostras")
        tap("Nova amostra")
        both("nova amostra")
        compose.onNodeWithContentDescription("Voltar").performClick()
        tap("Fios")
        both("fios")
        tap("Chenille · rosa")
        both("editar fio")
        compose.onNodeWithContentDescription("Voltar").performClick()
        tap("Ajustes")
        both("ajustes")
        compose.onNodeWithContentDescription("Voltar").performClick()
        tap("Calcular pela receita")
        both("escolher receita")
        tap("Coelho Bento")
        waitFor("Falta conferir")
        both("receita com pendências")
        runBlocking {
            costing.setLineChecked(bunny.uid, "Stuff firmly.", true)
            val chenille = costing.yarns.first().single()
            costing.addSample(StitchSample(stitch = "HALF_DOUBLE_CROCHET", yarnId = chenille.id, seconds = BigDecimal("400"), grams = BigDecimal("3"), takenAt = 3))
        }
        waitFor("Usar no orçamento")
        tap("Adicionar material")
        waitFor("Custo unitário (R$)")
        compose.onNode(hasSetTextAction() and androidx.compose.ui.test.hasText("Custo unitário (R$)")).performTextInput("0,75")
        waitFor("Usar no orçamento")
        both("receita pronta")
        tap("Usar no orçamento")
        waitFor("Receita: Coelho Bento")
        compose.onAllNodes(hasSetTextAction())[0].performTextClearance()
        compose.onAllNodes(hasSetTextAction())[0].performTextInput("2")
        both("orçamento pela receita")
    }

    @Test
    fun `everything that can be tapped is at least 48 dp each way`() {
        val small = mutableListOf<String>()
        everyScreen { screen ->
            val min = with(compose.density) { 48f * density } - 0.5f
            nodes().filter { it.config.getOrNull(SemanticsActions.OnClick) != null }
                // Only targets fully on screen: a chip half scrolled out of its row is measured where it is whole.
                .filter { it.boundsInRoot.width.toInt() == it.size.width && it.boundsInRoot.height.toInt() == it.size.height }
                .forEach { node ->
                    val t = node.touchBoundsInRoot
                    if (t.width < min || t.height < min) small += "$screen: ${node.config} is ${t.width}x${t.height} px"
                }
        }
        assertEquals(emptyList<String>(), small)
    }

    @Test
    fun `no text is cut off`() {
        val cut = mutableListOf<String>()
        everyScreen { screen ->
            nodes().forEach { node ->
                val layout = node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action ?: return@forEach
                val results = mutableListOf<TextLayoutResult>()
                layout(results)
                // Cut: lines dropped past the limit, shortened with an ellipsis, a one-line text wider than its room,
                // or a single word broken across two lines.
                results.filter {
                    (it.lineCount > 1 && it.layoutInput.text.text.trim().none { c -> c.isWhitespace() } && it.layoutInput.text.text.length > 2) ||
                    it.multiParagraph.didExceedMaxLines ||
                        (0 until it.lineCount).any { line -> it.isLineEllipsized(line) } ||
                        (!it.layoutInput.softWrap && it.multiParagraph.intrinsics.maxIntrinsicWidth > it.layoutInput.constraints.maxWidth)
                }
                    .forEach { cut += "$screen: \"${it.layoutInput.text}\" at ${it.size}" }
            }
        }
        assertEquals(emptyList<String>(), cut)
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class PricingAccessibilityTest : PricingAccessibilityChecks(1f)

/** Android's largest font setting, 200 %, on a narrow phone. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class PricingLargestFontTest : PricingAccessibilityChecks(2f)
