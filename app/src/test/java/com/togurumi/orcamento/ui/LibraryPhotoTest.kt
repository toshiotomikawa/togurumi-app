package com.togurumi.orcamento.ui

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.util.Base64
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.togurumi.orcamento.MainActivity
import com.togurumi.orcamento.TogurumiApplication
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** The form while a picked photo is still being copied. Real image decoding needs native graphics. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LibraryPhotoTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val dao get() = (compose.activity.application as TogurumiApplication).database.recipes()

    private fun waitFor(text: String) =
        compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test
    fun `Salvar waits for the picked photo to finish copying`() {
        val png = Base64.decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==",
            Base64.DEFAULT,
        )
        val image = Uri.fromFile(File.createTempFile("picked", ".png", compose.activity.cacheDir).apply { writeBytes(png) })
        compose.onNodeWithText("Biblioteca").performClick()
        waitFor("Nenhuma receita ainda")
        compose.onNodeWithContentDescription("Nova receita").performClick()
        compose.onNodeWithText("Nome da peça").performTextInput("Urso Mel")
        compose.onNodeWithText("Escolher foto").performClick()

        val shadow = shadowOf(compose.activity)
        val request = shadow.nextStartedActivityForResult
        val salvar = compose.onNodeWithText("Salvar").fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        // The picker answers and she taps Salvar at once, before the copy has finished.
        compose.runOnUiThread {
            shadow.receiveResult(request.intent, Activity.RESULT_OK, Intent().setData(image))
            salvar()
        }

        waitFor("Trocar foto")
        compose.onNodeWithText("Salvar").performClick()
        compose.waitUntil(5_000) { runBlocking { dao.all().first().isNotEmpty() } }
        assertTrue(runBlocking { dao.all().first().single().photo } != null)
    }
}
