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

/** Worked stitches by type. A type that was never worked reads as zero. Sums are checked: they never wrap around. */
class StitchCounts private constructor(private val counts: LongArray) {

    operator fun get(type: StitchType): Long = counts[type.ordinal]

    /** All worked stitches, every type together. */
    val total: Long get() = counts.fold(0L) { sum, n -> Math.addExact(sum, n) }

    fun isEmpty(): Boolean = counts.all { it == 0L }

    operator fun plus(other: StitchCounts): StitchCounts =
        StitchCounts(LongArray(counts.size) { Math.addExact(counts[it], other.counts[it]) })

    operator fun times(factor: Int): StitchCounts =
        StitchCounts(LongArray(counts.size) { Math.multiplyExact(counts[it], factor.toLong()) })

    /** Only the types that were worked, in the order of [StitchType]. */
    fun asMap(): Map<StitchType, Long> = StitchType.entries.filter { this[it] != 0L }.associateWith { this[it] }

    override fun equals(other: Any?): Boolean = other is StitchCounts && counts.contentEquals(other.counts)

    override fun hashCode(): Int = counts.contentHashCode()

    override fun toString(): String = asMap().toString()

    companion object {
        val EMPTY = StitchCounts(LongArray(StitchType.entries.size))

        fun of(vararg pairs: Pair<StitchType, Int>): StitchCounts {
            val counts = LongArray(StitchType.entries.size)
            for ((type, n) in pairs) counts[type.ordinal] += n
            return StitchCounts(counts)
        }

        internal fun of(counts: IntArray): StitchCounts = StitchCounts(LongArray(counts.size) { counts[it].toLong() })
    }
}
