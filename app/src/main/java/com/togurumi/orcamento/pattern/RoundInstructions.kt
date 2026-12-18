package com.togurumi.orcamento.pattern

/** What one round's text says to work, before counting. */
internal sealed interface Instruction

/** A run of stitches of one type, such as "2 sc", "inc", "dec" or "6 sc in MR". */
internal data class StitchRun(
    val type: StitchType,
    val kind: Kind,
    val count: Int?,
    val multiplier: Int,
    val place: Place,
    val join: Boolean,
    val unknownWords: List<String>,
) : Instruction

/** Stitches in brackets or between asterisks, worked [repeat] times. */
internal data class RepeatGroup(val items: List<Instruction>, val repeat: Repeat) : Instruction

/** Words with no stitch count, such as "turn" or "fasten off". */
internal data class Ignored(val text: String) : Instruction

/** A piece of the round that could not be read. */
internal data class Unreadable(val text: String) : Instruction

internal enum class Kind { PLAIN, INCREASE, DECREASE }

internal sealed interface Place {
    /** One stitch into each stitch, the default. */
    data object Default : Place
    data object MagicRing : Place
    /** All the stitches of the run go into one stitch: "2 sc in next st". */
    data object OneStitch : Place
    /**
     * "Sl st in next sc", "pbx no próximo pb": closes the round when no later piece of the round works stitches,
     * otherwise goes into one stitch. [RoundInstructions.resolveJoins] decides, once the round is split into pieces.
     */
    data object NextOrJoin : Place

    /** "In first st", "to first dc", "no 1º ponto": a slip stitch there joins the round; any other stitch goes into one stitch. */
    data object First : Place
    /** "In the same st": the stitch the run before went into, so no stitch of the round before is used up. */
    data object Same : Place
    /** "In next 3 sts". */
    data class Next(val stitches: Int) : Place
    /** "Around", "em volta", "in the remaining sts": every stitch not yet worked. A number with it is ambiguous. */
    data object Around : Place
    /** "In each st", "em todos os pontos": every stitch not yet worked, a number being the stitches in each. */
    data object Each : Place
    /** "In each st to last st", "across to last st": every stitch not yet worked but the last, one stitch in each. */
    data object AllButLast : Place
}

internal sealed interface Repeat {
    data class Times(val n: Int) : Repeat
    data object Around : Repeat
    /** "(sc, dc) in each st": the whole group goes into every stitch not yet worked. */
    data object Each : Repeat
}

/** The largest number read from a pattern. Anything above it is not a real count and is set aside for review. */
internal const val MAX_QUANTITY = 10_000

/** Reads a number from a pattern, or null when it is not a number or above [MAX_QUANTITY]. */
internal fun readQuantity(digits: String): Int? = digits.toIntOrNull()?.takeIf { it <= MAX_QUANTITY }

internal object RoundInstructions {

    fun parse(foldedBody: String): List<Instruction> = parseSequence(convertAsterisks(Vocabulary.prepare(foldedBody)))

    /**
     * Decide, depois de a volta estar dividida em peças, se cada pbx no próximo ponto fecha a volta. Fecha quando
     * nenhuma peça depois dele trabalha pontos (ponto, aumento, diminuição ou repetição, com o número escrito ou
     * não); instruções sem pontos, correntinhas e outros pbx não contam como trabalho. Se uma peça depois dele
     * não foi lida, não dá para saber: o pbx vai num ponto e a volta fica para conferência.
     */
    fun resolveJoins(items: List<Instruction>): List<Instruction> {
        if (items.none { it is StitchRun && it.place == Place.NextOrJoin }) return items
        val result = mutableListOf<Instruction>()
        items.forEachIndexed { i, item ->
            if (item !is StitchRun || item.place != Place.NextOrJoin) {
                result += item
                return@forEachIndexed
            }
            val later = items.drop(i + 1)
            when {
                later.any { it is Unreadable } -> {
                    result += item.copy(place = Place.OneStitch)
                    result += Unreadable("pbx no próximo ponto (não dá para saber se fecha a volta)")
                }
                later.any { worksStitches(it) } -> result += item.copy(place = Place.OneStitch)
                else -> result += item.copy(place = Place.Default, join = true)
            }
        }
        return result
    }

