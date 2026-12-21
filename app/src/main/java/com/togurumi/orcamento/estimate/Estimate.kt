package com.togurumi.orcamento.estimate

import com.togurumi.orcamento.pattern.ParsedPattern
import com.togurumi.orcamento.pattern.PatternPart
import com.togurumi.orcamento.pattern.StitchType
import com.togurumi.orcamento.pricing.MaterialItem
import com.togurumi.orcamento.pricing.cents
import com.togurumi.orcamento.pricing.costByWeight
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/*
 * Time and yarn worked out from a pattern (brief sections 5 to 8). Plain Kotlin: no screen, no database.
 *
 * Crochet time of a part = its worked stitches of each type x (sample seconds / sample stitches) of the newest sample
 * of that type in the part's yarn. Grams work the same way with the sample's weight. Joins, stuffing and finishing
 * are added on top. Nothing that could not be read or priced is ever counted as zero: it becomes a [Gap], and an
 * estimate with a gap is not [Estimate.complete].
 */

/** How a part is joined to the rest of the piece (section 6). */
enum class JoinType {
    /** Worked into the piece as it is made: no extra time. */
    NO_SEW,

    /** Crocheted on: seconds per join stitch from the settings. */
    LOW_SEW,

    /** Sewn on afterwards: seconds per join stitch from the settings. */
    SEWN,
}

/** A material bought by weight, such as a yarn. Price, weight and length may be unknown while the maker fills them in. */
data class Yarn(
    val id: Long,
    val name: String,
    val colour: String = "",
    val composition: String = "",
    val price: BigDecimal? = null,
    val packGrams: BigDecimal? = null,
    val packMeters: BigDecimal? = null,
) {
    /** "Chenille · rosa" */
    val label: String get() = listOf(name, colour).filter { it.isNotBlank() }.joinToString(" · ")
}

/**
 * One timed sample: [stitches] stitches (50 by default) of one stitch type in one yarn, taking [seconds] and weighing [grams].
 * [stitch] is a stitch type's name, so types added later need no new column.
 */
data class StitchSample(
    val id: Long = 0,
    val stitch: String,
    val yarnId: Long,
    val stitches: Int = SAMPLE_STITCHES,
    val seconds: BigDecimal,
    val grams: BigDecimal,
    /** When the sample was made, in milliseconds since 1970. */
    val takenAt: Long,
    val notes: String = "",
) {
    init {
        require(stitches > 0) { "A amostra precisa ter pontos" }
        require(seconds.signum() > 0) { "O tempo da amostra precisa ser maior que zero" }
        require(grams.signum() > 0) { "O peso da amostra precisa ser maior que zero" }
    }

    val secondsPerStitch: BigDecimal get() = seconds.divide(BigDecimal(stitches), MathContext.DECIMAL64)
    val gramsPerStitch: BigDecimal get() = grams.divide(BigDecimal(stitches), MathContext.DECIMAL64)
}

/** The sample size the brief sets. */
const val SAMPLE_STITCHES = 50

/** The newest sample of [stitch] in [yarnId]: latest date first, then the one recorded last. */
fun newestSample(samples: List<StitchSample>, stitch: String, yarnId: Long): StitchSample? =
    samples.filter { it.stitch == stitch && it.yarnId == yarnId }.maxWithOrNull(compareBy({ it.takenAt }, { it.id }))

/** What the maker chose for one part of a recipe. [joinStitches] is per piece; a part made twice is joined twice. */
data class PartSetup(
    val yarnId: Long? = null,
    val join: JoinType = JoinType.NO_SEW,
    val joinStitches: Int = 0,
) {
    init {
        require(joinStitches >= 0) { "Os pontos de junção não podem ser negativos" }
    }
}

/** A material that is not yarn (section 8): stuffing, safety eyes, a key ring, packaging. */
data class ExtraItem(
    val name: String,
    val quantity: BigDecimal,
    val unitCost: BigDecimal,
    val multiplier: BigDecimal,
    val notes: String = "",
) {
    init {
        require(quantity.signum() >= 0) { "A quantidade não pode ser negativa" }
        require(unitCost.signum() >= 0) { "O custo não pode ser negativo" }
        require(multiplier.signum() >= 0) { "O multiplicador não pode ser negativo" }
    }

    val cost: BigDecimal get() = cents(quantity.multiply(unitCost))
}

