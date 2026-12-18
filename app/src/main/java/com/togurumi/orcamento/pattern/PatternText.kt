package com.togurumi.orcamento.pattern

import java.text.Normalizer

/**
 * Lower case without accents, one character for one character, so that a match in the folded text
 * points at the same place in the original line.
 */
internal fun fold(text: String): String = buildString(text.length) { for (c in text) append(foldChar(c)) }

private fun foldChar(c: Char): Char = when (c) {
    'ª' -> 'a'
    'º', '°' -> 'o'
    '–', '—', '−' -> '-'
    '×' -> 'x'
    '‘', '’' -> '\''
    '“', '”' -> '"'
    else -> Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar()
}

/** Pattern words in English and Portuguese, rewritten to one short form before the line is read. */
internal object Vocabulary {

    private val stitchNames: List<Pair<Regex, String>> = listOf(
        """\bhalf\s*double\s+crochets?\b""" to " hdc ",
        """\bdouble\s+crochets?\b""" to " dc ",
        """\bsingle\s+crochets?\b""" to " sc ",
        """\b(?:treble|triple)\s+crochets?\b""" to " tr ",
        """\bslip\s*stitch(?:es)?\b""" to " slst ",
        """\bsl\s*\.?\s*sts?\b""" to " slst ",
        """\bchains?\b""" to " ch ",
        """\bmei[oa]s?\s+pontos?\s+altos?\b""" to " mpa ",
        """\bpontos?\s+altos?\s+duplos?\b""" to " pad ",
        """\bpontos?\s+baixissimos?\b""" to " pbx ",
        """\bpontos?\s+baixos?\b""" to " pb ",
        """\bpontos?\s+altos?\b""" to " pa ",
        """\b(?:correntinhas?|correntes?)\b""" to " corr ",
        """\bmagic\s+(?:ring|circle|loop)\b""" to " mr ",
        """\b(?:anel|circulo)\s+magico\b""" to " mr ",
        """\binv(?:isible)?\s*dec(?:rease)?s?\b""" to " dec ",
        """\b(?:increases?|aumentos?|aumentar|aum)\b""" to " inc ",
        """\b(?:decreases?|diminuicoes|diminuicao|diminuir|dim)\b""" to " dec ",
    ).map { (pattern, replacement) -> Regex(pattern) to replacement }

    private val togetherStitch = Regex("""\b(sc|hdc|dc|tr)\s*2\s*tog\b""")

    /** "Aum de mpa": an increase made in another stitch type. */
    private val modifierOfStitch = Regex("""\b(inc|dec)\s+de\s+(sc|hdc|dc|tr|pb|mpa|pa|pad)\b""")

    private const val ST = """(?:sts?|stitch(?:es)?|pontos?|pts?|sc|pb|ch|corr)"""
    private const val TYPED = """(?:sc|pb|ch|corr|hdc|mpa|dc|pa|tr|trc|pad|slst|pbx)s?"""

