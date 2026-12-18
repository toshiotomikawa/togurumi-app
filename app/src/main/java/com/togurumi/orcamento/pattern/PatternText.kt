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

    // As listas de que todo lugar de um ponto só é feito: a preposição, um artigo opcional, "top of" (só faz sentido
    // com o primeiro ponto, mas não muda o lugar), o ordinal ou "próximo", e o ponto, genérico ou pelo tipo.
    private const val PLACE_PREP = """\b(?:in|into|to|at|no|na|num|numa|em|ao|a)"""
    private const val PLACE_ARTICLE = """(?:(?:the|o|a)\s+)?"""
    private const val PLACE_TOP = """(?:(?:top\s+of|topo\s+d[oa])\s+(?:the\s+)?)?"""
    private const val PLACE_STITCH = """(?:$ST|$TYPED|correntinhas?|stitch(?:es)?)"""
    private const val FIRST = """(?:first|1\s*st|primeir[oa]|1\s*[oa])"""
    private const val NEXT = """(?:next|following|proxim[oa])"""
    private const val SAME = """(?:same|mesm[oa])"""
    private const val ANY_ONE = """(?:last|ultim[oa]|segund[oa]|terceir[oa]|2\s*nd|3\s*rd|\d+\s*th|\d+\s*[oa]|one|um|uma|1)"""
    // Uma troca só é de cor quando a linha diz ("cor", "color", "colour") ou quando a palavra é uma cor desta lista
    // fechada, nas duas línguas, com gênero, plural e tons comuns. Uma palavra fora da lista depois de "mude para"
    // ou "switch to" fica na linha e a volta leva aviso: uma cor que falta custa um aviso, nunca um ponto.
    private const val SHADE_BEFORE = """(?:(?:light|dark|pale|bright|baby|pastel|deep)\s+)?"""
    private const val SHADE_AFTER = """(?:\s+(?:clar[oa]s?|escur[oa]s?|bebe|pastel|neon))?"""
    private const val COLOUR_NAME =
        """$SHADE_BEFORE(?:branc[oa]s?|pret[oa]s?|azul|azuis|vermelh[oa]s?|verdes?|amarel[oa]s?|rosas?|rox[oa]s?|""" +
            """laranjas?|marrom|marrons|cinzas?|beges?|lilas|violetas?|dourad[oa]s?|pratead[oa]s?|cremes?|caramelos?|""" +
            """vinhos?|salmao|turquesas?|coral|corais|nudes?|grafites?|mostardas?|terracotas?|fucsias?|""" +
            """white|black|blue|red|green|yellow|pink|purple|orange|brown|gr[ae]y|beige|lilac|violet|gold(?:en)?|silver|""" +
            """cream|ivory|navy|teal|turquoise|peach|mint|tan|burgundy|mustard|lavender|magenta|maroon|mc|cc|""" +
            """(?:main|contrast)\s+colou?r)$SHADE_AFTER\b"""
    // A linha diz que é uma cor: "cor rosa", "color B", "colour dark green". Uma palavra de ponto aqui ainda fica,
    // pela regra de [erasesWork].
    private const val COLOUR_SAID = """(?:cor|colou?r)\s+$SHADE_BEFORE[a-z]+$SHADE_AFTER\b"""
    private const val COLOUR_PLACE = """(?:\s+$PLACE_PREP\s+$PLACE_ARTICLE(?:$ANY_ONE|$FIRST|$NEXT)\s+$PLACE_STITCH)?"""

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
        // Frases de ligação: "para fechar", "para unir", "to close" fecham a volta; "para virar", "to turn" não somam nada.
        """\b(?:para|pra)\s+(?:fechar|unir)(?:\s+a\s+volta)?\b""" to " @JOIN ",
        """\bto\s+(?:close|join)(?:\s+(?:the\s+)?(?:round|rnd))?\b""" to " @JOIN ",
        """\b(?:para|pra)\s+(?:virar|subir)\b""" to " ",
        """\bto\s+turn\b""" to " ",
        // Troca de cor: "com a cor rosa", "na cor amarela", "troque para a cor branca", "change to color B". Pode
        // dizer em que ponto se troca ("no último ponto", "in last st"): continua sem pontos.
        """\b(?:troque|troca|trocar|mude|mudar)\s+de\s+cor$COLOUR_PLACE\b""" to " ",
        """\bchange\s+colou?rs?$COLOUR_PLACE\b""" to " ",
        """\b(?:troque|troca|trocar|mude|mudar)\s+(?:para\s+)?(?:a\s+)?(?:$COLOUR_SAID|$COLOUR_NAME)$COLOUR_PLACE\b""" to " ",
        """\b(?:com|na|em)\s+(?:a\s+)?$COLOUR_SAID""" to " ",
        """\b(?:change|switch)\s+to\s+(?:$COLOUR_SAID|$COLOUR_NAME)$COLOUR_PLACE\b""" to " ",
        """\b(?:with|in)\s+$COLOUR_SAID""" to " ",
        // Notas sobre a correntinha de subida: "(não conta como ponto)", "(does not count as a stitch)".
        """[(\[]\s*(?:nao\s+contam?\s+como\s+(?:um\s+)?(?:ponto|pt)s?|does\s+not\s+count\s+as\s+(?:a\s+)?(?:st|stitch)(?:es)?|doesn'?t\s+count\s+as\s+(?:a\s+)?(?:st|stitch))\s*[)\]]""" to " ",
        // "Repita de * a * mais 5 vezes", "repeat from * to * 5 more times": a referência às estrelas é o grupo antes.
        """\b(rep(?:eat)?|repetir|repita|repete)\s+(?:de|from)\s+\*\s+(?:a|ate|to)\s+\*""" to " $1 ",
        // "In each st to last st", "across to last st": todos os pontos que faltam, menos o último.
        """\b(?:(?:in|into)\s+(?:each|every)\s+$ST\s+(?:across\s+|around\s+)?|across\s+|around\s+)?(?:to|until)\s+(?:the\s+)?last\s+$PLACE_STITCH\b""" to " @BUTLAST ",
        """\b(?:em\s+(?:cada|todos\s+os)\s+$ST\s+)?ate\s+o\s+penultimo\s+$PLACE_STITCH\b""" to " @BUTLAST ",
        // Os lugares de um ponto só, definidos uma vez: primeiro, próximo, mesmo, e um ponto qualquer (último,
        // segundo, um). Todo jeito de escrever sai das mesmas listas e dá o mesmo marcador.
        """$PLACE_PREP\s+$PLACE_ARTICLE$PLACE_TOP$FIRST\s+$PLACE_STITCH(?:\s+(?:da\s+volta|of\s+(?:the\s+)?(?:round|rnd|row)))?\b""" to " @FIRST ",
        """$PLACE_PREP\s+$PLACE_ARTICLE$NEXT\s+$PLACE_STITCH\b""" to " @JOINNEXT ",
        """$PLACE_PREP\s+$PLACE_ARTICLE$PLACE_STITCH\s+(?:seguinte|following)\b""" to " @JOINNEXT ",
        // "No mesmo ponto da união", "in the same st as the join": o ponto onde a volta foi fechada, que ainda não
        // foi trabalhado nesta volta.
        """$PLACE_PREP\s+$PLACE_ARTICLE$SAME\s+(?:so\s+)?$PLACE_STITCH\s+(?:d[ao]\s+(?:uniao|juncao|emenda|pbx)|as\s+(?:the\s+)?(?:join|joining|slst))\b""" to " @ONE ",
        """$PLACE_PREP\s+$PLACE_ARTICLE$SAME(?:\s+(?:so\s+)?$PLACE_STITCH)?\b""" to " @SAME ",
        """$PLACE_PREP\s+$PLACE_ARTICLE$ANY_ONE\s+$PLACE_STITCH\b""" to " @ONE ",
        """\b(?:num|numa)\s+$PLACE_STITCH\b""" to " @ONE ",
        """\b(?:to\s+)?(?:join(?:ed)?|fechar|feche|fecha|unir|una)\b""" to " @JOIN ",
        // Instruções sem pontos em qualquer lugar da linha: cortar, prender, encher, arrematar.
        """\b(?:corte|cortar|prenda|prender)\s+o\s+fio(?:\s+d[ao]\s+cor(?:\s+[a-z]+)?)?\b""" to " ",
        """\bdeixando\s+uma\s+ponta(?:\s+longa)?(?:\s+para\s+(?:a\s+)?costura)?\b""" to " ",
        """\b(?:encha|encher)\s+(?:com\s+fibra|a\s+peca|bem)\b""" to " ",
        """\bweave\s+in\s+(?:the\s+)?ends\b""" to " ",
        // "Em cada um dos pontos restantes", "até o fim da volta", "across": todos os pontos que faltam.
        """\bem\s+cada\s+um\s+d[oa]s\s+(?:(?:$ST)\s+)?restantes\b""" to " @EACH ",
        """\bem\s+cada\s+um\s+d[oa]s\s+$ST\b""" to " @EACH ",
        """\bate\s+o\s+(?:fim|final)\s+da\s+(?:volta|carreira|fileira)\b""" to " @AROUND ",
        """\b(?:in|into)\s+(?:each|every)\s+$ST\s+across\b""" to " @EACH ",
        """\b(?:all\s+)?across\b""" to " @AROUND ",
        // A place named by stitch type ("in each sc", "no próximo pb"): the type is not tracked, so the place is not read.
        """\b(?:in|into|no|na|nos|nas|em|num|numa)\s+(?:(?:the|each|every|of|next|same|remaining|rem|last|first|following|cada|todos|todas|os|as|o|a|um|uma|dos|das|proxim[oa]s?|mesm[oa]|restantes?|ultim[oa]|primeir[oa]|\d+)\s+){0,5}$TYPED\b""" to " @TYPED ",
        """\b(?:in|into)\s+(?:each\s+of\s+)?(?:the\s+)?next\s+(\d+)(?:\s+$ST)?\b""" to " @NEXT_$1 ",
        """\b(?:em\s+cada\s+um\s+dos|nos|nas)\s+proxim[oa]s\s+(\d+)(?:\s+$ST)?\b""" to " @NEXT_$1 ",
        """\b(?:em\s+cada\s+um\s+dos|nos|nas)\s+(\d+)\s+proxim[oa]s(?:\s+$ST)?\b""" to " @NEXT_$1 ",
        """\b(?:in|into)\s+(?:each|every)\s+(?:of\s+the\s+)?(?:remaining|rem)\s+$ST\b""" to " @EACH ",
        """\b(?:in|into)\s+(?:the\s+)?(?:remaining|rem)\s+$ST\b""" to " @AROUND ",
        """\b(?:to|until)\s+(?:the\s+)?end\b""" to " @AROUND ",
        """\b(?:nos|em\s+todos\s+os)\s+pontos\s+restantes\b""" to " @AROUND ",
        """\b(?:no|nos)\s+restantes?\b""" to " @AROUND ",
        """\bate\s+o\s+(?:fim|final)\b""" to " @AROUND ",
        """\b(?:in|into)\s+(?:each|every)\s+$ST(?:\s+around)?\b""" to " @EACH ",
        """\b(?:all\s+)?around\b""" to " @AROUND ",
        """\bem\s+(?:todos\s+os|cada|todo\s+o)\s+$ST(?:\s+(?:ao\s+redor|em\s+volta|around))?\b""" to " @EACH ",
        """\b(?:em\s+)?toda\s+a\s+volta\b""" to " @AROUND ",
        """\b(?:na\s+|a\s+)?volta\s+toda\b""" to " @AROUND ",
        """\bem\s+todos\b""" to " @EACH ",
        """\bem\s+volta\b""" to " @AROUND ",
        """\bao\s+redor\b""" to " @AROUND ",
        """\b(?:in\s+|through\s+)?(?:the\s+)?(?:back|front)\s+loops?(?:\s+only)?\b""" to " ",
        """\b(?:somente\s+|apenas\s+|so\s+)?(?:nas?\s+|pelas?\s+|em\s+)?alcas?\s+(?:de\s+tras|da\s+frente|traseiras?|dianteiras?)\b""" to " ",
        """\b(?:in|through)\s+(?:the\s+)?(?:blo|flo|bl|fl)\b""" to " ",
    ).map { (pattern, replacement) -> Regex(pattern) to replacement }

    private val letterDigit = Regex("""(?<=[a-z])(?=\d)|(?<=\d)(?=[a-z])""")
    private val spaces = Regex("""\s+""")

    /**
     * Só os nomes dos pontos, nas formas curtas ("pontos baixos" vira "pb", "aumento" vira "inc"), sem mexer
     * no resto da linha. O total da volta é procurado depois disso, para que "(18 pontos baixos)" e "(18 pb)"
     * sejam lidos do mesmo jeito.
     */
    fun normaliseStitches(folded: String): String {
        var s = togetherStitch.replace(folded) { " ${it.groupValues[1]} dec " }
        for ((regex, replacement) in stitchNames) s = regex.replace(s, replacement)
        return spaces.replace(s, " ").trim()
    }

    /** Short forms for the stitch names and markers for the places in the fabric. */
    fun prepare(folded: String): String {
        var s = letterDigit.replace(folded, " ")
        s = togetherStitch.replace(s) { " ${it.groupValues[1]} dec " }
        for ((regex, replacement) in stitchNames) s = regex.replace(s, replacement)
        s = modifierOfStitch.replace(s, " $1 $2 ")
        for ((regex, replacement) in places) s = regex.replace(s) { m -> unlessWork(m, replacement) }
        return spaces.replace(s, " ").trim()
    }

    /**
     * O texto que uma regra põe no lugar do que encontrou, a não ser que isso apague trabalho. Uma regra que troca o
     * texto por um lugar (@EACH, @ONE...) só diz onde o ponto vai, e o ponto citado ali é um lugar. Qualquer outra
     * regra que some com palavras de ponto, aumento, diminuição ou correntinha não vale: o texto fica, e é lido como
     * ponto ou fica para conferência.
     */
    private fun unlessWork(match: MatchResult, replacement: String): String {
        var result = replacement
        match.groupValues.forEachIndexed { i, v -> if (i > 0) result = result.replace("$$i", v) }
        if ('@' in replacement) return result
        return if (erasesWork(match.value, result)) match.value else result
    }

    // Um lugar de um ponto só escrito dentro do texto ("no último pb", "in next sc"): o ponto citado ali é um lugar.
    private val namedPlace by lazy {
        Regex("""$PLACE_PREP\s+$PLACE_ARTICLE$PLACE_TOP(?:$ANY_ONE|$FIRST|$NEXT|$SAME)\s+$PLACE_STITCH\b""")
    }
    private val stitchWords by lazy { baseStitch.keys + increase + decrease }
    private val wordSplit = Regex("""[^a-z0-9]+""")

    /**
     * True quando trocar [matched] por [result] apagaria uma palavra de ponto, aumento, diminuição ou correntinha.
     * Toda regra que apaga texto passa por aqui, as de [places] e as palavras de acabamento do fim da linha.
     */
    fun erasesWork(matched: String, result: String): Boolean {
        fun words(text: String) = wordSplit.split(text).filter { it in stitchWords }
        val lost = words(namedPlace.replace(matched, " ")).toMutableList()
        words(result).forEach { lost.remove(it) }
        return lost.isNotEmpty()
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
        "turn", "turning", "vire", "virar", "suba", "subir", "levante", "levantar", "fasten", "off", "arremate", "arrematar", "finalize", "finish",
        "stuff", "stuffing", "encha", "encher", "enchimento", "start", "begin", "comece", "cut", "corte",
        "yarn", "fio", "leave", "leaving", "deixe", "deixando", "long", "longo", "longa", "tail", "ponta",
    )
}
