package com.togurumi.orcamento.pattern

import com.togurumi.orcamento.pattern.StitchType.SINGLE_CROCHET
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Texto só sai da conta quando se sabe que não tem ponto. Uma troca é troca de cor quando a linha diz ("cor",
 * "color", "colour", "de cor") ou quando a palavra é uma cor da lista fechada. Qualquer outra palavra depois de
 * "mude para", "troque para", "switch to" ou "change to" fica na linha e a volta leva aviso.
 */
class PatternColourTest {

    private val c1 = "C1: 6 pb (6)"
    private val r1 = "R1: 6 sc (6)"

    private fun ler(contexto: String, linha: String): PatternRound =
        PatternParser.parse("$contexto\n$linha").parts.flatMap { it.rounds }.last()

    @Test
    fun `um ponto desconhecido depois de mude para ou switch to leva aviso`() {
        val linhas = listOf(
            c1 to "C2: 5 pb, mude para baixíssimo no último ponto",
            c1 to "C2: 5 pb, mude para baixissimo no ultimo ponto",
            c1 to "C2: 5 pb, mude para baixissimo no ultimo pb",
            c1 to "C2: 5 pb, mude para pbxs no último ponto",
            c1 to "C2: 5 pb, MUDE PARA PIPOCA NO ULTIMO PB",
            c1 to "C2: 5 pb, mude para pipoca no último ponto",
            r1 to "R2: 5 sc, switch to bobble in last st",
            r1 to "R2: 5 sc, switch to bobble in last st, fasten off",
            r1 to "R2: 5 sc, switch to puff in last st",
        )
        val falhas = mutableListOf<String>()
        for ((contexto, linha) in linhas) {
            // Sem total, com o total certo (6) e com o total que esconde a perda (5).
            for (total in listOf("", " (6)", " (5)")) {
                val volta = ler(contexto, linha + total)
                if (volta.flags.isEmpty()) falhas += "${linha + total}: ${volta.workedPerRound} sem aviso"
            }
        }
        assertTrue(falhas.joinToString("\n"), falhas.isEmpty())
    }

    // Palavras que o leitor não conhece como ponto: pontos de verdade que ele não conta, abreviações erradas ou no
    // plural, e palavras inventadas.
    private val desconhecidas = listOf(
        "popcorn", "bobble", "puff", "shell", "picot", "cluster", "crocodile", "bead", "spike", "waffle", "moss",
        "star", "vstitch", "bullion", "camel", "linen", "griddle", "lemon", "berry", "thermal",
        "pipoca", "leque", "concha", "pico", "crocodilo", "tufo", "caroco", "relevo", "bolinha", "espinho",
        "estrela", "tranca", "pipocas", "leques", "baixissimo", "baixo", "alto", "fantasia", "grao", "arroz",
        "pbxs", "pbs", "pas", "mpas", "corrs", "aums", "dims", "pbb", "paa", "dcc", "hdcc", "slt", "sk", "sx",
        "aumm", "dimm", "corrr", "zork", "blim", "glorp", "plim", "quack", "bix", "pof", "trepa", "fofinho",
        "xablau", "zumzum", "brinco",
    )

    private val trocasPt = listOf("mude para {W} no último ponto", "troque para {W}", "mude para {W}", "troque para {W} no próximo ponto")
    private val trocasEn = listOf("switch to {W} in last st", "change to {W}", "switch to {W}", "change to {W} in next st")

