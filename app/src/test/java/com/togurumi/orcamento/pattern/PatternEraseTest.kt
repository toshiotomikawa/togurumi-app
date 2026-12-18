package com.togurumi.orcamento.pattern

import com.togurumi.orcamento.pattern.StitchType.CHAIN
import com.togurumi.orcamento.pattern.StitchType.DOUBLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.HALF_DOUBLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.SINGLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.SLIP_STITCH
import com.togurumi.orcamento.pattern.StitchType.TREBLE_CROCHET
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Texto só pode sumir da conta quando nada nele pode ser ponto. Cada palavra de ponto, aumento, diminuição ou
 * correntinha que o leitor conhece, nas duas línguas, abreviada e por extenso, é posta dentro do texto de cada regra
 * que apaga palavras. Ela tem de ser contada certo ou levar aviso; nunca pode sumir em silêncio.
 *
 * Regras que apagam texto e não têm lugar para outra palavra (o texto é fixo, como "deixando uma ponta longa",
 * "encha com fibra", "weave in ends", "nas alças da frente", "in BLO", "para virar", "to turn", "(não conta como
 * ponto)", "repita de * a *") não entram: nenhuma palavra de ponto cabe nelas.
 */
class PatternEraseTest {

    /** Uma palavra de ponto e o que ela trabalha quando vem sozinha, sem número. */
    private class Palavra(val texto: String, val pontos: StitchCounts, val produz: Int)

    private val palavrasEn = listOf(
        Palavra("sc", StitchCounts.of(SINGLE_CROCHET to 1), 1),
        Palavra("single crochet", StitchCounts.of(SINGLE_CROCHET to 1), 1),
        Palavra("hdc", StitchCounts.of(HALF_DOUBLE_CROCHET to 1), 1),
        Palavra("half double crochet", StitchCounts.of(HALF_DOUBLE_CROCHET to 1), 1),
        Palavra("dc", StitchCounts.of(DOUBLE_CROCHET to 1), 1),
        Palavra("double crochet", StitchCounts.of(DOUBLE_CROCHET to 1), 1),
        Palavra("tr", StitchCounts.of(TREBLE_CROCHET to 1), 1),
        Palavra("treble crochet", StitchCounts.of(TREBLE_CROCHET to 1), 1),
        Palavra("sl st", StitchCounts.of(SLIP_STITCH to 1), 0),
        Palavra("slip stitch", StitchCounts.of(SLIP_STITCH to 1), 0),
        Palavra("ch", StitchCounts.of(CHAIN to 1), 0),
        Palavra("chain", StitchCounts.of(CHAIN to 1), 0),
        Palavra("inc", StitchCounts.of(SINGLE_CROCHET to 2), 2),
        Palavra("increase", StitchCounts.of(SINGLE_CROCHET to 2), 2),
        Palavra("dec", StitchCounts.of(SINGLE_CROCHET to 1), 1),
        Palavra("decrease", StitchCounts.of(SINGLE_CROCHET to 1), 1),
        Palavra("sc2tog", StitchCounts.of(SINGLE_CROCHET to 1), 1),
    )
    private val palavrasPt = listOf(
        Palavra("pb", StitchCounts.of(SINGLE_CROCHET to 1), 1),
        Palavra("ponto baixo", StitchCounts.of(SINGLE_CROCHET to 1), 1),
        Palavra("mpa", StitchCounts.of(HALF_DOUBLE_CROCHET to 1), 1),
        Palavra("meio ponto alto", StitchCounts.of(HALF_DOUBLE_CROCHET to 1), 1),
        Palavra("pa", StitchCounts.of(DOUBLE_CROCHET to 1), 1),
        Palavra("ponto alto", StitchCounts.of(DOUBLE_CROCHET to 1), 1),
        Palavra("pad", StitchCounts.of(TREBLE_CROCHET to 1), 1),
        Palavra("ponto alto duplo", StitchCounts.of(TREBLE_CROCHET to 1), 1),
        Palavra("pbx", StitchCounts.of(SLIP_STITCH to 1), 0),
        Palavra("ponto baixíssimo", StitchCounts.of(SLIP_STITCH to 1), 0),
        Palavra("corr", StitchCounts.of(CHAIN to 1), 0),
        Palavra("correntinha", StitchCounts.of(CHAIN to 1), 0),
        Palavra("aum", StitchCounts.of(SINGLE_CROCHET to 2), 2),
        Palavra("aumento", StitchCounts.of(SINGLE_CROCHET to 2), 2),
        Palavra("dim", StitchCounts.of(SINGLE_CROCHET to 1), 1),
        Palavra("diminuição", StitchCounts.of(SINGLE_CROCHET to 1), 1),
    )

