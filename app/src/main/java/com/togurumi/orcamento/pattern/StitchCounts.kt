package com.togurumi.orcamento.pattern

/** The stitch types the maker prices. Increases and decreases are worked in one of these types. */
enum class StitchType {
    SINGLE_CROCHET,
    HALF_DOUBLE_CROCHET,
    DOUBLE_CROCHET,
    TREBLE_CROCHET,
    SLIP_STITCH,
    CHAIN,
}

/** Worked stitches by type. A type that was never worked reads as zero. */
class StitchCounts private constructor(private val counts: IntArray) {

    operator fun get(type: StitchType): Int = counts[type.ordinal]

    /** All worked stitches, every type together. */
    val total: Int get() = counts.sum()

    fun isEmpty(): Boolean = total == 0

    operator fun plus(other: StitchCounts): StitchCounts =
        StitchCounts(IntArray(counts.size) { counts[it] + other.counts[it] })

    operator fun times(factor: Int): StitchCounts = StitchCounts(IntArray(counts.size) { counts[it] * factor })

    /** Only the types that were worked, in the order of [StitchType]. */
    fun asMap(): Map<StitchType, Int> = StitchType.entries.filter { this[it] != 0 }.associateWith { this[it] }

    override fun equals(other: Any?): Boolean = other is StitchCounts && counts.contentEquals(other.counts)

    override fun hashCode(): Int = counts.contentHashCode()

    override fun toString(): String = asMap().toString()

    companion object {
        val EMPTY = StitchCounts(IntArray(StitchType.entries.size))

        fun of(vararg pairs: Pair<StitchType, Int>): StitchCounts {
            val counts = IntArray(StitchType.entries.size)
            for ((type, n) in pairs) counts[type.ordinal] += n
            return StitchCounts(counts)
        }

        internal fun of(counts: IntArray): StitchCounts = StitchCounts(counts.copyOf())
    }
}
