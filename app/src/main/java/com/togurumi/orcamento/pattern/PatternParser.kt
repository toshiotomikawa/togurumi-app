package com.togurumi.orcamento.pattern

/**
 * Reads an amigurumi pattern pasted by the maker, in Portuguese or English: part names ("Head", "Braço x2")
 * and numbered rounds ("R1: 6 sc in MR (6)", "C4: (2 pb, aum) x6 (24)", "R5-9: sc around (24)").
 *
 * The parser never guesses: a round whose stitches disagree with its stated total is flagged, and a line it
 * cannot read is kept in [PatternPart.unreadLines].
 */
object PatternParser {

    /** "UK terms", "termos britânicos": the pattern's stitch names mean other stitches, which this parser does not read. */
    private val ukTerms = Regex(
        """\b(?:uk|british)\s+(?:crochet\s+)?(?:terms|terminology)\b""" +
            """|\b(?:termos|terminologia)\s+(?:do\s+|em\s+)?(?:uk|reino\s+unido|britanic[oa]s?|ingles(?:es)?\s+britanic[oa]s?)\b""",
    )

    fun parse(text: String): ParsedPattern {
        val parts = mutableListOf<PartBuilder>()
        var current = PartBuilder(name = null, repeat = 1, lineNumber = null)
        parts += current
        var inUkTerms = false

        for ((index, raw) in text.lines().withIndex()) {
            val lineNumber = index + 1
            val line = cleanLine(raw)
            if (line.isEmpty()) continue
            val folded = fold(line)

            val label = RoundLabel.match(folded)
            if (label != null) {
                val body = folded.substring(label.bodyStart)
                current.addRound(lineNumber, line, label, body)
                continue
            }
            if (ukTerms.containsMatchIn(folded)) {
                inUkTerms = true
                current.unread += UnreadLine(lineNumber, raw.trim())
                continue
            }
            val header = PartHeader.match(raw.trim())
            if (header != null && (header.certain || current.repeat == 1)) {
                current = PartBuilder(header.name, header.repeat, lineNumber)
                parts += current
                continue
            }
            if (header != null) {
                // "CHANGE COLOR", "**CHANGE COLOR**" or "CHANGE COLOR:" inside "Arm x2" may not be a new part:
                // the repeat is kept and the next round says so.
                val unread = UnreadLine(lineNumber, raw.trim())
                current.unread += unread
                current.uncertainBoundary = unread
                continue
            }
            if (!current.addUnlabeledRound(lineNumber, line, folded)) current.unread += UnreadLine(lineNumber, raw.trim())
        }
        val kept = parts.filter { it.name != null || it.rounds.isNotEmpty() || it.unread.isNotEmpty() }
        val built = kept.map { it.build() }
        if (!inUkTerms) return ParsedPattern(built)
        val uk = RoundFlag(FlagKind.UK_TERMS, "O molde diz usar termos britânicos (UK), mas os pontos foram lidos em termos americanos")
        return ParsedPattern(built.map { part -> part.copy(rounds = part.rounds.map { it.copy(flags = it.flags + uk) }) })
    }

    /** The most rounds one line may name ("R5-9"); a longer range is not a real pattern line. */
    private const val MAX_ROUND_RANGE = 1_000

    private val bullet = Regex("""^[•·▪-]\s+""")
    private val bold = Regex("""\*\*(.+?)\*\*|__(.+?)__""")

    /**
     * Trims the line and drops list bullets and paired markdown bold, which carry no meaning for the count.
     * A lone "**" stays, and the round reader flags it.
     */
    private fun cleanLine(raw: String): String =
        bold.replace(bullet.replace(raw.trim(), "")) { it.groupValues[1].ifEmpty { it.groupValues[2] } }.trim()

    private class PartBuilder(val name: String?, val repeat: Int, val lineNumber: Int?) {
        val rounds = mutableListOf<PatternRound>()
        val unread = mutableListOf<UnreadLine>()

        /** An upper case line that might have started a new part, to be named on the next round. */
        var uncertainBoundary: UnreadLine? = null

        private val previousTotal: Int? get() = rounds.lastOrNull()?.let { it.statedTotal ?: it.producedTotal }

