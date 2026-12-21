package com.togurumi.orcamento.estimate

import com.togurumi.orcamento.pattern.ParsedPattern
import com.togurumi.orcamento.pattern.PatternParser
import com.togurumi.orcamento.pattern.PatternPart
import com.togurumi.orcamento.pattern.PatternRound
import com.togurumi.orcamento.pattern.StitchCounts
import com.togurumi.orcamento.pattern.StitchType
import com.togurumi.orcamento.pattern.StitchType.CHAIN
import com.togurumi.orcamento.pattern.StitchType.DOUBLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.SINGLE_CROCHET
import com.togurumi.orcamento.pattern.StitchType.SLIP_STITCH
import com.togurumi.orcamento.pattern.UnreadLine
import com.togurumi.orcamento.pricing.MaterialItem
import com.togurumi.orcamento.pricing.calculateQuote
import com.togurumi.orcamento.pricing.materialPrice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.math.BigDecimal

/**
 * Time and yarn from the pattern, with numbers worked by hand in each test's comment.
 * Money is compared with compareTo (through [eq]), so 13.68 and 13.680 are the same.
 */
class EstimateTest {

    private fun d(s: String) = BigDecimal(s)
    private fun eq(expected: String, actual: BigDecimal?) =
        assertTrue("expected $expected, got $actual", actual != null && d(expected).compareTo(actual) == 0)

    private val chenille = Yarn(1, "Chenille", "rosa", price = d("24"), packGrams = d("100"), packMeters = d("100"))
    private val chenilleBege = Yarn(2, "Chenille", "bege", price = d("30"), packGrams = d("100"), packMeters = d("80"))
    private val day = 86_400_000L

    /** 50 stitches of [stitch] in [yarn] taking [seconds] and weighing [grams], made on day [on]. */
    private fun sample(stitch: StitchType, seconds: String, grams: String, yarn: Yarn = chenille, on: Long = 1, id: Long = on) =
        StitchSample(id = id, stitch = stitch.name, yarnId = yarn.id, seconds = d(seconds), grams = d(grams), takenAt = on * day)

    /** One part, made [repeat] times, with the given worked stitches in a single clean round. */
    private fun part(name: String?, repeat: Int = 1, vararg worked: Pair<StitchType, Int>, unread: List<String> = emptyList()): PatternPart {
        val counts = StitchCounts.of(*worked)
        val round = PatternRound(1, "R1", 1, 1, false, counts, counts, counts.total.toInt(), counts.total.toInt(), 0, 0, emptyList())
        return PatternPart(name, repeat, null, listOf(round), unread.mapIndexed { i, t -> UnreadLine(10 + i, t) })
    }

    private fun pattern(vararg parts: PatternPart) = ParsedPattern(parts.toList())

    // ---- The brief's own example -------------------------------------------------------------------------------

