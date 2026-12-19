package com.togurumi.orcamento.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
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
    private val store get() = (compose.activity.application as TogurumiApplication).store

    private fun seed(vararg recipes: Recipe) = runBlocking { recipes.forEach { store.save(it) } }

    /** Room answers on its own threads, so the screen is waited for rather than assumed. */
    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun waitForIcon(label: String) =
        compose.waitUntil(5_000) { compose.onAllNodes(hasContentDescription(label)).fetchSemanticsNodes().isNotEmpty() }

    private fun waitGone(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isEmpty() }

    private fun openLibrary() = compose.onNodeWithText("Biblioteca").performClick()

    private val full = Recipe(
        name = "Coelho Bento",
        designer = "@designer.a",
        link = "https://example.com/coelho",
        category = "Animais",
        materials = "Fio algodão 4/4, agulha 2,5 mm",
        finalSize = "18 cm",
        abbreviations = "pb: ponto baixo",
        pattern = "Head\nR1: 6 sc in MR (6)\nStuff firmly, then close.\nR2: inc around (12)",
        assembly = "Costurar as orelhas na volta 20",
        notes = "Usar olhos de 9 mm",
    )

    @Test
    fun `add a recipe by hand and find it in the list`() {
        openLibrary()
        waitFor("Nenhuma receita ainda")
        compose.onNodeWithContentDescription("Nova receita").performClick()
        compose.onNodeWithText("Nome da peça").performTextInput("Urso Mel")
        compose.onNodeWithText("Animais").performScrollTo().performClick()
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
    fun `the form offers the seven categories and keeps an older one`() {
        seed(Recipe(name = "Estrela", category = "Decoração"))
        openLibrary()
        waitFor("Estrela")
        compose.onNodeWithText("Estrela").performClick()
        waitForIcon("Editar receita")
        compose.onNodeWithContentDescription("Editar receita").performClick()
        waitFor("Chaveiros")

        listOf("Almofadas", "Animais", "Chapéus e acessórios", "Chaveiros", "Comidas", "Outros", "Personagens")
            .forEach { compose.onNodeWithText(it).assertIsNotSelected() }
        compose.onNodeWithText("Decoração").assertIsSelected()

        compose.onNodeWithText("Chaveiros").performScrollTo().performClick()
        compose.onNodeWithText("Chaveiros").assertIsSelected()
        compose.onNodeWithText("Decoração").assertIsNotSelected()
        compose.onNodeWithText("Salvar").performClick()
        compose.waitUntil(5_000) { runBlocking { dao.all().first().single().category == "Chaveiros" } }
    }

    @Test
    fun `search finds by name or designer, ignoring accents`() {
        seed(Recipe(name = "Coração", category = "Decoração"), Recipe(name = "Zebra", designer = "@designer.a"))
        openLibrary()
        waitFor("Zebra")

        compose.onNodeWithText("Buscar por nome ou designer").performTextInput("coracao")
        waitGone("Zebra")
        compose.onNodeWithText("Coração").assertExists()

        compose.onNodeWithText("coracao").performTextClearance()
        compose.onNodeWithText("Buscar por nome ou designer").performTextInput("designer.a")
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
            "Coelho Bento", "Designer: @designer.a", "Post original", "Animais", "Materiais", "Tamanho final",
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

    @Test
    fun `Salvar pressed twice before the save returns makes one recipe`() {
        openLibrary()
        waitFor("Nenhuma receita ainda")
        compose.onNodeWithContentDescription("Nova receita").performClick()
        compose.onNodeWithText("Nome da peça").performTextInput("Urso Mel")
        val salvar = compose.onNodeWithText("Salvar").fetchSemanticsNode()
        val click = salvar.config[SemanticsActions.OnClick].action!!
        compose.runOnUiThread { click(); click() }

        compose.waitUntil(5_000) { compose.onAllNodesWithText("Salvar").fetchSemanticsNodes().isEmpty() }
        Thread.sleep(500)
        assertEquals(1, runBlocking { dao.all().first().size })
    }

    @Test
    fun `an open recipe shows every saved line once, in place`() {
        seed(full)
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")

        val lines = listOf("R1: 6 sc in MR (6)", "Stuff firmly, then close.", "R2: inc around (12)")
        lines.forEach { compose.onAllNodesWithText(it, substring = true).assertCountEquals(1) }
        val tops = lines.map { compose.onNodeWithText(it, substring = true).fetchSemanticsNode().positionInRoot.y }
        assertEquals(lines.toString(), tops.sorted(), tops)
    }

    @Test
    fun `touch on the search field and on the last heart reaches them, not the add button`() {
        seed(*Array(10) { Recipe(name = "Peça ${'A' + it}") })
        openLibrary()
        waitFor("Peça A")

        compose.onNodeWithText("Buscar por nome ou designer").performTouchInput { click(Offset(28.dp.toPx(), centerY)) }
        compose.waitForIdle()
        compose.onAllNodesWithText("Salvar").assertCountEquals(0)

        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(9)
        waitFor("Peça J")
        compose.onAllNodes(hasContentDescription("Marcar como favorita")).onLast().performTouchInput { click() }
        compose.waitUntil(5_000) { runBlocking { dao.all().first().any { it.favorite } } }
        assertEquals(listOf("Peça J"), runBlocking { dao.all().first().filter { it.favorite }.map { it.name } })
    }

    @Test
    fun `search, filters and scroll are kept after opening a recipe`() {
        seed(*Array(10) { Recipe(name = "Coelho ${'A' + it}", category = "Animais") }, Recipe(name = "Estrela", category = "Decoração"))
        openLibrary()
        waitFor("Coelho A")

        compose.onNodeWithText("Buscar por nome ou designer").performTextInput("coelho")
        compose.onAllNodesWithText("Animais")[0].performClick()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(9)
        waitFor("Coelho J")
        compose.onNodeWithText("Coelho J").performClick()
        waitForIcon("Voltar")
        compose.onNodeWithContentDescription("Voltar").performClick()

        waitFor("coelho")
        compose.onNodeWithText("Coelho J").assertIsDisplayed().assertIsFocused()
        compose.onAllNodesWithText("Estrela").assertCountEquals(0)
        compose.onAllNodes(hasText("Animais") and isSelected()).assertCountEquals(1)
    }

    @Test
    fun `deleting a row far down a long list gives focus to the row now in its place`() {
        seed(*Array(30) { Recipe(name = "Peça %02d".format(it + 1)) })
        openLibrary()
        waitFor("Peça 01")

        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(25)
        waitFor("Peça 26")
        compose.onNodeWithText("Peça 26").performClick()
        // The recipe is read from the database before its actions appear.
        compose.waitUntil(5_000) { compose.onAllNodesWithContentDescription("Apagar receita").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithContentDescription("Apagar receita").performClick()
        compose.onNodeWithText("Apagar").performClick()

        waitFor("Peça 27")
        compose.waitForIdle()
        compose.onAllNodesWithText("Peça 26").assertCountEquals(0)
        compose.onNodeWithText("Peça 27").assertIsDisplayed().assertIsFocused()
    }
    @Test
    fun `G4 the link to the original post is a button at least 48 dp tall`() {
        seed(full)
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Post original")
        compose.onNodeWithText("Post original")
            .assertHeightIsAtLeast(48.dp)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button))
    }
}
