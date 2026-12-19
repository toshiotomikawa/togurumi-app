package com.togurumi.orcamento.pricing

import java.math.BigDecimal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

class PricingTest {
    private fun bd(s: String) = BigDecimal(s)

    @Test
    fun `57 g of a 24 BRL 100 g yarn costs 13_68, and 41_04 at 3x`() {
        val cost = costByWeight(bd("24"), bd("100"), bd("57"))
        assertEquals(bd("13.68"), cost)
        assertEquals(bd("41.04"), materialPrice(MaterialItem(cost, bd("3"))))
    }

    @Test
    fun `full formula with default settings`() {
        // labour 4 h x 15 = 60.00; materials 13.68 x 3 = 41.04 and 5.00 x 2 = 10.00, so 51.04
        // base 111.04; fee 10 + 11.104 = 21.10; total 132.14; customer 133; deposit 66.50 rounded up to 67
        val q = calculateQuote(
            hours = bd("4"),
            materials = listOf(MaterialItem(bd("13.68"), bd("3")), MaterialItem(bd("5"), bd("2"))),
        )
        assertEquals(bd("60.00"), q.labour)
        assertEquals(bd("51.04"), q.materials)
        assertEquals(bd("111.04"), q.base)
        assertEquals(bd("21.10"), q.customFee)
        assertEquals(bd("132.14"), q.exactTotal)
        assertEquals(bd("133"), q.customerPrice)
        assertEquals(bd("67"), q.deposit)
        assertEquals(bd("66"), q.remainder)
    }

    @Test
    fun `87_42 shows as 88 with a 44 deposit`() {
        // base 70.38; fee 10 + 7.038 = 17.04; exact 87.42
        val q = calculateQuote(hours = bd("0"), materials = listOf(MaterialItem(bd("70.38"), bd("1"))))
        assertEquals(bd("87.42"), q.exactTotal)
        assertEquals(bd("88"), q.customerPrice)
        assertEquals(bd("44"), q.deposit)
        assertEquals(bd("44"), q.remainder)
    }

    @Test
    fun `a whole total is not rounded up again`() {
        // base 80; fee 18; 98.00 stays 98
        val q = calculateQuote(hours = bd("0"), materials = listOf(MaterialItem(bd("80"), bd("1"))))
        assertEquals(bd("98.00"), q.exactTotal)
        assertEquals(bd("98"), q.customerPrice)
    }

    @Test
    fun `discount comes off the exact total before rounding`() {
        // 98.00 - 10.50 = 87.50, shown as 88
        val q = calculateQuote(
            hours = bd("0"),
            materials = listOf(MaterialItem(bd("80"), bd("1"))),
            discount = bd("10.50"),
        )
        assertEquals(bd("87.50"), q.exactTotal)
        assertEquals(bd("88"), q.customerPrice)
    }

    @Test
    fun `discount comes off cents before rounding up`() {
        // 87.42 - 0.50 = 86.92, shown as 87; deposit 43.50 rounded up to 44
        val q = calculateQuote(
            hours = bd("0"),
            materials = listOf(MaterialItem(bd("70.38"), bd("1"))),
            discount = bd("0.50"),
        )
        assertEquals(bd("86.92"), q.exactTotal)
        assertEquals(bd("87"), q.customerPrice)
        assertEquals(bd("44"), q.deposit)
        assertEquals(bd("43"), q.remainder)
    }

    @Test
    fun `fee rounds half up at a tie`() {
        // base 0.05: fee 10 + 0.005 = 10.005, so 10.01
        val q = calculateQuote(hours = bd("0"), materials = listOf(MaterialItem(bd("0.05"), bd("1"))))
        assertEquals(bd("10.01"), q.customFee)
    }

    @Test
    fun `non-default deposit percentage`() {
        // 88 at 30%: 26.40 rounded up to 27, and 61
        val q = calculateQuote(
            hours = bd("0"),
            materials = listOf(MaterialItem(bd("70.38"), bd("1"))),
            settings = PricingSettings(depositPercent = bd("30")),
        )
        assertEquals(bd("88"), q.customerPrice)
        assertEquals(bd("27"), q.deposit)
        assertEquals(bd("61"), q.remainder)
    }