        fun addRound(lineNumber: Int, line: String, label: RoundLabel.Label, foldedBody: String) {
            val stated = StatedTotal.extract(foldedBody)
            val instructions = RoundInstructions.parse(stated.body)
            rounds += countRound(
                lineNumber, line, label.first, label.last, inferred = false, instructions, stated.total, stated.unreadTotal,
                invalidRange = label.invalidRange,
            )
        }

        /** A line with no round number counts as the next round only when it reads cleanly and ends with a stated total. */
        fun addUnlabeledRound(lineNumber: Int, line: String, folded: String): Boolean {
            val stated = StatedTotal.extract(folded)
            if (stated.total == null || stated.unreadTotal != null) return false
            val instructions = RoundInstructions.parse(stated.body)
            if (!readsCleanly(instructions)) return false
            val number = (rounds.lastOrNull()?.last ?: 0) + 1
            rounds += countRound(lineNumber, line, number, number, inferred = true, instructions, stated.total, null)
            return true
        }

        private fun readsCleanly(items: List<Instruction>): Boolean {
            var stitches = false
            fun walk(list: List<Instruction>): Boolean = list.all {
                when (it) {
                    is Unreadable -> false
                    is StitchRun -> { stitches = true; it.unknownWords.isEmpty() }
                    is RepeatGroup -> walk(it.items)
                    is Ignored -> true
                }
            }
            return walk(items) && stitches
        }

        private fun countRound(
            lineNumber: Int,
            line: String,
            first: Int,
            last: Int,
            inferred: Boolean,
            instructions: List<Instruction>,
            stated: Int?,
            unreadTotal: String?,
            invalidRange: Boolean = false,
        ): PatternRound {
            val flags = mutableListOf<RoundFlag>()
            uncertainBoundary?.let {
                flags += RoundFlag(
                    FlagKind.UNCERTAIN_PART,
                    "A linha ${it.lineNumber} (\"${it.text}\") pode começar uma nova parte; contei esta volta em ${name ?: "a parte anterior"}",
                )
                uncertainBoundary = null
            }
            if (unreadTotal != null) {
                flags += RoundFlag(FlagKind.UNREADABLE_INSTRUCTION, "O total indicado \"$unreadTotal\" não é uma quantidade válida")
            }
            if (stated == null && RoundInstructions.unclearRepeat(instructions)) {
                flags += RoundFlag(
                    FlagKind.UNREADABLE_INSTRUCTION,
                    "Não está claro o que a multiplicação repete; sem o total da volta, confira a contagem",
                )
            }
            if (invalidRange || last - first >= MAX_ROUND_RANGE) {
                flags += RoundFlag(FlagKind.UNREADABLE_INSTRUCTION, "O intervalo de voltas desta linha não é válido; não contei")
                return PatternRound(lineNumber, line, first, last, inferred, StitchCounts.EMPTY, StitchCounts.EMPTY, null, stated, 0, 0, flags)
            }
            rounds.lastOrNull()?.let { previous ->
                if (first != previous.last + 1) {
                    flags += RoundFlag(FlagKind.ROUND_SEQUENCE, "Depois da volta ${previous.last} vem a volta $first")
                }
            }

            val tallies = mutableListOf<Tally>()
            var available = previousTotal
            for (round in first..last) {
                var tally = Tally(available).also { it.evaluate(instructions) }
                if (tally.needsPrevious && available == null && round == first) {
                    val fromStated = Tally.availableFromStated(instructions, stated)
                    if (fromStated != null) {
                        tally = Tally(fromStated).also { it.evaluate(instructions) }
                        flags += RoundFlag(
                            FlagKind.COUNT_FROM_STATED_TOTAL,
                            "Sem volta anterior, contei a partir do total indicado ($stated); o total não pôde ser conferido",
                        )
                    }
                }
                tallies += tally
                available = tally.producedTotal ?: stated
            }

            if (tallies.any { it.needsPrevious }) {
                flags += RoundFlag(
                    FlagKind.UNKNOWN_PREVIOUS_TOTAL,
                    "Não sei quantos pontos tem a volta anterior, então não contei o que é feito em volta",
                )
            }
            if (stated == null && tallies.any { it.usedPrevious }) {
                flags += RoundFlag(
                    FlagKind.UNVERIFIED_COUNT,
                    "Sem total indicado, a contagem depende da volta anterior e não pôde ser conferida",
                )
            }
            tallies.flatMap { it.problems }.distinct().forEach { flags += RoundFlag(FlagKind.UNREADABLE_INSTRUCTION, it) }

            val perRound = tallies.map { StitchCounts.of(it.worked) }
            val worked = perRound.fold(StitchCounts.EMPTY) { sum, counts -> sum + counts }
            if (worked.isEmpty()) flags += RoundFlag(FlagKind.NO_STITCHES, "Nenhum ponto lido nesta volta")
            if (perRound.distinct().size > 1) {
                flags += RoundFlag(FlagKind.ROUNDS_DIFFER, "As voltas $first a $last não trabalham os mesmos pontos")
            }

            val produced = tallies.last().producedTotal
            if (stated != null && produced != null && stated != produced) {
                flags += RoundFlag(FlagKind.TOTAL_MISMATCH, "A volta produz $produced pontos, mas o total indicado é $stated")
            }

            return PatternRound(
                lineNumber = lineNumber,
                text = line,
                first = first,
                last = last,
                numberInferred = inferred,
                workedPerRound = perRound.first(),
                worked = worked,
                producedTotal = produced,
                statedTotal = stated,
                increases = tallies.first().increases,
                decreases = tallies.first().decreases,
                flags = flags,
            )
        }

