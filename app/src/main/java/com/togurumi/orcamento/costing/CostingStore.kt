package com.togurumi.orcamento.costing

import androidx.room.withTransaction
import com.togurumi.orcamento.estimate.EstimateSettings
import com.togurumi.orcamento.estimate.ExtraItem
import com.togurumi.orcamento.estimate.PartSetup
import com.togurumi.orcamento.estimate.SampleRef
import com.togurumi.orcamento.estimate.StitchSample
import com.togurumi.orcamento.library.RecipeDatabase
import com.togurumi.orcamento.pricing.PricingSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.math.BigDecimal

/** Every default the maker can change (section 14, the part this version prices with). */
data class AppSettings(
    val pricing: PricingSettings = PricingSettings(),
    val estimate: EstimateSettings = EstimateSettings(),
)

fun SettingsRow?.toSettings(): AppSettings {
    if (this == null) return AppSettings()
    // A row that no longer reads (it never should) falls back to the defaults rather than stopping the app.
    return runCatching {
        AppSettings(
            PricingSettings(
                hourlyRate = BigDecimal(hourlyRate),
                defaultMaterialMultiplier = BigDecimal(defaultMultiplier),
                customFeeFixed = BigDecimal(customFeeFixed),
                customFeePercent = BigDecimal(customFeePercent),
                depositPercent = BigDecimal(depositPercent),
            ),
            EstimateSettings(
                lowSewSecondsPerStitch = BigDecimal(lowSewSeconds),
                sewnSecondsPerStitch = BigDecimal(sewnSeconds),
                finishingBaseMinutes = BigDecimal(finishingBaseMinutes),
                finishingMinutesPerGram = BigDecimal(finishingMinutesPerGram),
            ),
        )
    }.getOrDefault(AppSettings())
}

fun AppSettings.toRow() = SettingsRow(
    hourlyRate = pricing.hourlyRate.toPlainString(),
    customFeeFixed = pricing.customFeeFixed.toPlainString(),
    customFeePercent = pricing.customFeePercent.toPlainString(),
    defaultMultiplier = pricing.defaultMaterialMultiplier.toPlainString(),
    depositPercent = pricing.depositPercent.toPlainString(),
    lowSewSeconds = estimate.lowSewSecondsPerStitch.toPlainString(),
    sewnSeconds = estimate.sewnSecondsPerStitch.toPlainString(),
    finishingBaseMinutes = estimate.finishingBaseMinutes.toPlainString(),
    finishingMinutesPerGram = estimate.finishingMinutesPerGram.toPlainString(),
)

/** How one recipe is priced, as the maker set it up. */
data class RecipeCosting(
    val defaultYarnId: Long?,
    val setups: Map<String, PartSetup>,
    val extras: List<ExtraRow>,
    val checkedLines: Set<String>,
) {
    val extraItems: List<ExtraItem> get() = extras.mapNotNull { it.toItem() }

    /** Extra materials whose quantity, cost or multiplier is still blank or not a number. */
    val unpricedExtras: List<String> get() = extras.filter { it.toItem() == null }.map { it.name.ifBlank { "Material" } }
}

/** The one owner of yarns, samples, recipe setups and settings. */
class CostingStore(private val db: RecipeDatabase) {
    private val dao = db.costing()

    val yarns: Flow<List<YarnRow>> = dao.yarns()
    val samples: Flow<List<StitchSample>> = dao.samples().map { rows -> rows.mapNotNull { runCatching { it.toSample() }.getOrNull() } }

    /** Saved samples that no longer read: the estimate refuses to fall back to an older sample in their place. */
    val unreadableSamples: Flow<List<SampleRef>> = dao.samples().map { rows ->
        rows.filter { runCatching { it.toSample() }.isFailure }.map { SampleRef(it.stitch, it.yarnId, it.takenAt, it.id) }
    }
    val settings: Flow<AppSettings> = dao.settings().map { it.toSettings() }

    fun costing(uid: String): Flow<RecipeCosting> {
        val row = dao.costing(uid)
        val parts = dao.partSetups(uid)
        val extras = dao.extras(uid)
        return kotlinx.coroutines.flow.combine(row, parts, extras) { r, p, e ->
            RecipeCosting(
                defaultYarnId = r?.defaultYarnId,
                setups = p.associate { it.partKey to it.toSetup() },
                extras = e,
                checkedLines = r?.checkedLines.orEmpty().split('\n').filter { it.isNotBlank() }.toSet(),
            )
        }
    }

    suspend fun saveYarn(yarn: YarnRow): Long = io { dao.saveYarn(yarn).let { if (it == -1L) yarn.id else it } }

    /** Deletes a yarn with its samples, and takes it off every recipe that used it, in one step. */
    suspend fun deleteYarn(id: Long) = io {
        db.withTransaction { dao.deleteSamplesOf(id); dao.forgetPartYarn(id); dao.forgetDefaultYarn(id); dao.deleteYarn(id) }
    }

    suspend fun addSample(sample: StitchSample): Long = io { dao.insertSample(SampleRow.of(sample.copy(id = 0))) }

    suspend fun deleteSample(id: Long) = io { dao.deleteSample(id) }

    suspend fun setDefaultYarn(uid: String, yarnId: Long?) = io {
        db.withTransaction {
            val current = currentCosting(uid)
            dao.saveCosting(current.copy(defaultYarnId = yarnId))
        }
    }

    /** Marks a line as read and kept, or takes the mark back. */
    suspend fun setLineChecked(uid: String, line: String, checked: Boolean) = io {
        db.withTransaction {
            val current = currentCosting(uid)
            val lines = current.checkedLines.split('\n').filter { it.isNotBlank() }.toMutableSet()
            if (checked) lines += line else lines -= line
            dao.saveCosting(current.copy(checkedLines = lines.sorted().joinToString("\n")))
        }
    }

    suspend fun savePartSetup(uid: String, key: String, setup: PartSetup) = io {
        dao.savePartSetup(PartSetupRow(uid, key, setup.yarnId, setup.join.name, setup.joinStitches))
    }

    suspend fun saveExtra(row: ExtraRow): Long = io { dao.saveExtra(row) }

    suspend fun deleteExtra(id: Long) = io { dao.deleteExtra(id) }

    suspend fun saveSettings(settings: AppSettings) = io { dao.saveSettings(settings.toRow()) }

    suspend fun resetSettings() = io { dao.resetSettings() }

    private suspend fun currentCosting(uid: String): CostingRow = dao.costingNow(uid) ?: CostingRow(uid)

    /**
     * Writes run one at a time, in the order they were asked for: the lock is taken before leaving the caller's
     * thread, and it is fair, so a field saved on every keystroke always ends with its last value.
     */
    private val writes = Mutex()

    private suspend fun <T> io(block: suspend () -> T): T = writes.withLock { withContext(NonCancellable + Dispatchers.IO) { block() } }
}
