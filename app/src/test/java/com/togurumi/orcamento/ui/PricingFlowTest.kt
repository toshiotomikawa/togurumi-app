package com.togurumi.orcamento.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.togurumi.orcamento.MainActivity
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.library.Recipe
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * The maker's path, end to end on the real screens: record a sample, price the yarn, pick a recipe, and the quote
 * fills in; then she types over a number and the screen says so.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class PricingFlowTest {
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
        val node = compose.onNodeWithText(text)
        // Chips in the pinned header do not scroll; everything else is scrolled into view first.
        runCatching { node.performScrollTo() }
        node.performClick()
        compose.waitForIdle()
    }

    /** 120 worked sc: 6 + 12 + 18 + 12 + 72. */
    private val bear = Recipe(
        name = "Ursinho Pilot",
        category = "Animais",
        pattern = "Corpo\nR1: 6 sc in MR (6)\nR2: inc around (12)\nR3: (sc, inc) x6 (18)\nR4: (sc, dec) x6 (12)\nR5-R10: sc around (12)",
    )

    @Test
    fun `a sample, a priced yarn and a recipe fill the quote`() {
        runBlocking { app.store.save(bear) }

        // The atelier: a 50 sc sample of chenille, 5 min, 2 g.
        tap("⚙️ Amostras, fios e ajustes")
        tap("Nova amostra")
        tap("Ponto baixo (pb)")
        field("Minutos").performTextInput("5")
        field("Peso da amostra (g)").performTextInput("2")
        tap("Salvar amostra")
        waitFor("6 s e 0,04 g por ponto")

        // The yarn's price: 24 reais for 100 g, 100 m.
        tap("Fios")
        tap("Chenille")
        field("Preço do novelo (R$)").performTextInput("24")
        field("Peso do novelo (g)").performTextInput("100")
        field("Metragem do novelo (m)").performTextInput("100")
        tap("Salvar fio")
        waitFor("R$ 24,00 · 100 g · 100 m")
        compose.onNodeWithContentDescription("Voltar").performClick()

        // The recipe. 120 sc x 6 s = 720 s; 4.8 g; finishing 5 + 0.48 min = 328.8 s; total 1048.8 s = 0.29 h.
        tap("🧶 Calcular pela receita")
        tap("Ursinho Pilot")
        waitFor("Tempo total: 17 min 29 s")
        compose.onNodeWithText("12 min").assertExists() // crochet
        tap("Usar no orçamento")

        waitFor("Receita: Ursinho Pilot")
        field("Horas").assertExists()
        compose.onNode(hasSetTextAction() and hasText("0,29")).assertExists()
        // 4.8 g of 24/100 = 1.152 -> 1.15, at 3x.
        compose.onNode(hasSetTextAction() and hasText("1,15")).assertExists()
        compose.onAllNodesWithText("🧶 Horas: calculadas pela receita (receita: 17 min 29 s)").assertCountEquals(1)
        compose.onAllNodesWithText("🧶 Custo e multiplicador: calculados pela receita").assertCountEquals(1)
        // 0.29 x 15 = 4.35; 1.15 x 3 = 3.45; base 7.80; fee 10.78; exact 18.58 -> 19.
        waitFor("R$ 18,58")
        compose.onNodeWithText("R$ 19").assertExists()

        // She types her own hours: the field says so, and the price follows her number. 1 h: 15 + 3.45 = 18.45 + 11.85 = 30.30.
        compose.onNode(hasSetTextAction() and hasText("0,29")).performTextClearance()
        field("Horas").performTextInput("1")
        waitFor("✏️ Horas: digitadas por você (a receita deu 0,29)")
        waitFor("R$ 30,30")
        // And can put the recipe's number back.
        tap("Usar 0,29")
        waitFor("R$ 18,58")
        compose.onAllNodesWithText("🧶 Horas: calculadas pela receita (receita: 17 min 29 s)").assertCountEquals(1)
        // The material's cost typed over is marked on its own line.
        compose.onNode(hasSetTextAction() and hasText("1,15")).performTextClearance()
        compose.onNode(hasSetTextAction() and hasText("Custo (R$)")).performTextInput("2")
        waitFor("✏️ Custo: digitado por você (a receita deu 1,15)")
    }

    @Test
    fun `a recipe with a missing sample does not fill anything`() {
        runBlocking { app.store.save(bear) }
        tap("🧶 Calcular pela receita")
        tap("Ursinho Pilot")
        waitFor("Falta amostra de pb em Chenille")
        compose.onAllNodesWithText("Usar no orçamento").assertCountEquals(0)
        tap("Fazer amostra")
        // The form opens on the stitch and yarn that were missing.
        waitFor("Nova amostra de 50 pontos")
        field("Segundos").performTextInput("300")
        field("Peso da amostra (g)").performTextInput("2")
        tap("Salvar amostra")
        waitFor("6 s e 0,04 g por ponto")
        val samples = runBlocking { app.costing.samples.first() }
        assertEquals(1, samples.size)
        assertEquals("SINGLE_CROCHET", samples.single().stitch)
    }

    @Test
    fun `an unread line must be marked before the recipe is used`() {
        runBlocking {
            app.store.save(bear.copy(pattern = bear.pattern + "\nStuff firmly and close."))
            val chenille = app.costing.yarns.first().single()
            app.costing.saveYarn(chenille.copy(price = "24", packGrams = "100"))
            app.costing.addSample(
                com.togurumi.orcamento.estimate.StitchSample(stitch = "SINGLE_CROCHET", yarnId = chenille.id, seconds = java.math.BigDecimal("300"), grams = java.math.BigDecimal("2"), takenAt = 1),
            )
        }
        tap("🧶 Calcular pela receita")
        tap("Ursinho Pilot")
        waitFor("não foi lida")
        compose.onAllNodesWithText("Usar no orçamento").assertCountEquals(0)
        tap("É só instrução, sem pontos")
        waitFor("Usar no orçamento")
        waitFor("Linhas conferidas")
    }

    @Test
    fun `a new other material blocks the quote until its cost is typed`() {
        runBlocking {
            app.store.save(bear)
            val chenille = app.costing.yarns.first().single()
            app.costing.saveYarn(chenille.copy(price = "24", packGrams = "100"))
            app.costing.addSample(
                com.togurumi.orcamento.estimate.StitchSample(stitch = "SINGLE_CROCHET", yarnId = chenille.id, seconds = java.math.BigDecimal("300"), grams = java.math.BigDecimal("2"), takenAt = 1),
            )
        }
        tap("🧶 Calcular pela receita")
        tap("Ursinho Pilot")
        waitFor("Usar no orçamento")
        tap("Adicionar material")
        // Blank cost: never a free material.
        waitFor("Falta o custo de: Material")
        compose.onAllNodesWithText("Usar no orçamento").assertCountEquals(0)
        field("Material").performTextInput("Olhos de segurança")
        field("Custo unitário (R$)").performTextInput("0,75")
        waitFor("Usar no orçamento")
        compose.waitUntil(5_000) {
            runBlocking { app.costing.costing(bear.uid).first() }.extras.singleOrNull()?.let { it.name == "Olhos de segurança" && it.unitCost == "0.75" } == true
        }
    }

    @Test
    fun `the settings change the hourly rate the quote starts with`() {
        tap("⚙️ Amostras, fios e ajustes")
        tap("Ajustes")
        field("Valor da hora (R$)").performTextClearance()
        field("Valor da hora (R$)").performTextInput("20")
        tap("Salvar ajustes")
        compose.waitUntil(5_000) { runBlocking { app.costing.settings.first() }.pricing.hourlyRate.toPlainString() == "20" }
        compose.onNodeWithContentDescription("Voltar").performClick()
        compose.waitUntil(5_000) { compose.onAllNodes(hasSetTextAction() and hasText("20")).fetchSemanticsNodes().isNotEmpty() }
        // 2 h x 20 = 40; fee 14; 54.
        field("Horas").performTextInput("2")
        waitFor("R$ 54,00")
    }
}
