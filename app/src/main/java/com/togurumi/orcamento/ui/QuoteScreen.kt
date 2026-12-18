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
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.unit.dp
import com.togurumi.orcamento.pricing.MaterialItem
import com.togurumi.orcamento.pricing.PricingSettings
import com.togurumi.orcamento.pricing.Quote
import com.togurumi.orcamento.pricing.calculateQuote
import com.togurumi.orcamento.pricing.formatReais
import com.togurumi.orcamento.pricing.formatWholeReais
import com.togurumi.orcamento.pricing.parseDecimal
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

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Orçamento", style = MaterialTheme.typography.headlineMedium)

        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            NumberField("Horas", hours, { hours = it }, Modifier.weight(1f))
            NumberField("Valor da hora (R$)", rate, { rate = it }, Modifier.weight(1f))
        }

        Text("Materiais", style = MaterialTheme.typography.titleMedium)
        rows.forEachIndexed { index, row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                NumberField("Custo (R$)", row.cost, { rows[index] = row.copy(cost = it) }, Modifier.weight(1f))
                NumberField("Multiplicador", row.multiplier, { rows[index] = row.copy(multiplier = it) }, Modifier.weight(1f))
                TextButton(onClick = { rows.removeAt(index) }) { Text("Remover") }
            }
        }
        OutlinedButton(onClick = { rows.add(MaterialRow(multiplier = defaultMultiplier)) }) {
            Text("Adicionar material")
        }

        NumberField("Desconto (R$, opcional)", discount, { discount = it }, Modifier.fillMaxWidth())

        if (started) {
            quote.fold(
                onSuccess = { Breakdown(it) },
                onFailure = { Text(it.message ?: "Confira os valores", color = MaterialTheme.colorScheme.error) },
            )
        }
    }
}

@Composable
private fun NumberField(label: String, value: String, onChange: (String) -> Unit, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = numberKeyboard,
        modifier = modifier,
    )
}

@Composable
private fun Breakdown(q: Quote) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Cálculo interno", style = MaterialTheme.typography.titleMedium)
            Line("Mão de obra", formatReais(q.labour))
            Line("Materiais", formatReais(q.materials))
            Line("Preço base", formatReais(q.base))
            Line("Taxa de personalizado", formatReais(q.customFee))
            if (q.discount.signum() > 0) Line("Desconto", "− " + formatReais(q.discount))
            Line("Valor exato", formatReais(q.exactTotal), bold = true)
            HorizontalDivider()
            Text("Para a cliente", style = MaterialTheme.typography.titleMedium)
            if (q.discount.signum() > 0) Line("Desconto", "− " + formatReais(q.discount))
            Line("Preço", formatWholeReais(q.customerPrice), bold = true)
            Line("Sinal", formatReais(q.deposit))
            Line("Restante", formatReais(q.remainder))
        }
    }
}

@Composable
private fun Line(label: String, value: String, bold: Boolean = false) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Normal
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = weight)
        Text(value, fontWeight = weight)
    }
}