    private fun worksStitches(item: Instruction): Boolean = when (item) {
        is RepeatGroup -> true
        is StitchRun -> item.kind != Kind.PLAIN || (item.type != StitchType.CHAIN && item.type != StitchType.SLIP_STITCH)
        is Ignored, is Unreadable -> false
    }

    /**
     * True when a multiplier follows other stitches with no brackets, as in "sc, inc x6": it may repeat
     * the last stitch or everything before it. Only a stated total can settle which.
     */
    fun unclearRepeat(items: List<Instruction>): Boolean {
        val stitches = items.filter { it is StitchRun || it is RepeatGroup }
        return stitches.drop(1).any { it is StitchRun && it.multiplier != 1 } ||
            stitches.any { it is RepeatGroup && unclearRepeat(it.items) }
    }

    // "*sc, inc* x6" and "*sc, inc; repeat from * 5 more times" become brackets; the second must say how often.
    private const val STAR_REPEAT = "@REP_FROM_STAR"
    private val repeatFromStar = Regex(
        """\*([^*]*?)[\s,;.]*\b(?:rep(?:eat)?|repetir|repita|repete)\s+(?:from|desde|a\s+partir)\s*(?:do|de)?\s*\*""",
    )
    private val starPair = Regex("""\*([^*]+)\*""")

    private fun convertAsterisks(s: String): String {
        val converted = repeatFromStar.replace(s) { "(${it.groupValues[1]}) $STAR_REPEAT " }
        return starPair.replace(converted) { "(${it.groupValues[1]})" }
    }

    private val wordSeparators = listOf(" and ", " e ", " then ", " depois ")

    /** Splits on commas, semicolons, full stops, "+", "and" and "e" outside brackets. */
    private fun splitTopLevel(s: String): List<String> {
        val pieces = mutableListOf<String>()
        var depth = 0
        var start = 0
        var i = 0
        while (i < s.length) {
            val c = s[i]
            when {
                c == '(' || c == '[' || c == '{' -> depth++
                c == ')' || c == ']' || c == '}' -> depth = maxOf(0, depth - 1)
                depth == 0 && isSeparator(s, i) -> {
                    pieces += s.substring(start, i)
                    start = i + 1
                }
                depth == 0 && c == ' ' -> {
                    val word = wordSeparators.firstOrNull { s.startsWith(it, i) }
                    if (word != null) {
                        pieces += s.substring(start, i)
                        start = i + word.length
                        i = start
                        continue
                    }
                }
            }
            i++
        }
        pieces += s.substring(start)
        return pieces.map { it.trim() }.filter { it.isNotEmpty() }
    }

    private fun isSeparator(s: String, i: Int): Boolean = when (s[i]) {
        ',', ';', '+', '&' -> true
        '.' -> i + 1 == s.length || s[i + 1] == ' '
        else -> false
    }

    private fun parseSequence(s: String): List<Instruction> = withRepeats(splitTopLevel(s)).flatMap { parseItem(it) }

    // "(2 pb, 1 dim), repita mais 5 vezes": a piece that only says how often goes with the group just before it.
    private val repeatOnly = Regex(
        """^(?:rep(?:eat)?|repetir|repita|repete)\s*(?:mais\s+\d+\s+vez(?:es)?|\d+\s+more\s+times|\d+\s*(?:x|times|vezes|vez)|@AROUND|@EACH)\s*$""",
    )

    private fun withRepeats(items: List<String>): List<String> {
        val merged = mutableListOf<String>()
        for (item in items) {
            val previous = merged.lastOrNull()
            if (previous != null && previous.trimEnd().lastOrNull() in listOf(')', ']', '}') && repeatOnly.matches(item.trim())) {
                merged[merged.size - 1] = "$previous ${item.trim()}"
            } else {
                merged += item
            }
        }
        return merged
    }

    private val prefixMultiplier = Regex("""^(\d+)\s*(?:x|times|vezes|vez)\s*(?=[(\[{])""")

