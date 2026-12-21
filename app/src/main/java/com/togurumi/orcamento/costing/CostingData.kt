package com.togurumi.orcamento.costing

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.togurumi.orcamento.estimate.ExtraItem
import com.togurumi.orcamento.estimate.JoinType
import com.togurumi.orcamento.estimate.PartSetup
import com.togurumi.orcamento.estimate.StitchSample
import com.togurumi.orcamento.estimate.Yarn
import kotlinx.coroutines.flow.Flow
import java.math.BigDecimal

/*
 * What the maker records for pricing from the pattern, kept on the phone beside the recipes (database version 2).
 * Money, grams and seconds are stored as text, exactly as BigDecimal writes them, so nothing is rounded by a float.
 */

/** A yarn or other material bought by weight (section 5). Price, weight and length may be blank while unknown. */
@Entity(tableName = "yarn")
data class YarnRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String = "",
    val composition: String = "",
    val colour: String = "",
    val price: String = "",
    val packGrams: String = "",
    val packMeters: String = "",
    val notes: String = "",
) {
    fun toYarn() = Yarn(id, name, colour, composition, price.toBigDecimalOrNull(), packGrams.toBigDecimalOrNull(), packMeters.toBigDecimalOrNull())
}

/** One timed sample of [stitches] stitches. Every sample is kept: the newest of a stitch and yarn is the one used. */
@Entity(tableName = "stitch_sample", indices = [Index(value = ["stitch", "yarnId"])])
data class SampleRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val stitch: String,
    val yarnId: Long,
    val stitches: Int,
    val seconds: String,
    val grams: String,
    val takenAt: Long,
    val notes: String = "",
) {
    fun toSample() = StitchSample(id, stitch, yarnId, stitches, BigDecimal(seconds), BigDecimal(grams), takenAt, notes)

    companion object {
        fun of(s: StitchSample) = SampleRow(s.id, s.stitch, s.yarnId, s.stitches, s.seconds.toPlainString(), s.grams.toPlainString(), s.takenAt, s.notes)
    }
}

/**
 * How one library recipe is priced, found by the recipe's uid: the yarn most parts use, and the lines the maker
 * read and kept (one per line of text).
 */
@Entity(tableName = "recipe_costing")
data class CostingRow(
    @PrimaryKey val recipeUid: String,
    val defaultYarnId: Long? = null,
    val checkedLines: String = "",
)

/** The yarn and join of one part of a recipe, by the part's key (its name and which one of that name it is). */
@Entity(tableName = "part_setup", primaryKeys = ["recipeUid", "partKey"])
data class PartSetupRow(
    val recipeUid: String,
    val partKey: String,
    val yarnId: Long? = null,
    val joinType: String = JoinType.NO_SEW.name,
    val joinStitches: Int = 0,
) {
    fun toSetup() = PartSetup(yarnId, runCatching { JoinType.valueOf(joinType) }.getOrDefault(JoinType.NO_SEW), joinStitches)
}

/** A material that is not yarn, used by one recipe (section 8). Numbers are kept as typed ("." for ","), blank while unknown. */
@Entity(tableName = "extra_material", indices = [Index(value = ["recipeUid"])])
data class ExtraRow(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val recipeUid: String,
    val position: Int,
    val name: String,
    val quantity: String,
    val unitCost: String,
    val multiplier: String,
    val notes: String = "",
) {
    /** The item, or null while its quantity, cost or multiplier is blank or not a number: then it is a gap, never free. */
    fun toItem(): ExtraItem? = runCatching {
        ExtraItem(name.ifBlank { "Material" }, BigDecimal(quantity.trim()), BigDecimal(unitCost.trim()), BigDecimal(multiplier.trim()), notes)
    }.getOrNull()
}

/** The maker's settings (section 14), one row. A missing row means every default. */
@Entity(tableName = "settings")
data class SettingsRow(
    @PrimaryKey val id: Int = 1,
    val hourlyRate: String,
    val customFeeFixed: String,
    val customFeePercent: String,
    val defaultMultiplier: String,
    val depositPercent: String,
    val lowSewSeconds: String,
    val sewnSeconds: String,
    val finishingBaseMinutes: String,
    val finishingMinutesPerGram: String,
)

@Dao
interface CostingDao {
    @Query("SELECT * FROM yarn ORDER BY name COLLATE NOCASE, colour COLLATE NOCASE, id")
    fun yarns(): Flow<List<YarnRow>>

    @Upsert
    suspend fun saveYarn(yarn: YarnRow): Long

    @Query("DELETE FROM yarn WHERE id = :id")
    suspend fun deleteYarn(id: Long)

    @Query("UPDATE part_setup SET yarnId = NULL WHERE yarnId = :id")
    suspend fun forgetPartYarn(id: Long)

    @Query("UPDATE recipe_costing SET defaultYarnId = NULL WHERE defaultYarnId = :id")
    suspend fun forgetDefaultYarn(id: Long)

    @Query("SELECT * FROM stitch_sample ORDER BY takenAt DESC, id DESC")
    fun samples(): Flow<List<SampleRow>>

    @Insert
    suspend fun insertSample(sample: SampleRow): Long

    @Query("DELETE FROM stitch_sample WHERE id = :id")
    suspend fun deleteSample(id: Long)

    @Query("DELETE FROM stitch_sample WHERE yarnId = :yarnId")
    suspend fun deleteSamplesOf(yarnId: Long)

    @Query("SELECT * FROM recipe_costing WHERE recipeUid = :uid")
    fun costing(uid: String): Flow<CostingRow?>

    @Query("SELECT * FROM recipe_costing WHERE recipeUid = :uid")
    suspend fun costingNow(uid: String): CostingRow?

    @Upsert
    suspend fun saveCosting(row: CostingRow)

    @Query("SELECT * FROM part_setup WHERE recipeUid = :uid")
    fun partSetups(uid: String): Flow<List<PartSetupRow>>

    @Upsert
    suspend fun savePartSetup(row: PartSetupRow)

    @Query("SELECT * FROM extra_material WHERE recipeUid = :uid ORDER BY position, id")
    fun extras(uid: String): Flow<List<ExtraRow>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun saveExtra(row: ExtraRow): Long

    @Query("DELETE FROM extra_material WHERE id = :id")
    suspend fun deleteExtra(id: Long)

    @Query("SELECT * FROM settings WHERE id = 1")
    fun settings(): Flow<SettingsRow?>

    @Upsert
    suspend fun saveSettings(row: SettingsRow)

    @Query("DELETE FROM settings")
    suspend fun resetSettings()
}
