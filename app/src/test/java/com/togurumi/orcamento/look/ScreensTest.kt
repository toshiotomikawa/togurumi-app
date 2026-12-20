package com.togurumi.orcamento.look

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.net.Uri
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.github.takahirom.roborazzi.captureRoboImage
import com.togurumi.orcamento.MainActivity
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.library.Recipe
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runner.RunWith
import org.junit.runners.model.Statement
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import java.io.File
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A picture of every screen and state, for the look to be judged by eye.
 * The same file runs on the app before and after the restyle, so it only uses what both have: texts and labels.
 * Pictures go to build/outputs/roborazzi, named by [prefix] and state.
 */
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ScreensTest(private val prefix: String, private val fontScale: Float = 1f) {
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

    private fun seed(vararg recipes: Recipe) = runBlocking { recipes.forEach { store.save(it) } }

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun shot(state: String) {
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/outputs/roborazzi/$prefix/$state.png")
    }

    private fun scrollDown() {
        repeat(3) { compose.onAllNodes(hasScrollAction())[0].performTouchInput { swipeUp() } }
    }

    private val full = Recipe(
        name = "Coelho Bento",
        designer = "@designer.a",
        link = "https://example.com/coelho",
        category = "Animais",
        favorite = true,
        materials = "Fio algodão 4/4 bege e rosa, agulha 2,5 mm, olhos de 9 mm, enchimento",
        finalSize = "18 cm",
        abbreviations = "pb: ponto baixo · aum: aumento · dim: diminuição",
        pattern = "Head\nR1: 6 sc in MR (6)\nR2: inc around (12)\nR3: (sc, inc) x6 (18)\nStuff firmly, then close.\nR4: dec around (9)\nEar x2\nR1: 6 sc in MR (6)\nR2-4: sc around (6)",
        assembly = "Costurar as orelhas na volta 20, entre os olhos.",
        notes = "Usar olhos de 9 mm com trava.",
    )

    private val shelf = arrayOf(
        full,
        Recipe(name = "Abacate Feliz", category = "Comidas"),
        Recipe(name = "Almofada Nuvem", category = "Almofadas", favorite = true),
        Recipe(name = "Chaveiro Morango", category = "Chaveiros"),
        Recipe(name = "Gatinho Mel", designer = "@designer.b", category = "Animais"),
        Recipe(name = "Gorro de Ursinho", category = "Chapéus e acessórios"),
        Recipe(name = "Menina Flor", category = "Personagens"),
        Recipe(name = "Polvo Azul", category = "Animais"),
    )

    private fun openLibrary() = compose.onNodeWithText("Biblioteca").performClick()

    /** A stand-in photo of a piece: a soft ground with a round body and two ears, saved the way the app saves picked photos. */
    private fun photo(): String {
        val bitmap = Bitmap.createBitmap(800, 800, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            drawRGB(214, 222, 200)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { setARGB(255, 196, 150, 108) }
            drawCircle(250f, 260f, 90f, paint); drawCircle(550f, 260f, 90f, paint); drawCircle(400f, 470f, 230f, paint)
            paint.setARGB(255, 60, 40, 30); drawCircle(330f, 440f, 22f, paint); drawCircle(470f, 440f, 22f, paint)
        }
        val file = File(compose.activity.cacheDir, "piece.png").apply { outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        return runBlocking { requireNotNull(store.addPhoto(Uri.fromFile(file))) }
    }

    @Test fun `01 quote empty`() = shot("01-quote-empty")

    @Test fun `02 quote filled`() {
        compose.onNodeWithText("Horas").performTextInput("4")
        compose.onNodeWithText("Custo (R$)").performTextInput("10")
        compose.onNodeWithText("Desconto (R$, opcional)").performTextInput("1,50")
        shot("02-quote-filled")
        scrollDown()
        shot("02b-quote-filled-bottom")
    }

    @Test fun `03 quote error`() {
        compose.onNodeWithText("Horas").performTextInput("4h")
        shot("03-quote-error")
    }

    @Test fun `04 pattern empty`() {
        compose.onNodeWithText("Receita").performClick()
        shot("04-pattern-empty")
    }

    @Test fun `05 pattern clean`() {
        compose.onNodeWithText("Receita").performClick()
        compose.onNodeWithText("Cole a receita").performTextInput("Head\nR1: 6 sc in MR (6)\nR2: inc around (12)\nR3: (sc, inc) x6 (18)\nArm x2\nR1: 5 sc in MR (5)\nR2-4: sc around (5)")
        shot("05-pattern-clean")
    }

    @Test fun `06 pattern flagged`() {
        compose.onNodeWithText("Receita").performClick()
        compose.onNodeWithText("Cole a receita").performTextInput("R1: 6 sc in MR (6)\nR2: inc around (10)\nuse a soft yarn here\nR3: (sc, inc) x6 (18)")
        shot("06-pattern-flagged")
        scrollDown()
        shot("06b-pattern-flagged-bottom")
    }

    @Test fun `07 library empty`() {
        openLibrary()
        waitFor("Nenhuma receita ainda")
        shot("07-library-empty")
    }

    @Test fun `08 library list`() {
        seed(*shelf)
        openLibrary()
        waitFor("Abacate Feliz")
        shot("08-library-list")
    }

    @Test fun `09 library nothing found`() {
        seed(*shelf)
        openLibrary()
        waitFor("Abacate Feliz")
        compose.onNodeWithText("Buscar por nome ou designer").performTextInput("zebra")
        waitFor("Nada encontrado")
        shot("09-library-nothing-found")
    }

    @Test fun `10 library recipe open`() {
        seed(full)
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")
        shot("10-library-recipe")
        scrollDown()
        shot("10b-library-recipe-bottom")
    }

    @Test fun `11 library new recipe form`() {
        seed(full)
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithContentDescription("Nova receita").performClick()
        waitFor("Nome da peça")
        shot("11-library-form-new")
    }

    @Test fun `12 library edit form`() {
        seed(full)
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")
        compose.onNodeWithContentDescription("Editar receita").performClick()
        waitFor("Salvar")
        shot("12-library-form-edit")
        scrollDown()
        shot("12b-library-form-edit-bottom")
    }

    @Test fun `13 library delete dialog`() {
        seed(full)
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")
        compose.onNodeWithContentDescription("Apagar receita").performClick()
        shot("13-library-delete-dialog")
    }

    @Test fun `14 library just saved`() {
        openLibrary()
        waitFor("Nenhuma receita ainda")
        compose.onNodeWithContentDescription("Nova receita").performClick()
        compose.onNodeWithText("Nome da peça").performTextInput("Urso Mel")
        compose.onNodeWithText("Salvar").performClick()
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Salvar").fetchSemanticsNodes().isEmpty() }
        shot("14-library-just-saved")
    }

    @Test fun `16 library form photo error`() {
        openLibrary()
        waitFor("Nenhuma receita ainda")
        compose.onNodeWithContentDescription("Nova receita").performClick()
        compose.onNodeWithText("Nome da peça").performTextInput("Urso Mel")
        compose.onNodeWithText("Escolher foto").performClick()
        val shadow = shadowOf(compose.activity)
        val request = shadow.nextStartedActivityForResult
        val notImage = Uri.fromFile(File(compose.activity.cacheDir, "notes.txt").apply { writeText("not a picture") })
        compose.runOnUiThread { shadow.receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(notImage)) }
        compose.waitUntil(5_000) { compose.onAllNodesWithText("Não deu para abrir essa imagem. A foto anterior foi mantida.").fetchSemanticsNodes().isNotEmpty() }
        shot("16-library-form-photo-error")
    }

    @Test fun `17 library just deleted`() {
        seed(full, shelf[1])
        openLibrary()
        waitFor("Coelho Bento")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")
        compose.onNodeWithContentDescription("Apagar receita").performClick()
        compose.onNodeWithText("Apagar").performClick()
        waitFor("Abacate Feliz")
        shot("17-library-just-deleted")
    }

    @Test fun `18 library with photos`() {
        val name = photo()
        seed(full.copy(photo = name), shelf[1].copy(photo = name), shelf[2])
        openLibrary()
        waitFor("Coelho Bento")
        shot("18-library-list-photos")
        compose.onNodeWithText("Coelho Bento").performClick()
        waitFor("Montagem")
        shot("18b-library-recipe-photo")
        compose.onNodeWithContentDescription("Editar receita").performClick()
        waitFor("Salvar")
        shot("18c-library-form-photo")
    }

    @Test fun `15 library hundred recipes scrolled`() {
        seed(*Array(100) { Recipe(name = "Peça %03d".format(it + 1), category = shelf[it % shelf.size].category, favorite = it % 7 == 0) })
        openLibrary()
        waitFor("Peça 001")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(60)
        shot("15-library-100-scrolled")
    }
}

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class Screens360Test : ScreensTest("360dp")

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class Screens411Test : ScreensTest("411dp")

/** The largest font setting Android offers (200 %), at the narrower width. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class Screens360LargeFontTest : ScreensTest("360dp-font200", fontScale = 2f)