    @Test
    fun `se a palavra sozinha leva aviso, a troca para ela também leva`() {
        val falhas = mutableListOf<String>()
        var pares = 0
        for (palavra in desconhecidas) {
            for ((ingles, trocas) in listOf(false to trocasPt, true to trocasEn)) {
                val contexto = if (ingles) r1 else c1
                val inicio = if (ingles) "R2: 5 sc, " else "C2: 5 pb, "
                for (troca in trocas) for (total in listOf("", " (5)")) {
                    pares++
                    val semTroca = troca.replace(Regex("""^(?:mude para|troque para|switch to|change to) """), "")
                    val nua = ler(contexto, inicio + semTroca.replace("{W}", palavra) + total)
                    val comTroca = ler(contexto, inicio + troca.replace("{W}", palavra) + total)
                    if (nua.flags.isNotEmpty() && comTroca.flags.isEmpty()) {
                        falhas += "${inicio + troca.replace("{W}", palavra) + total}: sem aviso, mas \"${semTroca.replace("{W}", palavra)}\" leva"
                    }
                }
            }
        }
        println("Pares de palavra desconhecida: $pares, com ${desconhecidas.size} palavras; troca sem aviso: ${falhas.size}")
        assertTrue(desconhecidas.size >= 60)
        assertTrue(falhas.take(40).joinToString("\n"), falhas.isEmpty())
    }

    private val coresPt = listOf(
        "branco", "branca", "brancos", "brancas", "preto", "preta", "azul", "azuis", "azul claro", "azul escuro",
        "azul bebê", "vermelho", "vermelha", "verde", "verdes", "verde claro", "verde escuro", "amarelo", "amarela",
        "rosa", "rosa claro", "rosa bebê", "roxo", "roxa", "laranja", "marrom", "marrons", "cinza", "cinza claro",
        "bege", "lilás", "violeta", "dourado", "dourada", "prateado", "prateada", "creme", "caramelo", "vinho",
        "salmão", "turquesa", "coral", "nude", "grafite", "mostarda", "terracota", "fúcsia",
    )
    private val coresEn = listOf(
        "white", "black", "blue", "light blue", "dark blue", "red", "green", "dark green", "light green", "yellow",
        "pink", "baby pink", "purple", "orange", "brown", "grey", "gray", "light grey", "beige", "lilac", "violet",
        "gold", "golden", "silver", "cream", "ivory", "navy", "teal", "turquoise", "coral", "peach", "mint", "tan",
        "burgundy", "mustard", "lavender", "magenta", "maroon", "MC", "CC", "main color", "contrast colour",
    )
    private val textosCorPt = listOf(
        "mude para {C}", "troque para {C}", "troque para {C} no último ponto", "mude para a cor {C}",
        "troque para a cor {C} no último ponto", "na cor {C}", "com a cor {C}",
    )
    private val textosCorEn = listOf(
        "change to {C}", "switch to {C}", "switch to {C} in last st", "change to color {C}", "change to colour {C} in last st",
        "with color {C}", "in colour {C}",
    )

    @Test
    fun `trocas de cor continuam limpas`() {
        val falhas = mutableListOf<String>()
        var linhas = 0
        fun conferir(contexto: String, linha: String) {
            linhas++
            val volta = ler(contexto, linha)
            if (volta.workedPerRound != StitchCounts.of(SINGLE_CROCHET to 6) || volta.statedTotal != 6 || volta.flags.isNotEmpty()) {
                falhas += "$linha: ${volta.workedPerRound} total ${volta.statedTotal} avisos ${volta.flags.map { it.kind }}"
            }
        }
        for (cor in coresPt) for (texto in textosCorPt) conferir(c1, "C2: 6 pb, ${texto.replace("{C}", cor)} (6)")
        for (cor in coresEn) for (texto in textosCorEn) {
            // "Change to color main color" não se escreve: os nomes que já dizem "color" ficam fora dos textos com "color".
            if ("colo" in cor && "colo" in texto) continue
            conferir(r1, "R2: 6 sc, ${texto.replace("{C}", cor)} (6)")
        }
        for ((contexto, linha) in listOf(
            r1 to "R2: change to color B, 6 sc (6)",
            c1 to "C2: 6 pb, troque para a cor rosa (6)",
            c1 to "C2: 6 pb, mude para branco (6)",
            r1 to "R2: switch to blue, 6 sc (6)",
        )) conferir(contexto, linha)
        println("Trocas de cor conferidas: $linhas; com erro: ${falhas.size}")
        assertEquals(falhas.take(40).joinToString("\n"), 0, falhas.size)
    }
}
