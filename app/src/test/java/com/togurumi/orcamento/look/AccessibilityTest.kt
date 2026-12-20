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

/** Touch targets and the largest font, checked on every screen. Real text measuring needs native graphics. */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class AccessibilityChecks(private val fontScale: Float) {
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

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun nodes(): List<SemanticsNode> = compose.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()

    /** Each screen state in turn, with a check run on each. */
    private fun everyScreen(check: (String) -> Unit) {
        runBlocking {
            store.save(
                Recipe(
                    name = "Coelho Bento", designer = "@designer.a", link = "https://example.com/coelho", category = "Animais",
                    materials = "Fio algodão 4/4", finalSize = "18 cm", pattern = "Head\nR1: 6 sc in MR (6)\nR2: inc around (10)\nuse a soft yarn",
                    assembly = "Costurar as orelhas", notes = "Olhos de 9 mm",
                ),
            )
        }
        compose.onNodeWithText("Horas").performTextInput("4")
        compose.onNodeWithText("Custo (R$)").performTextInput("10")
        check("orçamento")
        compose.onNodeWithText("Receita").performClick()
        compose.onNodeWithText("Cole a receita").performTextInput("R1: 6 sc in MR (6)\nR2: inc around (10)\nuse a soft yarn here")
        check("receita")
        compose.onNodeWithText("Biblioteca").performClick()
        waitFor("Coelho Bento")
        check("biblioteca")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")
        check("receita aberta")
        compose.onNodeWithContentDescription("Apagar receita").performClick()
        check("apagar")
        compose.onNodeWithText("Cancelar").performClick()
        compose.onNodeWithContentDescription("Editar receita").performClick()
        waitFor("Salvar")
        check("formulário")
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
class AccessibilityTest : AccessibilityChecks(1f)

/** Android's largest font setting, 200 %, on a narrow phone. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class LargestFontTest : AccessibilityChecks(2f)