    private fun parseItem(item: String): List<Instruction> {
        var text = item
        var prefix: Int? = null
        prefixMultiplier.find(text)?.let {
            prefix = readQuantity(it.groupValues[1]) ?: return listOf(Unreadable(item))
            text = text.substring(it.range.last + 1)
        }
        if (text.isEmpty() || text[0] !in "([{") return parseRun(item)
        val close = matchingBracket(text) ?: return listOf(Unreadable(item))
        val inner = parseSequence(text.substring(1, close))
        var after = text.substring(close + 1).trim()
        val fromStar = after.startsWith(STAR_REPEAT)
        if (fromStar) after = after.removePrefix(STAR_REPEAT).trim()
        val (written, rest) = parseRepeat(after) ?: return listOf(Unreadable(item))
        // "*sc, inc; repeat from *" with no "around" or "5 more times": how often is not written.
        if (fromStar && written == null) return listOf(Unreadable(item))
        // "2x (sc, inc) x2": a count on both sides may mean 2 or 4 repeats, so it is not read.
        if (prefix != null && written != null) return listOf(Unreadable(item))
        val group = RepeatGroup(inner, written ?: Repeat.Times(prefix ?: 1))
        return listOf(group) + if (rest.isBlank()) emptyList() else parseItem(rest.trim())
    }

    /** Where the bracket that opens [s] closes, or null when the brackets do not pair up: "(sc, inc]" is not read. */
    private fun matchingBracket(s: String): Int? {
        val open = ArrayDeque<Char>()
        for (i in s.indices) {
            when (val c = s[i]) {
                '(' -> open.addLast(')')
                '[' -> open.addLast(']')
                '{' -> open.addLast('}')
                ')', ']', '}' -> {
                    if (open.removeLastOrNull() != c) return null
                    if (open.isEmpty()) return i
                }
            }
        }
        return null
    }

    private const val REP = """(?:rep(?:eat)?|repetir|repita|repete)"""
    private val repeatForms: List<Pair<Regex, (Int) -> Repeat>> = listOf(
        Regex("""^(?:x|\*)\s*(\d+)\b""") to { n -> Repeat.Times(n) },
        Regex("""^$REP?\s*(\d+)\s+more\s+times\b""") to { n -> Repeat.Times(n + 1) },
        Regex("""^$REP?\s*mais\s+(\d+)\s+vez(?:es)?\b""") to { n -> Repeat.Times(n + 1) },
        Regex("""^$REP?\s*(\d+)\s*(?:x|times|vezes|vez)\b""") to { n -> Repeat.Times(n) },
    )
    private val repeatAround = Regex("""^$REP?\s*@AROUND\b""")
    private val repeatEach = Regex("""^$REP?\s*@EACH\b""")

    /** The repeat written after a group, or null when its number is not a real count. */
    private fun parseRepeat(after: String): Pair<Repeat?, String>? {
        for ((regex, make) in repeatForms) {
            val m = regex.find(after) ?: continue
            val n = readQuantity(m.groupValues[1]) ?: return null
            return make(n) to after.substring(m.range.last + 1)
        }
        repeatAround.find(after)?.let { return Repeat.Around to after.substring(it.range.last + 1) }
        repeatEach.find(after)?.let { return Repeat.Each to after.substring(it.range.last + 1) }
        return null to after
    }

    private val brackets = Regex("""[(){}\[\]*]""")  // left in a run only when they do not pair up
    private val suffixMultiplier = Regex("""\bx\s*(\d+)\b""")
    private val leadingMultiplier = Regex("""\b(\d+)\s*x\b""")
    private val timesMultiplier = Regex("""\b(\d+)\s+(?:times|vezes|vez)\b""")
    // Hyphens, slashes and colons stay inside words: "sc/inc", "2-3" or ": 12" may carry a count, so they are not read.
    private val tokenSplit = Regex("""[\s'"!?]+""")

    private sealed interface Token {
        data class Number(val n: Int) : Token
        data class Base(val type: StitchType) : Token
        data object Inc : Token
        data object Dec : Token
        data class Mark(val place: Place) : Token
        data object Join : Token
        data class Multiply(val n: Int) : Token
        data object Skip : Token
        data class Unknown(val word: String) : Token
        /** A number above [MAX_QUANTITY]. */
        data object TooBig : Token
        /** "In 2nd ch from hook" (chains skipped) or "in each sc" (a place by stitch type): not counted by this parser. */
        data object Unsupported : Token
    }

