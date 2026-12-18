package com.togurumi.orcamento.pattern

import com.togurumi.orcamento.pattern.StitchType.CHAIN
import com.togurumi.orcamento.pattern.StitchType.DOUBLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.HALF_DOUBLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.SINGLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.SLIP_STITCH
import com.togurumi.orcamento.pattern.StitchType.TREBLE_CROCHET
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PatternParserTest {

    private fun rounds(text: String): List<PatternRound> = PatternParser.parse(text).parts.flatMap { it.rounds }

    private fun last(text: String): PatternRound = rounds(text).last()

    private fun sc(n: Int) = StitchCounts.of(SINGLE_CROCHET to n)

    private fun kinds(round: PatternRound) = round.flags.map { it.kind }

    private fun assertClean(round: PatternRound) = assertTrue("flags: ${round.flags}", round.flags.isEmpty())

    @Test
    fun `magic ring round in English`() {
        val r = last("R1: 6 sc in MR (6)")
        assertEquals(1, r.first)
        assertEquals(sc(6), r.worked)
        assertEquals(6, r.statedTotal)
        assertEquals(6, r.producedTotal)
        assertClean(r)
    }

    @Test
    fun `magic ring round in Portuguese`() {
        val r = last("C1: 6 pb no anel mágico (6)")
        assertEquals(sc(6), r.worked)
        assertClean(r)
    }

    @Test
    fun `repeat in parentheses with increases counts each increase as two`() {
        val r = last("Rnd 3: (sc, inc) x6 (18)")
        assertEquals(3, r.first)
        assertEquals(sc(18), r.worked)
        assertEquals(6, r.increases)
        assertEquals(18, r.producedTotal)
        assertClean(r)
    }

    @Test
    fun `Portuguese repeat with aum`() {
        val r = last("C4: (2 pb, aum) x6 (24)")
        assertEquals(4, r.first)
        assertEquals(sc(24), r.worked)
        assertClean(r)
    }

    @Test
    fun `range of rounds counts every round`() {
        val r = last("R4: (3 sc, inc) x6 (30)\nR5-9: sc around (30)")
        assertEquals(5, r.first)
        assertEquals(9, r.last)
        assertEquals(5, r.roundCount)
        assertEquals(sc(30), r.workedPerRound)
        assertEquals(sc(150), r.worked)
        assertClean(r)
    }

    @Test
    fun `range written in other ways`() {
        val pattern = """
            R1: 6 sc in MR (6)
            Rounds 2 to 4: sc around (6)
            C5 a 6: pb em todos os pontos (6)
            R7-R8: sc in each st around (6)
            R9–10: sc around (6)
        """.trimIndent()
        val all = rounds(pattern)
        assertEquals(listOf(1 to 1, 2 to 4, 5 to 6, 7 to 8, 9 to 10), all.map { it.first to it.last })
        all.forEach { assertClean(it) }
    }

    @Test
    fun `six aumentos counts twelve worked stitches`() {
        val r = last("R1: 6 pb no anel mágico (6)\nR2: 6 aumentos (12)")
        assertEquals(sc(12), r.worked)
        assertEquals(6, r.increases)
        assertEquals(12, r.producedTotal)
        assertClean(r)
    }

    @Test
    fun `six diminuicoes counts six worked stitches`() {
        val r = last("R7: (pb, aum) x6 (18)\nR8: (pb, dim) x6 (12)\nR9: 6 diminuições (6)")
        assertEquals(sc(6), r.worked)
        assertEquals(6, r.decreases)
        assertEquals(6, r.producedTotal)
        assertClean(r)
    }

    @Test
    fun `decreases count one worked stitch each`() {
        val r = last("R7: (2 sc, inc) x6 (24)\nR8: (2 sc, dec) x6 (18)")
        assertEquals(sc(18), r.worked)
        assertEquals(6, r.decreases)
        assertClean(r)
    }

    @Test
    fun `line without a round number but with a total is the next round`() {
        val all = rounds("1ª volta: 6 pb no anel mágico (6)\n6 aumentos (12)")
        assertEquals(2, all.size)
        assertEquals(2, all[1].first)
        assertTrue(all[1].numberInferred)
        assertEquals(sc(12), all[1].worked)
        assertFalse(all[0].numberInferred)
    }

    @Test
    fun `mismatched stated total is flagged and not corrected`() {
        val r = last("R2: 6 inc (12)\nR3: (sc, inc) x6 (20)")
        assertEquals(sc(18), r.worked)
        assertEquals(18, r.producedTotal)
        assertEquals(20, r.statedTotal)
        assertEquals(listOf(FlagKind.TOTAL_MISMATCH), kinds(r))
        assertTrue(r.needsReview)
    }

    @Test
    fun `unreadable line is kept with its line number`() {
        val parsed = PatternParser.parse("Head\nR1: 6 sc in MR (6)\n\nStuff the head firmly before closing.\nR2: inc around (12)")
        val unread = parsed.unreadLines
        assertEquals(listOf(UnreadLine(4, "Stuff the head firmly before closing.")), unread)
        assertEquals(unread, parsed.parts.single().unreadLines)
        assertEquals(2, parsed.parts.single().rounds.size)
    }

    @Test
    fun `part with x2 is counted twice in the totals`() {
        val parsed = PatternParser.parse("Arm x2\nR1: 6 sc in MR (6)\nR2-4: sc around (6)")
        val arm = parsed.parts.single()
        assertEquals("Arm", arm.name)
        assertEquals(2, arm.repeat)
        assertEquals(sc(24), arm.workedOnce)
        assertEquals(sc(48), arm.workedTotal)
        assertEquals(sc(48), parsed.totals)
    }

    @Test
    fun `Portuguese part names with repeats`() {
        val pattern = """
            Cabeça:
            C1: 6 pb no anel mágico (6)
            Braços (faça 2)
            C1: 5 pb no anel mágico (5)
            ## Orelhas 2x
            C1: 4 pb no anel mágico (4)
        """.trimIndent()
        val parsed = PatternParser.parse(pattern)
        assertEquals(listOf("Cabeça" to 1, "Braços" to 2, "Orelhas" to 2), parsed.parts.map { it.name to it.repeat })
        assertEquals(sc(6 + 10 + 8), parsed.totals)
    }

    @Test
    fun `grand totals add every part and its repeats`() {
        val pattern = """
            HEAD
            R1: 6 sc in MR (6)
            R2: inc around (12)
            Ear (make 2)
            R1: 6 hdc in MR (6)
            Body:
            R1: 6 dc in MR (6)
        """.trimIndent()
        val parsed = PatternParser.parse(pattern)
        assertEquals(listOf("HEAD", "Ear", "Body"), parsed.parts.map { it.name })
        assertEquals(StitchCounts.of(SINGLE_CROCHET to 18, HALF_DOUBLE_CROCHET to 12, DOUBLE_CROCHET to 6), parsed.totals)
    }

    @Test
    fun `half double, double and treble in English`() {
        val r = last("R4: 6 hdc, 6 dc, 6 tr (18)")
        assertEquals(StitchCounts.of(HALF_DOUBLE_CROCHET to 6, DOUBLE_CROCHET to 6, TREBLE_CROCHET to 6), r.worked)
        assertClean(r)
    }

    @Test
    fun `mpa, pa and pad in Portuguese`() {
        val r = last("C5: 6 mpa, 6 pa, 6 pad (18)")
        assertEquals(StitchCounts.of(HALF_DOUBLE_CROCHET to 6, DOUBLE_CROCHET to 6, TREBLE_CROCHET to 6), r.worked)
        assertClean(r)
    }

    @Test
    fun `chain and joining slip stitch are worked but do not change the total`() {
        val r = last("R5: sc around (18)\nR6: ch 1, sc around, sl st to join (18)")
        assertEquals(StitchCounts.of(SINGLE_CROCHET to 18, CHAIN to 1, SLIP_STITCH to 1), r.worked)
        assertEquals(18, r.producedTotal)
        assertClean(r)
    }

    @Test
    fun `corr and pbx in Portuguese`() {
        val r = last("C5: pb em todos os pontos (12)\nC6: 1 corr, pb em todos os pontos, feche com 1 pbx (12)")
        assertEquals(StitchCounts.of(SINGLE_CROCHET to 12, CHAIN to 1, SLIP_STITCH to 1), r.worked)
        assertClean(r)
    }

    @Test
    fun `round of chains only ends with its chains`() {
        val r = last("R1: ch 6 (6)")
        assertEquals(StitchCounts.of(CHAIN to 6), r.worked)
        assertEquals(6, r.producedTotal)
        assertClean(r)
    }

    @Test
    fun `increase of another stitch type counts in that type`() {
        val r = last("R3: (hdc, hdc inc) x6 (18)\nC4: (2 mpa, aum de mpa) x6 (24)")
        assertEquals(StitchCounts.of(HALF_DOUBLE_CROCHET to 24), r.worked)
        assertEquals(StitchCounts.of(HALF_DOUBLE_CROCHET to 18), rounds("R3: (hdc, hdc inc) x6 (18)").single().worked)
        assertClean(r)
    }

    @Test
    fun `sc2tog and invisible decrease are decreases`() {
        val r = last("R1: 12 sc in MR (12)\nR2: (sc2tog, invdec, sc 2) x2 (8)")
        assertEquals(sc(8), r.worked)
        assertEquals(4, r.decreases)
        assertClean(r)
    }

    @Test
    fun `increase around and pb em todos os pontos follow the round before`() {
        val all = rounds("C1: 6 pb no anel mágico (6)\nC2: aum em todos os pontos (12)\nC3: pb em todos os pontos (12)")
        assertEquals(sc(12), all[1].worked)
        assertEquals(sc(12), all[2].worked)
        all.forEach { assertClean(it) }
    }

    @Test
    fun `repeat written with brackets, asterisks and times`() {
        val start = "R1: 6 sc in MR (6)\nR2: inc around (12)\nR3: (sc, inc) x6 (18)\n"
        listOf(
            "R4: [2 sc, inc] x 6 (24)",
            "R4: *2 sc, inc* 6 times (24)",
            "C4: 6x (2 pb, aum) (24)",
            "C4: (2 pb, aum) 6 vezes (24)",
            "R4: *sc 2, inc; repeat from * 5 more times (24)",
            "R4: (sc in next 2 sts, 2 sc in next st) around (24)",
        ).forEach { line ->
            val r = last(start + line)
            assertEquals(line, sc(24), r.worked)
            assertTrue("$line: ${r.flags}", r.flags.isEmpty())
        }
    }

    @Test
    fun `two stitches in one stitch is an increase`() {
        val r = last("R1: 6 sc in MR (6)\nR2: 2 sc in each st around (12)\nR3: (sc, 2 sc in next st) x6 (18)")
        assertEquals(sc(18), r.worked)
        assertEquals(6, r.increases)
        assertClean(r)
    }

    @Test
    fun `remaining stitches are counted from the round before`() {
        val r = last("R1: 12 sc in MR (12)\nR2: inc, sc in each remaining st (13)")
        assertEquals(sc(13), r.worked)
        assertClean(r)
    }

    @Test
    fun `around with no round before counts from the stated total and says so`() {
        val r = last("R5-9: sc around (24)")
        assertEquals(sc(120), r.worked)
        assertEquals(listOf(FlagKind.COUNT_FROM_STATED_TOTAL), kinds(r))
    }

    @Test
    fun `around with no round before and no total is flagged`() {
        val r = last("R3: sc around")
        assertTrue(r.worked.isEmpty())
        assertNull(r.producedTotal)
        assertTrue(FlagKind.UNKNOWN_PREVIOUS_TOTAL in kinds(r))
    }

    @Test
    fun `unreadable words inside a round are flagged and the rest still counts`() {
        val r = last("R2: 6 inc (12)\nR3: (sc, inc) x6, with pink yarn (18)")
        assertEquals(sc(18), r.worked)
        assertEquals(listOf(FlagKind.UNREADABLE_INSTRUCTION), kinds(r))
    }

    @Test
    fun `instructions after the total are ignored`() {
        val r = last("R9: 12 sc in MR (12)\nR10: (sc 2, dec) x3 (9). Fasten off, leaving a long tail.")
        assertEquals(sc(9), r.worked)
        assertEquals(9, r.statedTotal)
        assertClean(r)
    }

    @Test
    fun `stated total in other forms`() {
        val start = "R1: 6 sc in MR (6)\n"
        listOf(
            "R2: inc around [12]",
            "R2: inc around (12 sts)",
            "R2: aum em todos (12 pontos)",
            "R2: inc around = 12",
            "R2: inc around - 12",
        ).forEach {
            assertEquals(it, 12, last(start + it).statedTotal)
            assertTrue(it, last(start + it).flags.isEmpty())
        }
    }

    @Test
    fun `missing round number is flagged`() {
        val r = last("R1: 6 sc in MR (6)\nR3: inc around (12)")
        assertEquals(listOf(FlagKind.ROUND_SEQUENCE), kinds(r))
    }

    @Test
    fun `range whose rounds grow is flagged`() {
        val r = last("R1: 6 sc in MR (6)\nR2-3: inc around (24)")
        assertEquals(StitchCounts.of(SINGLE_CROCHET to 12 + 24), r.worked)
        assertEquals(listOf(FlagKind.ROUNDS_DIFFER), kinds(r))
    }

    @Test
    fun `full English words`() {
        val all = rounds(
            """
                Round 1: 6 single crochet in a magic ring (6)
                Round 2: increase in each stitch around (12)
                Round 3: (single crochet, increase) x6 (18)
                Round 4: (single crochet, decrease) x6 (12)
            """.trimIndent(),
        )
        assertEquals(listOf(sc(6), sc(12), sc(18), sc(12)), all.map { it.worked })
        all.forEach { assertClean(it) }
    }

    @Test
    fun `rounds before any part name go to a part without a name`() {
        val parsed = PatternParser.parse("Materials: 3 mm hook\nR1: 6 sc in MR (6)\nTail\nR1: 4 sc in MR (4)")
        assertNull(parsed.parts[0].name)
        assertEquals(listOf(UnreadLine(1, "Materials: 3 mm hook")), parsed.parts[0].unreadLines)
        assertEquals("Tail", parsed.parts[1].name)
        assertEquals(sc(10), parsed.totals)
    }

    @Test
    fun `round label with nothing after it is flagged`() {
        val r = last("R1:")
        assertEquals(listOf(FlagKind.NO_STITCHES), kinds(r))
    }

    @Test
    fun `whole pattern sets aside only what needs review`() {
        val pattern = """
            Head
            R1: 6 sc in MR (6)
            R2: (sc, inc) x6 (20)
            R3-4: sc around (20)
            Stuff the head.
            Arm x2
            R1: 5 sc in MR (5)
            R2-6: sc around (5)
        """.trimIndent()
        val parsed = PatternParser.parse(pattern)
        assertEquals(1, parsed.roundsToReview.size)
        assertEquals(3, parsed.roundsToReview.single().lineNumber)
        assertEquals(1, parsed.unreadLines.size)
        // Head: 6, then 18 (stated 20, flagged), then 2 rounds of 20 from the stated total; arms: (5 + 25) x2
        assertEquals(sc(6 + 18 + 40 + 60), parsed.totals)
    }

    // Audit of 49e2d62: each of these read a wrong total without a flag, or threw.

    @Test
    fun `P1 adjacent increases each count`() {
        val r = last("R1: inc inc inc")
        assertEquals(sc(6), r.worked)
        assertEquals(3, r.increases)
        assertClean(r)
    }

    @Test
    fun `P1 adjacent sc2tog each count`() {
        val r = last("R1: 6 sc\nR2: sc2tog sc2tog sc2tog")
        assertEquals(sc(3), r.worked)
        assertEquals(3, r.decreases)
        assertEquals(3, r.producedTotal)
        assertClean(r)
    }

    @Test
    fun `P1 adjacent stitches that are not one stitch and its modifier are flagged`() {
        val r = last("R1: 6 sc\nR2: sc inc inc")
        assertTrue(FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
    }

    @Test
    fun `P2 an upper case instruction inside a repeated part keeps the repeat`() {
        val parsed = PatternParser.parse("Arm x2\nR1: 6 sc\nCHANGE COLOR\nR2: 6 sc")
        assertEquals(sc(24), parsed.totals)
        assertEquals(listOf(UnreadLine(3, "CHANGE COLOR")), parsed.unreadLines)
        assertEquals(2, parsed.roundsToReview.single().first)
        assertEquals(listOf(FlagKind.UNCERTAIN_PART), kinds(parsed.roundsToReview.single()))
    }

    @Test
    fun `P3 a number with em volta is flagged`() {
        val r = last("R1: 6 pb\nR2: 6 pb em volta")
        assertTrue(FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
    }

    @Test
    fun `P3 a number with dec around is flagged`() {
        val r = last("R1: 6 sc\nR2: 6 dec around")
        assertTrue(FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
    }

    @Test
    fun `P3 a multiplier after a comma list with no stated total is flagged`() {
        val r = last("R1: 6 sc\nR2: sc, inc x6")
        assertTrue(r.needsReview)
    }

    @Test
    fun `P4 a huge stated total is flagged, not thrown`() {
        val r = last("R1: 6 sc (9999999999)")
        assertTrue(r.needsReview)
    }

    @Test
    fun `P4 a huge quantity is flagged, never negative`() {
        val r = last("R1: 50000 sc x50000")
        assertTrue(r.needsReview)
        assertTrue(r.worked.total >= 0)
    }

    @Test
    fun `P4 nested repeats too large to count are flagged`() {
        val r = last("R1: ((sc) x9999) x9999")
        assertTrue(r.needsReview)
    }

    @Test
    fun `P4 a range of rounds too long to count is flagged`() {
        val r = last("R1: 6 sc\nR2-99999: sc around")
        assertTrue(r.needsReview)
    }

    @Test
    fun `P5 a pattern in UK terms is set aside for review`() {
        val parsed = PatternParser.parse("UK TERMS\nR1: 6 dc (6)")
        assertEquals(listOf(FlagKind.UK_TERMS), kinds(parsed.roundsToReview.single()))
        assertEquals(listOf(UnreadLine(1, "UK TERMS")), parsed.unreadLines)
    }

    @Test
    fun `P6 a group around with no stitches left is flagged`() {
        val r = last("R1: 6 sc\nR2: 8 sc, (sc, inc) around")
        assertTrue(FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
    }

    @Test
    fun `P6 brackets of different types are flagged`() {
        val r = last("R1: 6 sc\nR2: (sc, inc] x3")
        assertTrue(FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
    }

    // Second audit, of 3d49cac: a round is clean only when every word and number in it was read.

    @Test
    fun `N1 a stitch named as the place to work is flagged`() {
        for (text in listOf("R1: 6 sc\nR2: 2 sc in sc", "C1: 6 pb\nC2: 2 pb no pb")) {
            val r = last(text)
            assertTrue("$text: ${r.flags}", FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
        }
    }

    @Test
    fun `N2 bold or a colon does not end a repeated part`() {
        for (line in listOf("**CHANGE COLOR**", "CHANGE COLOR:")) {
            val parsed = PatternParser.parse("Arm x2\nR1: 6 sc\n$line\nR2: 6 sc")
            assertEquals(line, sc(24), parsed.totals)
            assertEquals(line, listOf(FlagKind.UNCERTAIN_PART), kinds(parsed.roundsToReview.single()))
        }
    }

    @Test
    fun `N3 a number on an increase in each stitch is flagged`() {
        val r = last("R1: 6 sc\nR2: 2 inc in each st")
        assertTrue(FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
    }

    @Test
    fun `N3 a multiplier after other stitches inside brackets with no stated total is flagged`() {
        val r = last("R1: 6 sc\nR2: (sc, inc x2) x3")
        assertTrue(r.needsReview)
    }

    @Test
    fun `N4 stacked multipliers are flagged, never negative`() {
        val r = last("R1: sc x10000 x10000 x10000")
        assertTrue(r.needsReview)
        assertTrue(r.worked.total >= 0)
    }

    @Test
    fun `N4 a range with an invalid end is flagged`() {
        val r = last("R1-9999999999: 6 sc")
        assertTrue(FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
    }

    @Test
    fun `stated total with brackets of different types is not read as a total`() {
        val r = last("R1: 6 sc (6]")
        assertNull(r.statedTotal)
        assertTrue(r.needsReview)
    }

    // Third audit, of 03049a6: no text that could change a count may be dropped before it is checked.

    @Test
    fun `T1 a place standing alone after a comma is flagged`() {
        for (text in listOf("C1: 6 pb\nC2: aum, em todos os pontos", "R1: 6 sc\nR2: sc, in next 3 sts")) {
            val r = last(text)
            assertTrue("$text: ${r.flags}", FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
        }
    }

    @Test
    fun `T1 a magic ring or a join standing alone still reads cleanly`() {
        assertClean(last("R1: MR, 6 sc (6)"))
        assertClean(last("R1: 6 sc in MR (6)\nR2: sc around, join (6)"))
    }

    @Test
    fun `T2 counting from the hook is flagged`() {
        for (text in listOf(
            "R1: ch 6\nR2: sc in 2nd ch from hook, sc in each remaining ch",
            "R1: ch 6\nR2: sc in 3rd ch from hook, sc in each remaining ch",
            "C1: 6 corr\nC2: pb na 2ª corr a partir da agulha, pb nos pontos restantes",
        )) {
            val r = last(text)
            assertTrue("$text: ${r.flags}", FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
        }
    }

    @Test
    fun `T3 double stars that are not paired bold are flagged`() {
        val r = last("R1: 6 sc\nR2: sc, inc ** 3")
        assertTrue(FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
    }

    @Test
    fun `T4 a count before and after one group is flagged`() {
        val r = last("R1: 2x (sc, inc) x2")
        assertTrue(FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
    }

    // Fourth audit, of b9c59e9: a place phrase must keep its meaning, not only be consumed.

    @Test
    fun `K1 a group in each stitch works the whole group into every stitch`() {
        for (text in listOf("R1: 6 sc\nR2: (sc, dc) in each st (12)", "C1: 6 pb\nC2: (pb, pa) em cada ponto (12)")) {
            val r = last(text)
            assertEquals(text, StitchCounts.of(SINGLE_CROCHET to 6, DOUBLE_CROCHET to 6), r.worked)
            assertClean(r)
        }
    }

    @Test
    fun `K1 control - a group around still fills the round`() {
        val r = last("R1: 6 sc\nR2: (sc, inc) around (9)")
        assertEquals(sc(9), r.worked)
        assertClean(r)
    }

    @Test
    fun `K2 the same stitch is not used up again`() {
        for (text in listOf(
            "R1: 6 sc\nR2: sc in next st, dc in same st, sc in remaining sts (7)",
            "C1: 6 pb\nC2: pb no próximo ponto, pa no mesmo ponto, pb nos pontos restantes (7)",
        )) {
            val r = last(text)
            assertEquals(text, StitchCounts.of(SINGLE_CROCHET to 6, DOUBLE_CROCHET to 1), r.worked)
            assertClean(r)
        }
    }

    @Test
    fun `K3 a place named by stitch type is flagged`() {
        for (text in listOf("R1: 3 sc, 3 dc\nR2: sc in each sc", "R1: 3 sc, 3 dc\nR2: sc in each ch")) {
            val r = last(text)
            assertTrue("$text: ${r.flags}", FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
        }
    }

    @Test
    fun `K4 repeat from star with no extent is flagged`() {
        for (text in listOf("R1: 6 sc\nR2: *sc, inc; repeat from *", "C1: 6 pb\nC2: *pb, aum; repita a partir de *")) {
            val r = last(text)
            assertTrue("$text: ${r.flags}", FlagKind.UNREADABLE_INSTRUCTION in kinds(r))
        }
    }

    @Test
    fun `K4 control - repeat from star with an extent counts`() {
        assertEquals(sc(9), last("R1: 6 sc\nR2: *sc, inc; repeat from * around (9)").worked)
        assertEquals(sc(9), last("R1: 6 sc\nR2: *sc, inc; rep from * 2 more times (9)").worked)
    }

    @Test
    fun `net - a count taken from the round before with no stated total is unverified`() {
        val r = last("R1: 6 sc in MR (6)\nR2: inc around")
        assertEquals(sc(12), r.worked)
        assertTrue("flags: ${r.flags}", r.needsReview)
    }

    @Test
    fun `K3 guard - a slip stitch join into the first sc still reads`() {
        val r = last("R1: 6 sc in MR (6)\nR2: inc around, sl st in first sc (12)")
        assertEquals(StitchCounts.of(SINGLE_CROCHET to 12, SLIP_STITCH to 1), r.worked)
        assertClean(r)
    }
    @Test
    fun `G1 a total written with the stitch name is the total, not more stitches`() {
        val pt = rounds("C1: 6 pb no anel mágico (6 pb)\nC2: 6 aum (12 pb)\nC3: (1 pb, aum) x6 (18 pb)")
        assertEquals(listOf(6, 12, 18), pt.map { it.statedTotal })
        assertEquals(sc(18), pt.last().worked)
        pt.forEach(::assertClean)

        val en = last("R1: 6 sc in MR (6)\nR2: inc x6 (12)\nR3: (sc, inc) x6 (18 sc)")
        assertEquals(18, en.statedTotal)
        assertEquals(sc(18), en.worked)
        assertClean(en)
    }

    @Test
    fun `G1 a group joined with plus is worked stitches, not the total`() {
        for (line in listOf("C1: 6 pb + (6 pa)", "C1: 6 pb & (6 pa)", "C1: 6 pb e (6 pa)", "C1: 6 pb, (6 pa)", "R1: 6 sc and (6 dc)")) {
            val r = last(line)
            assertEquals(line, null, r.statedTotal)
            assertEquals(line, StitchCounts.of(SINGLE_CROCHET to 6, DOUBLE_CROCHET to 6), r.worked)
        }
        assertEquals(StitchCounts.of(DOUBLE_CROCHET to 6), last("C1: (6 pa)").worked)
        // Sem ligação e com outro ponto, não dá para saber se "(6 pa)" é total ou mais pontos: vai para conferência.
        assertTrue(last("C1: 6 pb (6 pa)").needsReview)
    }

    @Test
    fun `G1 a closing group naming a stitch the round does not work is flagged`() {
        val r = last("C1: (1 pb, aum) x6 (18 pa)")
        assertTrue("flags: ${r.flags}", r.flags.any { it.kind == FlagKind.AMBIGUOUS_GROUP })
    }

    @Test
    fun `G1 a total written with the full stitch name or followed by finishing words is the total`() {
        val antes = "C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\n"
        for (linha in listOf(
            "C3: (1 pb, aum) x6 (18 pontos baixos)",
            "C3: (1 pb, aum) x6 (18 pb), arremate",
            "C3: (1 ponto baixo, 1 aumento) x6 (18 pontos baixos). Arremate e corte o fio.",
            "C3: (1 pb, aum) x6 (18), feche no primeiro ponto",
        )) {
            val r = last(antes + linha)
            assertEquals(linha, sc(18), r.worked)
            assertEquals(linha, 18, r.statedTotal)
            assertClean(r)
        }
    }

    @Test
    fun `G1 a closing group after a comma is flagged even when finishing words follow`() {
        val r = last("C1: 6 pb no anel mágico, (6 pb). Arremate.")
        assertEquals(sc(6), r.worked)
        assertEquals(listOf(FlagKind.AMBIGUOUS_GROUP), kinds(r))
    }

    @Test
    fun `G1 a closing group after a comma that repeats the count is flagged, not added`() {
        val r = last("C1: 6 pb no anel mágico, (6 pb)")
        assertEquals(sc(6), r.worked)
        assertEquals(listOf(FlagKind.AMBIGUOUS_GROUP), r.flags.map { it.kind })

        // O que já se lia certo continua igual.
        assertClean(last("C1: 6 pb + (6 pa)"))
        assertEquals(StitchCounts.of(SINGLE_CROCHET to 6, DOUBLE_CROCHET to 6), last("C1: 6 pb + (6 pa)").worked)
        val c4 = last("C1: 6 pb no anel mágico (6)\nC2: 6 aum (12)\nC3: (1 pb, aum) x6 (18)\nC4: 18 pb (18)")
        assertEquals(sc(18), c4.worked)
        assertClean(c4)
        val same = last("C1: 6 pb, (2 pb no mesmo ponto)")
        assertEquals(sc(8), same.worked)
        assertEquals(listOf(FlagKind.UNVERIFIED_COUNT), same.flags.map { it.kind })
    }

    @Test
    fun `G2 a round that works into more stitches than the round before has is flagged`() {
        val r = last("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3: 13 sc (13)")
        assertEquals(listOf(FlagKind.MORE_THAN_PREVIOUS), r.flags.map { it.kind })
        // Control: a whole round, a join that uses no stitch and a range stay clean.
        assertClean(last("R1: 6 sc in MR (6)\nR2: ch 1, 2 sc in each st around, sl st to first sc (12)"))
        assertClean(last("R1: 6 sc in MR (6)\nR2: 6 inc (12)\nR3-5: 12 sc (12)"))
    }
}
