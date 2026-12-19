package com.togurumi.orcamento.pricing

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Editable defaults (brief section 4). Percentages are whole numbers: 10 means 10%. */
data class PricingSettings(
    val hourlyRate: BigDecimal = BigDecimal("15"),
    val defaultMaterialMultiplier: BigDecimal = BigDecimal("3"),
    val customFeeFixed: BigDecimal = BigDecimal("10"),
    val customFeePercent: BigDecimal = BigDecimal("10"),
    val depositPercent: BigDecimal = BigDecimal("50"),
) {
    init {
        require(hourlyRate.signum() >= 0) { "O valor da hora não pode ser negativo" }
        require(defaultMaterialMultiplier.signum() >= 0) { "O multiplicador não pode ser negativo" }
        require(customFeeFixed.signum() >= 0) { "A taxa fixa não pode ser negativa" }
        require(customFeePercent.signum() >= 0) { "O percentual da taxa não pode ser negativo" }
        require(depositPercent.signum() >= 0 && depositPercent <= HUNDRED) { "O sinal precisa ficar entre 0% e 100%" }
    }
}

/** One material line: what it cost the maker, and the multiplier charged for it. */
data class MaterialItem(val cost: BigDecimal, val multiplier: BigDecimal) {
    init {
        require(cost.signum() >= 0) { "O custo não pode ser negativo" }
        require(multiplier.signum() >= 0) { "O multiplicador não pode ser negativo" }
    }
}

data class Quote(
    val labour: BigDecimal,
    val materials: BigDecimal,
    val base: BigDecimal,
    val customFee: BigDecimal,
    val discount: BigDecimal,
    /** What the maker sees, in cents. */
    val exactTotal: BigDecimal,
    /** What the customer sees: exactTotal rounded up to the next whole real. */
    val customerPrice: BigDecimal,
    /** Rounded up to a whole real: 87 splits into 44 and 43. */
    val deposit: BigDecimal,
    val remainder: BigDecimal,
)

private val HUNDRED = BigDecimal("100")

/** Every money line is rounded to cents, half up, where it is computed, so the breakdown adds up on screen. */
fun cents(value: BigDecimal): BigDecimal = value.setScale(2, RoundingMode.HALF_UP)

// Never Kotlin's `/` on BigDecimal: it keeps the dividend's scale and rounds half-even (50% of 85 would be 42).
private fun percentOf(value: BigDecimal, percent: BigDecimal) = value.multiply(percent).divide(HUNDRED, MathContext.DECIMAL64)

/** Cost of the grams used from a pack: 57 g of a 24.00 pack of 100 g costs 13.68. */
fun costByWeight(packPrice: BigDecimal, packGrams: BigDecimal, gramsUsed: BigDecimal): BigDecimal {
    require(packPrice.signum() >= 0) { "O preço do novelo não pode ser negativo" }
    require(packGrams.signum() > 0) { "O peso do novelo precisa ser maior que zero" }
    require(gramsUsed.signum() >= 0) { "Os gramas usados não podem ser negativos" }
    return cents(packPrice.multiply(gramsUsed).divide(packGrams, MathContext.DECIMAL64))
}

fun materialPrice(item: MaterialItem): BigDecimal = cents(item.cost * item.multiplier)

fun calculateQuote(
    hours: BigDecimal,
    materials: List<MaterialItem>,
    discount: BigDecimal = BigDecimal.ZERO,
    settings: PricingSettings = PricingSettings(),
): Quote {
    require(hours.signum() >= 0) { "As horas não podem ser negativas" }
    require(discount.signum() >= 0) { "O desconto não pode ser negativo" }

    val labour = cents(hours * settings.hourlyRate)
    val materialsTotal = materials.fold(cents(BigDecimal.ZERO)) { sum, item -> sum + materialPrice(item) }
    val base = labour + materialsTotal
    val customFee = cents(settings.customFeeFixed + percentOf(base, settings.customFeePercent))
    val discountCents = cents(discount)
    val exactTotal = base + customFee - discountCents
    require(exactTotal.signum() >= 0) { "O desconto é maior que o total" }

    val customerPrice = exactTotal.setScale(0, RoundingMode.CEILING)
    val deposit = percentOf(customerPrice, settings.depositPercent).setScale(0, RoundingMode.CEILING)
    return Quote(
        labour = labour,
        materials = materialsTotal,
        base = base,
        customFee = customFee,
        discount = discountCents,
        exactTotal = exactTotal,
        customerPrice = customerPrice,
        deposit = deposit,
        remainder = customerPrice - deposit,
    )
}
