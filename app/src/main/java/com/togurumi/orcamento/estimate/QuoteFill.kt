package com.togurumi.orcamento.estimate

import java.math.BigDecimal

/** Where a number on the quote came from. */
enum class Source {
    /** Typed by the maker, with nothing calculated for it. */
    TYPED,

    /** Worked out from the recipe, and left as it was. */
    CALCULATED,

    /** Worked out from the recipe, then typed over by the maker. Hers wins. */
    OVERRIDDEN,
}

/** The text in a field and, when the recipe filled it, the calculated text, so the screen can say which is which. */
data class Filled(val text: String, val calculated: String? = null) {
    val source: Source
        get() = when {
            calculated == null -> Source.TYPED
            sameNumber(text, calculated) -> Source.CALCULATED
            else -> Source.OVERRIDDEN
        }
}

/** "4,50" and "4.5" are the same number; text that is not a number is only the same as itself. */
private fun sameNumber(a: String, b: String): Boolean {
    val x = a.trim().replace(',', '.').toBigDecimalOrNull()
    val y = b.trim().replace(',', '.').toBigDecimalOrNull()
    return if (x != null && y != null) x.compareTo(y) == 0 else a.trim() == b.trim()
}

/** A number as the maker types it: "4,5", never "4.50E+1". */
fun decimalText(value: BigDecimal): String = value.stripTrailingZeros().let { if (it.scale() < 0) it.setScale(0) else it }.toPlainString().replace('.', ',')

/** Money as the maker types it: "2,50". */
fun moneyText(value: BigDecimal): String = value.setScale(2, java.math.RoundingMode.HALF_UP).toPlainString().replace('.', ',')

/** One material line the recipe fills: its name, cost and multiplier. */
data class FilledMaterial(val name: String, val cost: String, val multiplier: String)

/** Hours and material lines for the quote, from a whole estimate. */
data class QuoteFill(val hours: String, val materials: List<FilledMaterial>)

/**
 * What the recipe puts on the quote: the hours, then one line per yarn (its grams' cost, at the default multiplier)
 * and one per extra item (at its own multiplier). Null while the estimate has a gap: a missing number is never
 * filled in as zero.
 */
fun quoteFill(estimate: Estimate, defaultMultiplier: BigDecimal): QuoteFill? {
    if (!estimate.complete) return null
    val yarns = estimate.yarns.map {
        FilledMaterial("${it.yarn.label} · ${formatGrams(it.grams)}", moneyText(it.cost!!), decimalText(defaultMultiplier))
    }
    val extras = estimate.extras.map { FilledMaterial(it.name, moneyText(it.cost), decimalText(it.multiplier)) }
    return QuoteFill(decimalText(estimate.hours), yarns + extras)
}
