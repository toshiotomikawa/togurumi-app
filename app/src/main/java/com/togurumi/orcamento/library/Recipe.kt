package com.togurumi.orcamento.library

import android.content.Context
import android.net.Uri
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

/** One piece of the catalogue, filled in by hand. [pattern] is the parts and rounds as pasted text, read by the pattern parser. */
@Entity(tableName = "recipe")
data class Recipe(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val designer: String = "",
    val link: String = "",
    val category: String = "",
    val favorite: Boolean = false,
    val materials: String = "",
    val finalSize: String = "",
    val abbreviations: String = "",
    val pattern: String = "",
    val assembly: String = "",
    val notes: String = "",
    /** File name of the piece's photo inside the app's own storage, or null. */
    val photo: String? = null,
)

@Dao
interface RecipeDao {
    @Query("SELECT * FROM recipe")
    fun all(): Flow<List<Recipe>>

    @Query("SELECT * FROM recipe WHERE id = :id")
    fun byId(id: Long): Flow<Recipe?>

    @Upsert
    suspend fun upsert(recipe: Recipe): Long

    @Query("UPDATE recipe SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Delete
    suspend fun delete(recipe: Recipe)
}

/** Saves [recipe] and returns its id, new or kept. */
suspend fun RecipeDao.save(recipe: Recipe): Long = upsert(recipe).let { if (recipe.id == 0L) it else recipe.id }

@Database(entities = [Recipe::class], version = 1, exportSchema = false)
abstract class RecipeDatabase : RoomDatabase() {
    abstract fun recipes(): RecipeDao

    companion object {
        fun open(context: Context): RecipeDatabase =
            Room.databaseBuilder(context, RecipeDatabase::class.java, "togurumi.db").build()
    }
}

private val portuguese: Collator = Collator.getInstance(Locale.forLanguageTag("pt-BR")).apply { strength = Collator.SECONDARY }
private val marks = Regex("""\p{M}+""")

/** Lower case with accents removed, so "coracao" finds "Coração". */
internal fun searchKey(s: String): String = marks.replace(Normalizer.normalize(s, Normalizer.Form.NFD), "").lowercase(Locale.ROOT)

/** The recipes matching the search, in alphabetical order as Portuguese readers expect it. */
fun filterRecipes(all: List<Recipe>, query: String, category: String?, favoritesOnly: Boolean): List<Recipe> {
    val key = searchKey(query.trim())
    return all.filter { recipe ->
        (key.isEmpty() || key in searchKey(recipe.name) || key in searchKey(recipe.designer)) &&
            (category == null || recipe.category.trim() == category) &&
            (!favoritesOnly || recipe.favorite)
    }.sortedWith(compareBy(portuguese) { it.name })
}

/** The categories in use, in alphabetical order. */
fun categoriesOf(all: List<Recipe>): List<String> =
    all.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct().sortedWith(portuguese)

/** Photos copied from the gallery into the app's own storage, so they stay when the original is moved or deleted. */
object Photos {
    private fun dir(context: Context) = File(context.filesDir, "photos").apply { mkdirs() }

    fun file(context: Context, name: String) = File(dir(context), name)

    /** Copies the picked image and returns its new file name, or null when it could not be read. */
    suspend fun copy(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        val name = UUID.randomUUID().toString()
        val target = file(context, name)
        runCatching {
            val input = context.contentResolver.openInputStream(uri) ?: return@runCatching null
            input.use { source -> target.outputStream().use { source.copyTo(it) } }
            name
        }.getOrNull().also { if (it == null) target.delete() }
    }

    fun delete(context: Context, name: String?) {
        if (name != null) file(context, name).delete()
    }
}
