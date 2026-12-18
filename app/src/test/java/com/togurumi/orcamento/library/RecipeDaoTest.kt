package com.togurumi.orcamento.library

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class RecipeDaoTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val db = Room.inMemoryDatabaseBuilder(context, RecipeDatabase::class.java).allowMainThreadQueries().build()
    private val dao = db.recipes()

    @After
    fun close() = db.close()

    @Test
    fun `save inserts a new recipe and updates it in place`() = runBlocking {
        val id = dao.save(Recipe(name = "Coelho", category = "Animais", pattern = "R1: 6 sc in MR (6)"))
        assertTrue(id > 0)
        assertEquals("Coelho", dao.byId(id).first()?.name)

        assertEquals(id, dao.save(dao.byId(id).first()!!.copy(name = "Coelha")))
        val all = dao.all().first()
        assertEquals(1, all.size)
        assertEquals("Coelha", all.single().name)
        assertEquals("R1: 6 sc in MR (6)", all.single().pattern)
    }

    @Test
    fun `favourite toggles without touching the rest`() = runBlocking {
        val id = dao.save(Recipe(name = "Urso", notes = "olhos 9 mm"))
        dao.setFavorite(id, true)
        val r = dao.byId(id).first()!!
        assertTrue(r.favorite)
        assertEquals("olhos 9 mm", r.notes)
    }

    @Test
    fun `delete removes the recipe`() = runBlocking {
        val id = dao.save(Recipe(name = "Gato"))
        dao.delete(dao.byId(id).first()!!)
        assertNull(dao.byId(id).first())
        assertTrue(dao.all().first().isEmpty())
    }

    @Test
    fun `search ignores case and accents, filters, and sorts as in Portuguese`() {
        val all = listOf(
            Recipe(id = 1, name = "Zebra", designer = "@ana.croche", category = "Animais"),
            Recipe(id = 2, name = "Coração", category = "Decoração", favorite = true),
            Recipe(id = 3, name = "Árvore", designer = "Bia", category = "Decoração"),
            Recipe(id = 4, name = "abelha", category = "Animais "),
        )
        assertEquals(listOf("abelha", "Árvore", "Coração", "Zebra"), filterRecipes(all, "", null, false).map { it.name })
        assertEquals(listOf("Coração"), filterRecipes(all, "coracao", null, false).map { it.name })
        assertEquals(listOf("Zebra"), filterRecipes(all, "ANA", null, false).map { it.name })
        assertEquals(listOf("abelha", "Zebra"), filterRecipes(all, "", "Animais", false).map { it.name })
        assertEquals(listOf("Coração"), filterRecipes(all, "", "Decoração", true).map { it.name })
        assertEquals(listOf("Animais", "Decoração"), categoriesOf(all))
    }

    @Test
    fun `a picked photo is copied into app storage and deleted with its name`() = runBlocking {
        val source = File(context.cacheDir, "picked.jpg").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val name = Photos.copy(context, Uri.fromFile(source))!!
        source.delete()
        assertTrue(Photos.file(context, name).readBytes().contentEquals(byteArrayOf(1, 2, 3)))
        Photos.delete(context, name)
        assertTrue(!Photos.file(context, name).exists())
    }
}