    @Test
    fun `zero grams used costs nothing`() {
        assertEquals(bd("0.00"), costByWeight(bd("24"), bd("100"), bd("0")))
    }

    @Test
    fun `invalid settings are refused`() {
        assertThrows(IllegalArgumentException::class.java) { PricingSettings(hourlyRate = bd("-15")) }
        assertThrows(IllegalArgumentException::class.java) { PricingSettings(defaultMaterialMultiplier = bd("-1")) }
        assertThrows(IllegalArgumentException::class.java) { PricingSettings(customFeeFixed = bd("-1")) }
        assertThrows(IllegalArgumentException::class.java) { PricingSettings(customFeePercent = bd("-1")) }
        assertThrows(IllegalArgumentException::class.java) { PricingSettings(depositPercent = bd("-1")) }
        assertThrows(IllegalArgumentException::class.java) { PricingSettings(depositPercent = bd("150")) }
        PricingSettings(depositPercent = bd("100"))
        PricingSettings(depositPercent = bd("0"))
    }

    @Test
    fun `fractional hours and custom settings`() {
        val settings = PricingSettings(hourlyRate = bd("20"), customFeeFixed = bd("0"), customFeePercent = bd("0"))
        val q = calculateQuote(hours = bd("2.5"), materials = emptyList(), settings = settings)
        assertEquals(bd("50.00"), q.labour)
        assertEquals(bd("50.00"), q.exactTotal)
        assertEquals(bd("50"), q.customerPrice)
    }

    @Test
    fun `odd price rounds the deposit up to a whole real`() {
        // 98 - 11 = 87.00, so 44 + 43
        val q = calculateQuote(
            hours = bd("0"),
            materials = listOf(MaterialItem(bd("80"), bd("1"))),
            discount = bd("11"),
        )
        assertEquals(bd("87"), q.customerPrice)
        assertEquals(bd("44"), q.deposit)
        assertEquals(bd("43"), q.remainder)
    }

    @Test
    fun `invalid input is refused`() {
        assertThrows(IllegalArgumentException::class.java) { calculateQuote(bd("-1"), emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { calculateQuote(bd("1"), emptyList(), discount = bd("-1")) }
        assertThrows(IllegalArgumentException::class.java) { calculateQuote(bd("1"), emptyList(), discount = bd("1000")) }
        assertThrows(IllegalArgumentException::class.java) { MaterialItem(bd("-1"), bd("3")) }
        assertThrows(IllegalArgumentException::class.java) { costByWeight(bd("24"), bd("0"), bd("57")) }
        assertThrows(IllegalArgumentException::class.java) { costByWeight(bd("-24"), bd("100"), bd("57")) }
        assertThrows(IllegalArgumentException::class.java) { costByWeight(bd("24"), bd("100"), bd("-57")) }
    }

    @Test
    fun `money formats in Brazilian style`() {
        assertEquals("R$ 1.234,50", formatReais(bd("1234.5")))
        assertEquals("R$ 88", formatWholeReais(bd("88")))
    }

    @Test
    fun `parses comma decimals and rejects junk`() {
        assertEquals(bd("13.68"), parseDecimal("13,68"))
        assertEquals(bd("2.5"), parseDecimal(" 2.5 "))
        assertNull(parseDecimal("abc"))
        assertNull(parseDecimal(""))
    }
    @Test
    fun `G3 a number in exponent form is refused instead of hanging the quote`() {
        // "1e99999999" esgota a memória ao arredondar para centavos, e o app fecha.
        assertNull(parseDecimal("1e99999999"))
        assertNull(parseDecimal("1E3"))
        assertNull(parseDecimal("+5"))
        assertEquals(bd("-5"), parseDecimal("-5"))
        assertEquals(bd("0.5"), parseDecimal(",5"))
        assertEquals(bd("12"), parseDecimal("12"))
    }
}
