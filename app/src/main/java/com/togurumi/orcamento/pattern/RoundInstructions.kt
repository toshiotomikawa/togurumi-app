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
    /** "In next 3 sts". */
    data class Next(val stitches: Int) : Place
    /** "Around", "in each st", "in the remaining sts": every stitch not yet worked. */
    data object Around : Place
}

internal sealed interface Repeat {
    data class Times(val n: Int) : Repeat
    data object Around : Repeat
}

internal object RoundInstructions {

    fun parse(foldedBody: String): List<Instruction> = parseSequence(convertAsterisks(Vocabulary.prepare(foldedBody)))

    // "*sc, inc* x6" and "*sc, inc; repeat from * 5 more times" become brackets.
    private val repeatFromStar = Regex(
        """\*([^*]*?)[\s,;.]*\b(?:rep(?:eat)?|repetir|repita|repete)\s+(?:from|desde|a\s+partir)\s*(?:do|de)?\s*\*""",
    )
    private val starPair = Regex("""\*([^*]+)\*""")

    private fun convertAsterisks(s: String): String {
        val converted = repeatFromStar.replace(s) { "(${it.groupValues[1]})" }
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

    private fun parseSequence(s: String): List<Instruction> = splitTopLevel(s).flatMap { parseItem(it) }

    private val prefixMultiplier = Regex("""^(\d+)\s*(?:x|times|vezes|vez)\s*(?=[(\[{])""")

    private fun parseItem(item: String): List<Instruction> {
        var text = item
        var prefix = 1
        prefixMultiplier.find(text)?.let {
            prefix = it.groupValues[1].toInt()
            text = text.substring(it.range.last + 1)
        }
        if (text.isEmpty() || text[0] !in "([{") return parseRun(item)
        val close = matchingBracket(text) ?: return listOf(Unreadable(item))
        val inner = parseSequence(text.substring(1, close))
        val (repeat, rest) = parseRepeat(text.substring(close + 1).trim())
        val group = when (repeat) {
            is Repeat.Times -> RepeatGroup(inner, Repeat.Times(repeat.n * prefix))
            Repeat.Around -> if (prefix == 1) RepeatGroup(inner, Repeat.Around) else Unreadable(item)
        }
        return listOf(group) + if (rest.isBlank()) emptyList() else parseItem(rest.trim())
    }

    private fun matchingBracket(s: String): Int? {
        var depth = 0
        for (i in s.indices) {
            when (s[i]) {
                '(', '[', '{' -> depth++
                ')', ']', '}' -> if (--depth == 0) return i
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

    private fun parseRepeat(after: String): Pair<Repeat, String> {
        for ((regex, make) in repeatForms) {
            val m = regex.find(after) ?: continue
            return make(m.groupValues[1].toInt()) to after.substring(m.range.last + 1)
        }
        repeatAround.find(after)?.let { return Repeat.Around to after.substring(it.range.last + 1) }
        return Repeat.Times(1) to after
    }

    private val brackets = Regex("""[(){}\[\]*]""")
    private val suffixMultiplier = Regex("""\bx\s*(\d+)\b""")
    private val leadingMultiplier = Regex("""\b(\d+)\s*x\b""")
    private val timesMultiplier = Regex("""\b(\d+)\s+(?:times|vezes|vez)\b""")
    private val tokenSplit = Regex("""[\s\-/'"!?:]+""")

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
    }

    private fun tokenize(item: String): List<Token> {
        var s = brackets.replace(item, " ")
        s = suffixMultiplier.replace(s, " @MUL_$1 ")
        s = leadingMultiplier.replace(s, " @MUL_$1 ")
        s = timesMultiplier.replace(s, " @MUL_$1 ")
        return s.split(tokenSplit).map { it.trim('.', ',', ';') }.filter { it.isNotEmpty() }.map { word ->
            when {
                word.all { it.isDigit() } -> word.toIntOrNull()?.let { Token.Number(it) } ?: Token.Unknown(word)
                word.startsWith("@MUL_") -> Token.Multiply(word.removePrefix("@MUL_").toInt())
                word.startsWith("@NEXT_") -> Token.Mark(Place.Next(word.removePrefix("@NEXT_").toInt()))
                word == "@MR" -> Token.Mark(Place.MagicRing)
                word == "@ONE" -> Token.Mark(Place.OneStitch)
                word == "@AROUND" -> Token.Mark(Place.Around)
                word == "@JOIN" -> Token.Join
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
        var multiplier = 1
        var join = false
        val unknown = mutableListOf<String>()
    }

    /** Reads an item with no brackets. "2 sc 2 hdc" holds two runs; numbers go with the stitch they stand next to. */
    private fun parseRun(item: String): List<Instruction> {
        val tokens = tokenize(item)
        val meaningful = tokens.filter { it != Token.Skip }
        val isKeyword = { t: Token -> t is Token.Base || t == Token.Inc || t == Token.Dec }
        if (meaningful.none(isKeyword)) {
            val unknown = meaningful.filterIsInstance<Token.Unknown>()
            val stray = meaningful.any { it is Token.Number || it is Token.Multiply }
            return listOf(if (unknown.isEmpty() && !stray) Ignored(item) else Unreadable(item))
        }
        val numbersFirst = meaningful.first() is Token.Number
        val heads = mutableListOf<Head>()
        var pendingNumbers = mutableListOf<Int>()
        var current: Head? = null
        var lastWasKeyword = false
        val earlyExtras = mutableListOf<Token>()
        for (t in meaningful) {
            if (isKeyword(t)) {
                if (current == null || !lastWasKeyword) {
                    current = Head().also { heads += it }
                    if (numbersFirst) {
                        current.numbers += pendingNumbers
                        pendingNumbers = mutableListOf()
                    }
                }
                current.keywords += t
                lastWasKeyword = true
                continue
            }
            lastWasKeyword = false
            val target = current
            when (t) {
                is Token.Number -> if (numbersFirst || target == null) pendingNumbers += t.n else target.numbers += t.n
                is Token.Mark -> if (target == null) earlyExtras += t else target.places += t.place
                is Token.Multiply -> if (target == null) earlyExtras += t else target.multiplier *= t.n
                Token.Join -> if (target == null) earlyExtras += t else target.join = true
                is Token.Unknown -> if (target == null) earlyExtras += t else target.unknown += t.word
                else -> Unit
            }
        }
        val first = heads.first()
        for (t in earlyExtras) when (t) {
            is Token.Mark -> first.places += t.place
            is Token.Multiply -> first.multiplier *= t.n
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
        if (bases.size > 1 || (inc && dec) || head.numbers.size > 1 || head.places.size > 1) return Unreadable(item)
        return StitchRun(
            type = bases.firstOrNull() ?: StitchType.SINGLE_CROCHET,
            kind = if (inc) Kind.INCREASE else if (dec) Kind.DECREASE else Kind.PLAIN,
            count = head.numbers.firstOrNull(),
            multiplier = head.multiplier,
            place = head.places.firstOrNull() ?: Place.Default,
            join = head.join,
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
        this.worked[type.ordinal] += worked
        if (type == StitchType.CHAIN || type == StitchType.SLIP_STITCH) {
            producedLoose += produced
        } else {
            this.produced += produced
            hasMainStitches = true
        }
    }

    fun evaluate(items: List<Instruction>) {
        for (item in items) {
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
            is Repeat.Times -> repeat(repeat.n) { evaluate(group.items) }
            Repeat.Around -> {
                val left = remaining
                if (left == null) {
                    needsPrevious = true
                    return
                }
                val once = Tally(null).also { it.evaluate(group.items) }
                if (once.needsPrevious || once.consumed <= 0 || left % once.consumed != 0) {
                    problems += "O grupo repetido em volta não cabe exatamente nos $left pontos da volta anterior"
                    return
                }
                repeat(left / once.consumed) { evaluate(group.items) }
            }
        }
    }

    private fun evaluateRun(run: StitchRun) {
        if (run.unknownWords.isNotEmpty()) problems += "Palavras não reconhecidas: ${run.unknownWords.joinToString(" ")}"
        val loose = run.type == StitchType.CHAIN || run.type == StitchType.SLIP_STITCH
        val n = run.count ?: 1
        val m = run.multiplier
        when (val place = run.place) {
            Place.Default -> when (run.kind) {
                Kind.PLAIN -> {
                    val qty = n * m
                    work(run.type, qty, qty)
                    consumed += if (run.type == StitchType.CHAIN || (loose && run.join)) 0 else qty
                }
                Kind.INCREASE -> increase(run.type, n * m)
                Kind.DECREASE -> decrease(run.type, n * m)
            }
            Place.MagicRing -> {
                if (run.kind != Kind.PLAIN || run.count == null) {
                    problems += "Não entendi o anel mágico sem a quantidade de pontos"
                } else {
                    work(run.type, n * m, n * m)
                }
            }
            Place.OneStitch -> when (run.kind) {
                Kind.PLAIN -> {
                    work(run.type, n * m, n * m)
                    consumed += m
                    if (n == 2) increases += m
                }
                Kind.INCREASE -> increase(run.type, n * m)
                Kind.DECREASE -> problems += "Diminuição em um só ponto não faz sentido"
            }
            is Place.Next -> {
                val k = place.stitches * m
                when (run.kind) {
                    Kind.PLAIN -> {
                        work(run.type, n * k, n * k)
                        consumed += k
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
            Place.Around -> {
                val left = remaining
                if (left == null) {
                    needsPrevious = true
                    return
                }
                if (left <= 0 || m != 1) {
                    problems += "Não sobrou ponto da volta anterior para trabalhar em volta"
                    return
                }
                when (run.kind) {
                    Kind.PLAIN -> {
                        work(run.type, n * left, n * left)
                        consumed += left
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
        work(type, 2 * qty, 2 * qty)
        consumed += qty
        increases += qty
    }

    /** The maker's rule: a decrease is 1 worked stitch of its type. */
    private fun decrease(type: StitchType, qty: Int) {
        work(type, qty, qty)
        consumed += 2 * qty
        decreases += qty
    }

    companion object {
        /**
         * For a round that is only "sc around" (or "inc around", "dec around") and has no round before it,
         * the number of stitches it works into, read back from the stated total. Null when that cannot be done exactly.
         */
        fun availableFromStated(items: List<Instruction>, stated: Int?): Int? {
            if (stated == null) return null
            val run = items.filter { it !is Ignored }.singleOrNull() as? StitchRun ?: return null
            if (run.place != Place.Around || run.multiplier != 1) return null
            val perStitch = run.count ?: 1
            return when (run.kind) {
                Kind.PLAIN -> if (perStitch > 0 && stated % perStitch == 0) stated / perStitch else null
                Kind.INCREASE -> if (stated % 2 == 0) stated / 2 else null
                Kind.DECREASE -> stated * 2
            }
        }
    }
}