        fun build() = PatternPart(name, repeat, lineNumber, rounds.toList(), unread.toList())
    }
}

/** The round number at the start of a line: "R1:", "Rnd 3:", "C4:", "R5-9:", "Rounds 5 to 9", "1ª volta:", "5.". */
internal object RoundLabel {

    /** [invalidRange]: the line names a range whose end is not a real round number, such as "R1-9999999999" or "R5-3". */
    data class Label(val first: Int, val last: Int, val bodyStart: Int, val invalidRange: Boolean = false)

    private const val P = """(?:rounds?|rnds?|rds?|rows?|r|carreiras?|carr|c|voltas?|vt|v|rodadas?|fileiras?)"""
    private const val SEP = """(?:\s*[:.)\-]\s*|\s+|$)"""

    private val forms = listOf(
        Regex("""^$P\.?\s*(\d+)[-~]$P?\.?\s*(\d+)$SEP"""),
        Regex("""^$P\.?\s*(\d+)\s+(?:to|thru|through|a|ate|e)\s+$P?\.?\s*(\d+)$SEP"""),
        Regex("""^$P\.?\s*(\d+)\s*[-~]\s*$P?\.?\s*(\d+)\s*[:.)]\s*"""),
        Regex("""^$P\.?\s*(\d+)()$SEP"""),
        Regex("""^(\d+)\s*[ao]?\s*(?:(?:-|ate|a|e)\s*(\d+)\s*[ao]?\s*)?(?:voltas?|carreiras?|rodadas?|rounds?|rows?|rnds?|fileiras?)\b\s*[:.)\-]?\s*"""),
        Regex("""^(\d+)(?:\s*[-~]\s*(\d+))?\s*[:.)]\s*"""),
    )

    fun match(folded: String): Label? {
        for (regex in forms) {
            val m = regex.find(folded) ?: continue
            val first = readQuantity(m.groupValues[1]) ?: continue
            val end = m.groupValues[2]
            val last = if (end.isEmpty()) first else readQuantity(end)
            if (last == null || last < first) return Label(first, first, m.range.last + 1, invalidRange = true)
            return Label(first, last, m.range.last + 1)
        }
        return null
    }
}

/** The total a pattern writes at the end of a round: "(18)", "[18]", "(18 sts)", "(18 pontos)", "= 18", "- 18". */
internal object StatedTotal {

    /** [unreadTotal] is a total written so large that it is not a real count, such as "(9999999999)". */
    data class Split(val total: Int?, val body: String, val unreadTotal: String? = null)

    private const val UNIT = """(?:\s*(?:sts?|stitches|pts?|pontos?|p))?"""
    private val bracketed = Regex("""\(\s*(\d+)$UNIT\s*\)|\[\s*(\d+)$UNIT\s*]|\{\s*(\d+)$UNIT\s*}""")
    private val trailing = Regex("""(?:=|->|→|\s-)\s*(\d+)$UNIT\s*[.;]?\s*$""")