    /**
     * Places in the fabric, rewritten to markers: @MR, @ONE, @SAME, @NEXT_N, @AROUND, @EACH, @JOIN, @TYPED, @FROM_HOOK.
     * @EACH says the number is per stitch ("2 sc in each st"); with @AROUND a number is ambiguous.
     * The markers are upper case so that no later rule matches them again. Order matters.
     */
    private val places: List<Pair<Regex, String>> = listOf(
        """\b(?:in\s+|into\s+)?(?:the\s+)?\d+\s*(?:st|nd|rd|th)\s+(?:ch|st|stitch)\s+from\s+(?:the\s+)?hook\b""" to " @FROM_HOOK ",
        """\b(?:na|no)\s+\d+\s*[ao]?\s+corr\s+(?:a\s+partir\s+)?da\s+agulha\b""" to " @FROM_HOOK ",
        """\b(?:in|into|inside|no|num|em|dentro\s+do)\s+(?:a\s+|the\s+|um\s+)?mr\b""" to " @MR ",
        """\bmr\b""" to " @MR ",
        """\bto\s+(?:the\s+)?first\s+$ST\b""" to " @JOIN ",
        """\bno\s+primeiro\s+$ST\b""" to " @JOIN ",
        """\b(?:to\s+)?(?:join(?:ed)?|fechar|feche|fecha|unir|una)\b""" to " @JOIN ",
        // "Sl st in first sc" joins the round, whatever the stitch is called.
        """\bslst\s+(?:in|into|no|na)\s+(?:the\s+)?(?:first|primeir[oa])\s+$TYPED\b""" to " slst @JOIN ",
        // A place named by stitch type ("in each sc", "no próximo pb"): the type is not tracked, so the place is not read.
        """\b(?:in|into|no|na|nos|nas|em|num|numa)\s+(?:(?:the|each|every|of|next|same|remaining|rem|last|first|following|cada|todos|todas|os|as|o|a|um|uma|dos|das|proxim[oa]s?|mesm[oa]|restantes?|ultim[oa]|primeir[oa]|\d+)\s+){0,5}$TYPED\b""" to " @TYPED ",
        """\b(?:in|into)\s+(?:each\s+of\s+)?(?:the\s+)?next\s+(\d+)(?:\s+$ST)?\b""" to " @NEXT_$1 ",
        """\b(?:em\s+cada\s+um\s+dos|nos|nas)\s+proxim[oa]s\s+(\d+)(?:\s+$ST)?\b""" to " @NEXT_$1 ",
        """\b(?:em\s+cada\s+um\s+dos|nos|nas)\s+(\d+)\s+proxim[oa]s(?:\s+$ST)?\b""" to " @NEXT_$1 ",
        """\b(?:in|into)\s+(?:the\s+)?same(?:\s+$ST)?\b""" to " @SAME ",
        """\b(?:no|na|em|num|numa)\s+mesm[oa]\s+(?:so\s+)?$ST\b""" to " @SAME ",
        """\b(?:in|into)\s+(?:the\s+)?(?:next|one|a|last|first|following)\s+$ST\b""" to " @ONE ",
        """\b(?:no|na|em|num|numa)\s+(?:proxim[oa]|um|uma|1|ultim[oa]|primeir[oa])\s+(?:so\s+)?$ST\b""" to " @ONE ",
        """\bno\s+ponto\s+seguinte\b""" to " @ONE ",
        """\b(?:in|into)\s+(?:each|every)\s+(?:of\s+the\s+)?(?:remaining|rem)\s+$ST\b""" to " @EACH ",
        """\b(?:in|into)\s+(?:the\s+)?(?:remaining|rem)\s+$ST\b""" to " @AROUND ",
        """\b(?:to|until)\s+(?:the\s+)?end\b""" to " @AROUND ",
        """\b(?:nos|em\s+todos\s+os)\s+pontos\s+restantes\b""" to " @AROUND ",
        """\b(?:no|nos)\s+restantes?\b""" to " @AROUND ",
        """\bate\s+o\s+(?:fim|final)\b""" to " @AROUND ",
        """\b(?:in|into)\s+(?:each|every)\s+$ST(?:\s+around)?\b""" to " @EACH ",
        """\b(?:all\s+)?around\b""" to " @AROUND ",
        """\bem\s+(?:todos\s+os|cada|todo\s+o)\s+$ST\b""" to " @EACH ",
        """\b(?:em\s+)?toda\s+a\s+volta\b""" to " @AROUND ",
        """\b(?:na\s+|a\s+)?volta\s+toda\b""" to " @AROUND ",
        """\bem\s+todos\b""" to " @EACH ",
        """\bem\s+volta\b""" to " @AROUND ",
        """\bao\s+redor\b""" to " @AROUND ",
        """\b(?:in\s+|through\s+)?(?:the\s+)?(?:back|front)\s+loops?(?:\s+only)?\b""" to " ",
        """\b(?:somente\s+|apenas\s+|so\s+)?(?:na\s+|pela\s+)?alcas?\s+(?:de\s+tras|da\s+frente|traseiras?|dianteiras?)\b""" to " ",
    ).map { (pattern, replacement) -> Regex(pattern) to replacement }

    private val letterDigit = Regex("""(?<=[a-z])(?=\d)|(?<=\d)(?=[a-z])""")
    private val spaces = Regex("""\s+""")

    /** Short forms for the stitch names and markers for the places in the fabric. */
    fun prepare(folded: String): String {
        var s = letterDigit.replace(folded, " ")
        s = togetherStitch.replace(s) { " ${it.groupValues[1]} dec " }
        for ((regex, replacement) in stitchNames) s = regex.replace(s, replacement)
        s = modifierOfStitch.replace(s, " $1 $2 ")
        for ((regex, replacement) in places) s = regex.replace(s, replacement)
        return spaces.replace(s, " ").trim()
    }

    val baseStitch: Map<String, StitchType> = mapOf(
        "sc" to StitchType.SINGLE_CROCHET, "scs" to StitchType.SINGLE_CROCHET, "pb" to StitchType.SINGLE_CROCHET,
        "hdc" to StitchType.HALF_DOUBLE_CROCHET, "hdcs" to StitchType.HALF_DOUBLE_CROCHET,
        "mpa" to StitchType.HALF_DOUBLE_CROCHET,
        "dc" to StitchType.DOUBLE_CROCHET, "dcs" to StitchType.DOUBLE_CROCHET, "pa" to StitchType.DOUBLE_CROCHET,
        "tr" to StitchType.TREBLE_CROCHET, "trs" to StitchType.TREBLE_CROCHET, "trc" to StitchType.TREBLE_CROCHET,
        "pad" to StitchType.TREBLE_CROCHET,
        "slst" to StitchType.SLIP_STITCH, "pbx" to StitchType.SLIP_STITCH,
        "ch" to StitchType.CHAIN, "chs" to StitchType.CHAIN, "corr" to StitchType.CHAIN,
    )

    val increase = setOf("inc", "incs")
    val decrease = setOf("dec", "decs")

    /**
     * Words that carry no count: loops, and instructions such as "turn" or "fasten off". Place words
     * ("in", "no", "each") are not here: a place is read only as a whole phrase in [places], and a place
     * word left over means a place that was not understood, so the round is set aside.
     */
    val ignorable = setOf(
        "st", "sts", "stitch", "stitches", "ponto", "pontos", "pt", "pts", "p",
        "the", "a", "an", "with", "com", "and", "e", "then", "sp", "space", "it", "both", "loop", "loops", "only",
        "blo", "flo", "bl", "fl", "inv", "invisible", "invisivel", "work", "trabalhe", "make", "faca",
        "turn", "turning", "vire", "virar", "fasten", "off", "arremate", "arrematar", "finalize", "finish",
        "stuff", "stuffing", "encha", "encher", "enchimento", "start", "begin", "comece", "cut", "corte",
        "yarn", "fio", "leave", "leaving", "deixe", "deixando", "long", "longo", "longa", "tail", "ponta",
    )
}