    private fun tokenize(item: String): List<Token> {
        var s = suffixMultiplier.replace(item, " @MUL_$1 ")
        s = leadingMultiplier.replace(s, " @MUL_$1 ")
        s = timesMultiplier.replace(s, " @MUL_$1 ")
        return s.split(tokenSplit).map { it.trim('.', ',', ';') }.filter { it.isNotEmpty() }.map { word ->
            when {
                word.all { it.isDigit() } -> readQuantity(word)?.let { Token.Number(it) } ?: Token.TooBig
                word.startsWith("@MUL_") -> readQuantity(word.removePrefix("@MUL_"))?.let { Token.Multiply(it) } ?: Token.TooBig
                word.startsWith("@NEXT_") -> readQuantity(word.removePrefix("@NEXT_"))?.let { Token.Mark(Place.Next(it)) } ?: Token.TooBig
                word == "@MR" -> Token.Mark(Place.MagicRing)
                word == "@ONE" -> Token.Mark(Place.OneStitch)
                word == "@JOINNEXT" -> Token.Mark(Place.NextOrJoin)
                word == "@FIRST" -> Token.Mark(Place.First)
                word == "@SAME" -> Token.Mark(Place.Same)
                word == "@AROUND" -> Token.Mark(Place.Around)
                word == "@EACH" -> Token.Mark(Place.Each)
                word == "@BUTLAST" -> Token.Mark(Place.AllButLast)
                word == "@JOIN" -> Token.Join
                word == "@FROM_HOOK" || word == "@TYPED" -> Token.Unsupported
                word in Vocabulary.increase -> Token.Inc
                word in Vocabulary.decrease -> Token.Dec
                word in Vocabulary.ignorable -> Token.Skip
                else -> Vocabulary.baseStitch[word]?.let { Token.Base(it) } ?: Token.Unknown(word)
            }
        }
    }

    private class Head {
        val keywords = mutableListOf<Token>()
        val numbers = mutableListOf<Int>()
        val places = mutableListOf<Place>()
        val multipliers = mutableListOf<Int>()
        var join = false
        val unknown = mutableListOf<String>()
    }

    private fun isKeyword(t: Token) = t is Token.Base || t == Token.Inc || t == Token.Dec

    private fun isModifier(t: Token) = t == Token.Inc || t == Token.Dec

    /**
     * Stitch words written side by side. Each repeats a stitch ("inc inc inc") or a stitch with its
     * modifier ("sc dec sc dec", from "sc2tog sc2tog"); any other mix is not read, rather than guessed.
     */
    private fun splitCluster(cluster: List<Token>): List<List<Token>>? {
        if (cluster.all { it == cluster[0] }) return cluster.map { listOf(it) }
        val pair = cluster.take(2)
        val isPair = pair.size == 2 && pair.count { it is Token.Base } == 1 && pair.count(::isModifier) == 1
        val pairs = cluster.chunked(2)
        return if (isPair && pairs.all { it == pair }) pairs else null
    }

    /** Reads an item with no brackets. "2 sc 2 hdc" holds two runs; numbers go with the stitch they stand next to. */
    private fun parseRun(item: String): List<Instruction> {
        if (brackets.containsMatchIn(item)) return listOf(Unreadable(item))
        val tokens = tokenize(item)
        val meaningful = tokens.filter { it != Token.Skip }
        if (Token.TooBig in meaningful || Token.Unsupported in meaningful) return listOf(Unreadable(item))
        if (meaningful.none(::isKeyword)) {
            // Only words with no count, a magic ring or a join may stand alone; "em todos os pontos" alone says where, not what.
            // "Feche no primeiro ponto": the first stitch alone says where the round is joined.
            val standalone = meaningful.all { it == Token.Join || it == Token.Mark(Place.MagicRing) || it == Token.Mark(Place.First) }
            return listOf(if (standalone) Ignored(item) else Unreadable(item))
        }
        val numbersFirst = meaningful.first() is Token.Number
        val heads = mutableListOf<Head>()
        var pendingNumbers = mutableListOf<Int>()
        val earlyExtras = mutableListOf<Token>()
        val cluster = mutableListOf<Token>()
        fun closeCluster(): Boolean {
            if (cluster.isEmpty()) return true
            val units = splitCluster(cluster) ?: return false
            for ((i, unit) in units.withIndex()) {
                val head = Head().also { it.keywords += unit; heads += it }
                if (i == 0 && numbersFirst) {
                    head.numbers += pendingNumbers
                    pendingNumbers = mutableListOf()
                }
            }
            cluster.clear()
            return true
        }
        for (t in meaningful) {
            if (isKeyword(t)) {
                cluster += t
                continue
            }
            if (!closeCluster()) return listOf(Unreadable(item))
            val target = heads.lastOrNull()
            when (t) {
                is Token.Number -> if (numbersFirst || target == null) pendingNumbers += t.n else target.numbers += t.n
                is Token.Mark -> if (target == null) earlyExtras += t else target.places += t.place
                is Token.Multiply -> if (target == null) earlyExtras += t else target.multipliers += t.n
                Token.Join -> if (target == null) earlyExtras += t else target.join = true
                is Token.Unknown -> if (target == null) earlyExtras += t else target.unknown += t.word
                else -> Unit
            }
        }
        if (!closeCluster()) return listOf(Unreadable(item))
        val first = heads.first()
        for (t in earlyExtras) when (t) {
            is Token.Mark -> first.places += t.place
            is Token.Multiply -> first.multipliers += t.n
            Token.Join -> first.join = true
            is Token.Unknown -> first.unknown += t.word
            else -> Unit
        }
        if (pendingNumbers.isNotEmpty()) {
            // Numbers left after the last stitch when numbers come first ("sc, 2"), or before any stitch otherwise.
            if (numbersFirst) heads.last().numbers += pendingNumbers else first.numbers += pendingNumbers
        }
        return heads.map { toRun(it, item) }
    }