/** The time defaults of sections 6 and 7, editable in the settings. */
data class EstimateSettings(
    val lowSewSecondsPerStitch: BigDecimal = BigDecimal("8"),
    val sewnSecondsPerStitch: BigDecimal = BigDecimal("20"),
    val finishingBaseMinutes: BigDecimal = BigDecimal("5"),
    val finishingMinutesPerGram: BigDecimal = BigDecimal("0.10"),
) {
    init {
        require(lowSewSecondsPerStitch.signum() >= 0) { "O tempo de junção não pode ser negativo" }
        require(sewnSecondsPerStitch.signum() >= 0) { "O tempo de costura não pode ser negativo" }
        require(finishingBaseMinutes.signum() >= 0) { "O tempo de acabamento não pode ser negativo" }
        require(finishingMinutesPerGram.signum() >= 0) { "O tempo por grama não pode ser negativo" }
    }
}

/** Something that stops the estimate from being whole. The maker sees each one, in Portuguese, and can fix it. */
sealed interface Gap {
    /** A pasted line the reader could not read, and the maker has not marked as having no stitches. */
    data class UnreadLine(val lineNumber: Int, val text: String) : Gap

    /** A round the reader flagged (a wrong or missing total, an unreadable instruction), not yet checked by the maker. */
    data class RoundToCheck(val lineNumber: Int, val text: String, val reasons: List<String>) : Gap

    /** Parts with stitches but no yarn chosen, listed together: choosing the main yarn usually settles them all. */
    data class NoYarn(val parts: List<String>) : Gap

    /** No sample of a stitch type in the yarn a part uses. */
    data class NoSample(val part: String, val stitch: StitchType, val yarn: Yarn, val stitches: Long) : Gap

    /** A yarn without price or weight, so its cost cannot be worked out. */
    data class NoPrice(val yarn: Yarn) : Gap

    /** The recipe has no rounds at all. */
    data object NoStitches : Gap

    /** Other materials whose quantity, cost or multiplier is still blank or not a number. */
    data class NoExtraCost(val names: List<String>) : Gap

    /** A crocheted or sewn part with no join stitches: its join would silently add nothing. [key] is its [partKeys] key. */
    data class NoJoinStitches(val part: String, val key: String, val join: JoinType) : Gap

    /** The newest saved sample of a stitch in a yarn could not be read, so an older one is not used in its place. */
    data class UnreadableSample(val part: String, val stitch: StitchType, val yarn: Yarn) : Gap
}

/** A saved sample row that could not be read: only what is needed to know it is the newest. */
data class SampleRef(val stitch: String, val yarnId: Long, val takenAt: Long, val id: Long)

/** One part, with everything it adds. Times and grams count every piece of the part ("Arm x2" counts both arms). */
data class PartEstimate(
    val name: String,
    val repeat: Int,
    val yarn: Yarn?,
    val stitchesByType: Map<StitchType, Long>,
    /** Crochet seconds of the stitch types that had a sample. */
    val crochetSeconds: BigDecimal,
    val grams: BigDecimal,
    val join: JoinType,
    val joinSeconds: BigDecimal,
)

/** Grams of one yarn across the piece, with its cost when the yarn has a price and a weight. */
data class YarnUse(val yarn: Yarn, val grams: BigDecimal, val meters: BigDecimal?, val cost: BigDecimal?)

data class Estimate(
    val parts: List<PartEstimate>,
    val crochetSeconds: BigDecimal,
    val lowSewSeconds: BigDecimal,
    val sewnSeconds: BigDecimal,
    val finishingSeconds: BigDecimal,
    val grams: BigDecimal,
    val yarns: List<YarnUse>,
    val extras: List<ExtraItem>,
    val gaps: List<Gap>,
    /** Lines and rounds the maker checked and kept, shown so she can undo it. */
    val checked: List<String>,
) {
    /** True when nothing is missing: every line read or checked, every stitch timed, every yarn priced. */
    val complete: Boolean get() = gaps.isEmpty()

    val totalSeconds: BigDecimal get() = crochetSeconds + lowSewSeconds + sewnSeconds + finishingSeconds

    /**
     * The grams to show as the piece's total: the sum of each yarn's grams as shown (to 0,1 g), so the lines add up
     * on screen. Finishing time still uses the exact [grams].
     */
    val shownGrams: BigDecimal get() =
        if (yarns.isEmpty()) grams.setScale(1, RoundingMode.HALF_UP) else yarns.fold(BigDecimal.ZERO) { sum, u -> sum + u.grams.setScale(1, RoundingMode.HALF_UP) }

    /** Hours for the quote, to two decimals (36 seconds), rounded half up. */
    val hours: BigDecimal get() = hoursOf(totalSeconds)

    /** One material line per yarn and per extra item; only for a [complete] estimate, ready for [com.togurumi.orcamento.pricing.calculateQuote]. */
    fun materialItems(defaultMultiplier: BigDecimal): List<MaterialItem> {
        check(complete) { "Uma estimativa com pendências não vira orçamento" }
        return yarns.map { MaterialItem(it.cost!!, defaultMultiplier) } + extras.map { MaterialItem(it.cost, it.multiplier) }
    }
}

