package com.togurumi.orcamento.pattern

import com.togurumi.orcamento.pattern.FlagKind.AMBIGUOUS_GROUP
import com.togurumi.orcamento.pattern.FlagKind.MORE_THAN_PREVIOUS
import com.togurumi.orcamento.pattern.FlagKind.NO_STITCHES
import com.togurumi.orcamento.pattern.FlagKind.TOTAL_MISMATCH
import com.togurumi.orcamento.pattern.FlagKind.UNREADABLE_INSTRUCTION
import com.togurumi.orcamento.pattern.FlagKind.UNVERIFIED_COUNT
import com.togurumi.orcamento.pattern.StitchType.DOUBLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.SINGLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.SLIP_STITCH
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Linhas de volta como aparecem em receitas de amigurumi, cada uma com a contagem esperada e os avisos.
 * Uma linha sem aviso tem de contar certo; uma linha que pode ser lida de dois jeitos tem de levar aviso.
 */
class PatternCorpusTest {

    /** [contexto]: as voltas anteriores, para que a linha tenha de onde partir. */
    private class Caso(
        val contexto: String?,
        val linha: String,
        val pontos: StitchCounts,
        val total: Int?,
        val avisos: List<FlagKind>,
        val ingles: Boolean = false,
    )

    private companion object {
        const val C1_6 = "C1: 6 pb no anel mágico (6)"
        const val C2_12 = "$C1_6\nC2: 6 aum (12)"
        const val C3_18 = "$C2_12\nC3: (1 pb, aum) x6 (18)"
        const val C4_24 = "$C3_18\nC4: (2 pb, aum) x6 (24)"
        const val R1_6 = "Rnd 1: 6 sc in magic ring (6)"
        const val R2_12 = "$R1_6\nRnd 2: inc in each st around (12)"
        const val R3_18 = "$R2_12\nRnd 3: (sc, inc) x6 (18)"
        const val R4_24 = "$R3_18\nRnd 4: (2 sc, inc) x6 (24)"
    }

