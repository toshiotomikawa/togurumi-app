package com.togurumi.orcamento.library

import android.content.Context
import android.net.Uri
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipeStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, RecipeDatabase::class.java).build()
    private val dao = db.recipes()
    private val store = RecipeStore(context, db)
    private val committed = File(context.filesDir, "photos")
    private val staged = File(context.filesDir, "photos-staged")

    @After
    fun close() = db.close()

    /** A real 1×1 PNG, so the check that a picked file is an image has something to pass. */
    private fun picked(bytes: ByteArray = PNG): Uri =
        Uri.fromFile(File.createTempFile("picked", ".png", context.cacheDir).apply { writeBytes(bytes) })

    private fun rows() = runBlocking { dao.all().first() }

    @Test
    fun `saving one draft twice at once keeps one recipe and its photo`() = runBlocking {
        val photo = store.stage(picked())!!
        val draft = Recipe(name = "Urso", photo = photo)
        val ids = List(2) { async { store.save(draft, Recipe()) } }.awaitAll()

        assertEquals(ids[0], ids[1])
        assertEquals(1, rows().size)
        assertTrue(File(committed, photo).exists())
        assertFalse(File(staged, photo).exists())
    }

    @Test
    fun `a save repeated after the form came back updates the same recipe`() = runBlocking {
        val draft = Recipe(name = "Urso")
        val first = store.save(draft, Recipe())
        // The restored form still holds id 0 but the same uid.
        assertEquals(first, store.save(draft.copy(name = "Ursa"), Recipe()))
        assertEquals(listOf("Ursa"), rows().map { it.name })
    }

    @Test
    fun `a photo still named by another recipe is never deleted`() = runBlocking {
        val photo = store.stage(picked())!!
        store.save(Recipe(name = "A", photo = photo), Recipe())
        store.save(Recipe(name = "B", photo = photo), Recipe())
        store.delete(rows().first { it.name == "A" })
        assertTrue(File(committed, photo).exists())
        store.delete(rows().single())
        assertFalse(File(committed, photo).exists())
    }

    @Test
    fun `saving with the photo removed or replaced deletes the old file only after the save`() = runBlocking {
        val a = store.stage(picked())!!
        val id = store.save(Recipe(name = "Gato", photo = a), Recipe())
        val saved = dao.byId(id).first()!!

        val b = store.stage(picked())!!
        store.save(saved.copy(photo = b), saved)
        assertFalse(File(committed, a).exists())
        assertTrue(File(committed, b).exists())

        val withB = dao.byId(id).first()!!
        store.save(withB.copy(photo = null), withB)
        assertNull(dao.byId(id).first()!!.photo)
        assertFalse(File(committed, b).exists())
    }

    @Test
    fun `cancelling after the save committed keeps the saved photo`() = runBlocking {
        val photo = store.stage(picked())!!
        store.save(Recipe(name = "Polvo", photo = photo), Recipe())
        // What the form's cancel does with a photo it picked.
        store.release(photo)
        assertTrue(File(committed, photo).exists())
    }

    @Test
    fun `a file that is not an image is refused and leaves nothing behind`() = runBlocking {
        assertNull(store.stage(picked(byteArrayOf(1, 2, 3))))
        assertTrue(staged.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `reconcile finishes promotions, drops orphans and keeps recent staged photos`() = runBlocking {
        // A row saved just before the app was closed, its photo still staged.
        val pending = store.stage(picked())!!
        dao.insert(Recipe(name = "Coruja", photo = pending))
        val orphan = File(committed.apply { mkdirs() }, "orphan").apply { writeText("x") }
        val recent = store.stage(picked())!!
        val old = File(staged, store.stage(picked())!!).apply { setLastModified(0) }

        store.reconcile()

        assertTrue(File(committed, pending).exists())
        assertFalse(orphan.exists())
        assertTrue(File(staged, recent).exists())
        assertFalse(old.exists())
    }

    private companion object {
        val PNG: ByteArray = Base64.decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==",
            Base64.DEFAULT,
        )
    }
}
