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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.platform.LocalContext
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.estimate.Estimate
import com.togurumi.orcamento.estimate.Filled
import com.togurumi.orcamento.estimate.Source
import com.togurumi.orcamento.estimate.decimalText
import com.togurumi.orcamento.estimate.formatDuration
import com.togurumi.orcamento.estimate.formatGrams
import com.togurumi.orcamento.estimate.quoteFill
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

/**
 * One material line. [name] and the calc fields are set when a recipe filled the line, so the screen can say
 * whether each number was calculated or typed over.
 */
private data class MaterialRow(
    val cost: String = "",
    val multiplier: String,
    val name: String? = null,
    val calcCost: String? = null,
    val calcMultiplier: String? = null,
)

private val numberKeyboard = KeyboardOptions(keyboardType = KeyboardType.Decimal)

/**
 * Keeps the material rows across rotation and activity recreation, as the row count, then five texts per row.
 * The count comes first because an empty saved list is restored as absent, which would bring the default row back.
 */
private val rowsSaver = listSaver<SnapshotStateList<MaterialRow>, String?>(
    save = { rows -> listOf<String?>(rows.size.toString()) + rows.flatMap { listOf(it.cost, it.multiplier, it.name, it.calcCost, it.calcMultiplier) } },
    restore = { saved ->
        saved.drop(1).chunked(5) { MaterialRow(it[0]!!, it[1]!!, it[2], it[3], it[4]) }.take(saved[0]!!.toInt()).toMutableStateList()
    },
)

/** Where the quote tab is: the quote itself, choosing a recipe, one recipe's setup, or the atelier. */
private enum class QuoteLevel(val depth: Int) { MAIN(0), PICK(1), SETUP(2), ATELIER(3) }