    private fun toRun(head: Head, item: String): Instruction {
        val bases = head.keywords.filterIsInstance<Token.Base>().map { it.type }.distinct()
        val inc = Token.Inc in head.keywords
        val dec = Token.Dec in head.keywords
        if (bases.size > 1 || (inc && dec) || head.numbers.size > 1 || head.places.size > 1 || head.multipliers.size > 1) {
            return Unreadable(item)
        }
        val count = head.numbers.firstOrNull()
        val type = bases.firstOrNull() ?: StitchType.SINGLE_CROCHET
        val slip = type == StitchType.SLIP_STITCH && !inc && !dec
        // The first stitch and the next stitch mean the same however they are written; what they do depends only
        // on the stitch: a slip stitch in the first stitch joins, and in the next stitch is decided by resolveJoins.
        val written = head.places.firstOrNull() ?: Place.Default
        val place = when {
            written == Place.First && slip -> Place.Default
            written == Place.First || (written == Place.NextOrJoin && !slip) -> Place.OneStitch
            else -> written
        }
        return StitchRun(
            type = type,
            kind = if (inc) Kind.INCREASE else if (dec) Kind.DECREASE else Kind.PLAIN,
            count = count,
            multiplier = head.multipliers.firstOrNull() ?: 1,
            // "1 pb nos pontos restantes": com 1, "em volta" e "em cada ponto" dizem o mesmo.
            place = if (place == Place.Around && count == 1 && !inc && !dec) Place.Each else place,
            join = head.join || (written == Place.First && slip),
            unknownWords = head.unknown,
        )
    }
}

/** The count of one round, given how many stitches the round before ended with ([available], null when unknown). */
internal class Tally(val available: Int?) {
    val worked = IntArray(StitchType.entries.size)
    var produced = 0
    var producedLoose = 0
    var hasMainStitches = false
    var consumed = 0
    var increases = 0
    var decreases = 0
    val problems = mutableListOf<String>()
    var needsPrevious = false

    /** True when part of the count was worked out from the stitches of the round before (around, each, remaining, same). */
    var usedPrevious = false

    /** Items counted so far; past [MAX_STEPS] the round is too large to be real and counting stops. */
    private var steps = 0
    private var tooLarge = false

    /** Stitches of the round before not yet worked into. */
    val remaining: Int? get() = available?.let { it - consumed }

    /** What the round ends with. Chains and slip stitches count only in a round made of nothing else. */
    val producedTotal: Int?
        get() = when {
            hasMainStitches -> produced
            producedLoose > 0 -> producedLoose
            else -> null
        }

    fun work(type: StitchType, worked: Int, produced: Int) {
        this.worked[type.ordinal] = Math.addExact(this.worked[type.ordinal], worked)
        if (type == StitchType.CHAIN || type == StitchType.SLIP_STITCH) {
            producedLoose = Math.addExact(producedLoose, produced)
        } else {
            this.produced = Math.addExact(this.produced, produced)
            hasMainStitches = true
        }
    }

