package com.togurumi.orcamento.pricing

import java.math.BigDecimal
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.util.Locale

private val ptBR = DecimalFormatSymbols(Locale.forLanguageTag("pt-BR"))

/** "R$ 1.234,50": the exact value, for the maker. */
fun formatReais(value: BigDecimal): String = "R$ " + DecimalFormat("#,##0.00", ptBR).format(value)

/** "R$ 88": the whole value the customer sees. */
fun formatWholeReais(value: BigDecimal): String = "R$ " + DecimalFormat("#,##0", ptBR).format(value)

/** Reads "13,68" or "13.68"; null when blank or not a number. */
fun parseDecimal(text: String): BigDecimal? = text.trim().replace(',', '.').toBigDecimalOrNull()
