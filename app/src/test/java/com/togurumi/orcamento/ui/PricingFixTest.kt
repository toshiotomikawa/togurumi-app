package com.togurumi.orcamento.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.togurumi.orcamento.MainActivity
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.estimate.StitchSample
import com.togurumi.orcamento.library.Recipe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.math.BigDecimal

/** The audit findings, each on the real screens. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class PricingFixTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val app get() = compose.activity.application as TogurumiApplication

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun field(label: String): androidx.compose.ui.test.SemanticsNodeInteraction {
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction() and hasText(label)).fetchSemanticsNodes().isNotEmpty() }
        return compose.onNode(hasSetTextAction() and hasText(label))
    }

    private fun tap(text: String) {
        waitFor(text)
        val node = compose.onNodeWithText(text, substring = true)
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    private val hasError = SemanticsMatcher.keyIsDefined(SemanticsProperties.Error)

    private val bear = Recipe(
        name = "Ursinho Pilot",
        pattern = "Corpo\nR1: 6 sc in MR (6)\nR2: inc around (12)\nBraço x2\nR1: 6 sc in MR (6)\nR2: 6 hdc (6)",
    )

    /** Chenille priced, samples of pb and mpa: the bear is complete until a join is chosen. */
    private fun seed() = runBlocking {
        app.store.save(bear)
        val chenille = app.costing.yarns.first().single()
        app.costing.saveYarn(chenille.copy(price = "24", packGrams = "100"))
        listOf("SINGLE_CROCHET", "HALF_DOUBLE_CROCHET").forEach {
            app.costing.addSample(StitchSample(stitch = it, yarnId = chenille.id, seconds = BigDecimal("300"), grams = BigDecimal("2"), takenAt = 1))
        }
    }

    private fun openBear() {
        tap("🧶 Calcular pela receita")
        tap("Ursinho Pilot")
        waitFor("Usar no orçamento")
    }

    @Test
    fun `H1 a sewn part with blank or wrong join stitches blocks the quote, with a fix button`() {
        seed()
        openBear()
        // Braço is the second part: its "Costurada" chip is the second one on screen.
        compose.onAllNodesWithText("Costurada")[1].performScrollTo().performClick()
        waitFor("Braço: faltam os pontos da junção (Costurada)")
        compose.onAllNodesWithText("Usar no orçamento").assertCountEquals(0)

        // Text that is not a whole number blocks too, and is marked.
        field("Pontos para juntar cada peça").performTextInput("abc")
        compose.waitForIdle()
        waitFor("Braço: faltam os pontos da junção")
        compose.onNode(hasSetTextAction() and hasText("Pontos para juntar cada peça") and hasError).assertExists()
        compose.onAllNodesWithText("Usar no orçamento").assertCountEquals(0)

        // A real number unblocks it: 2 arms x 6 stitches x 20 s = 4 min.
        field("Pontos para juntar cada peça").performTextClearance()
        field("Pontos para juntar cada peça").performTextInput("6")
        waitFor("Usar no orçamento")
        compose.onNodeWithText("Costuras").assertExists()

        // Clearing it blocks again: the old 6 never stays silently.
        field("Pontos para juntar cada peça").performTextClearance()
        waitFor("Braço: faltam os pontos da junção")
        compose.onAllNodesWithText("Usar no orçamento").assertCountEquals(0)

        // The fix button marks the part as no-sew.
        tap("Sem costura nesta parte")
        waitFor("Usar no orçamento")
    }

    @Test
    fun `M1 other materials keep the last keystroke through recreation, and negatives are marked`() {
        seed()
        openBear()
        tap("Adicionar material")
        field("Material").performTextInput("Olhos")
        field("Custo unitário (R$)").performTextInput("0,7")
        compose.activityRule.scenario.recreate()
        // Still on the recipe, with what she typed, even the last "7".
        field("Custo unitário (R$)")
        compose.onNode(hasSetTextAction() and hasText("0,7")).assertExists()
        compose.onNode(hasSetTextAction() and hasText("Olhos")).assertExists()
        compose.waitUntil(5_000) { runBlocking { app.costing.costing(bear.uid).first() }.extras.singleOrNull()?.unitCost == "0.7" }

        // A negative quantity is marked on its field and blocks the quote.
        field("Quantidade").performTextClearance()
        field("Quantidade").performTextInput("-1")
        compose.onNode(hasSetTextAction() and hasText("Quantidade") and hasError).assertExists()
        waitFor("o custo de: Olhos")
        compose.onAllNodesWithText("Usar no orçamento").assertCountEquals(0)
    }

    @Test
    fun `M1 the sample form keeps what she typed through recreation`() {
        tap("Amostras, fios e ajustes")
        tap("Nova amostra")
        tap("Ponto alto (pa)")
        field("Minutos").performTextInput("4")
        field("Peso da amostra (g)").performTextInput("2,5")
        compose.activityRule.scenario.recreate()
        field("Peso da amostra (g)")
        compose.onNode(hasSetTextAction() and hasText("2,5")).assertExists()
        compose.onNode(hasSetTextAction() and hasText("4")).assertExists()
        compose.onNode(hasText("Ponto alto (pa)") and isSelected()).assertExists()
        // A negative time is marked.
        field("Segundos").performTextInput("-3")
        compose.onNode(hasSetTextAction() and hasText("Segundos") and hasError).assertExists()
    }

    @Test
    fun `M1 a deposit above 100 percent or a negative rate is marked and not saved`() {
        tap("Amostras, fios e ajustes")
        tap("Ajustes")
        field("Sinal (%)").performTextClearance()
        field("Sinal (%)").performTextInput("150")
        compose.onNode(hasSetTextAction() and hasText("Sinal (%)") and hasError).assertExists()
        field("Valor da hora (R$)").performTextClearance()
        field("Valor da hora (R$)").performTextInput("-5")
        compose.onNode(hasSetTextAction() and hasText("Valor da hora (R$)") and hasError).assertExists()
        tap("Salvar ajustes")
        waitFor("valor inválido")
        assertEquals(null, runBlocking { app.database.costing().settings().first() })
    }

    @Test
    fun `M2 a saved rate and multiplier show with a comma on the quote`() {
        runBlocking {
            val s = app.costing.settings.first()
            app.costing.saveSettings(s.copy(pricing = s.pricing.copy(hourlyRate = BigDecimal("15.5"), defaultMaterialMultiplier = BigDecimal("2.5"))))
        }
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction() and hasText("15,5")).fetchSemanticsNodes().isNotEmpty() }
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction() and hasText("2,5")).fetchSemanticsNodes().isNotEmpty() }
        compose.onAllNodes(hasSetTextAction() and hasText("15.5")).assertCountEquals(0)
        compose.onAllNodes(hasSetTextAction() and hasText("2.5")).assertCountEquals(0)
    }

    @Test
    fun `L4 typing over the cost keeps the multiplier's calculated note`() {
        seed()
        openBear()
        tap("Usar no orçamento")
        waitFor("Custo e multiplicador: calculados pela receita")
        val cost = compose.onAllNodes(hasSetTextAction() and hasText("Custo (R$)"))[0]
        cost.performTextClearance()
        cost.performTextInput("9")
        waitFor("✏️ Custo: digitado por você")
        compose.onNodeWithText("🧶 Multiplicador: calculado pela receita").assertExists()
    }

    @Test
    fun `L5 a second new sample opens blank, not on the stitch she came for`() {
        runBlocking {
            app.store.save(bear)
            val chenille = app.costing.yarns.first().single()
            app.costing.saveYarn(chenille.copy(price = "24", packGrams = "100"))
            app.costing.addSample(StitchSample(stitch = "SINGLE_CROCHET", yarnId = chenille.id, seconds = BigDecimal("300"), grams = BigDecimal("2"), takenAt = 1))
        }
        tap("🧶 Calcular pela receita")
        tap("Ursinho Pilot")
        waitFor("Falta amostra de mpa")
        tap("Fazer amostra")
        compose.onNode(hasText("Meio ponto alto (mpa)") and isSelected()).assertExists()
        field("Minutos").performTextInput("6")
        field("Peso da amostra (g)").performTextInput("3")
        tap("Salvar amostra")
        tap("Nova amostra")
        waitFor("Nova amostra de 50 pontos")
        compose.onNode(hasText("Ponto baixo (pb)") and isSelected()).assertExists()
        compose.onNode(hasText("Meio ponto alto (mpa)") and isSelected()).assertDoesNotExist()
    }
}
