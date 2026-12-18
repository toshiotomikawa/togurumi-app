package com.togurumi.orcamento.library

import android.content.Context
import android.net.Uri
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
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
import java.io.ByteArrayOutputStream
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.TimeUnit

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RecipeStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, RecipeDatabase::class.java).build()
    private val dao = db.recipes()
    private val store = RecipeStore(context, db)
    private val photos = File(context.filesDir, "photos")
    private val week = TimeUnit.DAYS.toMillis(7)

    @After
    fun close() = db.close()

    private fun picked(bytes: ByteArray = RED): Uri =
        Uri.fromFile(File.createTempFile("picked", ".png", context.cacheDir).apply { writeBytes(bytes) })

    private fun rows() = runBlocking { dao.all().first() }

    private suspend fun add(bytes: ByteArray = RED) = store.addPhoto(picked(bytes))!!

    @Test
    fun `saving one draft twice at once keeps one recipe and its photo`() = runBlocking {
        val photo = add()
        val draft = Recipe(name = "Urso", photo = photo)
        val ids = List(2) { async { store.save(draft) } }.awaitAll()

        assertEquals(ids[0], ids[1])
        assertEquals(1, rows().size)
        assertTrue(store.photoFile(photo).isFile)
    }

    @Test
    fun `the same image added twice is one file`() = runBlocking {
        assertEquals(add(), add())
        assertEquals(1, photos.listFiles()!!.size)
        assertTrue(add(BLUE) != add(RED))
    }

    @Test
    fun `a file that is not an image is refused and leaves nothing behind`() = runBlocking {
        assertNull(store.addPhoto(picked(byteArrayOf(1, 2, 3))))
        assertTrue(photos.listFiles().orEmpty().isEmpty())
    }

    @Test
    fun `nothing is deleted while the app runs`() = runBlocking {
        val a = add()
        val id = store.save(Recipe(name = "Gato", photo = a))
        val b = add(BLUE)
        store.save(dao.byId(id).first()!!.copy(photo = b))
        store.save(dao.byId(id).first()!!.copy(photo = null))
        store.delete(dao.byId(id).first()!!)
        assertTrue(store.photoFile(a).isFile)
        assertTrue(store.photoFile(b).isFile)
    }

    @Test
    fun `N1 a restored draft naming a photo cleared at start-up keeps the saved photo`() = runBlocking {
        val a = add()
        val id = store.save(Recipe(name = "Gato", photo = a))
        val saved = dao.byId(id).first()!!
        val b = add(BLUE)
        // The app closed with the draft naming b, and a start-up more than a week later cleared b.
        store.cleanUp(now = System.currentTimeMillis() + week + 1_000)
        assertFalse(store.photoFile(b).exists())

        val refused = runCatching { store.save(saved.copy(name = "Gata", photo = b)) }.exceptionOrNull()
        assertTrue(refused is PhotoUnavailable)
        val row = dao.byId(id).first()!!
        assertEquals("Gato", row.name)
        assertEquals(a, row.photo)
        assertTrue(store.photoFile(a).isFile)
        assertEquals(a, store.savedPhoto(saved))
    }

    @Test
    fun `N2 a broken photo file neither commits a row nor stops the start-up clean`() = runBlocking {
        // A name whose file is a folder, as when the storage is damaged: nothing can read it.
        val blocked = "0".repeat(64)
        File(photos, blocked).apply { mkdirs() }.resolve("x").writeText("x")
        val refused = runCatching { store.save(Recipe(name = "Urso", photo = blocked)) }.exceptionOrNull()
        assertTrue(refused is PhotoUnavailable)
        assertTrue(rows().isEmpty())

        dao.insert(Recipe(name = "Urso", photo = blocked))
        val orphan = File(photos, "orphan").apply { writeText("x") }
        store.cleanUp(now = System.currentTimeMillis() + week + 1_000)
        assertFalse(orphan.exists())
        assertTrue(File(photos, blocked).exists())
    }

    @Test
    fun `N3 a retried save finds the saved row by uid and its real photo`() = runBlocking {
        val a = add()
        val draft = Recipe(name = "Polvo", photo = a)
        store.save(draft)
        // The form never learned the id; its retry names a photo that is gone.
        val refused = runCatching { store.save(draft.copy(name = "Polva", photo = "gone")) }.exceptionOrNull()
        assertTrue(refused is PhotoUnavailable)
        assertEquals(a, rows().single().photo)
        assertEquals(a, store.savedPhoto(draft))

        val b = add(BLUE)
        store.save(draft.copy(photo = b))
        assertEquals(listOf(b), rows().map { it.photo })
    }

    @Test
    fun `start-up clean deletes only old files no recipe names`() = runBlocking {
        val used = add()
        store.save(Recipe(name = "Coruja", photo = used))
        val unused = add(BLUE)
        store.cleanUp(now = System.currentTimeMillis() + week - 60_000)
        assertTrue(store.photoFile(unused).isFile)

        store.cleanUp(now = System.currentTimeMillis() + week + 1_000)
        assertFalse(store.photoFile(unused).exists())
        assertTrue(store.photoFile(used).isFile)
    }

    @Test
    fun `R1 an image whose size reads but whose pixels are corrupt is refused and the saved photo survives`() = runBlocking {
        val a = add()
        val id = store.save(Recipe(name = "Gato", photo = a))
        // One byte flipped in the middle of the pixel data, as in the audit's probe.
        val idat = String(RED, Charsets.ISO_8859_1).indexOf("IDAT")
        val at = idat + 4 + (ByteBuffer.wrap(RED, idat - 4, 4).int / 2)
        val corrupt = RED.copyOf().also { it[at] = (it[at].toInt() xor 0xff).toByte() }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(corrupt, 0, corrupt.size, bounds)
        assertTrue("the corrupt file still has a size", bounds.outWidth > 0)

        assertNull(store.addPhoto(picked(corrupt)))
        // The same bytes already in the folder are refused as a replacement too.
        val damaged = "c".repeat(64)
        File(photos, damaged).writeBytes(corrupt)
        val refused = runCatching { store.save(dao.byId(id).first()!!.copy(photo = damaged)) }.exceptionOrNull()
        assertTrue(refused is PhotoUnavailable)

        store.cleanUp(now = System.currentTimeMillis() + week + 1_000)
        assertEquals(a, dao.byId(id).first()!!.photo)
        assertTrue(store.photoFile(a).isFile)
    }

    @Test
    fun `R2 an old unused photo picked again survives the next start-up clean`() = runBlocking {
        val a = add()
        store.photoFile(a).setLastModified(System.currentTimeMillis() - week - 60_000)
        // She picks the same image again; the draft names it but the app closes before she saves.
        assertEquals(a, add())
        store.cleanUp()
        assertTrue(store.photoFile(a).isFile)
    }

    private companion object {
        /** Two real PNGs with different bytes. */
        val RED = png(Color.RED)
        val BLUE = png(Color.BLUE)

        fun png(color: Int): ByteArray = ByteArrayOutputStream().also {
            Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }.compress(Bitmap.CompressFormat.PNG, 100, it)
        }.toByteArray()
    }
}
