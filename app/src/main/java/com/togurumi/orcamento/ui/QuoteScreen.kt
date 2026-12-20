package com.togurumi.orcamento.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.togurumi.orcamento.pricing.MaterialItem
import com.togurumi.orcamento.pricing.PricingSettings
import com.togurumi.orcamento.pricing.Quote
import com.togurumi.orcamento.pricing.calculateQuote
import com.togurumi.orcamento.pricing.formatReais
import com.togurumi.orcamento.pricing.formatWholeReais
import com.togurumi.orcamento.pricing.parseDecimal
import com.togurumi.orcamento.ui.theme.LocalMotion
import com.togurumi.orcamento.ui.theme.Palette
import com.togurumi.orcamento.ui.theme.Space
import java.math.BigDecimal

private data class MaterialRow(val cost: String = "", val multiplier: String)

private val numberKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)

/**
 * Keeps the material rows across rotation and activity recreation, as the row count, then cost, multiplier, cost, ...
 * The count comes first because an empty saved list is restored as absent, which would bring the default row back.
 */
private val rowsSaver = listSaver<SnapshotStateList<MaterialRow>, String>(
    save = { rows -> listOf(rows.size.toString()) + rows.flatMap { listOf(it.cost, it.multiplier) } },
    restore = { saved ->
        saved.drop(1).chunked(2) { MaterialRow(it[0], it[1]) }.take(saved[0].toInt()).toMutableStateList()
    },
)

@Composable
fun QuoteScreen(settings: PricingSettings = PricingSettings()) {
    val defaultMultiplier = settings.defaultMaterialMultiplier.toPlainString()
    var hours by rememberSaveable { mutableStateOf("") }
    var rate by rememberSaveable { mutableStateOf(settings.hourlyRate.toPlainString()) }
    var discount by rememberSaveable { mutableStateOf("") }
    val rows = rememberSaveable(saver = rowsSaver) { mutableStateListOf(MaterialRow(multiplier = defaultMultiplier)) }
    val started = hours.isNotBlank() || rows.any { it.cost.isNotBlank() }
    val motion = LocalMotion.current

    val quote: Result<Quote> = runCatching {
        val items = rows.map {
            MaterialItem(
                cost = if (it.cost.isBlank()) BigDecimal.ZERO else requireNotNull(parseDecimal(it.cost)) { "Custo inválido" },
                multiplier = requireNotNull(parseDecimal(it.multiplier)) { "Multiplicador inválido" },
            )
        }
        calculateQuote(
            hours = requireNotNull(parseDecimal(hours.ifBlank { "0" })) { "Horas inválidas" },
            materials = items,
            discount = requireNotNull(parseDecimal(discount.ifBlank { "0" })) { "Desconto inválido" },
            settings = settings.copy(hourlyRate = requireNotNull(parseDecimal(rate)) { "Valor da hora inválido" }),
        )
    }

    val stacked = largeText()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        Pair(stacked) { first ->
            NumberField("Horas", hours, { hours = it }, first)
            NumberField("Valor da hora (R$)", rate, { rate = it }, first)
        }

        SectionTitle("Materiais", Modifier.padding(top = Space.xs))
        rows.forEachIndexed { index, row ->
            Column {
                // Each material is named, with its own Remover beside the name.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("Material ${index + 1}", color = Palette.body, modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = { rows.removeAt(index) },
                        colors = ButtonDefaults.textButtonColors(contentColor = Palette.choc2),
                    ) { Text("Remover") }
                }
                Pair(stacked) { field ->
                    NumberField("Custo (R$)", row.cost, { rows[index] = row.copy(cost = it) }, field)
                    NumberField("Multiplicador", row.multiplier, { rows[index] = row.copy(multiplier = it) }, field)
                }
            }
        }
        val press = remember { MutableInteractionSource() }
        FilledTonalButton(
            onClick = { rows.add(MaterialRow(multiplier = defaultMultiplier)) },
            colors = ButtonDefaults.filledTonalButtonColors(containerColor = Palette.oliveSoft, contentColor = Palette.oliveDark),
            interactionSource = press,
            modifier = Modifier.pressScale(press),
        ) {
            Text("Adicionar material")
        }

        NumberField("Desconto (R$, opcional)", discount, { discount = it }, Modifier.fillMaxWidth())

        Swap(
            target = if (started) quote else null,
            key = { it?.isSuccess },
            label = "quote",
            transition = { fadeIn(motion.standard()) togetherWith fadeOut(motion.quick()) },
        ) { shown, _ ->
            when {
                shown == null -> EmptyState(BearWithCoin, "Ursinho de crochê segurando uma moeda", "Preencha as horas e os materiais para ver o preço 🧸")
                else -> shown.fold(
                    onSuccess = { Breakdown(it) },
                    onFailure = {
                        Paper(color = Palette.errorSoft, contentColor = Palette.error, padding = Space.s) {
                            Text(it.message ?: "Confira os valores", fontWeight = FontWeight.SemiBold)
                        }
                    },
                )
            }
        }
    }
}

/** Two fields side by side, or one above the other when the text is large. */
@Composable
private fun Pair(stacked: Boolean, content: @Composable (Modifier) -> Unit) {
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) { content(Modifier.fillMaxWidth()) }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) { content(Modifier.weight(1f)) }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    // A value that is not a number is marked on its own field, not only in the message below.
    TogurumiField(label, value, onChange, modifier, keyboardOptions = numberKeyboard, isError = value.isNotBlank() && parseDecimal(value) == null)
}

@Composable
private fun Breakdown(q: Quote) {
    Paper {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            // What the customer pays comes first; how it was reached follows.
            SectionTitle("Para a cliente")
            if (q.discount.signum() > 0) Line("Desconto", "− " + formatReais(q.discount))
            Line("Preço", formatWholeReais(q.customerPrice), bold = true, big = true)
            Line("Sinal", formatWholeReais(q.deposit))
            Line("Restante", formatWholeReais(q.remainder))
            StitchRow(Modifier.padding(vertical = Space.xs))
            SectionTitle("Cálculo interno")
            Line("Mão de obra", formatReais(q.labour))
            Line("Materiais", formatReais(q.materials))
            Line("Preço base", formatReais(q.base))
            Line("Taxa de personalizado", formatReais(q.customFee))
            if (q.discount.signum() > 0) Line("Desconto", "− " + formatReais(q.discount))
            Line("Valor exato", formatReais(q.exactTotal), bold = true)
        }
    }
}

@Composable
private fun Line(label: String, value: String, bold: Boolean = false, big: Boolean = false) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    val style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge
    val color = if (big) Palette.oliveDark else if (bold) Palette.choc else Palette.body
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
        Text(label, fontWeight = weight, color = color, style = if (big) style else MaterialTheme.typography.bodyLarge)
        Text(value, fontWeight = weight, color = color, style = style)
    }
}