    fun extract(folded: String): Split {
        val m = bracketed.findAll(folded).lastOrNull() ?: trailing.find(folded) ?: return Split(null, folded)
        val body = folded.removeRange(m.range)
        val digits = m.groupValues.drop(1).first { it.isNotEmpty() }
        val total = readQuantity(digits) ?: return Split(null, body, m.value.trim())
        return Split(total, body)
    }
}

/** A part name on a line of its own: "Head", "Cabeça:", "## Corpo", "Arm x2", "Orelhas (faça 2)". */
internal object PartHeader {

    /**
     * [certain]: a known part word ("Head", "Braço") or a count of pieces ("x2") says it is a part. Capitals,
     * bold or a colon alone may be an instruction such as "CHANGE COLOR:", so they do not end a repeated part.
     */
    data class Header(val name: String, val repeat: Int, val certain: Boolean)

    private val repeatForms = listOf(
        Regex("""[\s\-(]*(?:x\s*(\d+)|(\d+)\s*x)\s*\)?\s*$"""),
        Regex(
            """[\s\-(]*(?:make|faca|fazer|faz|crochet|croche|repeat|repetir)\s*(\d+)()""" +
                """\s*(?:pieces?|pecas?|unidades?|vezes|times|x)?\s*\)?\s*$""",
        ),
        Regex("""[\s\-(]*(\d+)()\s*(?:pieces?|pecas?|unidades?)\s*\)?\s*$"""),
    )

    private val partWords = setOf(
        "head", "body", "arm", "arms", "leg", "legs", "ear", "ears", "tail", "snout", "muzzle", "nose", "eye", "eyes",
        "wing", "wings", "foot", "feet", "hand", "hands", "hat", "horn", "horns", "beak", "mane", "hair", "cheek",
        "cheeks", "belly", "shell", "fin", "fins", "paw", "paws", "part", "piece",
        "cabeca", "corpo", "braco", "bracos", "perna", "pernas", "orelha", "orelhas", "rabo", "cauda", "focinho",
        "nariz", "olho", "olhos", "asa", "asas", "pe", "pes", "mao", "maos", "chapeu", "chifre", "chifres", "bico",
        "juba", "cabelo", "bochecha", "bochechas", "barriga", "casco", "nadadeira", "nadadeiras", "pata", "patas",
        "parte", "peca",
    )

    private val markdownHeading = Regex("""^#+\s*""")
    private val wordSplit = Regex("""\s+""")

    fun match(raw: String): Header? {
        var line = raw
        var markdown = false
        markdownHeading.find(line)?.let { line = line.substring(it.range.last + 1); markdown = true }
        if (line.contains("**") || line.contains("__")) {
            line = line.replace("**", "").replace("__", "")
            markdown = true
        }
        line = line.trim()
        val colon = line.endsWith(":")
        if (colon) line = line.dropLast(1).trim()

        val folded = fold(line)
        var repeat = 1
        var nameEnd = line.length
        for (regex in repeatForms) {
            val m = regex.find(folded) ?: continue
            repeat = readQuantity(m.groupValues[1].ifEmpty { m.groupValues[2] }) ?: continue
            nameEnd = m.range.first
            break
        }
        val name = line.substring(0, nameEnd).trim().trim('-', ':', '(', ' ')
        if (name.isEmpty() || name.length > 40 || repeat < 1 || name.any { it.isDigit() }) return null
        val words = wordSplit.split(fold(name)).filter { it.isNotEmpty() }
        if (words.size > 6 || hasStitches(fold(name))) return null

        val letters = name.filter { it.isLetter() }
        val allCaps = letters.length >= 2 && letters.all { it.isUpperCase() }
        val knownPart = words.first().trim(',', '.', '(', ')') in partWords
        return if (colon || repeat > 1 || markdown || allCaps || knownPart) Header(name, repeat, certain = knownPart || repeat > 1) else null
    }

    private fun hasStitches(folded: String): Boolean {
        fun any(list: List<Instruction>): Boolean = list.any {
            it is StitchRun || (it is RepeatGroup && any(it.items))
        }
        return any(RoundInstructions.parse(folded))
    }
}