    /** O texto de cada regra que apaga palavras, com {W} onde cabe outra palavra. */
    private val textosEn = listOf(
        "switch to {W} in last st",
        "change to {W} in last stitch",
        "change to {W}",
        "switch to colour {W}",
        "change to color {W} in next st",
        "with color {W}",
        "in colour {W}",
    )
    private val textosPt = listOf(
        "mude para {W} no último ponto",
        "troque para {W}",
        "troque para a cor {W}",
        "mude para a cor {W} no próximo ponto",
        "na cor {W}",
        "com a cor {W}",
        "corte o fio da cor {W}",
    )

    private val contextoEn = "R1: 6 sc in MR (6)"
    private val contextoPt = "C1: 6 pb no anel mágico (6)"

    private fun ler(contexto: String, linha: String): PatternRound =
        PatternParser.parse("$contexto\n$linha").parts.flatMap { it.rounds }.last()

    @Test
    fun `nenhuma palavra de ponto some dentro de um texto que se apaga`() {
        val falhas = mutableListOf<String>()
        var variantes = 0
        for (ingles in listOf(false, true)) {
            val palavras = if (ingles) palavrasEn else palavrasPt
            val textos = if (ingles) textosEn else textosPt
            val (contexto, inicio, antes) = if (ingles) Triple(contextoEn, "R2: ", StitchCounts.of(SINGLE_CROCHET to 5))
            else Triple(contextoPt, "C2: ", StitchCounts.of(SINGLE_CROCHET to 5))
            val cinco = if (ingles) "5 sc" else "5 pb"
            for (palavra in palavras) for (texto in textos) {
                val certo = 5 + palavra.produz
                // Sem total, com o total certo, e com o total que daria se a palavra sumisse.
                for (total in listOf(null, certo, 5)) {
                    variantes++
                    val linha = "$inicio$cinco, ${texto.replace("{W}", palavra.texto)}" + (total?.let { " ($it)" } ?: "")
                    val volta = ler(contexto, linha)
                    val esperado = antes + palavra.pontos
                    val contouCerto = volta.workedPerRound == esperado
                    if (!contouCerto && volta.flags.isEmpty()) {
                        falhas += "$linha: lido ${volta.workedPerRound} sem aviso, esperado $esperado"
                    }
                }
            }
        }
        println("Palavras de ponto dentro de textos que se apagam: $variantes; sumiram em silêncio: ${falhas.size}")
        assertTrue(falhas.take(40).joinToString("\n"), falhas.isEmpty())
    }

    @Test
    fun `as linhas da revisão do v9 contam o ponto que vem com a troca`() {
        val r1 = "R1: 6 sc in MR (6)"
        val r1b = "R1: 6 sc (6)"
        val c1 = "C1: 6 pb (6)"
        val casos = listOf(
            Triple(r1, "R2: 5 sc, switch to dc in last st", StitchCounts.of(SINGLE_CROCHET to 5, DOUBLE_CROCHET to 1)),
            Triple(c1, "C2: 5 pb, mude para pa no último ponto", StitchCounts.of(SINGLE_CROCHET to 5, DOUBLE_CROCHET to 1)),
            Triple(r1b, "R2: 5 sc, switch to inc in last stitch", StitchCounts.of(SINGLE_CROCHET to 7)),
            Triple(c1, "C2: 5 pb, mude para pbx no último ponto", StitchCounts.of(SINGLE_CROCHET to 5, SLIP_STITCH to 1)),
            Triple(r1b, "R2: 5 sc, switch to sl st in last stitch", StitchCounts.of(SINGLE_CROCHET to 5, SLIP_STITCH to 1)),
        )
        for ((contexto, linha, esperado) in casos) {
            val produz = esperado[SINGLE_CROCHET] + esperado[DOUBLE_CROCHET]
            for (total in listOf("", " ($produz)")) {
                val volta = ler(contexto, linha + total)
                assertEquals(linha + total, esperado, volta.workedPerRound)
            }
        }
    }

    @Test
    fun `trocas de cor de verdade continuam limpas`() {
        for ((contexto, linha) in listOf(
            "C1: 6 pb (6)" to "C2: 6 pb, troque para a cor branca no último ponto (6)",
            "C1: 6 pb (6)" to "C2: 6 pb, mude para branco (6)",
            "R1: 6 sc (6)" to "R2: 6 sc, change to white in last st (6)",
            "R1: 6 sc (6)" to "R2: change to color B, 6 sc (6)",
            "R1: 6 sc (6)" to "R2: switch to blue, 6 sc (6)",
            "C1: 6 pb (6)" to "C2: 6 pb, troque para a cor branca no último pb (6)",
        )) {
            val volta = ler(contexto, linha)
            assertEquals(linha, StitchCounts.of(SINGLE_CROCHET to 6), volta.workedPerRound)
            assertEquals(linha, 6, volta.statedTotal)
            assertEquals(linha, emptyList<FlagKind>(), volta.flags.map { it.kind })
        }
    }
}
