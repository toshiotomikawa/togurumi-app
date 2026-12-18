package com.togurumi.orcamento.pattern

import com.togurumi.orcamento.pattern.FlagKind.TOTAL_MISMATCH
import com.togurumi.orcamento.pattern.FlagKind.UNREADABLE_INSTRUCTION
import com.togurumi.orcamento.pattern.FlagKind.UNVERIFIED_COUNT
import com.togurumi.orcamento.pattern.StitchType.SINGLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.SLIP_STITCH
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * O pbx no próximo ponto: fecha a volta só quando nada depois dele, na mesma volta, trabalha pontos.
 * As linhas são montadas a partir de peças com contagem conhecida, e o esperado sai das peças, nunca do leitor.
 */
class PatternJoinTest {

    /** Uma peça de volta: o texto nas duas línguas, quantos pontos da volta anterior usa e o que produz. */
    private class Peca(
        val pt: String,
        val en: String,
        val usa: Int?,
        val produz: Int,
        val pb: Int,
        val trabalho: Boolean,
        val ilegivel: Boolean = false,
        /** A mesma peça com o "1" escrito, quando o número está implícito. */
        val comUm: Peca? = null,
    )

    private val anterior = 12
    private val contextoPt = "C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)"
    private val contextoEn = "R1: 6 sc in MR (6)\nR2: inc in each st around (12)"

    private val pbx = "pbx no próximo pb" to "sl st in next sc"
    private val antes = Peca("2 pb", "2 sc", 2, 2, 2, true)

    private val umPb = Peca("1 pb", "1 sc", 1, 1, 1, true)
    private val umAum = Peca("1 aum", "1 inc", 1, 2, 2, true)
    private val umDim = Peca("1 dim", "1 dec", 2, 1, 1, true)
    private val umRestantes = Peca("1 pb nos pontos restantes", "1 sc in each remaining st", null, 0, 0, true)

    private val seguintes = listOf(
        Peca("pb", "sc", 1, 1, 1, true, comUm = umPb),
        umPb,
        Peca("aum", "inc", 1, 2, 2, true, comUm = umAum),
        Peca("dim", "dec", 2, 1, 1, true, comUm = umDim),
        Peca("(pb, aum) x2", "(sc, inc) x2", 4, 6, 6, true),
        Peca("pb nos pontos restantes", "sc in each remaining st", null, 0, 0, true, comUm = umRestantes),
        umRestantes,
        Peca("arremate", "fasten off", 0, 0, 0, false),
        Peca("", "", 0, 0, 0, false),
        Peca("costure o pompom no topo", "sew the pompom on top", 0, 0, 0, false, ilegivel = true),
    )

    private class Resultado(val pontos: StitchCounts, val total: Int?, val avisos: List<FlagKind>)

    private fun ler(contexto: String, linha: String): PatternRound =
        PatternParser.parse("$contexto\n$linha").parts.flatMap { it.rounds }.last()

    /** A volta montada: [inicio] diz se o pbx abre a volta ou vem depois de "2 pb". */
    private fun montar(ingles: Boolean, inicio: Boolean, seguinte: Peca, total: String): Pair<String, Resultado> {
        val partes = buildList {
            if (!inicio) add(if (ingles) antes.en else antes.pt)
            add(if (ingles) pbx.second else pbx.first)
            val texto = if (ingles) seguinte.en else seguinte.pt
            if (texto.isNotEmpty()) add(texto)
        }
        val rotulo = if (ingles) "R3: " else "C3: "
        // O pbx usa um ponto da volta anterior só quando vem trabalho depois dele.
        val usadoAntes = (if (inicio) 0 else antes.usa!!) + (if (seguinte.trabalho) 1 else 0)
        val restantes = anterior - usadoAntes
        val pbSeguinte = if (seguinte.usa == null) restantes else seguinte.pb
        val produzSeguinte = if (seguinte.usa == null) restantes else seguinte.produz
        val pb = (if (inicio) 0 else antes.pb) + pbSeguinte
        val certo = (if (inicio) 0 else antes.produz) + produzSeguinte
        val pontos = StitchCounts.of(SINGLE_CROCHET to pb, SLIP_STITCH to 1)
        val (sufixo, escrito) = when (total) {
            "certo" -> " ($certo)" to certo
            "errado" -> " (${certo + 1})" to certo + 1
            else -> "" to null
        }
        val avisos = buildList {
            if (seguinte.ilegivel) add(UNREADABLE_INSTRUCTION)
            if (escrito == null && seguinte.usa == null) add(UNVERIFIED_COUNT)
            if (escrito != null && escrito != certo) add(TOTAL_MISMATCH)
        }
        return (rotulo + partes.joinToString(", ") + sufixo) to Resultado(pontos, escrito, avisos)
    }

    @Test
    fun `o pbx no próximo ponto só fecha a volta quando nada depois dele trabalha pontos`() {
        val falhas = mutableListOf<String>()
        var variantes = 0
        for (ingles in listOf(false, true)) {
            for (inicio in listOf(true, false)) {
                for (seguinte in seguintes) {
                    // Sem trabalho antes nem depois, a volta seria só o pbx: não é uma volta real.
                    if (inicio && !seguinte.trabalho) continue
                    for (total in listOf("nenhum", "certo", "errado")) {
                        val (linha, esperado) = montar(ingles, inicio, seguinte, total)
                        variantes++
                        val volta = ler(if (ingles) contextoEn else contextoPt, linha)
                        val avisos = volta.flags.map { it.kind }
                        val ok = volta.workedPerRound == esperado.pontos && volta.statedTotal == esperado.total &&
                            if (seguinte.ilegivel) avisos.toSet() == esperado.avisos.toSet() else avisos == esperado.avisos
                        if (!ok) {
                            falhas += "$linha: esperado ${esperado.pontos} total ${esperado.total} avisos ${esperado.avisos}, " +
                                "lido ${volta.workedPerRound} total ${volta.statedTotal} avisos $avisos"
                        }
                        if (total == "errado" && TOTAL_MISMATCH !in avisos) falhas += "$linha: total errado sem aviso"
                    }
                }
            }
        }
        println("Variantes do pbx: $variantes; com erro: ${falhas.size}")
        assertTrue(falhas.joinToString("\n"), falhas.isEmpty())
    }

    @Test
    fun `o número implícito e o 1 escrito dão o mesmo resultado`() {
        val falhas = mutableListOf<String>()
        var pares = 0
        for (ingles in listOf(false, true)) {
            for (inicio in listOf(true, false)) {
                for (seguinte in seguintes.filter { it.comUm != null }) {
                    for (total in listOf("nenhum", "certo", "errado")) {
                        pares++
                        val contexto = if (ingles) contextoEn else contextoPt
                        val (linha, _) = montar(ingles, inicio, seguinte, total)
                        val (linhaComUm, _) = montar(ingles, inicio, seguinte.comUm!!, total)
                        val a = ler(contexto, linha)
                        val b = ler(contexto, linhaComUm)
                        if (a.workedPerRound != b.workedPerRound || a.statedTotal != b.statedTotal ||
                            a.flags.map { it.kind } != b.flags.map { it.kind }
                        ) {
                            falhas += "$linha / $linhaComUm: ${a.workedPerRound} ${a.flags.map { it.kind }} " +
                                "contra ${b.workedPerRound} ${b.flags.map { it.kind }}"
                        }
                    }
                }
            }
        }
        println("Pares implícito e explícito: $pares; diferentes: ${falhas.size}")
        assertTrue(falhas.joinToString("\n"), falhas.isEmpty())
    }
}