    /** Counts [items]. A round too large to count is a problem for the maker to review, never a wrong number. */
    fun evaluate(items: List<Instruction>) {
        try {
            evaluateAll(items)
        } catch (e: ArithmeticException) {
            tooLarge = true
        }
        if (tooLarge) problems += "A volta é grande demais para ser contada; confira as quantidades"
    }

    private fun evaluateAll(items: List<Instruction>) {
        for (item in items) {
            if (tooLarge) return
            if (++steps > MAX_STEPS) {
                tooLarge = true
                return
            }
            when (item) {
                is Ignored -> Unit
                is Unreadable -> problems += "Não entendi \"${item.text}\""
                is RepeatGroup -> evaluateGroup(item)
                is StitchRun -> evaluateRun(item)
            }
        }
    }

    private fun evaluateGroup(group: RepeatGroup) {
        when (val repeat = group.repeat) {
            is Repeat.Times -> repeatCounted(repeat.n, group.items)
            Repeat.Around -> {
                val left = remaining
                if (left == null) {
                    needsPrevious = true
                    return
                }
                usedPrevious = true
                if (left <= 0) {
                    problems += "Não sobrou ponto da volta anterior para repetir o grupo em volta"
                    return
                }
                val once = Tally(null).also { it.evaluate(group.items) }
                if (once.needsPrevious || once.consumed <= 0 || left % once.consumed != 0) {
                    problems += "O grupo repetido em volta não cabe exatamente nos $left pontos da volta anterior"
                    return
                }
                repeatCounted(left / once.consumed, group.items)
            }
            Repeat.Each -> {
                val left = remaining
                if (left == null) {
                    needsPrevious = true
                    return
                }
                usedPrevious = true
                if (left <= 0) {
                    problems += "Não sobrou ponto da volta anterior para trabalhar o grupo em cada ponto"
                    return
                }
                val once = Tally(null).also { it.evaluate(group.items) }
                if (once.needsPrevious || once.problems.isNotEmpty()) {
                    problems += "Não entendi o grupo trabalhado em cada ponto"
                    return
                }
                // The whole group goes into one stitch, so each repetition uses up exactly one stitch.
                val before = consumed
                repeatCounted(left, group.items)
                consumed = Math.addExact(before, left)
            }
        }
    }

    /** Counts [items] [times] times, each repetition charged to the budget, stopping once it is spent. */
    private fun repeatCounted(times: Int, items: List<Instruction>) {
        for (i in 0 until times) {
            if (tooLarge || ++steps > MAX_STEPS) {
                tooLarge = true
                return
            }
            evaluateAll(items)
        }
    }

