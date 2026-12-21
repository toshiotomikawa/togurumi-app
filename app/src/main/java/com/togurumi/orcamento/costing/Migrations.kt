package com.togurumi.orcamento.costing

import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/*
 * Version 1 held only the library's recipes. Version 2 adds the tables for pricing from the pattern.
 * The recipe table is not touched, so every saved recipe stays exactly as it was.
 * The statements are Room's own (schemas/…/2.json); MigrationTest checks the result against the schema.
 */
internal val CREATE_V2_TABLES = listOf(
    "CREATE TABLE IF NOT EXISTS `yarn` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, `composition` TEXT NOT NULL, `colour` TEXT NOT NULL, `price` TEXT NOT NULL, `packGrams` TEXT NOT NULL, `packMeters` TEXT NOT NULL, `notes` TEXT NOT NULL)",
    "CREATE TABLE IF NOT EXISTS `stitch_sample` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `stitch` TEXT NOT NULL, `yarnId` INTEGER NOT NULL, `stitches` INTEGER NOT NULL, `seconds` TEXT NOT NULL, `grams` TEXT NOT NULL, `takenAt` INTEGER NOT NULL, `notes` TEXT NOT NULL)",
    "CREATE INDEX IF NOT EXISTS `index_stitch_sample_stitch_yarnId` ON `stitch_sample` (`stitch`, `yarnId`)",
    "CREATE TABLE IF NOT EXISTS `recipe_costing` (`recipeUid` TEXT NOT NULL, `defaultYarnId` INTEGER, `checkedLines` TEXT NOT NULL, PRIMARY KEY(`recipeUid`))",
    "CREATE TABLE IF NOT EXISTS `part_setup` (`recipeUid` TEXT NOT NULL, `partKey` TEXT NOT NULL, `yarnId` INTEGER, `joinType` TEXT NOT NULL, `joinStitches` INTEGER NOT NULL, PRIMARY KEY(`recipeUid`, `partKey`))",
    "CREATE TABLE IF NOT EXISTS `extra_material` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `recipeUid` TEXT NOT NULL, `position` INTEGER NOT NULL, `name` TEXT NOT NULL, `quantity` TEXT NOT NULL, `unitCost` TEXT NOT NULL, `multiplier` TEXT NOT NULL, `notes` TEXT NOT NULL)",
    "CREATE INDEX IF NOT EXISTS `index_extra_material_recipeUid` ON `extra_material` (`recipeUid`)",
    "CREATE TABLE IF NOT EXISTS `settings` (`id` INTEGER NOT NULL, `hourlyRate` TEXT NOT NULL, `customFeeFixed` TEXT NOT NULL, `customFeePercent` TEXT NOT NULL, `defaultMultiplier` TEXT NOT NULL, `depositPercent` TEXT NOT NULL, `lowSewSeconds` TEXT NOT NULL, `sewnSeconds` TEXT NOT NULL, `finishingBaseMinutes` TEXT NOT NULL, `finishingMinutesPerGram` TEXT NOT NULL, PRIMARY KEY(`id`))",
)

/** Chenille is the shop's main yarn (section 5), so it is there from the start; the maker fills in its price and weight. */
private fun seedChenille(db: SupportSQLiteDatabase) {
    db.execSQL("INSERT INTO `yarn` (`name`, `composition`, `colour`, `price`, `packGrams`, `packMeters`, `notes`) VALUES ('Chenille', 'Chenille', '', '', '', '', '')")
}

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        CREATE_V2_TABLES.forEach { db.execSQL(it) }
        seedChenille(db)
    }
}

/** A new install starts at version 2 with no migration, so it gets the same first yarn here. */
object SeedChenille : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) = seedChenille(db)
}
