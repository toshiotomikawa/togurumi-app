package com.togurumi.orcamento.ui

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.togurumi.orcamento.MainActivity
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.library.Recipe
import com.togurumi.orcamento.library.save
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class LibraryScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val dao get() = (compose.activity.application as TogurumiApplication).database.recipes()

    private fun seed(vararg recipes: Recipe) = runBlocking { recipes.forEach { dao.save(it) } }

    /** Room answers on its own threads, so the screen is waited for rather than assumed. */
    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun waitGone(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    private fun openLibrary() = compose.onNodeWithText("Biblioteca").performClick()

    private val full = Recipe(
        name = "Coelho Bento",
        designer = "@ana.croche",
        link = "https://example.com/coelho",
        category = "Animais",
        materials = "Fio algodão 4/4, agulha 2,5 mm",
        finalSize = "18 cm",
        abbreviations = "pb: ponto baixo",
        pattern = "Head\nR1: 6 sc in MR (6)\nR2: inc around (12)",
        assembly = "Costurar as orelhas na volta 20",
        notes = "Usar olhos de 9 mm",
    )

    @Test
    fun `add a recipe by hand and find it in the list`() {
        openLibrary()
        waitFor("Nenhuma receita ainda")
        compose.onNodeWithContentDescription("Nova receita").performClick()
        compose.onNodeWithText("Nome da peça").performTextInput("Urso Mel")
        compose.onNodeWithText("Categoria").performTextInput("Animais")
        compose.onNodeWithText("Partes e carreiras (cole a receita)").performTextInput("R1: 6 sc in MR (6)")
        compose.onNodeWithText("Salvar").performClick()

        waitFor("Partes e carreiras")
        compose.onNodeWithText("Tudo lido, nada para conferir").assertExists()
        compose.onNodeWithText("Urso Mel").assertExists()
        compose.onNodeWithContentDescription("Voltar").performClick()
        waitFor("Animais")
        compose.onAllNodesWithText("Urso Mel").assertCountEquals(1)
    }

    @Test
    fun `search finds by name or designer, ignoring accents`() {
        seed(Recipe(name = "Coração", category = "Decoração"), Recipe(name = "Zebra", designer = "@ana.croche"))
        openLibrary()
        waitFor("Zebra")

        compose.onNodeWithText("Buscar por nome ou designer").performTextInput("coracao")
        waitGone("Zebra")
        compose.onNodeWithText("Coração").assertExists()

        compose.onNodeWithText("coracao").performTextClearance()
        compose.onNodeWithText("Buscar por nome ou designer").performTextInput("ana")
        waitFor("Zebra")
        compose.onAllNodesWithText("Coração").assertCountEquals(0)
    }

    @Test
    fun `a category chip filters the list`() {
        seed(Recipe(name = "Gato", category = "Animais"), Recipe(name = "Estrela", category = "Decoração"))
        openLibrary()
        waitFor("Estrela")

        compose.onAllNodesWithText("Decoração")[0].performClick()
        waitGone("Gato")
        compose.onNodeWithText("Estrela").assertExists()
    }

    @Test
    fun `the favourite toggle is saved and filters`() {
        seed(Recipe(name = "Gato"), Recipe(name = "Pinguim"))
        openLibrary()
        waitFor("Pinguim")

        compose.onAllNodes(androidx.compose.ui.test.hasContentDescription("Marcar como favorita"))[1].performClick()
        compose.waitUntil(5_000) { runBlocking { dao.all().first().any { it.favorite } } }
        assertEquals(listOf("Pinguim"), runBlocking { dao.all().first().filter { it.favorite }.map { it.name } })

        compose.onNodeWithText("Favoritas").performClick()
        waitGone("Gato")
        compose.onNodeWithText("Pinguim").assertExists()
    }

    @Test
    fun `an open recipe reads in the standard order`() {
        seed(full)
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")

        val order = listOf(
            "Coelho Bento", "Designer: @ana.croche", "Post original", "Animais", "Materiais", "Tamanho final",
            "Abreviações", "Partes e carreiras", "Head", "Volta 2", "Montagem", "Observações",
        )
        val tops = order.map { compose.onNodeWithText(it).fetchSemanticsNode().positionInRoot.y }
        assertEquals(order.toString(), tops.sorted(), tops)
        compose.onNodeWithText("total da receita: 12").assertExists()
    }

    @Test
    fun `edit changes the saved recipe`() {
        seed(full)
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")
        compose.onNodeWithContentDescription("Editar receita").performClick()

        val nameField = hasSetTextAction() and hasText("Coelho Bento")
        compose.waitUntil(5_000) { compose.onAllNodes(nameField).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(nameField).performTextClearance()
        compose.onNodeWithText("Nome da peça").performTextInput("Coelha Bela")
        compose.onNodeWithText("Salvar").performClick()

        waitFor("Coelha Bela")
        compose.onNodeWithText("Usar olhos de 9 mm").assertExists()
        assertEquals(listOf("Coelha Bela"), runBlocking { dao.all().first().map { it.name } })
    }

    @Test
    fun `delete asks first and only then removes`() {
        seed(full)
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")

        compose.onNodeWithContentDescription("Apagar receita").performClick()
        compose.onNodeWithText("Apagar receita?").assertExists()
        compose.onNodeWithText("Cancelar").performClick()
        compose.onAllNodesWithText("Apagar receita?").assertCountEquals(0)
        assertEquals(1, runBlocking { dao.all().first().size })

        compose.onNodeWithContentDescription("Apagar receita").performClick()
        compose.onNodeWithText("Apagar").performClick()
        waitFor("Nenhuma receita ainda")
        assertTrue(runBlocking { dao.all().first().isEmpty() })
    }

    @Test
    fun `the open recipe and a half-filled form survive recreation`() {
        seed(full)
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")

        compose.activityRule.scenario.recreate()
        waitFor("Montagem")

        compose.onNodeWithContentDescription("Voltar").performClick()
        waitFor("Coelho Bento")
        compose.onNodeWithContentDescription("Nova receita").performClick()
        compose.onNodeWithText("Nome da peça").performTextInput("Polvo")
        compose.onNodeWithText("Montagem").performTextInput("Tentáculos por último")

        compose.activityRule.scenario.recreate()

        waitFor("Polvo")
        compose.onNodeWithText("Tentáculos por último").assertExists()
        compose.onNodeWithText("Salvar").assertExists()
    }
}
