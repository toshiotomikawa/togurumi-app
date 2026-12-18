package com.togurumi.orcamento.pattern

/** A pasted pattern, read part by part. Nothing from the text is dropped: lines that were not understood are in [unreadLines]. */
data class ParsedPattern(val parts: List<PatternPart>) {

    /** Worked stitches of the whole piece, counting each part as many times as it is made. */
    val totals: StitchCounts get() = parts.fold(StitchCounts.EMPTY) { sum, part -> sum + part.workedTotal }

    /** Every round the maker should check before trusting the count. */
    val roundsToReview: List<PatternRound> get() = parts.flatMap { part -> part.rounds.filter { it.needsReview } }

    /** Every line that is neither a part name nor a round, in the order it was pasted. */
    val unreadLines: List<UnreadLine> get() = parts.flatMap { it.unreadLines }
}

/**
 * One piece of the toy, such as the head or an arm.
 * [name] is null for rounds pasted before any part name. [repeat] is how many of this piece are made ("Arm x2").
 */
data class PatternPart(
    val name: String?,
    val repeat: Int,
    val lineNumber: Int?,
    val rounds: List<PatternRound>,
    val unreadLines: List<UnreadLine>,
) {
    /** Worked stitches of one piece. */
    val workedOnce: StitchCounts get() = rounds.fold(StitchCounts.EMPTY) { sum, round -> sum + round.worked }

    /** Worked stitches of every piece of this part: [workedOnce] times [repeat]. */
    val workedTotal: StitchCounts get() = workedOnce * repeat
}

/**
 * One line of rounds: a single round ("R3") or a range ("R5-9").
 *
 * An increase counts as 2 worked stitches of its type and a decrease as 1, as the maker set.
 * [producedTotal] is how many stitches the (last) round ends with by that reading; [statedTotal] is the
 * number the pattern writes at the end of the line. The two are kept apart, and a disagreement is a flag.
 */
data class PatternRound(
    val lineNumber: Int,
    val text: String,
    val first: Int,
    val last: Int,
    /** True when the line had no round number and the next number was assumed. */
    val numberInferred: Boolean,
    /** Worked stitches of one round (the first, for a range). */
    val workedPerRound: StitchCounts,
    /** Worked stitches of every round on the line. */
    val worked: StitchCounts,
    val producedTotal: Int?,
    val statedTotal: Int?,
    /** Increases in one round (the first, for a range). */
    val increases: Int,
    /** Decreases in one round (the first, for a range). */
    val decreases: Int,
    val flags: List<RoundFlag>,
) {
    val roundCount: Int get() = last - first + 1
    val needsReview: Boolean get() = flags.isNotEmpty()
}

enum class FlagKind {
    /** The stitches the round produces disagree with the stated total. */
    TOTAL_MISMATCH,

    /** The count was worked out from the round before ("around", "each", "remaining", "same") and no stated total confirms it. */
    UNVERIFIED_COUNT,

    /** Part of the round could not be read; the counts hold only what was read. */
    UNREADABLE_INSTRUCTION,

    /** "Around" or "remaining" with no earlier round to count from. */
    UNKNOWN_PREVIOUS_TOTAL,

    /** "Around" counted from the stated total, because there was no earlier round; the total could not be checked. */
    COUNT_FROM_STATED_TOTAL,

    /** The rounds of a range do not all work the same stitches. */
    ROUNDS_DIFFER,

    /** The round number does not follow the one before it. */
    ROUND_SEQUENCE,

    /** A round number with no stitches. */
    NO_STITCHES,

    /** An upper case line inside a part made more than once may have started a new part; the round was kept in the first. */
    UNCERTAIN_PART,

    /** The pattern says it is written in UK terms, and the stitches were read in US terms. */
    UK_TERMS,

    /** A volta trabalha em mais pontos do que a volta anterior tem: a leitura ou a receita está errada. */
    MORE_THAN_PREVIOUS,

    /** Um grupo entre parênteses no fim da linha tanto pode ser o total da volta quanto mais pontos. */
    AMBIGUOUS_GROUP,
}

/** Why a round needs the maker's review. [detail] is written for the maker, in Portuguese. */
data class RoundFlag(val kind: FlagKind, val detail: String)

/** A pasted line kept as it was, because it is neither a part name nor a round. */
data class UnreadLine(val lineNumber: Int, val text: String)