    private val casos = listOf(
        Caso(null, "C1: 6 pb no anel mágico (6)", StitchCounts.of(SINGLE_CROCHET to 6), 6, listOf()),
        Caso(null, "C1: 6 pb no anel mágico", StitchCounts.of(SINGLE_CROCHET to 6), null, listOf()),
        Caso(null, "C1: 6 pontos baixos no anel mágico (6 pontos)", StitchCounts.of(SINGLE_CROCHET to 6), 6, listOf()),
        Caso(null, "C1: 6 pb no anel mágico, (6 pb). Arremate.", StitchCounts.of(SINGLE_CROCHET to 6), null, listOf(AMBIGUOUS_GROUP)),
        Caso(null, "Volta 1: 8 pb no anel mágico = 8 pontos", StitchCounts.of(SINGLE_CROCHET to 8), 8, listOf()),
        Caso(null, "C1: 6 pb no anel mágico (6 pontos baixos).", StitchCounts.of(SINGLE_CROCHET to 6), 6, listOf()),
        Caso(null, "C1: 6 pb, (2 pb no mesmo ponto)", StitchCounts.of(SINGLE_CROCHET to 8), null, listOf(UNVERIFIED_COUNT)),
        Caso(null, "C1: 6 pb + (6 pa)", StitchCounts.of(SINGLE_CROCHET to 6, DOUBLE_CROCHET to 6), null, listOf()),
        Caso(C1_6, "C2: 6 aum (12)", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf()),
        Caso(C1_6, "C2: aum em todos os pontos (12)", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf()),
        Caso(C1_6, "C2: 2 pb em cada ponto (12 pontos)", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf()),
        Caso(C1_6, "C2: 6 aumentos = 12 pb", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf()),
        Caso(C1_6, "C2: aumento em todos os pontos - 12 pontos", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf()),
        Caso(C1_6, "2ª volta: 6 aum (12 pb)", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf()),
        Caso(C1_6, "C2: 6 aum (12). Fechar com 1 pbx.", StitchCounts.of(SINGLE_CROCHET to 12, SLIP_STITCH to 1), 12, listOf()),
        Caso(C1_6, "C2: 6 aum (12 pontos baixos), feche no primeiro ponto", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6 (18)", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6 (18 pontos baixos)", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6 (18 pb), arremate", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C2_12, "C3: *1 pb, 1 aum* repita 6 vezes (18)", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C2_12, "C3: (pb, aum) 6 vezes = 18 pontos", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C2_12, "C3: [1 pb, 1 aum] x 6 [18]", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6 → 18", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6 (total: 18)", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6 – 18 pontos", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C2_12, "C3: (1 ponto baixo, 1 aumento) x6 (18 pb)", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6, (18 pb)", StitchCounts.of(SINGLE_CROCHET to 18), null, listOf(AMBIGUOUS_GROUP)),
        Caso(C2_12, "C3: (1 pb, aum) x6 (18 pa)", StitchCounts.of(SINGLE_CROCHET to 18, DOUBLE_CROCHET to 18), null, listOf(AMBIGUOUS_GROUP, MORE_THAN_PREVIOUS)),
        Caso(C3_18, "C4: (2 pb, aum) x6 (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C3_18, "C4: 1 pb, aum, (2 pb, aum) x5, 1 pb (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C4_24, "C5-C8: 24 pb (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C4_24, "C5 a C8: pb em todos os pontos (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C4_24, "C5: 24 pb nas alças da frente (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C4_24, "C5: somente nas alças de trás, 24 pb (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C4_24, "C5: 24 pb (24) e arremate", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C4_24, "C5: 1 pb em cada ponto (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C4_24, "C5: (2 pb, dim) x6 (18)", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C4_24, "C5: (2 pontos baixos, 1 diminuição) x6 (18 pontos baixos), encha a peça", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C3_18, "C4: (1 pb, dim) x6 (12). Encha com fibra.", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf()),
        Caso(C2_12, "C3: 6 dim (6). Arremate e corte o fio.", StitchCounts.of(SINGLE_CROCHET to 6), 6, listOf()),
        Caso(C2_12, "C3: dim em todos os pontos (6), arremate deixando uma ponta longa", StitchCounts.of(SINGLE_CROCHET to 6), 6, listOf()),
        Caso(C2_12, "C3: 6 dim (6), feche e prenda o fio.", StitchCounts.of(SINGLE_CROCHET to 6), 6, listOf()),
        Caso(C4_24, "C5: com a cor rosa, 24 pb (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C4_24, "C5: 12 pb na cor amarela, 12 pb na cor rosa (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C4_24, "C5: troque para a cor branca e faça 24 pb (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C1_6, "C2: 6 aum (12) (12)", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf(AMBIGUOUS_GROUP)),
        Caso(C2_12, "C3: (1 pb, aum) x6 (18 pb) (6 pb)", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf(AMBIGUOUS_GROUP)),
        Caso(C1_6, "C2: 6 aum nas alças da frente (12 pb)", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6 (18 pb), feche com 1 pbx no primeiro ponto", StitchCounts.of(SINGLE_CROCHET to 18, SLIP_STITCH to 1), 18, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6 18 pb", StitchCounts.of(SINGLE_CROCHET to 18), null, listOf(AMBIGUOUS_GROUP)),
        Caso(C2_12, "C3: (1 pb, aum) x6 = 18", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(R1_6, "Rnd 2: inc in each st around (12)", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf(), ingles = true),
        Caso(R2_12, "Rnd 3: (sc, inc) x6 (18 sc)", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf(), ingles = true),
        Caso(R2_12, "Rnd 3: (sc, inc) x6 (18 single crochet), fasten off", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf(), ingles = true),
        Caso(R3_18, "Rnd 4: [2 sc, inc] repeat 6 times [24]", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf(), ingles = true),
        Caso(R4_24, "Rnd 5-8: sc in each st around (24 sts)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf(), ingles = true),
        Caso(R4_24, "Rnd 5: (2 sc, dec) x6 = 18", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf(), ingles = true),
        Caso(R3_18, "Rnd 4: in BLO, 18 sc (18)", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf(), ingles = true),
        Caso(R2_12, "Rnd 3: 6 dec (6). Finish off, leaving a long tail.", StitchCounts.of(SINGLE_CROCHET to 6), 6, listOf(), ingles = true),
        Caso(null, "Rnd 1: 6 sc in magic ring, (6 sc). Stuff.", StitchCounts.of(SINGLE_CROCHET to 6), null, listOf(AMBIGUOUS_GROUP), ingles = true),
        Caso(R2_12, "Rnd 3: (sc, inc) x6 (18 dc)", StitchCounts.of(SINGLE_CROCHET to 18, DOUBLE_CROCHET to 18), null, listOf(AMBIGUOUS_GROUP, MORE_THAN_PREVIOUS), ingles = true),
        Caso(R2_12, "Rnd 3: (sc, inc) x6 (18 stitches). Fasten off and stuff.", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf(), ingles = true),
        Caso(R1_6, "Rnd 2: 6 increases (12 single crochets)", StitchCounts.of(SINGLE_CROCHET to 12), 12, listOf(), ingles = true),
        Caso(R4_24, "Rnd 5: change to color B, sc in each st around (24)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf(), ingles = true),
        Caso(R2_12, "Rnd 3: (sc, inc) x6, (18 sc)", StitchCounts.of(SINGLE_CROCHET to 18), null, listOf(AMBIGUOUS_GROUP), ingles = true),
        Caso(C2_12, "C3: (1 pb, aum) x6 (18 pontos no total)", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(C4_24, "C5: 24 pb (total de 24 pontos)", StitchCounts.of(SINGLE_CROCHET to 24), 24, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6 - total: 18", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        // Linhas da revisão, lidas sozinhas.
        Caso(null, "C3: (1 pb, aum) x6 (18 pb), feche com 1 pbx no primeiro ponto", StitchCounts.of(SINGLE_CROCHET to 18, SLIP_STITCH to 1), 18, listOf()),
        Caso(null, "R1: (sc, inc) x4 (12 sc), join with 1 sl st", StitchCounts.of(SINGLE_CROCHET to 12, SLIP_STITCH to 1), 12, listOf(), ingles = true),
        Caso(null, "C1: (1 pb, aum) x6 (18 pb), troque para a cor branca", StitchCounts.of(SINGLE_CROCHET to 18), 18, listOf()),
        Caso(null, "C1: 4 pb + (4 pb), corte o fio", StitchCounts.of(SINGLE_CROCHET to 8), null, listOf()),
        // Linhas da revisão do v6, lidas sozinhas: nada depois do total é descartado.
        Caso(null, "C1: 6 pb (6), 3 corr, 1 pbx na primeira corr", StitchCounts.of(SINGLE_CROCHET to 6, StitchType.CHAIN to 3, SLIP_STITCH to 1), 6, listOf()),
        Caso(null, "R1: 6 sc in MR (6), 1 sl st in next sc", StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1), 6, listOf(), ingles = true),
        Caso(null, "C1: 6 pb (6), feche com 1 pbx no 1º pb", StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1), 6, listOf()),
        // Correntinhas de subida e de virar contam como correntinhas, sem aviso.
        Caso(null, "C1: suba 3 corr, 6 pa no anel mágico (6)", StitchCounts.of(DOUBLE_CROCHET to 6, StitchType.CHAIN to 3), 6, listOf()),
        Caso(null, "Row 1: ch 3, turn, 6 dc (6)", StitchCounts.of(DOUBLE_CROCHET to 6, StitchType.CHAIN to 3), 6, listOf(), ingles = true),
        Caso(null, "C1: 6 pb (6), 1 pb no mesmo ponto", StitchCounts.of(SINGLE_CROCHET to 7), 6, listOf(TOTAL_MISMATCH)),
        Caso(null, "C1: 6 pb (6), costure o pompom no topo", StitchCounts.of(SINGLE_CROCHET to 6), 6, listOf(UNREADABLE_INSTRUCTION)),
        // Revisão do v7: o pbx no próximo ponto só fecha a volta se nada depois dele trabalha pontos.
        Caso(R1_6, "R2: sl st in next sc, sc in each remaining st (5)", StitchCounts.of(SINGLE_CROCHET to 5, SLIP_STITCH to 1), 5, listOf(), ingles = true),
        Caso(R1_6, "R2: sl st in next sc, 1 sc in each remaining st (5)", StitchCounts.of(SINGLE_CROCHET to 5, SLIP_STITCH to 1), 5, listOf(), ingles = true),
        Caso(R1_6, "R2: sl st in next sc, sc in each remaining st (6)", StitchCounts.of(SINGLE_CROCHET to 5, SLIP_STITCH to 1), 6, listOf(TOTAL_MISMATCH), ingles = true),
        Caso(C1_6, "C2: pbx no próximo pb, pb nos pontos restantes (5)", StitchCounts.of(SINGLE_CROCHET to 5, SLIP_STITCH to 1), 5, listOf()),
        Caso(null, "R1: 6 sc in MR (6), sl st to next sc", StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1), 6, listOf(), ingles = true),
        // Frases de ligação comuns, nas duas línguas, não levam aviso.
        Caso(null, "C1: 6 pb (6), 1 pbx para fechar", StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1), 6, listOf()),
        Caso(null, "C1: 6 pb (6), 2 corr para virar", StitchCounts.of(SINGLE_CROCHET to 6, StitchType.CHAIN to 2), 6, listOf()),
        Caso(null, "C1: 6 pb (6), 1 pbx para unir", StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1), 6, listOf()),
        Caso(null, "R1: 6 sc in MR (6), 1 sl st to close", StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1), 6, listOf(), ingles = true),
        Caso(null, "R1: 6 sc in MR (6), 1 sl st to join", StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1), 6, listOf(), ingles = true),
        Caso(null, "R1: 6 sc in MR (6), ch 1 to turn", StitchCounts.of(SINGLE_CROCHET to 6, StitchType.CHAIN to 1), 6, listOf(), ingles = true),
        // "To first dc" é um lugar, como "in first dc".
        Caso(null, "R1: 8 dc in MR (8 dc), join with sl st to first dc", StitchCounts.of(DOUBLE_CROCHET to 8, SLIP_STITCH to 1), 8, listOf(), ingles = true),
        Caso(null, "R1: 6 sc in MR (6), sl st to the first sc", StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1), 6, listOf(), ingles = true),
        Caso(null, "C1: 6 pb no anel mágico (6), pbx ao primeiro pb", StitchCounts.of(SINGLE_CROCHET to 6, SLIP_STITCH to 1), 6, listOf()),
        Caso(null, "C1: 6 pa no anel mágico (6), pbx à primeira pa", StitchCounts.of(DOUBLE_CROCHET to 6, SLIP_STITCH to 1), 6, listOf()),
        // Linhas escritas à parte, do jeito que se escreve em receitas, com a contagem esperada de quem escreveu.
        Caso(null, "C1: 6 pb no anel mágico (6)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6), 6, listOf()),
        Caso("C1: 6 pb no anel mágico (6)", "C2: 6 aum (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), 12, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: (1 pb, 1 aum) x6 (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 18, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "Volta 4: *2 pb, 1 aum* repetir 6 vezes = 24 pontos", StitchCounts.of(StitchType.SINGLE_CROCHET to 24), 24, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)", "C5: (3 pb, aum) 6 vezes [30]", StitchCounts.of(StitchType.SINGLE_CROCHET to 30), 30, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)\nC5: (3 pb, 1 aum) x6 (30)", "C6: (3 pb, 1 dim) x6 (24)", StitchCounts.of(StitchType.SINGLE_CROCHET to 24), 24, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)", "C5: (2 pb, dim invisível) x6 - 18", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 18, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)\nC5: (2 pb, 1 dim) x6 (18)", "C6: (1 pb, 1 dim) x6 (12). Encha com fibra.", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), 12, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)\nC5: (2 pb, 1 dim) x6 (18)\nC6: (1 pb, 1 dim) x6 (12)", "C7: 6 dim (6). Corte o fio e arremate.", StitchCounts.of(StitchType.SINGLE_CROCHET to 6), 6, listOf()),
        Caso(null, "C1: 6 pb no anel mágico, 1 pbx no primeiro pb para fechar (6)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6, StitchType.SLIP_STITCH to 1), 6, listOf()),
        Caso("C1: 6 pb no anel mágico (6)", "C2: suba 1 corr, 6 aum, feche com 1 pbx no 1º pb (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.CHAIN to 1, StitchType.SLIP_STITCH to 1), 12, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: nas alças de trás, 18 pb (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 18, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: 18 pb nas alças de trás (18)", "C5: pb em todos os pontos, somente nas alças da frente (18 pb)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 18, listOf()),
        Caso("C1: 6 pb no anel mágico (6)", "C2: 1 pbx no próximo pb, 5 pb (5)", StitchCounts.of(StitchType.SINGLE_CROCHET to 5, StitchType.SLIP_STITCH to 1), 5, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 4 pb, 1 pbx no próximo ponto, 7 pb (11)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11, StitchType.SLIP_STITCH to 1), 11, listOf()),
        Caso("C1: 6 pb no anel mágico (6)", "C2: pbx no próximo ponto, pb em cada um dos pontos restantes (5)", StitchCounts.of(StitchType.SINGLE_CROCHET to 5, StitchType.SLIP_STITCH to 1), 5, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: *1 pb, 1 aum* 6x (total: 18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 18, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: (1 pb, aum) x6 (16)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 16, listOf(FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: (2 pb, aum) x6, 3 pb (24)", StitchCounts.of(StitchType.SINGLE_CROCHET to 27), 24, listOf(FlagKind.MORE_THAN_PREVIOUS, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: 6 pb, 2 aum, pb até o fim da volta", StitchCounts.of(StitchType.SINGLE_CROCHET to 20), null, listOf(FlagKind.UNVERIFIED_COUNT)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 6 pb, 6 aum (16)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 16, listOf(FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)", "C5: (2 pb, dim) x (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 3), 18, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("Carreira 1: a partir da 2ª corr da agulha, 9 pb (9)", "Carreira 2: 1 corr para virar, 9 pb (9)", StitchCounts.of(StitchType.SINGLE_CROCHET to 9, StitchType.CHAIN to 1), 9, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: (1 aum, 1 pb) 6 vezes, feche com pbx no primeiro ponto (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1), 18, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)", "C5: troque para a cor branca e faça 24 pb nas alças da frente (24). Corte o fio da cor anterior.", StitchCounts.of(StitchType.SINGLE_CROCHET to 24), 24, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)\nC5: (3 pb, 1 aum) x6 (30)", "C6: (4 pb, 1 aum) x6 = 36 pb", StitchCounts.of(StitchType.SINGLE_CROCHET to 36), 36, listOf()),
        Caso("C1: 6 pb no anel mágico (6)", "C2: 2 pb em cada ponto, 1 pbx no próximo pb (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.SLIP_STITCH to 1), 12, listOf()),
        Caso("C1: 6 pb no anel mágico, feche com pbx (6)\nC2: suba 1 corr, 6 aum, feche com pbx (12)", "C3: suba 1 corr, 1 pb no mesmo ponto da união, 1 aum, (1 pb, 1 aum) x5, pbx no 1º pb (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.CHAIN to 1, StitchType.SLIP_STITCH to 1), 18, listOf()),
        Caso("Rnd 1: 6 sc in magic ring (6)", "Rnd 2: inc in each st around (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), 12, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: inc in each st around (12)", "Rnd 3: [sc, inc] x6 (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 18, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: inc in each st around (12)\nRnd 3: [sc, inc] x6 (18)", "Rnd 4: change to color B, BLO sc in each st around (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 18, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: inc in each st around (12)\nRnd 3: [sc, inc] x6 (18)\nRnd 4: sc in each st around (18)", "Rnd 5: [sc 1, invdec] repeat 6 times (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), 12, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: inc in each st around (12)\nRnd 3: [sc, inc] x6 (18)\nRnd 4: sc in each st around (18)\nRnd 5: [sc, dec] x6 (12)", "Rnd 6: dec 6 times (6). Stuff firmly, fasten off and leave a long tail.", StitchCounts.of(StitchType.SINGLE_CROCHET to 6), 6, listOf(), ingles = true),
        Caso(null, "Rnd 1: 8 sc in MR, sl st to first sc to join (8)", StitchCounts.of(StitchType.SINGLE_CROCHET to 8, StitchType.SLIP_STITCH to 1), 8, listOf(), ingles = true),
        Caso("Rnd 1: 8 sc in MR (8)", "Rnd 2: ch 1, inc in each st around, join with sl st in first sc (16)", StitchCounts.of(StitchType.SINGLE_CROCHET to 16, StitchType.CHAIN to 1, StitchType.SLIP_STITCH to 1), 16, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: inc in each st around (12)", "Rnd 3: sl st in next st, sc in next 10 sts, sl st in last st (10)", StitchCounts.of(StitchType.SINGLE_CROCHET to 10, StitchType.SLIP_STITCH to 2), 10, listOf(), ingles = true),
        Caso("Row 1: sc in 2nd ch from hook and in each ch across (18)\nRow 2: ch 1, turn, sc across (18)\nRow 3: ch 1, turn, sc across (18)", "Row 4: ch 1, turn, sc in each st across (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.CHAIN to 1), 18, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: inc in each st around (12)\nRnd 3: [sc, inc] x6 (18)", "Rnd 4: *sc 2, inc* repeat 6 times (20)", StitchCounts.of(StitchType.SINGLE_CROCHET to 24), 20, listOf(FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: inc in each st around (12)\nRnd 3: [sc, inc] x6 (18)\nRnd 4: [sc 2, inc] x6 (24)", "Rnd 5: sc around (30)", StitchCounts.of(StitchType.SINGLE_CROCHET to 24), 30, listOf(FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso(null, "Rnd 1: 12 dc in magic ring, join with sl st to top of first dc (12)", StitchCounts.of(StitchType.DOUBLE_CROCHET to 12, StitchType.SLIP_STITCH to 1), 12, listOf(), ingles = true),
        // Linhas escritas à parte para tentar enganar o leitor. As que ele não lê como quem escreveu ficam com o
        // aviso que recebem: a contagem dessas linhas é a do leitor, conferida no relatório.
        Caso("C1: 6 pb no anel mágico (6)", "C2: 6 aum, feche com 1 pbx no primeiro ponto (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.SLIP_STITCH to 1), 12, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: (1 pb, 1 aum) x6, 1 pbx no próximo ponto para fechar [18 pts]", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1), 18, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 6 pb, 1 pbx no ponto seguinte, 5 pb (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11, StitchType.SLIP_STITCH to 1), 12, listOf(FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: 1 pb, 2 pb no mesmo ponto, *2 pb, 2 pb no mesmo ponto* 5 vezes, 1 pb = 24 pontos", StitchCounts.of(StitchType.SINGLE_CROCHET to 24), 24, listOf()),
        Caso("Carreira 1: 10 pb (10)", "Carreira 2: suba 1 corr, vire, 10 pb (10)", StitchCounts.of(StitchType.SINGLE_CROCHET to 10, StitchType.CHAIN to 1), 10, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: 6 dim, depois pb em todos os pontos restantes (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), 12, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: *2 pb, 1 aum* 4 vezes (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 16), 18, listOf(FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)", "C5: 24 pb, troque para a cor branca no último ponto e feche com pbx no primeiro pb (24)", StitchCounts.of(StitchType.SINGLE_CROCHET to 24, StitchType.SLIP_STITCH to 1), 24, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)", "C5: *2 pb, 1 dim*, repita de * a * mais 5 vezes, feche com 1 pbx, arremate e deixe uma ponta longa (18 pontos)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1), 18, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: 18 pb, una ao 1º pb com 1 pbx (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1), 18, listOf()),
        Caso(null, "Carreira 1: 15 corr, 1 pb na segunda correntinha a partir da agulha e 13 pb nas correntinhas seguintes (14)", StitchCounts.of(StitchType.SINGLE_CROCHET to 1, StitchType.CHAIN to 15), 14, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 1 pbx no próximo ponto, 10 pb, 1 pbx no próximo ponto (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 10, StitchType.SLIP_STITCH to 2), 12, listOf(FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: *1 pb, 1 aum* 6 vezes (24)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 24, listOf(FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: alguns pb, 1 dim, depois mais pb (17)", StitchCounts.of(StitchType.SINGLE_CROCHET to 3), 17, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("Carreira 1: 10 pb (10)\nCarreira 2: 1 corr, vire, 10 pb (10)", "Carreira 3: 1 corr para virar, 1 dim, 6 pb, 1 dim (8)", StitchCounts.of(StitchType.SINGLE_CROCHET to 8, StitchType.CHAIN to 1), 8, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 2 corr (não contam como ponto), 2 pa em cada ponto ao redor, feche com 1 pbx no topo do primeiro pa (24)", StitchCounts.of(StitchType.DOUBLE_CROCHET to 24, StitchType.CHAIN to 2, StitchType.SLIP_STITCH to 1), 24, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: 1 aum no primeiro ponto, 16 pb, 1 aum no último ponto (20)", StitchCounts.of(StitchType.SINGLE_CROCHET to 20), 20, listOf()),
        Caso("C1: 12 pb no anel mágico (12)", "C2: 1 corr, 12 pb, feche com 1 pbx na primeira correntinha (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.CHAIN to 1, StitchType.SLIP_STITCH to 1), 12, listOf()),
        Caso("Rnd 1: 6 sc in magic ring (6)", "Rnd 2: inc in each st around, sl st in next st to join (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.SLIP_STITCH to 1), 12, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: 6 inc (12)", "Rnd 3: *sc in next st, 2 sc in next st; repeat from * 5 more times, join with sl st into the top of the first sc (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1), 18, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: 6 inc (12)", "Rnd 3: ch 1 (does not count as a stitch), sc in the same stitch as the join and in each remaining st around, sl st to first sc to join (12 sts)", StitchCounts.of(StitchType.SINGLE_CROCHET to 1, StitchType.SLIP_STITCH to 1, StitchType.CHAIN to 1), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("Row 1: 10 sc (10)", "Row 2: ch 1, turn, sc across (10)", StitchCounts.of(StitchType.SINGLE_CROCHET to 10, StitchType.CHAIN to 1), 10, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: 6 inc (12)", "Rnd 3: ch 3 (counts as first dc), dc in same st, 2 dc in each st around, join with sl st in the top of the beginning ch-3 (24)", StitchCounts.of(StitchType.DOUBLE_CROCHET to 24, StitchType.SLIP_STITCH to 1), 24, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.UNREADABLE_INSTRUCTION, FlagKind.UNREADABLE_INSTRUCTION), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: 6 inc (12)", "Rnd 3: 5 sc, sl st into the next stitch, 6 sc (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11, StitchType.SLIP_STITCH to 1), 12, listOf(FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: 6 inc (12)\nRnd 3: (sc, inc) x6 (18)", "Rnd 4: sc in each st to last st, inc in last st (19)", StitchCounts.of(StitchType.SINGLE_CROCHET to 19), 19, listOf(), ingles = true),
        Caso("Row 1: 8 sc (8)", "Row 2: ch 1, turn, inc in first st, sc across to last st, inc in last st (10)", StitchCounts.of(StitchType.SINGLE_CROCHET to 10, StitchType.CHAIN to 1), 10, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: 6 inc (12)\nRnd 3: (sc, inc) x6 (18)", "Rnd 4: sc in next 6 sts, hdc in next 6 sts, sc in next 6 sts — 18 sts", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.HALF_DOUBLE_CROCHET to 6), 18, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: 6 inc (12)\nRnd 3: (sc, inc) x6 (18)\nRnd 4: (2 sc, inc) x6 (24)", "Rnd 5: (sc 2, sc2tog) x 6, change to white in last st, sl st to first sc, fasten off (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1), 18, listOf(), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: 6 inc (12)\nRnd 3: (sc, inc) x6 (18)", "Rnd 4: (sc 2, inc) x 6, sl st to first sc to join (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 24, StitchType.SLIP_STITCH to 1), 18, listOf(FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("Rnd 1: 6 sc in magic ring (6)\nRnd 2: 6 inc (12)", "Rnd 3: sc around, inc in some sts (16)", StitchCounts.of(StitchType.SINGLE_CROCHET to 14), 16, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.MORE_THAN_PREVIOUS, FlagKind.TOTAL_MISMATCH), ingles = true),
        // Linhas escritas à parte para tentar fazer um ponto sumir sem aviso. As que o leitor não lê como quem
        // escreveu ficam com o aviso que recebem e a contagem do leitor, conferidas no relatório.
        Caso("C1: 6 pb no anel mágico (6)", "C2: 5 aum, mude para pa no último ponto (11)", StitchCounts.of(StitchType.SINGLE_CROCHET to 10, StitchType.DOUBLE_CROCHET to 1), 11, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 12 pb, arremate com 1 pbx no primeiro ponto", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.SLIP_STITCH to 1), null, listOf()),
        Caso(null, "C1: 6 pb no anel mágico, feche com 1 pbx (6)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6, StitchType.SLIP_STITCH to 1), 6, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: suba 1 corr, (1 pb, 1 aum) x 6, una com 1 pbx (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.CHAIN to 1, StitchType.SLIP_STITCH to 1), 18, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x 6 (18)", "C4: 18 pb (18) e mais 1 pbx para fechar", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1), 18, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 11 pb, troque para a cor branca e faça 1 pb no último ponto (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), 12, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 6 dim, encha com fibra, corte o fio deixando uma ponta e arremate com 1 pbx (6)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6, StitchType.SLIP_STITCH to 1), 6, listOf(FlagKind.MORE_THAN_PREVIOUS)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x 6 (18)", "C4: (2 pb, 1 aum) x 6 (24) (obs.: no final, faça 1 pbx no ponto seguinte para esconder o degrau)", StitchCounts.of(StitchType.SINGLE_CROCHET to 24, StitchType.SLIP_STITCH to 1), 24, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.UNREADABLE_INSTRUCTION, FlagKind.MORE_THAN_PREVIOUS)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 6 pb na alça de trás, mude para pa e faça 6 pa na alça de trás (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6, StitchType.DOUBLE_CROCHET to 7), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.MORE_THAN_PREVIOUS, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: (1 ponto baixo, 2 pontos baixos no mesmo ponto) x 6 (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 18, listOf()),
        Caso("C1: 6 pb no anel mágico (6)", "C2: 6 pb, faça 3 correntinhas para virar (6)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6, StitchType.CHAIN to 3), 6, listOf()),
        Caso(null, "C1: no anel mágico, 1 corr, 6 meios pontos altos, feche com 1 ponto baixíssimo (6)", StitchCounts.of(StitchType.HALF_DOUBLE_CROCHET to 6, StitchType.CHAIN to 1, StitchType.SLIP_STITCH to 1), 6, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: (1 pb, 1 aum) x 6, troque para a cor preta (18) e faça 1 pb para marcar o início", StitchCounts.of(StitchType.SINGLE_CROCHET to 19), 18, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.MORE_THAN_PREVIOUS, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x 6 (18)", "C4: 17 pb, mude para pbx no último ponto (17)", StitchCounts.of(StitchType.SINGLE_CROCHET to 17, StitchType.SLIP_STITCH to 1), 17, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 6 pb, 1 pa e 1 mpa no mesmo ponto, 5 pb (13)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11, StitchType.DOUBLE_CROCHET to 1, StitchType.HALF_DOUBLE_CROCHET to 1), 13, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 12 pb (12). Faça 1 corr, corte o fio e puxe.", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.CHAIN to 1), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: (1 pb, 1 aum) x 5, 1 pb, faça o último aumento com ponto alto (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 16, StitchType.DOUBLE_CROCHET to 2), 18, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x 6 (18)", "C4: 17 pb, troque para a cor marrom e faça 1 aum no último ponto, 1 corr e vire (19)", StitchCounts.of(StitchType.SINGLE_CROCHET to 19, StitchType.CHAIN to 1), 19, listOf()),
        Caso("R1: 6 sc in MR (6)", "R2: 5 inc, change to white and work 2 hdc in last st (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 10, StitchType.HALF_DOUBLE_CROCHET to 2), 12, listOf(), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: 12 sc, fasten off after 1 sl st in first st", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.SLIP_STITCH to 1), null, listOf(FlagKind.UNREADABLE_INSTRUCTION), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: (sc, inc) x 6, join with sl st to first sc (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1), 18, listOf(), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: ch 1 (does not count), 12 half double crochet in back loops only (12)", StitchCounts.of(StitchType.HALF_DOUBLE_CROCHET to 12), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (sc, inc) x 6 (18)", "R4: 17 sc, switch to slip stitch in last stitch (17)", StitchCounts.of(StitchType.SINGLE_CROCHET to 17, StitchType.SLIP_STITCH to 1), 17, listOf(FlagKind.UNREADABLE_INSTRUCTION), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: 11 sc, change to color B and work 2 sc in the last st (13)", StitchCounts.of(StitchType.SINGLE_CROCHET to 13), 13, listOf(), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: 6 sc (start stuffing here), 6 dc (12)", StitchCounts.of(StitchType.DOUBLE_CROCHET to 6), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (sc, inc) x 6 (18)", "R4: (2 sc, dec) x 4, 1 sc, then to close the gap work 1 treble crochet in the last st (14)", StitchCounts.of(StitchType.SINGLE_CROCHET to 13, StitchType.TREBLE_CROCHET to 1), 14, listOf(FlagKind.UNREADABLE_INSTRUCTION), ingles = true),
        Caso(null, "R1: ch 2, 6 sc in 2nd ch from hook, sl st to first sc to join (6)", StitchCounts.of(StitchType.SLIP_STITCH to 1, StitchType.CHAIN to 2), 6, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: 12 sc (12), then ch 3 and turn", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.CHAIN to 3), 12, listOf(), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: (sc, inc) x 6 (18) - sl st in next st, cut yarn and pull through to fasten off", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1), 18, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.UNREADABLE_INSTRUCTION, FlagKind.UNREADABLE_INSTRUCTION, FlagKind.MORE_THAN_PREVIOUS), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: 11 sc, change to dc (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11, StitchType.DOUBLE_CROCHET to 1), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION), ingles = true),
        // Linhas escritas à parte para tentar fazer trabalho sumir sem aviso, metade sem palavra de ponto conhecida.
        // As que o leitor não conta como quem escreveu ficam com o aviso que recebem e a contagem do leitor.
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 11 pb, 1 pipoca (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: *1 pb, 1 ponto pipoca* repita 6 vezes (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: (2 pbs, 1 aum) x6 (24)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), 24, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)", "C5: pbs em todos os pontos (24)", StitchCounts.EMPTY, 24, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 12 pb, faça o ponto especial no último ponto", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), null, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)", "C2: (1 pb e 1 ponto puff no mesmo ponto) x6 (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: 17 pb, 1 picô (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 17), 18, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)", "C5: 23 pb, 1 leque no último ponto", StitchCounts.of(StitchType.SINGLE_CROCHET to 23), null, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 6 pontos crocodilo (6)", StitchCounts.EMPTY, 6, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: 12 pb (12)", "C4: repita a carreira anterior (12)", StitchCounts.EMPTY, 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: 12 pb (12)", "C4: 11 pb, 1 ponto fantasia (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)", "C2: 6 pipocas (6)", StitchCounts.EMPTY, 6, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 10 pb, 2 pontos bolha (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 10), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 11 pb, mude para pipoca no último ponto (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: 17 pb, troque para ponto puff no último (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 17), 18, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)", "C5: 23 pb [último ponto: 1 pipoca] (24)", StitchCounts.EMPTY, 24, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 12 pb, faça o pompom no último ponto", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), null, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: (2 pb, 1 pp) x4 (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 8), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: 11 sc, 1 popcorn (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: (1 sc, 1 bobble) x6 (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)", "R4: sc around, picot in last st", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), null, listOf(FlagKind.UNVERIFIED_COUNT, FlagKind.UNREADABLE_INSTRUCTION), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: scs in each st around (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), 12, listOf(), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: 12 sc (12)", "R4: (1 dcc, 1 sc) x6 (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: (sc, scs2) x6 (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18), 18, listOf(FlagKind.MORE_THAN_PREVIOUS), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)", "R4: 17 sc, switch to puff in last st (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 17), 18, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)\nR4: (2 sc, 1 inc) x6 (24)", "R5: work crab stitch edging around (24)", StitchCounts.EMPTY, 24, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)\nR4: (2 sc, 1 inc) x6 (24)", "R5: 23 sc [last st: bobble] (24)", StitchCounts.EMPTY, 24, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: 6 clusters (6)", StitchCounts.EMPTY, 6, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)", "R4: *2 sc, nubby* 6 times (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12), 18, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)\nR4: 18 sc (18)", "R5: repeat previous round (18)", StitchCounts.EMPTY, 18, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES), ingles = true),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 11 pb, mude para pa no último ponto (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11, StitchType.DOUBLE_CROCHET to 1), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 11 pb, troque para a cor branca e faça 1 aum (13)", StitchCounts.of(StitchType.SINGLE_CROCHET to 13), 13, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 11 pb, mude para pbx no último ponto (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11, StitchType.SLIP_STITCH to 1), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: 18 pb, feche com 1 pbx e arremate", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1), null, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: 12 pb (12)", "C4: 6 dim (6), feche com pbx", StitchCounts.of(StitchType.SINGLE_CROCHET to 6, StitchType.SLIP_STITCH to 1), 6, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 12 pb (12) + 1 corr para virar", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.CHAIN to 1), 12, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 2 pb no mesmo ponto, 11 pb (13)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11), 13, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.TOTAL_MISMATCH)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)", "C4: 18 pb, no último ponto faça também 1 mpa (19)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.HALF_DOUBLE_CROCHET to 1), 19, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.MORE_THAN_PREVIOUS)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, 1 aum) x6 (18)\nC4: (2 pb, 1 aum) x6 (24)", "C5: 24 pb (obs.: o último ponto é um pa)", StitchCounts.EMPTY, null, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES)),
        Caso("C1: 6 pb no anel mágico (6)", "C2: 6 aum, troque para a cor B e faça 1 pbx no primeiro ponto (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.SLIP_STITCH to 1), 12, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 10 pb, mude para ponto alto nos 2 últimos pontos (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 10, StitchType.DOUBLE_CROCHET to 2), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: (1 pb, 1 dim) x4, arremate com 1 pbx (8)", StitchCounts.of(StitchType.SINGLE_CROCHET to 8, StitchType.SLIP_STITCH to 1), 8, listOf(FlagKind.MORE_THAN_PREVIOUS)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 12 pb, vire com 1 corr", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.CHAIN to 1), null, listOf()),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)", "C3: 12 pb, junte com pbx no primeiro ponto e faça 1 corr (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.SLIP_STITCH to 1, StitchType.CHAIN to 1), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)", "C2: 4 pb, troque para a cor marrom fazendo 1 dim (5)", StitchCounts.of(StitchType.SINGLE_CROCHET to 5), 5, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)", "C2: 5 pb, mude para aum no último ponto (7)", StitchCounts.of(StitchType.SINGLE_CROCHET to 7), 7, listOf(FlagKind.UNREADABLE_INSTRUCTION)),
        Caso("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: 6 dim (6)", "C4: 6 pb (6), troque para a cor branca no último ponto e feche com 1 pbx", StitchCounts.of(StitchType.SINGLE_CROCHET to 6, StitchType.SLIP_STITCH to 1), 6, listOf()),
        Caso(null, "C1: troque para a cor rosa e faça 6 pb no anel mágico (6)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6), 6, listOf()),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: 11 sc, change to hdc in last st (12)", StitchCounts.of(StitchType.SINGLE_CROCHET to 11, StitchType.HALF_DOUBLE_CROCHET to 1), 12, listOf(FlagKind.UNREADABLE_INSTRUCTION), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)", "R4: 17 sc, switch to inc in last stitch (19)", StitchCounts.of(StitchType.SINGLE_CROCHET to 19), 19, listOf(FlagKind.UNREADABLE_INSTRUCTION), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)\nR4: (2 sc, 1 inc) x6 (24)", "R5: 24 sc, change to color B and sl st to join (24)", StitchCounts.of(StitchType.SINGLE_CROCHET to 24, StitchType.SLIP_STITCH to 1), 24, listOf(), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: 6 dec (6). Fasten off after 1 sl st.", StitchCounts.of(StitchType.SINGLE_CROCHET to 6, StitchType.SLIP_STITCH to 1), 6, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.MORE_THAN_PREVIOUS), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: 12 sc (12), ch 1 and turn", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.CHAIN to 1), 12, listOf(), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)", "R4: sc 18, then 1 tr in the same st (19)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.TREBLE_CROCHET to 1), 19, listOf(), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: 12 sc (12)", "R4: 11 sc (note: last st is a dc) (12)", StitchCounts.EMPTY, 12, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.NO_STITCHES), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: switch to white and dec 6 times (6)", StitchCounts.of(StitchType.SINGLE_CROCHET to 6), 6, listOf(), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)", "R4: change to color C, sc in each st around, join with sl st, ch 1 (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 18, StitchType.SLIP_STITCH to 1, StitchType.CHAIN to 1), 18, listOf(), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: (1 sc, 1 inc) x6 (18)\nR4: (2 sc, 1 inc) x6 (24)", "R5: 23 sc, finishing with a hdc in the last st (24)", StitchCounts.of(StitchType.SINGLE_CROCHET to 23, StitchType.HALF_DOUBLE_CROCHET to 1), 24, listOf(FlagKind.UNREADABLE_INSTRUCTION), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)", "R3: (sc, inc) around, change to pink on the last inc (18)", StitchCounts.of(StitchType.SINGLE_CROCHET to 20), 18, listOf(FlagKind.UNREADABLE_INSTRUCTION, FlagKind.MORE_THAN_PREVIOUS, FlagKind.TOTAL_MISMATCH), ingles = true),
        Caso("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: 12 sc (12)", "R4: 12 sc, then in the same st work 2 dc (14)", StitchCounts.of(StitchType.SINGLE_CROCHET to 12, StitchType.DOUBLE_CROCHET to 2), 14, listOf(), ingles = true),
        // Linhas sem total: a base das variantes geradas abaixo.
        Caso(null, "C1: 8 pb no anel mágico", StitchCounts.of(SINGLE_CROCHET to 8), null, listOf()),
        Caso(C1_6, "C2: 6 aum", StitchCounts.of(SINGLE_CROCHET to 12), null, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6", StitchCounts.of(SINGLE_CROCHET to 18), null, listOf()),
        Caso(C2_12, "C3: (1 pb, aum) x6 nas alças da frente", StitchCounts.of(SINGLE_CROCHET to 18), null, listOf()),
        Caso(C3_18, "C4: (2 pb, aum) x6", StitchCounts.of(SINGLE_CROCHET to 24), null, listOf()),
        Caso(C3_18, "C4: 1 pb, aum, (2 pb, aum) x5, 1 pb", StitchCounts.of(SINGLE_CROCHET to 24), null, listOf()),
        Caso(C4_24, "C5-C8: 24 pb", StitchCounts.of(SINGLE_CROCHET to 24), null, listOf()),
        Caso(C4_24, "C5: (2 pb, dim) x6", StitchCounts.of(SINGLE_CROCHET to 18), null, listOf()),
        Caso(C2_12, "C3: 6 dim", StitchCounts.of(SINGLE_CROCHET to 6), null, listOf()),
        Caso(null, "Rnd 1: 6 sc in magic ring", StitchCounts.of(SINGLE_CROCHET to 6), null, listOf(), ingles = true),
        Caso(R1_6, "Rnd 2: 6 inc", StitchCounts.of(SINGLE_CROCHET to 12), null, listOf(), ingles = true),
        Caso(R2_12, "Rnd 3: (sc, inc) x6", StitchCounts.of(SINGLE_CROCHET to 18), null, listOf(), ingles = true),
        Caso(R3_18, "Rnd 4: [2 sc, inc] x6", StitchCounts.of(SINGLE_CROCHET to 24), null, listOf(), ingles = true),
        Caso(R4_24, "Rnd 5: (2 sc, dec) x6", StitchCounts.of(SINGLE_CROCHET to 18), null, listOf(), ingles = true),
    )

    @Test
    fun `cada linha do corpus conta certo ou leva aviso`() {
        val erros = casos.mapNotNull { caso ->
            val texto = listOfNotNull(caso.contexto, caso.linha).joinToString("\n")
            val volta = PatternParser.parse(texto).parts.flatMap { it.rounds }.last()
            val avisos = volta.flags.map { it.kind }
            when {
                volta.text != caso.linha -> "${caso.linha}: a última volta lida foi \"${volta.text}\""
                volta.workedPerRound != caso.pontos || volta.statedTotal != caso.total || avisos != caso.avisos ->
                    "${caso.linha}: esperado ${caso.pontos} total ${caso.total} avisos ${caso.avisos}, " +
                        "lido ${volta.workedPerRound} total ${volta.statedTotal} avisos $avisos"
                else -> null
            }
        }
        assertTrue(erros.joinToString("\n"), erros.isEmpty())
    }

    @Test
    fun `nenhuma linha do corpus soma pontos em silêncio`() {
        // Sem aviso, os pontos da volta têm de bater com o total escrito ou com a contagem esperada.
        val silenciosas = casos.filter { it.avisos.isEmpty() }.mapNotNull { caso ->
            val texto = listOfNotNull(caso.contexto, caso.linha).joinToString("\n")
            val volta = PatternParser.parse(texto).parts.flatMap { it.rounds }.last()
            val total = volta.statedTotal
            caso.linha.takeIf { volta.flags.isEmpty() && total != null && volta.producedTotal != total }
        }
        assertTrue(silenciosas.joinToString("\n"), silenciosas.isEmpty())
    }

    /** A volta lida como o texto dado, depois das voltas do contexto. */
    private fun ler(contexto: String?, linha: String): PatternRound =
        PatternParser.parse(listOfNotNull(contexto, linha).joinToString("\n")).parts.flatMap { it.rounds }.last()

    /** Finais de linha que só podem somar o que dizem: pontos com lugar, instruções sem pontos. */
    private val finais = listOf(
        "" to StitchCounts.EMPTY,
        ", arremate" to StitchCounts.EMPTY,
        ", troque de cor" to StitchCounts.EMPTY,
        ", vire" to StitchCounts.EMPTY,
        ", corte o fio e encha" to StitchCounts.EMPTY,
        ", feche com 1 pbx" to StitchCounts.of(SLIP_STITCH to 1),
        ", feche com 1 pbx no 1º pb" to StitchCounts.of(SLIP_STITCH to 1),
        ", 3 corr, 1 pbx na primeira corr" to StitchCounts.of(StitchType.CHAIN to 3, SLIP_STITCH to 1),
        ", 1 sl st in next sc" to StitchCounts.of(SLIP_STITCH to 1),
    )

    /** Uma frase que não é ponto nem instrução conhecida: tem de ficar na linha, com aviso. */
    private val desconhecida = ", costure o pompom no topo"

    @Test
    fun `escrever o total de qualquer jeito não muda a contagem`() {
        val base = casos.filter { it.avisos.isEmpty() && it.total == null }
        val falhas = mutableListOf<String>()
        var variantes = 0
        for (caso in base) {
            val n = caso.pontos.total - caso.pontos[StitchType.CHAIN] - caso.pontos[SLIP_STITCH]
            for (grupo in listOf("", " ($n)", " ($n pb)", " ($n sc)")) {
                val total = if (grupo.isEmpty()) null else n
                for ((resto, mais) in finais) {
                    variantes++
                    val linha = caso.linha + grupo + resto
                    val volta = ler(caso.contexto, linha)
                    val esperado = caso.pontos + mais
                    if (volta.workedPerRound != esperado || volta.statedTotal?.toLong() != total || volta.flags.isNotEmpty()) {
                        falhas += "$linha: esperado $esperado total $total sem avisos, lido ${volta.workedPerRound} " +
                            "total ${volta.statedTotal} avisos ${volta.flags.map { it.kind }}"
                    }
                }
                // Nada se descarta em silêncio: a frase desconhecida não soma pontos, mas leva aviso.
                variantes++
                val linha = caso.linha + grupo + desconhecida
                val volta = ler(caso.contexto, linha)
                if (volta.workedPerRound != caso.pontos || volta.statedTotal?.toLong() != total ||
                    volta.flags.map { it.kind } != listOf(UNREADABLE_INSTRUCTION)
                ) {
                    falhas += "$linha: esperado ${caso.pontos} total $total com aviso de leitura, lido ${volta.workedPerRound} " +
                        "total ${volta.statedTotal} avisos ${volta.flags.map { it.kind }}"
                }
            }
        }
        println("Variantes geradas: $variantes, a partir de ${base.size} linhas; com erro: ${falhas.size}")
        assertTrue("só ${base.size} linhas sem total", base.size >= 15)
        assertTrue(falhas.joinToString("\n"), falhas.isEmpty())
    }

    @Test
    fun `o corpus tem pelo menos 40 linhas em português e 10 em inglês`() {
        assertTrue(casos.count { !it.ingles } >= 40)
        assertTrue(casos.count { it.ingles } >= 10)
    }
}
