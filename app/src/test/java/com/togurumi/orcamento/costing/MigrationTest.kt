package com.togurumi.orcamento.costing

import android.content.ContentValues
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.togurumi.orcamento.library.RecipeDatabase
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.json.JSONObject
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

/**
 * A phone with recipes saved by the t4-look app (database version 1) updates to version 2 and keeps every recipe,
 * field for field. Version 1 is built exactly as Room built it, from the schema Room exported for it (schemas/…/1.json).
 * Opening it with the app's database runs the migration, and Room then checks every table against version 2's
 * entities: a missing or different table throws, and the test fails.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class MigrationTest {
    private val name = "migration-test.db"

    private val context = ApplicationProvider.getApplicationContext<android.content.Context>()
    private val schemas = File("schemas/${RecipeDatabase::class.java.name}").also { require(it.isDirectory) { "Run from the app module" } }

    /** A version 1 database, as the t4-look app made it: its tables and Room's own record of the schema. */
    private fun createVersion1(): SQLiteDatabase {
        val json = JSONObject(File(schemas, "1.json").readText()).getJSONObject("database")
        assertEquals(1, json.getInt("version"))
        context.deleteDatabase(name)
        val db = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name).apply { parentFile?.mkdirs() }, null)
        val entities = json.getJSONArray("entities")
        for (i in 0 until entities.length()) {
            val e = entities.getJSONObject(i)
            db.execSQL(e.getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
            val indices = e.optJSONArray("indices") ?: continue
            for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", e.getString("tableName")))
        }
        val setup = json.getJSONArray("setupQueries")
        for (i in 0 until setup.length()) db.execSQL(setup.getString(i))
        db.version = 1
        return db
    }

    private fun openApp() = Room.databaseBuilder(context, RecipeDatabase::class.java, name)
        .addMigrations(MIGRATION_1_2)
        .addCallback(SeedChenille)
        .allowMainThreadQueries()
        .build()

    private fun recipe(i: Int) = ContentValues().apply {
        put("uid", "uid-$i")
        put("name", "Peça $i 🧸 Coração")
        put("designer", "@designer.$i")
        put("link", "https://example.com/$i")
        put("category", if (i % 2 == 0) "Animais" else "Comidas")
        put("favorite", i % 3 == 0)
        put("materials", "Chenille, olhos de 9 mm")
        put("finalSize", "${10 + i} cm")
        put("abbreviations", "pb: ponto baixo")
        put("pattern", "Cabeça\nC1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nBraço x2\nC1: 5 pb (5)")
        put("assembly", "Costurar os braços")
        put("notes", "linha $i\ncom quebra")
        if (i % 2 == 0) put("photo", "abc$i") else putNull("photo")
    }

    @Test
    fun `version 1 recipes survive the move to version 2, field for field`() {
        createVersion1().apply {
            repeat(25) { insertOrThrow("recipe", null, recipe(it + 1)) }
            close()
        }

        val db = openApp()
        try {
            assertEquals(2, db.openHelper.readableDatabase.version)
            val recipes = runBlocking { db.recipes().all().first() }.sortedBy { it.id }
            assertEquals(25, recipes.size)
            recipes.forEachIndexed { index, r ->
                val i = index + 1
                val v = recipe(i)
                assertEquals(i.toLong(), r.id)
                assertEquals(v.getAsString("uid"), r.uid)
                assertEquals(v.getAsString("name"), r.name)
                assertEquals(v.getAsString("designer"), r.designer)
                assertEquals(v.getAsString("link"), r.link)
                assertEquals(v.getAsString("category"), r.category)
                assertEquals(v.getAsBoolean("favorite"), r.favorite)
                assertEquals(v.getAsString("materials"), r.materials)
                assertEquals(v.getAsString("finalSize"), r.finalSize)
                assertEquals(v.getAsString("abbreviations"), r.abbreviations)
                assertEquals(v.getAsString("pattern"), r.pattern)
                assertEquals(v.getAsString("assembly"), r.assembly)
                assertEquals(v.getAsString("notes"), r.notes)
                assertEquals(v.getAsString("photo"), r.photo)
            }
            // The new tables are there and usable; chenille is waiting for its price.
            val yarns = runBlocking { db.costing().yarns().first() }
            assertEquals(listOf("Chenille"), yarns.map { it.name })
            assertEquals("", yarns.single().price)
            assertEquals(emptyList<SampleRow>(), runBlocking { db.costing().samples().first() })
            assertEquals(null, runBlocking { db.costing().settings().first() })
        } finally {
            db.close()
        }
    }

    @Test
    fun `an empty version 1 database migrates too`() {
        createVersion1().close()
        val db = openApp()
        try {
            assertEquals(2, db.openHelper.readableDatabase.version)
            assertEquals(emptyList<Any>(), runBlocking { db.recipes().all().first() })
            assertEquals(1, runBlocking { db.costing().yarns().first() }.size)
        } finally {
            db.close()
        }
    }

    @Test
    fun `a new install starts with chenille as well`() {
        val db = Room.inMemoryDatabaseBuilder(context, RecipeDatabase::class.java)
            .addCallback(SeedChenille).allowMainThreadQueries().build()
        try {
            assertEquals(listOf("Chenille"), runBlocking { db.costing().yarns().first() }.map { it.name })
        } finally {
            db.close()
        }
    }
}