@Composable
fun QuoteScreen(settings: PricingSettings? = null) {
    val costing = rememberCosting()
    val app = LocalContext.current.applicationContext as TogurumiApplication
    val saved by costing.settings.collectAsState(initial = null)
    // A settings argument wins; otherwise the maker's saved settings, and the defaults until they load.
    val effective = settings ?: saved?.pricing ?: PricingSettings()
    val defaultMultiplier = decimalText(effective.defaultMaterialMultiplier)
    var hours by rememberSaveable { mutableStateOf("") }
    var hoursCalc by rememberSaveable { mutableStateOf<String?>(null) }
    var rate by rememberSaveable { mutableStateOf(decimalText(effective.hourlyRate)) }
    var rateTyped by rememberSaveable { mutableStateOf(false) }
    var discount by rememberSaveable { mutableStateOf("") }
    val rows = rememberSaveable(saver = rowsSaver) { mutableStateListOf(MaterialRow(multiplier = defaultMultiplier)) }
    // The recipe the numbers came from, by uid, with its name to show.
    var appliedUid by rememberSaveable { mutableStateOf<String?>(null) }
    var appliedName by rememberSaveable { mutableStateOf<String?>(null) }
    var appliedSummary by rememberSaveable { mutableStateOf<String?>(null) }
    var appliedTime by rememberSaveable { mutableStateOf<String?>(null) }
    var level by rememberSaveable { mutableStateOf(QuoteLevel.MAIN) }
    var setupUid by rememberSaveable { mutableStateOf<String?>(null) }
    var atelier by rememberSaveable { mutableStateOf(listOf<String?>(AtelierPane.SAMPLES.name, null, null, null)) }
    var atelierReturn by rememberSaveable { mutableStateOf(QuoteLevel.MAIN) }
    val toast = LocalToast.current
    val motion = LocalMotion.current

    // Saved settings arrive a moment after the screen opens: they replace the defaults the maker has not touched.
    LaunchedEffect(effective.hourlyRate) { if (!rateTyped) rate = decimalText(effective.hourlyRate) }
    LaunchedEffect(defaultMultiplier) {
        rows.forEachIndexed { i, r -> if (r.name == null && r.cost.isBlank()) rows[i] = r.copy(multiplier = defaultMultiplier) }
    }

    fun openAtelier(start: AtelierStart) {
        atelier = listOf(start.pane.name, start.stitch, start.yarnId?.toString(), start.editYarn?.toString())
        atelierReturn = level
        level = QuoteLevel.ATELIER
    }

    fun apply(uid: String, name: String, e: Estimate) {
        val fill = quoteFill(e, effective.defaultMaterialMultiplier) ?: return
        hours = fill.hours
        hoursCalc = fill.hours
        // Lines she typed by hand stay; the lines of an earlier recipe are replaced.
        val typed = rows.filter { it.name == null && it.cost.isNotBlank() }
        rows.clear()
        rows.addAll(fill.materials.map { MaterialRow(it.cost, it.multiplier, it.name, it.cost, it.multiplier) })
        rows.addAll(typed)
        appliedUid = uid
        appliedName = name
        appliedSummary = "${formatDuration(e.totalSeconds)} · ${formatGrams(e.shownGrams)} de fio"
        appliedTime = formatDuration(e.totalSeconds)
        level = QuoteLevel.MAIN
        toast("Orçamento preenchido pela receita 🧶")
    }

    val recipes by remember { app.database.recipes().all() }.collectAsState(initial = emptyList())
    val setupRecipe = recipes.firstOrNull { it.uid == setupUid }

    Swap(
        target = level,
        key = { it },
        label = "quote-level",
        transition = {
            val forward = targetState.depth > initialState.depth
            val from = { width: Int -> if (forward) width / 8 else -width / 8 }
            (fadeIn(motion.standard()) + slideInHorizontally(motion.standard(), from)) togetherWith
                (fadeOut(motion.quick()) + slideOutHorizontally(motion.quick()) { -from(it) })
        },
    ) { shown, _ ->
        when (shown) {
            QuoteLevel.PICK -> RecipePicker(onBack = { level = QuoteLevel.MAIN }, onPick = { setupUid = it.uid; level = QuoteLevel.SETUP })
            QuoteLevel.SETUP -> if (setupRecipe == null) {
                RecipePicker(onBack = { level = QuoteLevel.MAIN }, onPick = { setupUid = it.uid })
            } else {
                RecipeCostingScreen(
                    setupRecipe,
                    onBack = { level = if (appliedUid == setupRecipe.uid) QuoteLevel.MAIN else QuoteLevel.PICK },
                    onUse = { e -> apply(setupRecipe.uid, setupRecipe.name, e) },
                    onAtelier = ::openAtelier,
                )
            }
            QuoteLevel.ATELIER -> AtelierScreen(
                AtelierStart(AtelierPane.valueOf(atelier[0]!!), atelier[1], atelier[2]?.toLong(), atelier[3]?.toLong()),
                onBack = { level = atelierReturn },
            )
            QuoteLevel.MAIN -> QuoteForm(
                hours = Filled(hours, hoursCalc),
                onHours = { hours = it },
                rate = rate,
                onRate = { rate = it; rateTyped = true },
                discount = discount,
                onDiscount = { discount = it },
                rows = rows,
                defaultMultiplier = defaultMultiplier,
                settings = effective,
                applied = appliedName?.let { it to appliedSummary.orEmpty() },
                recipeTime = appliedTime,
                onPickRecipe = { level = QuoteLevel.PICK },
                onOpenApplied = { setupUid = appliedUid; level = QuoteLevel.SETUP },
                onClearApplied = {
                    appliedUid = null; appliedName = null; appliedSummary = null; appliedTime = null
                    if (hoursCalc != null && Filled(hours, hoursCalc).source == Source.CALCULATED) hours = ""
                    hoursCalc = null
                    rows.removeAll { it.name != null && it.calcCost != null && Filled(it.cost, it.calcCost).source == Source.CALCULATED }
                    rows.replaceAll { it.copy(name = null, calcCost = null, calcMultiplier = null) }
                    if (rows.isEmpty()) rows.add(MaterialRow(multiplier = defaultMultiplier))
                },
                onAtelier = { openAtelier(AtelierStart(AtelierPane.SAMPLES)) },
            )
        }
    }
}