    @Test
    fun `120 worked sc with a sample of 50 sc in 5 minutes take 12 minutes`() {
        // 300 s / 50 = 6 s per stitch; 120 x 6 = 720 s = 12 min.
        val e = estimate(pattern(part("Corpo", 1, SINGLE_CROCHET to 120)), emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")))
        eq("720", e.crochetSeconds)
        assertEquals("12 min", formatDuration(e.crochetSeconds))
    }

    @Test
    fun `the same 120 sc read from a pasted pattern, increases counting twice`() {
        // R1 6 sc; R2 6 inc = 12 worked; R3 (sc, inc) x6 = 18 worked; R4 (sc, dec) x6 = 12 worked;
        // R5-R10 12 sc around x6 = 72. 6 + 12 + 18 + 12 + 72 = 120.
        val parsed = PatternParser.parse("R1: 6 sc in MR (6)\nR2: inc around (12)\nR3: (sc, inc) x6 (18)\nR4: (sc, dec) x6 (12)\nR5-R10: sc around (12)")
        assertEquals(120L, parsed.totals[SINGLE_CROCHET])
        assertTrue(parsed.roundsToReview.joinToString { it.text }, parsed.roundsToReview.isEmpty())
        val e = estimate(parsed, emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")))
        eq("720", e.crochetSeconds)
        assertTrue(e.gaps.toString(), e.complete)
    }

    @Test
    fun `every stitch type uses its own sample`() {
        // sc 6 s, dc 9 s, sl st 2 s, ch 1.2 s per stitch: 10x6 + 20x9 + 5x2 + 10x1.2 = 60 + 180 + 10 + 12 = 262 s.
        val e = estimate(
            pattern(part("Saia", 1, SINGLE_CROCHET to 10, DOUBLE_CROCHET to 20, SLIP_STITCH to 5, CHAIN to 10)),
            emptyMap(), chenille.id, listOf(chenille),
            listOf(sample(SINGLE_CROCHET, "300", "2"), sample(DOUBLE_CROCHET, "450", "4"), sample(SLIP_STITCH, "100", "1"), sample(CHAIN, "60", "0.5")),
        )
        eq("262", e.crochetSeconds)
        // Grams: 10x0.04 + 20x0.08 + 5x0.02 + 10x0.01 = 0.4 + 1.6 + 0.1 + 0.1 = 2.2 g.
        eq("2.2", e.grams)
    }

    @Test
    fun `a part made twice counts twice`() {
        // Arm x2, 30 sc each: 60 sc x 6 s = 360 s.
        val e = estimate(pattern(part("Braço", 2, SINGLE_CROCHET to 30)), emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")))
        eq("360", e.crochetSeconds)
    }

    // ---- Samples ---------------------------------------------------------------------------------------------

    @Test
    fun `the newest sample is the one used, and history is kept`() {
        val old = sample(SINGLE_CROCHET, "400", "2", on = 1)
        val new = sample(SINGLE_CROCHET, "300", "2", on = 5)
        assertEquals(new, newestSample(listOf(new, old), SINGLE_CROCHET.name, chenille.id))
        assertEquals(new, newestSample(listOf(old, new), SINGLE_CROCHET.name, chenille.id))
        // Two samples on the same day: the one recorded last (higher id) wins.
        val sameDayLater = sample(SINGLE_CROCHET, "250", "2", on = 5, id = 9)
        assertEquals(sameDayLater, newestSample(listOf(sameDayLater, new, old), SINGLE_CROCHET.name, chenille.id))
        val e = estimate(pattern(part(null, 1, SINGLE_CROCHET to 50)), emptyMap(), chenille.id, listOf(chenille), listOf(old, new))
        eq("300", e.crochetSeconds)
    }

    @Test
    fun `a sample of another yarn or stitch is never borrowed`() {
        val e = estimate(
            pattern(part("Corpo", 1, SINGLE_CROCHET to 50)), emptyMap(), chenilleBege.id, listOf(chenille, chenilleBege),
            listOf(sample(SINGLE_CROCHET, "300", "2", yarn = chenille), sample(DOUBLE_CROCHET, "300", "2", yarn = chenilleBege)),
        )
        assertFalse(e.complete)
        assertEquals(listOf(Gap.NoSample("Corpo", SINGLE_CROCHET, chenilleBege, 50)), e.gaps)
        eq("0", e.crochetSeconds)
        assertNull(quoteFill(e, d("3")))
    }

    @Test
    fun `per stitch values of a sample`() {
        val s = sample(SINGLE_CROCHET, "300", "2.5")
        eq("6", s.secondsPerStitch)
        eq("0.05", s.gramsPerStitch)
    }

    @Test(expected = IllegalArgumentException::class)
    fun `a sample with no time is refused`() {
        sample(SINGLE_CROCHET, "0", "2")
    }

    // ---- Joins ----------------------------------------------------------------------------------------------

    @Test
    fun `joins use the spec's defaults, per piece`() {
        // Low-sew 30 join stitches x 8 s = 240 s = 4 min. Sewn 30 x 20 s = 600 s = 10 min, twice for two ears = 1200 s.
        // No-sew adds nothing even when stitches are typed.
        val p = pattern(part("Focinho", 1, SINGLE_CROCHET to 10), part("Orelha", 2, SINGLE_CROCHET to 10), part("Cauda", 1, SINGLE_CROCHET to 10))
        val keys = partKeys(p.parts)
        val setups = mapOf(
            keys[0] to PartSetup(join = JoinType.LOW_SEW, joinStitches = 30),
            keys[1] to PartSetup(join = JoinType.SEWN, joinStitches = 30),
            keys[2] to PartSetup(join = JoinType.NO_SEW, joinStitches = 30),
        )
        val e = estimate(p, setups, chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")))
        eq("240", e.lowSewSeconds)
        eq("1200", e.sewnSeconds)
        assertEquals("4 min", formatDuration(e.lowSewSeconds))
        assertEquals("20 min", formatDuration(e.sewnSeconds))
        eq("0", e.parts[2].joinSeconds)
    }

    @Test
    fun `a crocheted or sewn part with no join stitches is a gap, never a free join`() {
        // T5-FIX H1. No-sew with 0 is fine; low-sew or sewn with 0 blocks the quote.
        val p = pattern(part("Focinho", 1, SINGLE_CROCHET to 10), part("Orelha", 2, SINGLE_CROCHET to 10), part("Cauda", 1, SINGLE_CROCHET to 10))
        val keys = partKeys(p.parts)
        val setups = mapOf(
            keys[0] to PartSetup(join = JoinType.LOW_SEW, joinStitches = 0),
            keys[1] to PartSetup(join = JoinType.SEWN),
            keys[2] to PartSetup(join = JoinType.NO_SEW),
        )
        val e = estimate(p, setups, chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")))
        assertEquals(
            listOf<Gap>(Gap.NoJoinStitches("Focinho", "Focinho#0", JoinType.LOW_SEW), Gap.NoJoinStitches("Orelha", "Orelha#0", JoinType.SEWN)),
            e.gaps,
        )
        assertNull(quoteFill(e, d("3")))
        val fixed = estimate(p, setups + (keys[0] to PartSetup(join = JoinType.LOW_SEW, joinStitches = 6)) + (keys[1] to PartSetup(join = JoinType.SEWN, joinStitches = 6)),
            chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")))
        assertTrue(fixed.gaps.toString(), fixed.complete)
        eq("48", fixed.lowSewSeconds) // 6 x 8
        eq("240", fixed.sewnSeconds) // 2 x 6 x 20
    }

    @Test
    fun `an unreadable newest sample is a gap, and an older one is not used instead`() {
        // T5-FIX L6: the newest saved row for pb in chenille could not be read.
        val old = sample(SINGLE_CROCHET, "300", "2", on = 1)
        val p = pattern(part("Corpo", 1, SINGLE_CROCHET to 50))
        val e = estimate(p, emptyMap(), chenille.id, listOf(chenille), listOf(old), unreadableSamples = listOf(SampleRef(SINGLE_CROCHET.name, chenille.id, 5 * day, 7)))
        assertEquals(listOf<Gap>(Gap.UnreadableSample("Corpo", SINGLE_CROCHET, chenille)), e.gaps)
        eq("0", e.crochetSeconds)
        // An unreadable row older than a good one changes nothing.
        val ok = estimate(p, emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2", on = 9)), unreadableSamples = listOf(SampleRef(SINGLE_CROCHET.name, chenille.id, 5 * day, 7)))
        assertTrue(ok.complete)
    }

    @Test
    fun `the total grams shown add up the yarn lines as shown`() {
        // T5-FIX L3: rosa 9.36 g shows 9,4; bege 3.456 g shows 3,5; the total shows 12,9 (exact 12.816 still drives finishing).
        val p = pattern(part("Cabeça", 1, SINGLE_CROCHET to 234), part("Orelha", 1, SINGLE_CROCHET to 72))
        val setups = mapOf(partKeys(p.parts)[1] to PartSetup(yarnId = chenilleBege.id))
        val e = estimate(p, setups, chenille.id, listOf(chenille, chenilleBege), listOf(sample(SINGLE_CROCHET, "300", "2"), sample(SINGLE_CROCHET, "300", "2.4", yarn = chenilleBege)))
        eq("9.36", e.yarns[0].grams)
        eq("3.456", e.yarns[1].grams)
        eq("12.816", e.grams)
        assertEquals("12,9 g", formatGrams(e.shownGrams))
    }

    @Test
    fun `join seconds follow the settings`() {
        val p = pattern(part("Braço", 1, SINGLE_CROCHET to 10))
        val setups = mapOf(partKeys(p.parts)[0] to PartSetup(join = JoinType.SEWN, joinStitches = 12))
        val e = estimate(p, setups, chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")), settings = EstimateSettings(sewnSecondsPerStitch = d("25")))
        eq("300", e.sewnSeconds) // 12 x 25
    }

    @Test
    fun `two parts with the same name keep separate setups`() {
        val p = pattern(part("Orelha", 1, SINGLE_CROCHET to 5), part("Orelha", 1, SINGLE_CROCHET to 5))
        assertEquals(listOf("Orelha#0", "Orelha#1"), partKeys(p.parts))
    }

    // ---- Stuffing and finishing --------------------------------------------------------------------------------

    @Test
    fun `finishing is 5 minutes plus a tenth of a minute per gram`() {
        // 50 g: 5 + 5 = 10 min. 200 g: 5 + 20 = 25 min. Grams: 50 sc at 1 g each.
        val fifty = estimate(pattern(part("Corpo", 1, SINGLE_CROCHET to 50)), emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "50")))
        eq("50", fifty.grams)
        eq("600", fifty.finishingSeconds)
        val twoHundred = estimate(pattern(part("Corpo", 1, SINGLE_CROCHET to 200)), emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "50")))
        eq("1500", twoHundred.finishingSeconds)
        assertEquals("25 min", formatDuration(twoHundred.finishingSeconds))
    }

    @Test
    fun `finishing follows the settings`() {
        val e = estimate(
            pattern(part("Corpo", 1, SINGLE_CROCHET to 50)), emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "50")),
            settings = EstimateSettings(finishingBaseMinutes = d("8"), finishingMinutesPerGram = d("0.2")),
        )
        eq("1080", e.finishingSeconds) // (8 + 0.2 x 50) x 60
    }

    // ---- Yarn and cost ----------------------------------------------------------------------------------------

    @Test
    fun `57 g of a 24 reais 100 g yarn cost 13,68, and 41,04 at 3x`() {
        // 1140 sc at 0.05 g = 57 g.
        val e = estimate(pattern(part("Corpo", 1, SINGLE_CROCHET to 1140)), emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2.5")))
        val use = e.yarns.single()
        eq("57", use.grams)
        eq("13.68", use.cost)
        eq("57", use.meters) // 100 m per 100 g
        eq("41.04", materialPrice(e.materialItems(d("3")).single()))
    }

    @Test
    fun `each yarn is priced on its own grams`() {
        // Head in rosa 100 sc x 0.04 = 4 g -> 0.96. Ears x2 in bege 25 sc each = 50 sc x 0.06 = 3 g -> 0.90, 2.4 m.
        val p = pattern(part("Cabeça", 1, SINGLE_CROCHET to 100), part("Orelha", 2, SINGLE_CROCHET to 25))
        val setups = mapOf(partKeys(p.parts)[1] to PartSetup(yarnId = chenilleBege.id))
        val e = estimate(p, setups, chenille.id, listOf(chenille, chenilleBege), listOf(sample(SINGLE_CROCHET, "300", "2"), sample(SINGLE_CROCHET, "300", "3", yarn = chenilleBege)))
        assertEquals(2, e.yarns.size)
        eq("4", e.yarns.first { it.yarn == chenille }.grams)
        eq("0.96", e.yarns.first { it.yarn == chenille }.cost)
        eq("3", e.yarns.first { it.yarn == chenilleBege }.grams)
        eq("0.90", e.yarns.first { it.yarn == chenilleBege }.cost)
        eq("2.4", e.yarns.first { it.yarn == chenilleBege }.meters)
    }

    @Test
    fun `a yarn with no price is a gap, never a free yarn`() {
        val noPrice = chenille.copy(price = null)
        val e = estimate(pattern(part("Corpo", 1, SINGLE_CROCHET to 50)), emptyMap(), noPrice.id, listOf(noPrice), listOf(sample(SINGLE_CROCHET, "300", "2")))
        assertEquals(listOf(Gap.NoPrice(noPrice)), e.gaps)
        assertNull(e.yarns.single().cost)
        assertNull(quoteFill(e, d("3")))
    }

    @Test
    fun `a part with no yarn chosen is a gap`() {
        val e = estimate(pattern(part("Corpo", 1, SINGLE_CROCHET to 50)), emptyMap(), null, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")))
        assertEquals(listOf(Gap.NoYarn(listOf("Corpo"))), e.gaps)
        // Several parts without yarn are one gap, since choosing the main yarn settles them all.
        val two = estimate(pattern(part("Corpo", 1, SINGLE_CROCHET to 50), part("Braço", 2, SINGLE_CROCHET to 10)), emptyMap(), null, listOf(chenille), emptyList())
        assertEquals(listOf(Gap.NoYarn(listOf("Corpo", "Braço"))), two.gaps)
    }

    @Test
    fun `extra items cost quantity times unit cost, each at its own multiplier`() {
        // 2 eyes at 0.75 = 1.50 x 3 = 4.50; stuffing 1 x 4.00 x 2 = 8.00.
        val extras = listOf(ExtraItem("Olhos de segurança", d("2"), d("0.75"), d("3")), ExtraItem("Enchimento", d("1"), d("4"), d("2")))
        val e = estimate(pattern(part("Corpo", 1, SINGLE_CROCHET to 50)), emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")), extras)
        val items = e.materialItems(d("3"))
        assertEquals(3, items.size)
        eq("4.50", materialPrice(items[1]))
        eq("8.00", materialPrice(items[2]))
    }

    @Test
    fun `an extra material without a cost is a gap, never free`() {
        val e = estimate(
            pattern(part("Corpo", 1, SINGLE_CROCHET to 50)), emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")),
            unpricedExtras = listOf("Olhos"),
        )
        assertEquals(listOf<Gap>(Gap.NoExtraCost(listOf("Olhos"))), e.gaps)
        assertNull(quoteFill(e, d("3")))
    }

    @Test(expected = IllegalStateException::class)
    fun `an estimate with a gap cannot become material lines`() {
        val noPrice = chenille.copy(price = null)
        estimate(pattern(part("Corpo", 1, SINGLE_CROCHET to 50)), emptyMap(), noPrice.id, listOf(noPrice), listOf(sample(SINGLE_CROCHET, "300", "2")))
            .materialItems(d("3"))
    }

    // ---- Lines that were not read ------------------------------------------------------------------------------

    @Test
    fun `an unread line is a gap, never zero stitches`() {
        val e = estimate(
            pattern(part("Corpo", 1, SINGLE_CROCHET to 50, unread = listOf("work 3 bobbles evenly"))), emptyMap(), chenille.id, listOf(chenille),
            listOf(sample(SINGLE_CROCHET, "300", "2")),
        )
        assertFalse(e.complete)
        assertEquals(listOf(Gap.UnreadLine(10, "work 3 bobbles evenly")), e.gaps)
        assertNull(quoteFill(e, d("3")))
    }

    @Test
    fun `a line the maker checked stops being a gap and stays listed`() {
        val e = estimate(
            pattern(part("Corpo", 1, SINGLE_CROCHET to 50, unread = listOf("Stuff firmly,   then close."))), emptyMap(), chenille.id, listOf(chenille),
            listOf(sample(SINGLE_CROCHET, "300", "2")), checkedLines = setOf(lineKey("Stuff firmly, then close.")),
        )
        assertTrue(e.complete)
        assertEquals(listOf("Stuff firmly,   then close."), e.checked)
    }

    @Test
    fun `a flagged round from the reader is a gap until checked`() {
        val parsed = PatternParser.parse("R1: 6 sc in MR (6)\nR2: inc around (10)")
        val flagged = parsed.roundsToReview.single()
        val e = estimate(parsed, emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")))
        assertEquals(1, e.gaps.size)
        assertTrue(e.gaps.single() is Gap.RoundToCheck)
        val ok = estimate(parsed, emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")), checkedLines = setOf(lineKey(flagged.text)))
        assertTrue(ok.complete)
    }

    @Test
    fun `a pasted pattern with a note line is flagged until the maker marks it`() {
        val parsed = PatternParser.parse("Head\nR1: 6 sc in MR (6)\nR2: inc around (12)\nStuff firmly.\nR3: dec around (6)")
        val e = estimate(parsed, emptyMap(), chenille.id, listOf(chenille), listOf(sample(SINGLE_CROCHET, "300", "2")))
        assertEquals(listOf<Gap>(Gap.UnreadLine(4, "Stuff firmly.")), e.gaps)
        // Still counts what it read: 6 + 12 + 6 = 24 sc x 6 s = 144 s, shown as "at least".
        eq("144", e.crochetSeconds)
    }

    @Test
    fun `an empty pattern is a gap`() {
        assertEquals(listOf<Gap>(Gap.NoStitches), estimate(PatternParser.parse(""), emptyMap(), chenille.id, listOf(chenille), emptyList()).gaps)
    }

    // ---- Hours and the quote ------------------------------------------------------------------------------------

    @Test
    fun `hours round to two decimals, half up`() {
        eq("0.20", hoursOf(d("720")))
        eq("1.01", hoursOf(d("3636")))
        eq("0.01", hoursOf(d("18"))) // 0.005 h
        eq("0.00", hoursOf(d("17")))
        assertEquals("1 h 05 min", formatDuration(d("3900")))
        assertEquals("45 s", formatDuration(d("45")))
        assertEquals("2 min 30 s", formatDuration(d("150")))
        // From an hour up, to the nearest minute: 61 min 57 s reads 1 h 02 min, never cut to 1 h 01.
        assertEquals("1 h 02 min", formatDuration(d("3717")))
        assertEquals("1 h 01 min", formatDuration(d("3689")))
        assertEquals("2,50", moneyText(d("2.5")))
    }

    /**
     * A whole small piece, worked by hand:
     * Cabeça 120 sc in rosa (6 s, 0.04 g each): 720 s, 4.8 g.
     * Braço x2, 30 sc each in rosa, sewn with 10 stitches: 60 sc = 360 s, 2.4 g; join 2 x 10 x 20 s = 400 s.
     * Focinho 18 sc in bege (8 s, 0.06 g each), low-sew 12 stitches: 144 s, 1.08 g; join 12 x 8 = 96 s.
     * Crochet 720 + 360 + 144 = 1224 s. Grams 4.8 + 2.4 + 1.08 = 8.28 g.
     * Finishing 5 + 0.828 = 5.828 min = 349.68 s. Total 1224 + 400 + 96 + 349.68 = 2069.68 s = 0.5749 h -> 0.57 h.
     * Rosa 7.2 g of 24/100 g = 1.728 -> 1.73. Bege 1.08 g of 30/100 g = 0.324 -> 0.32. Eyes 2 x 0.75 = 1.50.
     * Quote at R$ 15/h: labour 0.57 x 15 = 8.55. Materials 1.73x3 + 0.32x3 + 1.50x3 = 5.19 + 0.96 + 4.50 = 10.65.
     * Base 19.20; fee 10 + 1.92 = 11.92; exact 31.12; customer 32; deposit 16; remainder 16.
     */
    @Test
    fun `a whole piece, from pattern to quote`() {
        val p = pattern(part("Cabeça", 1, SINGLE_CROCHET to 120), part("Braço", 2, SINGLE_CROCHET to 30), part("Focinho", 1, SINGLE_CROCHET to 18))
        val keys = partKeys(p.parts)
        val setups = mapOf(
            keys[1] to PartSetup(join = JoinType.SEWN, joinStitches = 10),
            keys[2] to PartSetup(yarnId = chenilleBege.id, join = JoinType.LOW_SEW, joinStitches = 12),
        )
        val samples = listOf(sample(SINGLE_CROCHET, "300", "2"), sample(SINGLE_CROCHET, "400", "3", yarn = chenilleBege))
        val extras = listOf(ExtraItem("Olhos", d("2"), d("0.75"), d("3")))
        val e = estimate(p, setups, chenille.id, listOf(chenille, chenilleBege), samples, extras)

        assertTrue(e.gaps.toString(), e.complete)
        eq("1224", e.crochetSeconds)
        eq("400", e.sewnSeconds)
        eq("96", e.lowSewSeconds)
        eq("8.28", e.grams)
        eq("349.68", e.finishingSeconds)
        eq("2069.68", e.totalSeconds)
        eq("0.57", e.hours)

        val fill = requireNotNull(quoteFill(e, d("3")))
        assertEquals("0,57", fill.hours)
        assertEquals(listOf("1,73", "0,32", "1,50"), fill.materials.map { it.cost })
        assertEquals(listOf("3", "3", "3"), fill.materials.map { it.multiplier })
        assertEquals("Chenille · rosa · 7,2 g", fill.materials[0].name)

        val q = calculateQuote(e.hours, e.materialItems(d("3")))
        eq("8.55", q.labour)
        eq("10.65", q.materials)
        eq("31.12", q.exactTotal)
        eq("32", q.customerPrice)
        eq("16", q.deposit)
        eq("16", q.remainder)
    }

    // ---- What was calculated and what was typed ------------------------------------------------------------------

    @Test
    fun `a field says whether it was calculated, typed over or typed`() {
        assertEquals(Source.CALCULATED, Filled("0,57", "0,57").source)
        assertEquals(Source.CALCULATED, Filled("0.570", "0,57").source)
        assertEquals(Source.OVERRIDDEN, Filled("1", "0,57").source)
        assertEquals(Source.OVERRIDDEN, Filled("", "0,57").source)
        assertEquals(Source.TYPED, Filled("2").source)
    }

    @Test
    fun `the maker's number wins over the calculated one`() {
        // Calculated 0.57 h; she types 1 h: labour 15.00 instead of 8.55, with the same materials.
        val materials = listOf(MaterialItem(d("1.73"), d("3")))
        val calculated = calculateQuote(d("0.57"), materials)
        val typed = Filled("1", "0,57")
        val overridden = calculateQuote(BigDecimal(typed.text), materials)
        eq("8.55", calculated.labour)
        eq("15.00", overridden.labour)
        assertEquals(Source.OVERRIDDEN, typed.source)
    }

    @Test
    fun `numbers are written the way the maker types them`() {
        assertEquals("0,57", decimalText(d("0.57")))
        assertEquals("1,5", decimalText(d("1.50")))
        assertEquals("30", decimalText(d("3.0E+1")))
        assertEquals("0", decimalText(d("0.00")))
    }
}