private val SIXTY = BigDecimal("60")
private val HOUR = BigDecimal("3600")

fun hoursOf(seconds: BigDecimal): BigDecimal = seconds.divide(HOUR, MathContext.DECIMAL64).setScale(2, RoundingMode.HALF_UP)

/** "1 h 05 min" (to the nearest minute from an hour up), "12 min 30 s", "45 s": seconds rounded half up. */
fun formatDuration(seconds: BigDecimal): String {
    var total = seconds.setScale(0, RoundingMode.HALF_UP).toLong()
    if (total >= 3600) total = (total + 30) / 60 * 60
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return when {
        h > 0 -> "$h h " + "%02d min".format(m)
        m > 0 && s == 0L -> "$m min"
        m > 0 -> "$m min $s s"
        else -> "$s s"
    }
}

/** "57,0 g" */
fun formatGrams(grams: BigDecimal): String = grams.setScale(1, RoundingMode.HALF_UP).toPlainString().replace('.', ',') + " g"

/** A part's key in the maker's setup: its name, and which one of that name it is, so two parts called "Orelha" stay apart. */
fun partKeys(parts: List<PatternPart>): List<String> {
    val seen = mutableMapOf<String, Int>()
    return parts.map { part ->
        val name = part.name?.trim().orEmpty()
        val n = seen.merge(name, 1, Int::plus)!! - 1
        "$name#$n"
    }
}

/** The name a part is shown with: its own, or "Sem nome" for rounds pasted before any part name. */
fun partName(part: PatternPart): String = part.name?.trim()?.ifEmpty { null } ?: "Sem nome"

/** The text a checked line is remembered by. */
fun lineKey(text: String): String = text.trim().replace(Regex("""\s+"""), " ")

/**
 * Works out time and yarn for [pattern].
 *
 * @param setups what the maker chose for each part, by [partKeys]; a part with none uses [defaultYarnId] and no join.
 * @param checkedLines lines ([lineKey]) the maker read and kept: an unread line she marked as having no stitches, or a
 *   flagged round she checked. They stop being gaps.
 */
