package com.togurumi.orcamento.library

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import com.togurumi.orcamento.costing.CostingDao
import com.togurumi.orcamento.costing.CostingRow
import com.togurumi.orcamento.costing.ExtraRow
import com.togurumi.orcamento.costing.MIGRATION_1_2
import com.togurumi.orcamento.costing.PartSetupRow
import com.togurumi.orcamento.costing.SampleRow
import com.togurumi.orcamento.costing.SeedChenille
import com.togurumi.orcamento.costing.SettingsRow
import com.togurumi.orcamento.costing.YarnRow
import kotlinx.coroutines.flow.Flow
import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import java.util.UUID

/** One piece of the catalogue, filled in by hand. [pattern] is the parts and rounds as pasted text, read by the pattern parser. */
@Entity(tableName = "recipe", indices = [Index(value = ["uid"], unique = true)])
data class Recipe(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Given when the form opens, so saving the same draft twice updates one row instead of making two. */
    val uid: String = UUID.randomUUID().toString(),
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

    @Query("SELECT id FROM recipe WHERE uid = :uid")
    suspend fun idOf(uid: String): Long?

    @Insert
    suspend fun insert(recipe: Recipe): Long

    @Update
    suspend fun update(recipe: Recipe)

    @Query("SELECT photo FROM recipe WHERE id = :id")
    suspend fun photoOf(id: Long): String?

    @Query("SELECT photo FROM recipe WHERE photo IS NOT NULL")
    suspend fun photos(): List<String>

    @Query("UPDATE recipe SET favorite = :favorite WHERE id = :id")
    suspend fun setFavorite(id: Long, favorite: Boolean)

    @Delete
    suspend fun delete(recipe: Recipe)
}

@Database(
    entities = [Recipe::class, YarnRow::class, SampleRow::class, CostingRow::class, PartSetupRow::class, ExtraRow::class, SettingsRow::class],
    version = 2,
    exportSchema = true,
)
abstract class RecipeDatabase : RoomDatabase() {
    abstract fun recipes(): RecipeDao

    abstract fun costing(): CostingDao

    companion object {
        fun open(context: Context): RecipeDatabase =
            Room.databaseBuilder(context, RecipeDatabase::class.java, "togurumi.db")
                .addMigrations(MIGRATION_1_2)
                .addCallback(SeedChenille)
                .build()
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

/** The categories the maker chose, offered in the form in alphabetical order. */
val CATEGORIES = listOf("Almofadas", "Animais", "Chapéus e acessórios", "Chaveiros", "Comidas", "Outros", "Personagens")

/** The categories in use, in alphabetical order. */
fun categoriesOf(all: List<Recipe>): List<String> =
    all.map { it.category.trim() }.filter { it.isNotEmpty() }.distinct().sortedWith(portuguese)