    private fun evaluateRun(run: StitchRun) {
        if (run.unknownWords.isNotEmpty()) problems += "Palavras não reconhecidas: ${run.unknownWords.joinToString(" ")}"
        val loose = run.type == StitchType.CHAIN || run.type == StitchType.SLIP_STITCH
        val n = run.count ?: 1
        val m = run.multiplier
        val placed = run.place == Place.Each || run.place == Place.OneStitch || run.place == Place.NextOrJoin ||
            run.place is Place.Next
        // "1 aum no último ponto": one increase in one place says the same as "aum no último ponto".
        if (run.count != null && run.count != 1 && run.kind != Kind.PLAIN && placed) {
            // "2 inc in each st": the place already says how many; the number would be dropped.
            problems += "O número ${run.count} junto do aumento ou da diminuição não tem uso; confira a volta"
            return
        }
        when (val place = run.place) {
            Place.Default -> when (run.kind) {
                Kind.PLAIN -> {
                    val qty = Math.multiplyExact(n, m)
                    work(run.type, qty, qty)
                    if (run.type != StitchType.CHAIN && !(loose && run.join)) consumed = Math.addExact(consumed, qty)
                }
                Kind.INCREASE -> increase(run.type, Math.multiplyExact(n, m))
                Kind.DECREASE -> decrease(run.type, Math.multiplyExact(n, m))
            }
            Place.MagicRing -> {
                if (run.kind != Kind.PLAIN || run.count == null) {
                    problems += "Não entendi o anel mágico sem a quantidade de pontos"
                } else {
                    work(run.type, Math.multiplyExact(n, m), Math.multiplyExact(n, m))
                }
            }
            Place.OneStitch, Place.NextOrJoin, Place.First -> when (run.kind) {
                Kind.PLAIN -> {
                    work(run.type, Math.multiplyExact(n, m), Math.multiplyExact(n, m))
                    consumed = Math.addExact(consumed, m)
                    if (n == 2) increases += m
                }
                Kind.INCREASE -> increase(run.type, Math.multiplyExact(n, m))
                Kind.DECREASE -> problems += "Diminuição em um só ponto não faz sentido"
            }
            Place.Same -> {
                if (consumed == 0 || run.kind != Kind.PLAIN) {
                    problems += "Não entendi \"no mesmo ponto\" aqui; confira a volta"
                    return
                }
                usedPrevious = true
                val qty = Math.multiplyExact(n, m)
                work(run.type, qty, qty)
                increases = Math.addExact(increases, qty)
            }
            is Place.Next -> {
                val k = Math.multiplyExact(place.stitches, m)
                when (run.kind) {
                    Kind.PLAIN -> {
                        work(run.type, Math.multiplyExact(n, k), Math.multiplyExact(n, k))
                        consumed = Math.addExact(consumed, k)
                        if (n == 2) increases += k
                    }
                    Kind.INCREASE -> increase(run.type, k)
                    Kind.DECREASE ->
                        if (k % 2 == 0) {
                            decrease(run.type, k / 2)
                        } else {
                            problems += "Diminuição sobre $k pontos não fecha em pares"
                        }
                }
            }
            Place.Around, Place.Each, Place.AllButLast -> {
                if (place == Place.Around && run.count != null) {
                    problems += "\"${run.count} em volta\" pode ser o total ou a quantidade em cada ponto; confira a volta"
                    return
                }
                val left = remaining?.let { if (place == Place.AllButLast) it - 1 else it }
                if (left == null) {
                    needsPrevious = true
                    return
                }
                usedPrevious = true
                if (left <= 0 || m != 1) {
                    problems += "Não sobrou ponto da volta anterior para trabalhar em volta"
                    return
                }
                when (run.kind) {
                    Kind.PLAIN -> {
                        work(run.type, Math.multiplyExact(n, left), Math.multiplyExact(n, left))
                        consumed = Math.addExact(consumed, left)
                        if (n == 2) increases += left
                    }
                    Kind.INCREASE -> increase(run.type, left)
                    Kind.DECREASE ->
                        if (left % 2 == 0) {
                            decrease(run.type, left / 2)
                        } else {
                            problems += "Diminuir em volta sobre $left pontos não fecha em pares"
                        }
                }
            }
        }
    }

    /** The maker's rule: an increase is 2 worked stitches of its type. */
    private fun increase(type: StitchType, qty: Int) {
        work(type, Math.multiplyExact(2, qty), Math.multiplyExact(2, qty))
        consumed = Math.addExact(consumed, qty)
        increases = Math.addExact(increases, qty)
    }

    /** The maker's rule: a decrease is 1 worked stitch of its type. */
    private fun decrease(type: StitchType, qty: Int) {
        work(type, qty, qty)
        consumed = Math.addExact(consumed, Math.multiplyExact(2, qty))
        decreases = Math.addExact(decreases, qty)
    }

    companion object {
        /** Items one round may count, repeats included; a real round has a few hundred at most. */
        const val MAX_STEPS = 100_000

        /**
         * For a round that is only "sc around" (or "inc around", "dec around") and has no round before it,
         * the number of stitches it works into, read back from the stated total. Null when that cannot be done exactly.
         */
        fun availableFromStated(items: List<Instruction>, stated: Int?): Int? {
            if (stated == null) return null
            val run = items.filter { it !is Ignored }.singleOrNull() as? StitchRun ?: return null
            if ((run.place != Place.Around && run.place != Place.Each) || run.multiplier != 1) return null
            if (run.place == Place.Around && run.count != null) return null
            val perStitch = run.count ?: 1
            return when (run.kind) {
                Kind.PLAIN -> if (perStitch > 0 && stated % perStitch == 0) stated / perStitch else null
                Kind.INCREASE -> if (stated % 2 == 0) stated / 2 else null
                Kind.DECREASE -> stated * 2
            }
        }
    }
}
