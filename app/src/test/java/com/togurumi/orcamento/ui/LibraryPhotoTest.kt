package com.togurumi.orcamento.ui

import android.app.Activity
import android.graphics.Bitmap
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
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
    @Test
    fun `G5 a photo the camera marked as turned is shown upright`() {
        val jpeg = ByteArrayOutputStream().also {
            Bitmap.createBitmap(40, 20, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, it)
        }.toByteArray()
        // Bloco EXIF mínimo com orientação 6 (girar 90 graus), como gravam muitas câmeras de celular.
        val exif = listOf(
            0xFF, 0xE1, 0x00, 0x22, 0x45, 0x78, 0x69, 0x66, 0x00, 0x00,
            0x4D, 0x4D, 0x00, 0x2A, 0x00, 0x00, 0x00, 0x08, 0x00, 0x01,
            0x01, 0x12, 0x00, 0x03, 0x00, 0x00, 0x00, 0x01, 0x00, 0x06, 0x00, 0x00,
            0x00, 0x00, 0x00, 0x00,
        ).map { it.toByte() }.toByteArray()
        val file = File(compose.activity.cacheDir, "deitada.jpg")
        file.writeBytes(jpeg.copyOfRange(0, 2) + exif + jpeg.copyOfRange(2, jpeg.size))

        val image = decodeSampled(file, 96)!!
        assertEquals(20, image.width)
        assertEquals(40, image.height)
    }
}