@Composable
private fun QuoteForm(
    hours: Filled,
    onHours: (String) -> Unit,
    rate: String,
    onRate: (String) -> Unit,
    discount: String,
    onDiscount: (String) -> Unit,
    rows: SnapshotStateList<MaterialRow>,
    defaultMultiplier: String,
    settings: PricingSettings,
    applied: kotlin.Pair<String, String>?,
    recipeTime: String?,
    onPickRecipe: () -> Unit,
    onOpenApplied: () -> Unit,
    onClearApplied: () -> Unit,
    onAtelier: () -> Unit,
) {
    val started = hours.text.isNotBlank() || rows.any { it.cost.isNotBlank() }
    val motion = LocalMotion.current

    val quote: Result<Quote> = runCatching {
        val items = rows.map {
            MaterialItem(
                cost = if (it.cost.isBlank()) BigDecimal.ZERO else requireNotNull(parseDecimal(it.cost)) { "Custo inválido" },
                multiplier = requireNotNull(parseDecimal(it.multiplier)) { "Multiplicador inválido" },
            )
        }
        calculateQuote(
            hours = requireNotNull(parseDecimal(hours.text.ifBlank { "0" })) { "Horas inválidas" },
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
        // Pricing from a recipe, and the atelier where samples, yarns and settings live.
        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            TonalAction(if (applied == null) "🧶 Calcular pela receita" else "Trocar receita", onClick = onPickRecipe)
            TonalAction("⚙️ Amostras, fios e ajustes", onClick = onAtelier)
        }
        if (applied != null) {
            Paper(color = Palette.oliveSoft, contentColor = Palette.oliveDark, padding = Space.s) {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Text("Receita: ${applied.first}", fontWeight = FontWeight.Bold)
                    Text(applied.second)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
                        TextButton(onClick = onOpenApplied, colors = ButtonDefaults.textButtonColors(contentColor = Palette.oliveDark)) { Text("Ver detalhes") }
                        TextButton(onClick = onClearApplied, colors = ButtonDefaults.textButtonColors(contentColor = Palette.choc2)) { Text("Tirar a receita") }
                    }
                }
            }
        }

        Pair(stacked) { first ->
            NumberField("Horas", hours.text, onHours, first)
            NumberField("Valor da hora (R$)", rate, onRate, first)
        }
        if (applied != null) SourceNote("Horas", hours, ending = "as", extra = recipeTime?.let { "receita: $it" }, onRestore = onHours)

        SectionTitle("Materiais", Modifier.padding(top = Space.xs))
        rows.forEachIndexed { index, row ->
            Column {
                // Each material is named, with its own Remover beside the name.
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(row.name ?: "Material ${index + 1}", color = Palette.body, modifier = Modifier.weight(1f))
                    TextButton(
                        onClick = { rows.removeAt(index) },
                        colors = ButtonDefaults.textButtonColors(contentColor = Palette.choc2),
                    ) { Text("Remover") }
                }
                Pair(stacked) { field ->
                    NumberField("Custo (R$)", row.cost, { rows[index] = row.copy(cost = it) }, field)
                    NumberField("Multiplicador", row.multiplier, { rows[index] = row.copy(multiplier = it) }, field)
                }
                if (applied != null) {
                    val cost = Filled(row.cost, row.calcCost)
                    val multiplier = Filled(row.multiplier, row.calcMultiplier)
                    if (cost.source == Source.OVERRIDDEN || multiplier.source == Source.OVERRIDDEN) {
                        // One note per field, so the one still calculated keeps saying so.
                        SourceNote("Custo", cost) { rows[index] = rows[index].copy(cost = it) }
                        SourceNote("Multiplicador", multiplier) { rows[index] = rows[index].copy(multiplier = it) }
                    } else {
                        SourceNote("Custo e multiplicador", cost, ending = "os") {}
                    }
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

        NumberField("Desconto (R$, opcional)", discount, onDiscount, Modifier.fillMaxWidth())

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

/**
 * [ending] agrees with [what]: "o" (custo), "as" (horas), "os" (custo e multiplicador).
 * Under a number, once a recipe was used: "Calculado pela receita" while it is the recipe's, or "digitado por você"
 * with the recipe's value and a button to put it back. Nothing is shown before a recipe is used, so a quote typed by
 * hand looks as before.
 */
@Composable
private fun SourceNote(what: String, field: Filled, ending: String = "o", extra: String? = null, onRestore: (String) -> Unit) {
    when (field.source) {
        Source.CALCULATED -> Text(
            "🧶 $what: calculad$ending pela receita" + (extra?.let { " ($it)" } ?: ""),
            color = Palette.oliveDark,
            style = MaterialTheme.typography.bodySmall,
        )
        Source.OVERRIDDEN -> FlowRow(verticalArrangement = Arrangement.Center, itemVerticalAlignment = Alignment.CenterVertically) {
            Text("✏️ $what: digitad$ending por você (a receita deu ${field.calculated})", color = Palette.choc, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
            TextButton(onClick = { onRestore(field.calculated!!) }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.oliveDark)) {
                Text("Usar ${field.calculated}")
            }
        }
        Source.TYPED -> Text("✏️ $what: digitad$ending por você", color = Palette.choc, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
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
