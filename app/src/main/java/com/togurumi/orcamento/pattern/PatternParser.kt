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
            val (stated, instructions, ambiguous) = read(foldedBody)
            rounds += countRound(
                lineNumber, line, label.first, label.last, inferred = false, instructions, stated.total, stated.unreadTotal,
                invalidRange = label.invalidRange, ambiguous = ambiguous,
            )
        }

        /** A line with no round number counts as the next round only when it reads cleanly and ends with a stated total. */
        fun addUnlabeledRound(lineNumber: Int, line: String, folded: String): Boolean {
            val (stated, instructions, ambiguous) = read(folded)
            if (stated.total == null || stated.unreadTotal != null || ambiguous != null) return false
            if (!readsCleanly(instructions)) return false
            val number = (rounds.lastOrNull()?.last ?: 0) + 1
            rounds += countRound(lineNumber, line, number, number, inferred = true, instructions, stated.total, null)
            return true
        }

        /**
         * Separa o total da volta das instruções, sempre pela mesma regra.
         *
         * Um grupo entre parênteses, colchetes ou chaves que só tem um número (com ou sem o nome do ponto,
         * "pontos" ou "total") é candidato a total, esteja onde estiver na linha e venha o que vier depois,
         * a não ser que esteja ligado ao que vem antes por "+", "&", "e" ou "and": aí é mais pontos.
         * Um candidato nunca é somado em silêncio como pontos trabalhados: ou é o total, ou leva aviso.
         * O texto depois do total é lido sozinho, como mais pontos (um pbx para fechar) ou como instruções
         * sem pontos (trocar de cor, cortar o fio, encher, arrematar). A decisão não usa a volta anterior.
         */
        private fun read(original: String): Reading = readPieces(original).let {
            it.copy(instructions = RoundInstructions.resolveJoins(it.instructions))
        }

        private fun readPieces(original: String): Reading {
            val text = Vocabulary.normaliseStitches(original)
            val candidates = StatedTotal.candidates(text)
            val group = candidates.firstOrNull() ?: return readWithoutGroup(text)

            val before = text.substring(0, group.range.first)
            var after = text.substring(group.range.last + 1)
            // Outros grupos só com número depois do primeiro nunca são pontos: saem da conta e levam aviso.
            val extras = candidates.drop(1)
            for (extra in extras.asReversed()) {
                val start = extra.range.first - group.range.last - 1
                after = after.removeRange(start, start + extra.text.length)
            }
            val extraNote = extras.takeIf { it.isNotEmpty() }?.let { list ->
                "A linha tem mais de um total: ${(listOf(group) + list).joinToString(", ") { "\"${it.text}\"" }}; usei o primeiro e não somei os outros"
            }
            fun note(vararg notes: String?) = notes.filterNotNull().joinToString("; ").ifEmpty { null }

            val beforeItems = RoundInstructions.parse(StatedTotal.withoutFinish(before))
            val total = group.count
                ?: return Reading(
                    StatedTotal.Split(null, before, unreadTotal = group.text),
                    beforeItems + RoundInstructions.parse(after),
                    extraNote,
                )
            val stitch = group.stitch
            if (stitch != null && !works(beforeItems, stitch)) {
                // "(18 pa)" numa volta só de pb: pode ser o total ou mais pontos; conta como pontos, com aviso.
                return Reading(
                    StatedTotal.Split(null, text),
                    beforeItems + RoundInstructions.parse(group.text) + RoundInstructions.parse(after),
                    note(
                        "O grupo \"${group.text}\" pode ser o total da volta ou mais pontos; contei como mais pontos",
                        extraNote,
                    ),
                )
            }
            if (group.afterComma && stitch != null) {
                // "6 pb, (6 pb)": a vírgula não diz se o grupo repete a contagem ou é mais pontos; não somo.
                return Reading(
                    StatedTotal.Split(null, before),
                    beforeItems + afterWork(after),
                    note("O grupo \"${group.text}\" pode repetir a contagem da volta ou ser mais pontos; não somei", extraNote),
                )
            }

            val own = Tally(previousTotal).also { it.evaluate(beforeItems) }
            val afterItems = afterWork(after)
            val beforeDiffers = own.producedTotal != null && own.producedTotal != total &&
                afterItems.any { it is StitchRun || it is RepeatGroup }
            return Reading(
                StatedTotal.Split(total, before),
                beforeItems + afterItems,
                note(
                    if (beforeDiffers) "Os pontos antes de \"${group.text}\" somam ${own.producedTotal}, não $total; confira" else null,
                    extraNote,
                ),
            )
        }

        /**
         * O texto depois do total, lido sozinho e sem descartar nada: o que é ponto conta, o que é reconhecido
         * como instrução sem pontos (acabamento, troca de cor, virar) sai da conta, e o resto fica para
         * conferência, com aviso.
         */
        private fun afterWork(after: String): List<Instruction> = RoundInstructions.parse(StatedTotal.withoutFinish(after))

        /** Sem grupo só com número: o total pode vir escrito com "=", "->", "-" ou "total:" no fim da linha. */
        private fun readWithoutGroup(text: String): Reading {
            StatedTotal.bareAfterRepeat(text)?.let { bare ->
                // "(1 pb, aum) x6 18 pb": o número logo depois da multiplicação pode ser o total sem parênteses.
                val beforeItems = RoundInstructions.parse(bare.before)
                val own = Tally(null).also { it.evaluate(beforeItems) }
                val repeats = own.producedTotal == bare.count && own.problems.isEmpty()
                return Reading(
                    StatedTotal.Split(null, bare.before),
                    if (repeats) beforeItems else RoundInstructions.parse(text),
                    if (repeats) "\"${bare.text}\" pode ser o total da volta escrito sem parênteses ou mais pontos; não somei"
                    else "\"${bare.text}\" pode ser o total da volta escrito sem parênteses ou mais pontos; contei como mais pontos",
                )
            }
            val stated = StatedTotal.extract(text)
            val instructions = RoundInstructions.parse(stated.body)
            val typed = stated.typedStitch
            if (typed != null && !works(instructions, typed)) {
                val group = text.removePrefix(stated.body.trimEnd()).trim()
                return Reading(
                    StatedTotal.Split(null, text),
                    RoundInstructions.parse(text),
                    "O grupo \"$group\" no fim da linha pode ser o total da volta ou mais pontos; contei como mais pontos",
                )
            }
            return Reading(stated, instructions)
        }

        /** [ambiguous]: um grupo no fim da linha que tanto pode ser o total quanto mais pontos. */
        private data class Reading(
            val stated: StatedTotal.Split,
            val instructions: List<Instruction>,
            val ambiguous: String? = null,
        )

        private fun works(items: List<Instruction>, type: StitchType): Boolean = items.any {
            when (it) {
                is StitchRun -> it.type == type
                is RepeatGroup -> works(it.items, type)
                else -> false
            }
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
            ambiguous: String? = null,
        ): PatternRound {
            val flags = mutableListOf<RoundFlag>()
            ambiguous?.let { flags += RoundFlag(FlagKind.AMBIGUOUS_GROUP, it) }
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
            tallies.firstOrNull { it.available != null && it.consumed > it.available }?.let {
                flags += RoundFlag(
                    FlagKind.MORE_THAN_PREVIOUS,
                    "A volta trabalha em ${it.consumed} pontos, mas a volta anterior tem ${it.available}",
                )
            }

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
    data class Split(val total: Int?, val body: String, val unreadTotal: String? = null, val typedStitch: StitchType? = null)

    private const val UNIT = """(?:\s*(?:sts?|stitches|pts?|pontos?|p))?"""
    // "total" escrito junto do número: "(total: 18)", "(total de 18 pontos)", "(18 pontos no total)".
    private const val TOTAL_WORD = """(?:total(?:\s+de)?\s*:?\s*)?"""
    private const val IN_TOTAL = """(?:\s+(?:no\s+|in\s+)?total)?"""
    private val trailing = Regex("""(?:=|=>|->|→|\s-|(?:(?:\s-|[,;=])\s*)?\btotal(?:\s+de)?\s*:?)\s*(\d+)$UNIT\s*[.;]?\s*$""")

    // Total escrito com o nome do ponto depois de um sinal, como "= 18 pb" ou "-> 18 sc", no fim da linha.
    // Os totais entre parênteses são lidos por [candidates].
    private const val TYPED = """\s*(sc|pb|hdc|mpa|dc|pa|tr|pad)s?"""
    private val typedAtEnd = Regex(
        """(?:=|=>|->|→|\s-)\s*(\d+)$TYPED\s*[.;]?\s*$""",
    )

    // Um sinal no fim da linha logo depois de "+", "&", "e", "and" ou vírgula não é total.
    private val joinedBefore = Regex("""(?:[,;+&(\[{]|\b(?:and|e|then|depois))\s*$""")

    // Instruções sem pontos que podem fechar a linha ou vir depois do total: acabamento, troca de cor e virar,
    // como em "(18 pb), arremate", "(6). Feche e corte o fio, deixando uma ponta longa." ou "(12), troque de cor".
    // A cor que a linha nomeia depois de "cor" ou "colour", com um tom: "cor azul claro", "colour dark green".
    private const val SAID_COLOUR =
        """(?:(?:light|dark|pale|bright|baby|pastel|deep)\s+)?[a-z]+(?:\s+(?:clar[oa]s?|escur[oa]s?|bebe|pastel|neon))?"""
    private const val FINISH =
        """(?:arremat\w*|finaliz\w*|fech\w*|corte\s+o\s+fio|cortar\s+o\s+fio|corte|cortar|ench\w*|prend\w*|""" +
            """(?:finish|fasten|tie)(?:ed)?\s+off|stuff(?:ing)?|cut\s+(?:the\s+)?yarn|weave\s+in(?:\s+(?:the\s+)?ends?)?|""" +
            """(?:troque|troca|trocar|mude|mudar)\s+(?:de\s+cor|para\s+(?:a\s+)?cor\s+$SAID_COLOUR|(?:a\s+)?cor\s+$SAID_COLOUR)|""" +
            """change\s+(?:colou?rs?|to\s+colou?r\s+$SAID_COLOUR)|vire|virar|turn)"""
    private const val FILLER =
        """(?:e|and|then|depois|o|a|os|as|the|fio|yarn|com|with|fibra|enchimento|deixando|deixe|leaving|leave|""" +
            """uma|um|ponta|longa|longo|long|tail|end|ends|para|pra|for|costura|costurar|sewing|a\s+peca|bem|firme|""" +
            """no|na|primeiro|primeira|ponto|in|into|first|st|stitch|top|of|firmly|well|lightly|""" +
            """da|do|cor|anterior)"""
    private val finishingTail = Regex(
        // "Para fechar", "para virar" e "to turn" dizem para que serve o ponto antes delas: ficam com ele.
        """(?:\s*[,.;:!]\s*|\s+)(?:(?:e|and|then|depois)\s+)?(?<!(?:para|pra|to)\s)$FINISH(?:\s*,?\s*$FILLER\b|\s*,?\s*$FINISH)*[\s.,;:!]*$""",
    )
    private val endPunctuation = Regex("""[\s.,;:!]+$""")

    /** A linha sem as palavras de acabamento e a pontuação do fim, que não mudam a contagem. */
    fun withoutFinish(text: String): String {
        var s = " $text"
        while (true) {
            val m = finishingTail.find(s) ?: break
            // Só sai o que não pode ser ponto: "troque para pa" fica e é lido.
            if (Vocabulary.erasesWork(m.value, "")) break
            s = s.substring(0, m.range.first)
        }
        return endPunctuation.replace(s, "").trimStart()
    }

    fun extract(folded: String): Split {
        val core = withoutFinish(folded)
        val m = trailing.find(core) ?: typed(core) ?: return Split(null, core)
        val body = core.removeRange(m.range)
        val numbers = m.groupValues.drop(1).filter { it.isNotEmpty() && it[0].isDigit() }
        val total = readQuantity(numbers.first()) ?: return Split(null, body, m.value.trim())
        val stitch = m.groupValues.drop(1).firstOrNull { it.isNotEmpty() && !it[0].isDigit() }
        return Split(total, body, typedStitch = stitch?.let { Vocabulary.baseStitch[it] })
    }

    /** Um grupo só com número, candidato a total: "(18)", "(18 pb)", "[24 pontos]", "(total: 18)". */
    data class Candidate(val range: IntRange, val text: String, val count: Int?, val stitch: StitchType?, val afterComma: Boolean)

    private val numberGroup = Regex(
        """([(\[{])\s*$TOTAL_WORD(\d+)\s*(?:(?:sts?|stitches|pts?|pontos?|p)\b|(sc|pb|hdc|mpa|dc|pa|tr|pad)s?\b)?$IN_TOTAL\s*([)\]}])""",
    )

    // Ligado ao que vem antes por "+", "&", "e" ou "and", ou dentro de outro grupo: são pontos, não total.
    private val joinedToWork = Regex("""(?:[+&(\[{]|\b(?:and|e))\s*$""")

    // Seguido de multiplicação, como "(2 pb) x6", o grupo é pontos repetidos.
    private val repeatedAfter = Regex("""^\s*(?:x\s*\d|\d+\s*(?:x|vezes|times)\b|vezes\b|times\b|repita\b|repeat\b)""")
    private val commaBefore = Regex("""[,;]\s*$""")
    private val pairs = mapOf("(" to ")", "[" to "]", "{" to "}")

    fun candidates(text: String): List<Candidate> = numberGroup.findAll(text).mapNotNull { m ->
        if (pairs[m.groupValues[1]] != m.groupValues[4]) return@mapNotNull null
        val before = text.substring(0, m.range.first)
        if (joinedToWork.containsMatchIn(before)) return@mapNotNull null
        if (repeatedAfter.containsMatchIn(text.substring(m.range.last + 1))) return@mapNotNull null
        Candidate(
            range = m.range,
            text = m.value.trim(),
            count = readQuantity(m.groupValues[2]),
            stitch = m.groupValues[3].takeIf { it.isNotEmpty() }?.let { Vocabulary.baseStitch[it] },
            afterComma = commaBefore.containsMatchIn(before),
        )
    }.toList()

    /** "N ponto" sozinho no fim da linha, logo depois de uma multiplicação, sem vírgula nem "+" entre eles. */
    data class Bare(val before: String, val count: Int, val text: String)

    private val bareAfterRepeat = Regex("""(?:\bx\s*\d+|\bvezes|\btimes)\s+((\d+)$TYPED)\s*$""")

    fun bareAfterRepeat(text: String): Bare? {
        val core = withoutFinish(text)
        val m = bareAfterRepeat.find(core) ?: return null
        val count = readQuantity(m.groupValues[2]) ?: return null
        return Bare(core.substring(0, m.groups[1]!!.range.first), count, m.groupValues[1].trim())
    }

    private fun typed(folded: String): MatchResult? {
        val m = typedAtEnd.find(folded) ?: return null
        val before = folded.substring(0, m.range.first)
        return m.takeIf { before.isNotBlank() && !joinedBefore.containsMatchIn(before) }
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
