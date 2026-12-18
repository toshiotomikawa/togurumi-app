package com.togurumi.orcamento.pattern

import com.togurumi.orcamento.pattern.StitchType.CHAIN
import com.togurumi.orcamento.pattern.StitchType.SINGLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.SLIP_STITCH
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Um lugar quer dizer a mesma coisa, seja qual for o jeito de escrever. As linhas são montadas com todas as
 * combinações de preposição, artigo, ordinal ou "próximo" e ponto (genérico ou pelo tipo), nas duas línguas, com o
 * pbx no fim e no meio da volta. Cada jeito tem de dar exatamente o mesmo que o jeito mais simples, e o jeito mais
 * simples é conferido com a contagem feita à mão.
 *
 * Combinações deixadas de fora, porque ninguém escreve assim: gênero que não concorda ("na primeiro pb"); um tipo de
 * ponto que a volta não trabalha ("pbx no próximo pa" numa volta só de pb); o pbx no primeiro ponto no meio da volta;
 * "join with" e "feche com" no meio da volta; "top of" fora do primeiro ponto.
 */
class PatternPlaceTest {

    private enum class Lugar { PRIMEIRO, PROXIMO, MESMO }

    /** Uma volta para montar: onde o pbx vai, o texto antes e depois dele, e a contagem feita à mão. */
    private class Molde(
        val contexto: String,
        val antes: String,
        val depois: String,
        val total: Int,
        val pontos: StitchCounts,
    )

    private class Forma(val texto: String, val lugar: Lugar, val molde: Molde, val simples: String)

    private val r1 = "R1: 6 sc in MR (6)"
    private val r12 = "$r1\nR2: 6 inc (12)"
    private val c1 = "C1: 6 pb no anel mágico (6)"
    private val c12 = "$c1\nC2: 6 aum (12)"