fun estimate(
    pattern: ParsedPattern,
    setups: Map<String, PartSetup>,
    defaultYarnId: Long?,
    yarns: List<Yarn>,
    samples: List<StitchSample>,
    extras: List<ExtraItem> = emptyList(),
    checkedLines: Set<String> = emptySet(),
    settings: EstimateSettings = EstimateSettings(),
    unpricedExtras: List<String> = emptyList(),
    unreadableSamples: List<SampleRef> = emptyList(),
): Estimate {
    val gaps = mutableListOf<Gap>()
    val checked = mutableListOf<String>()
    val yarnById = yarns.associateBy { it.id }

    // Lines first, in the order they were pasted, so the maker reads them top to bottom.
    for (part in pattern.parts) {
        val items = part.rounds.map { it.lineNumber to it } + part.unreadLines.map { it.lineNumber to it }
        for ((_, item) in items.sortedBy { it.first }) {
            when (item) {
                is com.togurumi.orcamento.pattern.PatternRound -> if (item.needsReview) {
                    if (lineKey(item.text) in checkedLines) checked += item.text
                    else gaps += Gap.RoundToCheck(item.lineNumber, item.text, item.flags.map { it.detail })
                }
                is com.togurumi.orcamento.pattern.UnreadLine ->
                    if (lineKey(item.text) in checkedLines) checked += item.text else gaps += Gap.UnreadLine(item.lineNumber, item.text)
            }
        }
    }
    if (pattern.parts.all { it.rounds.isEmpty() }) gaps += Gap.NoStitches

    val keys = partKeys(pattern.parts)
    val withoutYarn = mutableListOf<String>()
    val parts = pattern.parts.mapIndexed { index, part ->
        val setup = setups[keys[index]] ?: PartSetup()
        val name = partName(part)
        val yarn = (setup.yarnId ?: defaultYarnId)?.let { yarnById[it] }
        val counts = part.workedTotal.asMap()
        var seconds = BigDecimal.ZERO
        var grams = BigDecimal.ZERO
        if (counts.isNotEmpty() && yarn == null) withoutYarn += name
        if (yarn != null) {
            for ((type, n) in counts) {
                val sample = newestSample(samples, type.name, yarn.id)
                val broken = unreadableSamples.filter { it.stitch == type.name && it.yarnId == yarn.id }
                    .maxWithOrNull(compareBy({ it.takenAt }, { it.id }))
                val brokenIsNewest = broken != null &&
                    (sample == null || broken.takenAt > sample.takenAt || (broken.takenAt == sample.takenAt && broken.id > sample.id))
                if (brokenIsNewest) {
                    gaps += Gap.UnreadableSample(name, type, yarn)
                } else if (sample == null) {
                    gaps += Gap.NoSample(name, type, yarn, n)
                } else {
                    seconds += sample.secondsPerStitch.multiply(BigDecimal(n))
                    grams += sample.gramsPerStitch.multiply(BigDecimal(n))
                }
            }
        }
        val perStitch = when (setup.join) {
            JoinType.NO_SEW -> BigDecimal.ZERO
            JoinType.LOW_SEW -> settings.lowSewSecondsPerStitch
            JoinType.SEWN -> settings.sewnSecondsPerStitch
        }
        if (setup.join != JoinType.NO_SEW && setup.joinStitches <= 0) gaps += Gap.NoJoinStitches(name, keys[index], setup.join)
        val joinSeconds = perStitch.multiply(BigDecimal(setup.joinStitches)).multiply(BigDecimal(part.repeat))
        PartEstimate(name, part.repeat, yarn, counts, seconds, grams, setup.join, joinSeconds)
    }

    if (withoutYarn.isNotEmpty()) gaps += Gap.NoYarn(withoutYarn)
    val grams = parts.fold(BigDecimal.ZERO) { sum, p -> sum + p.grams }
    val yarnUses = parts.filter { it.yarn != null && it.stitchesByType.isNotEmpty() }.groupBy { it.yarn!!.id }.map { (_, ps) ->
        val yarn = ps.first().yarn!!
        val g = ps.fold(BigDecimal.ZERO) { sum, p -> sum + p.grams }
        val priced = yarn.price != null && yarn.packGrams != null && yarn.packGrams.signum() > 0
        if (!priced) gaps += Gap.NoPrice(yarn)
        YarnUse(
            yarn = yarn,
            grams = g,
            meters = if (yarn.packMeters != null && yarn.packGrams != null && yarn.packGrams.signum() > 0) {
                g.multiply(yarn.packMeters).divide(yarn.packGrams, MathContext.DECIMAL64)
            } else null,
            cost = if (priced) costByWeight(yarn.price!!, yarn.packGrams!!, g) else null,
        )
    }

    if (unpricedExtras.isNotEmpty()) gaps += Gap.NoExtraCost(unpricedExtras)
    val finishingMinutes = settings.finishingBaseMinutes + settings.finishingMinutesPerGram.multiply(grams)
    return Estimate(
        parts = parts,
        crochetSeconds = parts.fold(BigDecimal.ZERO) { sum, p -> sum + p.crochetSeconds },
        lowSewSeconds = parts.filter { it.join == JoinType.LOW_SEW }.fold(BigDecimal.ZERO) { sum, p -> sum + p.joinSeconds },
        sewnSeconds = parts.filter { it.join == JoinType.SEWN }.fold(BigDecimal.ZERO) { sum, p -> sum + p.joinSeconds },
        finishingSeconds = finishingMinutes.multiply(SIXTY),
        grams = grams,
        yarns = yarnUses,
        extras = extras,
        gaps = gaps.distinct(),
        checked = checked.distinct(),
    )
}