    // No fim da volta o pbx fecha a volta (primeiro e próximo) ou vai no mesmo ponto: em todos os casos não usa
    // ponto da volta anterior.
    private val fimEn = Molde(r1, "R2: 6 sc, ", "", 6, StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1))
    private val fimPt = Molde(c1, "C2: 6 pb, ", "", 6, StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1))
    private val fimCorrEn = Molde(r1, "R2: ch 1, 6 sc, ", "", 6, StitchCounts.of(SINGLE_CROCHET to 6, CHAIN to 1, SLIP_STITCH to 1))
    private val fimCorrPt = Molde(c1, "C2: 1 corr, 6 pb, ", "", 6, StitchCounts.of(SINGLE_CROCHET to 6, CHAIN to 1, SLIP_STITCH to 1))

    // No meio da volta: no próximo ponto o pbx usa um ponto (5 + 1 + 6 = 12); no mesmo ponto não usa nenhum.
    private val meioEn = Molde(r12, "R3: 5 sc, ", ", 6 sc", 11, StitchCounts.of(SINGLE_CROCHET to 11, SLIP_STITCH to 1))
    private val meioPt = Molde(c12, "C3: 5 pb, ", ", 6 pb", 11, StitchCounts.of(SINGLE_CROCHET to 11, SLIP_STITCH to 1))

    private fun formasEn(): List<Forma> = buildList {
        val preps = listOf("in", "into", "to", "at")
        val leadsFim = listOf("sl st", "1 sl st", "join with sl st")
        val sufixosFim = listOf("", " to join")
        fun add(lugar: Lugar, ordinais: List<String>, artigos: List<String>, pontos: List<String>, molde: Molde, leads: List<String>, sufixos: List<String>) {
            for (lead in leads) for (sufixo in sufixos) {
                val simples = "$lead in ${ordinais[0]} ${pontos[0]}$sufixo"
                for (p in preps) for (a in artigos) for (o in ordinais) for (s in pontos) {
                    add(Forma("$lead $p $a$o $s$sufixo", lugar, molde, simples))
                }
            }
        }
        val pontos = listOf("st", "stitch", "sc")
        add(Lugar.PRIMEIRO, listOf("first", "1st"), listOf("", "the ", "top of ", "top of the "), pontos, fimEn, leadsFim, sufixosFim)
        add(Lugar.PRIMEIRO, listOf("first", "1st"), listOf("", "the ", "top of ", "top of the "), listOf("ch"), fimCorrEn, leadsFim, sufixosFim)
        add(Lugar.PROXIMO, listOf("next"), listOf("", "the "), pontos, fimEn, leadsFim, sufixosFim)
        add(Lugar.PROXIMO, listOf("next"), listOf("", "the "), pontos, meioEn, listOf("sl st", "1 sl st"), listOf(""))
        add(Lugar.MESMO, listOf("same"), listOf("", "the "), pontos, fimEn, leadsFim, sufixosFim)
        add(Lugar.MESMO, listOf("same"), listOf("", "the "), pontos, meioEn, listOf("sl st", "1 sl st"), listOf(""))
    }

    private fun formasPt(): List<Forma> = buildList {
        val leadsFim = listOf("pbx", "1 pbx", "feche com 1 pbx")
        val sufixosFim = listOf("", " para fechar")
        fun add(lugar: Lugar, preps: List<String>, ordinais: List<String>, pontos: List<String>, molde: Molde, leads: List<String>, sufixos: List<String>) {
            for (lead in leads) for (sufixo in sufixos) {
                val simples = "$lead ${preps[0]} ${ordinais[0]} ${pontos[0]}$sufixo"
                for (p in preps) for (o in ordinais) for (s in pontos) add(Forma("$lead $p $o $s$sufixo", lugar, molde, simples))
            }
        }
        val masc = listOf("ponto", "pt", "pb")
        add(Lugar.PRIMEIRO, listOf("no", "ao"), listOf("primeiro", "1º", "1o"), masc, fimPt, leadsFim, sufixosFim)
        add(Lugar.PRIMEIRO, listOf("na", "à"), listOf("primeira", "1ª", "1a"), listOf("corr", "correntinha"), fimCorrPt, leadsFim, sufixosFim)
        add(Lugar.PROXIMO, listOf("no", "ao"), listOf("próximo"), masc, fimPt, leadsFim, sufixosFim)
        add(Lugar.PROXIMO, listOf("no", "ao"), listOf("próximo"), masc, meioPt, listOf("pbx", "1 pbx"), listOf(""))
        add(Lugar.MESMO, listOf("no"), listOf("mesmo"), masc, fimPt, leadsFim, sufixosFim)
        add(Lugar.MESMO, listOf("no"), listOf("mesmo"), masc, meioPt, listOf("pbx", "1 pbx"), listOf(""))
    }

    private fun linha(f: Forma, texto: String) = "${f.molde.antes}$texto${f.molde.depois} (${f.molde.total})"

    private fun ler(contexto: String, linha: String): PatternRound =
        PatternParser.parse("$contexto\n$linha").parts.flatMap { it.rounds }.last()

    @Test
    fun `todo jeito de escrever um lugar dá o mesmo que o jeito mais simples`() {
        val formas = formasEn() + formasPt()
        val falhas = mutableListOf<String>()
        val simplesConferidas = mutableSetOf<String>()
        for (f in formas) {
            val simples = ler(f.molde.contexto, linha(f, f.simples))
            if (simplesConferidas.add(linha(f, f.simples))) {
                // O jeito mais simples, conferido com a conta feita à mão.
                if (simples.workedPerRound != f.molde.pontos || simples.statedTotal != f.molde.total || simples.flags.isNotEmpty()) {
                    falhas += "${linha(f, f.simples)}: esperado ${f.molde.pontos} total ${f.molde.total} sem avisos, " +
                        "lido ${simples.workedPerRound} total ${simples.statedTotal} avisos ${simples.flags.map { it.kind }}"
                }
            }
            val volta = ler(f.molde.contexto, linha(f, f.texto))
            if (volta.workedPerRound != simples.workedPerRound || volta.statedTotal != simples.statedTotal ||
                volta.flags.map { it.kind } != simples.flags.map { it.kind }
            ) {
                falhas += "${linha(f, f.texto)}: lido ${volta.workedPerRound} total ${volta.statedTotal} avisos " +
                    "${volta.flags.map { it.kind }}, mas o jeito simples dá ${simples.workedPerRound} ${simples.flags.map { it.kind }}"
            }
        }
        println("Jeitos de escrever um lugar: ${formas.size}; jeitos simples conferidos à mão: ${simplesConferidas.size}; com erro: ${falhas.size}")
        assertTrue(falhas.take(40).joinToString("\n"), falhas.isEmpty())
    }

    @Test
    fun `as linhas da revisão do v8 leem limpas`() {
        for ((contexto, linha) in listOf(
            r1 to "R2: 6 sc, sl st in next sc to join (6)",
            r1 to "R2: 6 sc, sl st in next st to join (6)",
            c1 to "C2: 6 pb, feche com 1 pbx no próximo ponto (6)",
            c1 to "C2: 6 pb, feche com 1 pbx no próximo pb (6)",
        )) {
            val volta = ler(contexto, linha)
            assertEquals(linha, StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1), volta.workedPerRound)
            assertEquals(linha, 6, volta.statedTotal)
            assertEquals(linha, emptyList<FlagKind>(), volta.flags.map { it.kind })
        }
    }
}
