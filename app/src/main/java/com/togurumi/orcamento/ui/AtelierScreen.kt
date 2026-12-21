package com.togurumi.orcamento.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.costing.AppSettings
import com.togurumi.orcamento.costing.CostingStore
import com.togurumi.orcamento.costing.YarnRow
import com.togurumi.orcamento.estimate.EstimateSettings
import com.togurumi.orcamento.estimate.SAMPLE_STITCHES
import com.togurumi.orcamento.estimate.StitchSample
import com.togurumi.orcamento.estimate.decimalText
import com.togurumi.orcamento.estimate.formatDuration
import com.togurumi.orcamento.pattern.StitchType
import com.togurumi.orcamento.pricing.PricingSettings
import com.togurumi.orcamento.pricing.formatReais
import com.togurumi.orcamento.pricing.parseDecimal
import com.togurumi.orcamento.ui.theme.Palette
import com.togurumi.orcamento.ui.theme.Space
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** The maker's names for each stitch, with the short forms she reads in patterns. */
internal fun stitchName(type: StitchType): String = when (type) {
    StitchType.SINGLE_CROCHET -> "Ponto baixo (pb)"
    StitchType.HALF_DOUBLE_CROCHET -> "Meio ponto alto (mpa)"
    StitchType.DOUBLE_CROCHET -> "Ponto alto (pa)"
    StitchType.TREBLE_CROCHET -> "Ponto alto duplo (pad)"
    StitchType.SLIP_STITCH -> "Ponto baixíssimo (pbx)"
    StitchType.CHAIN -> "Corrente (corr)"
}

/** A stitch type by its stored name; a name this version does not know is shown as it was stored. */
internal fun stitchName(stored: String): String = StitchType.entries.firstOrNull { it.name == stored }?.let(::stitchName) ?: stored

internal fun shortStitch(type: StitchType): String = stitchName(type).substringAfter('(').substringBefore(')')

private val dateFormat get() = SimpleDateFormat("dd/MM/yyyy", Locale.forLanguageTag("pt-BR"))

internal fun formatDate(millis: Long): String = dateFormat.format(Date(millis))

/** "21/12/2026" read strictly; null when it is not a real date. */
internal fun parseDate(text: String): Long? = runCatching {
    val f = dateFormat.apply { isLenient = false }
    val d = f.parse(text.trim())!!
    d.time.takeIf { f.format(d) == text.trim() }
}.getOrNull()

@Composable
internal fun rememberCosting(): CostingStore {
    val app = LocalContext.current.applicationContext as TogurumiApplication
    return remember { app.costing }
}

/** The three parts of the atelier: samples, yarns and the settings. */
internal enum class AtelierPane(val label: String) { SAMPLES("Amostras"), YARNS("Fios"), SETTINGS("Ajustes") }

/** A sample or yarn to open straight away, when the maker comes from a gap in a recipe. */
internal data class AtelierStart(val pane: AtelierPane, val stitch: String? = null, val yarnId: Long? = null, val editYarn: Long? = null)

/** Samples, yarns and settings, one pane at a time, chosen with chips under the back button. */
@Composable
internal fun AtelierScreen(start: AtelierStart, onBack: () -> Unit) {
    var pane by rememberSaveable { mutableStateOf(start.pane) }
    // A form open inside a pane: "sample", "yarn:<id>" (0 for a new one), or nothing.
    var form by rememberSaveable {
        mutableStateOf(
            when {
                start.pane == AtelierPane.SAMPLES && start.stitch != null -> "sample"
                start.editYarn != null -> "yarn:${start.editYarn}"
                else -> null
            },
        )
    }
    BackHandler { if (form != null) form = null else onBack() }

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = Space.m, end = Space.m, top = Space.m), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", onClick = { if (form != null) form = null else onBack() })
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                AtelierPane.entries.forEach { p ->
                    Chip(p.label, selected = pane == p, onClick = { pane = p; form = null }) {}
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            val f = form
            when {
                // "sample" opens on the stitch and yarn she came for; a later "Nova amostra" opens blank ("sample-new").
                pane == AtelierPane.SAMPLES && f == "sample" -> key(f) { SampleForm(start.stitch, start.yarnId, onDone = { form = null }) }
                pane == AtelierPane.SAMPLES && f == "sample-new" -> key(f) { SampleForm(null, null, onDone = { form = null }) }
                pane == AtelierPane.SAMPLES -> SamplesPane(onNew = { form = "sample-new" })
                pane == AtelierPane.YARNS && f != null && f.startsWith("yarn:") -> YarnForm(f.removePrefix("yarn:").toLong(), onDone = { form = null })
                pane == AtelierPane.YARNS -> YarnsPane(onOpen = { form = "yarn:$it" })
                else -> SettingsPane()
            }
        }
    }
}

// ---- Samples -----------------------------------------------------------------------------------------------------

@Composable
private fun SamplesPane(onNew: () -> Unit) {
    val costing = rememberCosting()
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val samples by costing.samples.collectAsState(initial = null)
    val yarns by costing.yarns.collectAsState(initial = emptyList())
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    val all = samples ?: return

    TonalAction("Nova amostra", onClick = onNew)
    if (all.isEmpty()) {
        EmptyState(YarnAndHook, "Novelo com agulha de crochê", "Faça $SAMPLE_STITCHES pontos, cronometre e pese: o app usa a amostra mais recente 🧶")
        return
    }
    // One card per stitch and yarn, the newest sample first; a tap shows its history.
    all.groupBy { it.stitch to it.yarnId }.forEach { (key, history) ->
        val newest = history.first()
        val yarn = yarns.firstOrNull { it.id == key.second }
        val id = "${key.first}:${key.second}"
        Paper {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Column(
                    Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = "Ver histórico") { open = if (open == id) null else id },
                    verticalArrangement = Arrangement.spacedBy(Space.xs),
                ) {
                    Text(stitchName(key.first), style = MaterialTheme.typography.titleMedium, color = Palette.choc)
                    Text(yarn?.toYarn()?.label ?: "Fio apagado", color = Palette.body)
                    Text(perStitch(newest), color = Palette.choc, fontWeight = FontWeight.SemiBold)
                    Text("${newest.stitches} pontos em ${formatDuration(newest.seconds)} · ${decimalText(newest.grams)} g", color = Palette.body)
                    Text(
                        "Em uso: amostra de ${formatDate(newest.takenAt)}" + if (history.size > 1) " · ${history.size} no histórico" else "",
                        color = Palette.body,
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
                if (open == id) {
                    StitchRow(Modifier.padding(vertical = Space.xs))
                    history.forEachIndexed { index, s ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    formatDate(s.takenAt) + if (index == 0) " · em uso" else "",
                                    color = Palette.choc,
                                    fontWeight = if (index == 0) FontWeight.Bold else FontWeight.Normal,
                                )
                                Text("${s.stitches} pontos em ${formatDuration(s.seconds)} · ${decimalText(s.grams)} g", color = Palette.body, style = MaterialTheme.typography.bodySmall)
                                if (s.notes.isNotBlank()) Text(s.notes, color = Palette.body, style = MaterialTheme.typography.bodySmall)
                            }
                            IconAction(Icons.Filled.Delete, "Apagar amostra de ${formatDate(s.takenAt)}", onClick = {
                                scope.launch { costing.deleteSample(s.id); toast("Amostra apagada 🍂") }
                            })
                        }
                    }
                }
            }
        }
    }
}

/** "6 s e 0,04 g por ponto" */
private fun perStitch(s: StitchSample): String {
    val sec = s.secondsPerStitch.setScale(1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')
    val g = s.gramsPerStitch.round(MathContext(2)).stripTrailingZeros().toPlainString().replace('.', ',')
    return "$sec s e $g g por ponto"
}

private val numbers = KeyboardOptions(keyboardType = KeyboardType.Decimal)
private val wholeNumbers = KeyboardOptions(keyboardType = KeyboardType.Number)

@Composable
private fun SampleForm(stitch: String?, yarnId: Long?, onDone: () -> Unit) {
    val costing = rememberCosting()
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val yarns by costing.yarns.collectAsState(initial = null)
    var type by rememberSaveable { mutableStateOf(stitch ?: StitchType.SINGLE_CROCHET.name) }
    var yarn by rememberSaveable { mutableStateOf(yarnId) }
    var minutes by rememberSaveable { mutableStateOf("") }
    var seconds by rememberSaveable { mutableStateOf("") }
    var grams by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var date by rememberSaveable { mutableStateOf(formatDate(System.currentTimeMillis())) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    val list = yarns ?: return
    // The only yarn is the one she means.
    if (yarn == null && list.size == 1) yarn = list.first().id

    SectionTitle("Nova amostra de $SAMPLE_STITCHES pontos")
    Text("Faça $SAMPLE_STITCHES pontos do mesmo tipo, marque o tempo e pese a amostra.", color = Palette.body)

    SectionTitle("Ponto")
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        StitchType.entries.forEach { t -> Chip(stitchName(t), selected = type == t.name, onClick = { type = t.name }) {} }
    }
    SectionTitle("Fio")
    if (list.isEmpty()) Text("Cadastre um fio na aba Fios primeiro.", color = Palette.error, fontWeight = FontWeight.Bold)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
        list.forEach { y -> Chip(y.toYarn().label, selected = yarn == y.id, onClick = { yarn = y.id }) {} }
    }

    SectionTitle("Tempo dos $SAMPLE_STITCHES pontos")
    Stopwatch { total -> minutes = (total / 60).toString(); seconds = (total % 60).toString() }
    // Side by side, or one above the other when the text is large, as on the quote.
    val minutesField = @Composable { m: Modifier ->
        TogurumiField("Minutos", minutes, { minutes = it }, m, keyboardOptions = wholeNumbers, isError = minutes.isNotBlank() && (minutes.trim().toIntOrNull() ?: -1) < 0)
    }
    val secondsField = @Composable { m: Modifier ->
        TogurumiField("Segundos", seconds, { seconds = it }, m, keyboardOptions = numbers, isError = seconds.isNotBlank() && (parseDecimal(seconds)?.signum() ?: -1) < 0)
    }
    if (largeText()) {
        minutesField(Modifier.fillMaxWidth())
        secondsField(Modifier.fillMaxWidth())
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(Space.xs)) {
            minutesField(Modifier.weight(1f))
            secondsField(Modifier.weight(1f))
        }
    }
    TogurumiField("Peso da amostra (g)", grams, { grams = it }, Modifier.fillMaxWidth(), keyboardOptions = numbers, isError = grams.isNotBlank() && (parseDecimal(grams)?.signum() ?: -1) <= 0)
    TogurumiField("Observações (opcional)", notes, { notes = it }, Modifier.fillMaxWidth(), multiline = true, minLines = 2)
    TogurumiField("Data da amostra (dd/mm/aaaa)", date, { date = it }, Modifier.fillMaxWidth(), keyboardOptions = wholeNumbers, isError = parseDate(date) == null)
    problem?.let { ErrorNote(it) }

    PrimaryAction("Salvar amostra") {
        val result = runCatching {
            val y = requireNotNull(yarn) { "Escolha o fio da amostra" }
            val m = if (minutes.isBlank()) 0 else requireNotNull(minutes.trim().toIntOrNull()?.takeIf { it >= 0 }) { "Minutos inválidos" }
            val s = if (seconds.isBlank()) BigDecimal.ZERO else requireNotNull(parseDecimal(seconds)?.takeIf { it.signum() >= 0 }) { "Segundos inválidos" }
            val g = requireNotNull(parseDecimal(grams)?.takeIf { it.signum() > 0 }) { "Informe o peso da amostra em gramas" }
            val total = BigDecimal(m).multiply(BigDecimal(60)) + s
            require(total.signum() > 0) { "Informe o tempo da amostra" }
            val day = requireNotNull(parseDate(date)) { "Data inválida: use dd/mm/aaaa" }
            require(day <= System.currentTimeMillis()) { "A data da amostra não pode ser no futuro" }
            // Today's sample keeps the time it was saved, so two samples of one day stay in order.
            val takenAt = if (formatDate(day) == formatDate(System.currentTimeMillis())) System.currentTimeMillis() else day
            StitchSample(stitch = type, yarnId = y, seconds = total, grams = g, takenAt = takenAt, notes = notes.trim())
        }
        result.fold(
            onSuccess = { sample ->
                problem = null
                scope.launch { costing.addSample(sample); toast("Amostra salva 🧶"); onDone() }
            },
            onFailure = { problem = it.message ?: "Confira os valores" },
        )
    }
}

/** A plain stopwatch: Iniciar, then Parar fills the time fields. It keeps running across rotation. */
@Composable
private fun Stopwatch(onStop: (Long) -> Unit) {
    var startedAt by rememberSaveable { mutableStateOf<Long?>(null) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    val start = startedAt
    LaunchedEffect(start) {
        while (start != null) {
            now = System.currentTimeMillis()
            delay(TICK_MS)
        }
    }
    val elapsed = if (start == null) 0L else (now - start).coerceAtLeast(0L) / 1000
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
        if (start == null) {
            TonalAction("⏱️ Iniciar cronômetro") { startedAt = System.currentTimeMillis(); now = startedAt!! }
        } else {
            PrimaryAction("Parar") { startedAt = null; onStop(((System.currentTimeMillis() - start) / 1000).coerceAtLeast(1)) }
            Text("%d:%02d".format(elapsed / 60, elapsed % 60), style = MaterialTheme.typography.titleLarge, color = Palette.choc)
        }
    }
}

private const val TICK_MS = 250L

// ---- Yarns -------------------------------------------------------------------------------------------------------

@Composable
private fun YarnsPane(onOpen: (Long) -> Unit) {
    val costing = rememberCosting()
    val yarns by costing.yarns.collectAsState(initial = null)
    val list = yarns ?: return
    TonalAction("Novo fio") { onOpen(0L) }
    if (list.isEmpty()) {
        EmptyState(YarnAndHook, "Novelo com agulha de crochê", "Cadastre seus fios com preço e peso do novelo 🧶")
        return
    }
    list.forEach { y ->
        Paper(Modifier.clickable(role = Role.Button, onClickLabel = "Editar fio") { onOpen(y.id) }) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(y.toYarn().label.ifBlank { "Sem nome" }, style = MaterialTheme.typography.titleMedium, color = Palette.choc)
                if (y.composition.isNotBlank()) Text(y.composition, color = Palette.body)
                val yarn = y.toYarn()
                val price = yarn.price
                val packGrams = yarn.packGrams
                if (price == null || packGrams == null) {
                    Text("Falta preço ou peso do novelo", color = Palette.error, fontWeight = FontWeight.Bold)
                } else {
                    Text(
                        listOfNotNull(formatReais(price), decimalText(packGrams) + " g", yarn.packMeters?.let { decimalText(it) + " m" }).joinToString(" · "),
                        color = Palette.choc,
                    )
                }
            }
        }
    }
}

@Composable
private fun YarnForm(id: Long, onDone: () -> Unit) {
    val costing = rememberCosting()
    val yarns by costing.yarns.collectAsState(initial = null)
    val samples by costing.samples.collectAsState(initial = emptyList())
    val list = yarns ?: return
    val original = if (id == 0L) YarnRow() else list.firstOrNull { it.id == id } ?: return
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    var name by rememberSaveable { mutableStateOf(original.name) }
    var composition by rememberSaveable { mutableStateOf(original.composition) }
    var colour by rememberSaveable { mutableStateOf(original.colour) }
    var price by rememberSaveable { mutableStateOf(original.price.toBigDecimalOrNull()?.let(::decimalText).orEmpty()) }
    var packGrams by rememberSaveable { mutableStateOf(original.packGrams.toBigDecimalOrNull()?.let(::decimalText).orEmpty()) }
    var packMeters by rememberSaveable { mutableStateOf(original.packMeters.toBigDecimalOrNull()?.let(::decimalText).orEmpty()) }
    var notes by rememberSaveable { mutableStateOf(original.notes) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    SectionTitle(if (id == 0L) "Novo fio" else "Editar fio")
    TogurumiField("Nome", name, { name = it }, Modifier.fillMaxWidth())
    TogurumiField("Composição (ex.: chenille, algodão)", composition, { composition = it }, Modifier.fillMaxWidth())
    TogurumiField("Cor (opcional)", colour, { colour = it }, Modifier.fillMaxWidth())
    TogurumiField("Preço do novelo (R$)", price, { price = it }, Modifier.fillMaxWidth(), keyboardOptions = numbers, isError = price.isNotBlank() && (parseDecimal(price)?.signum() ?: -1) < 0)
    TogurumiField("Peso do novelo (g)", packGrams, { packGrams = it }, Modifier.fillMaxWidth(), keyboardOptions = numbers, isError = packGrams.isNotBlank() && (parseDecimal(packGrams)?.signum() ?: -1) <= 0)
    TogurumiField("Metragem do novelo (m)", packMeters, { packMeters = it }, Modifier.fillMaxWidth(), keyboardOptions = numbers, isError = packMeters.isNotBlank() && (parseDecimal(packMeters)?.signum() ?: -1) <= 0)
    TogurumiField("Observações (opcional)", notes, { notes = it }, Modifier.fillMaxWidth(), multiline = true, minLines = 2)
    problem?.let { ErrorNote(it) }

    PrimaryAction("Salvar fio") {
        val read = runCatching {
            require(name.isNotBlank()) { "Dê um nome ao fio" }
            fun optional(text: String, what: String, positive: Boolean): String =
                if (text.isBlank()) "" else requireNotNull(parseDecimal(text)?.takeIf { if (positive) it.signum() > 0 else it.signum() >= 0 }) { "$what inválido" }.toPlainString()
            YarnRow(
                id = original.id, name = name.trim(), composition = composition.trim(), colour = colour.trim(),
                price = optional(price, "Preço", false), packGrams = optional(packGrams, "Peso", true),
                packMeters = optional(packMeters, "Metragem", true), notes = notes.trim(),
            )
        }
        read.fold(
            onSuccess = { row -> problem = null; scope.launch { costing.saveYarn(row); toast("Fio salvo 🧶"); onDone() } },
            onFailure = { problem = it.message },
        )
    }
    if (id != 0L) {
        TextButton(onClick = { confirmDelete = true }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.error)) { Text("Apagar fio") }
    }
    if (confirmDelete) {
        val count = samples.count { it.yarnId == id }
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            containerColor = Palette.card,
            titleContentColor = Palette.choc,
            textContentColor = Palette.body,
            title = { Text("Apagar fio?") },
            text = { Text(if (count == 0) "\"${original.name}\" sai da lista de fios." else "\"${original.name}\" sai da lista, com as suas $count amostras.") },
            confirmButton = {
                TextButton(
                    onClick = { confirmDelete = false; scope.launch { costing.deleteYarn(id); toast("Fio apagado 🍂"); onDone() } },
                    colors = ButtonDefaults.textButtonColors(contentColor = Palette.error),
                ) { Text("Apagar") }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Cancelar") } },
        )
    }
}

// ---- Settings ----------------------------------------------------------------------------------------------------

/** One editable default: its label, how it reads from the settings, and how a typed value goes back into them. */
private class SettingField(val label: String, val get: (AppSettings) -> BigDecimal, val set: (AppSettings, BigDecimal) -> AppSettings)

private val settingFields = listOf(
    SettingField("Valor da hora (R$)", { it.pricing.hourlyRate }) { s, v -> s.copy(pricing = s.pricing.copy(hourlyRate = v)) },
    SettingField("Taxa fixa de personalizado (R$)", { it.pricing.customFeeFixed }) { s, v -> s.copy(pricing = s.pricing.copy(customFeeFixed = v)) },
    SettingField("Percentual de personalizado (%)", { it.pricing.customFeePercent }) { s, v -> s.copy(pricing = s.pricing.copy(customFeePercent = v)) },
    SettingField("Multiplicador padrão de material", { it.pricing.defaultMaterialMultiplier }) { s, v -> s.copy(pricing = s.pricing.copy(defaultMaterialMultiplier = v)) },
    SettingField("Sinal (%)", { it.pricing.depositPercent }) { s, v -> s.copy(pricing = s.pricing.copy(depositPercent = v)) },
    SettingField("Junção crochetada (segundos por ponto)", { it.estimate.lowSewSecondsPerStitch }) { s, v -> s.copy(estimate = s.estimate.copy(lowSewSecondsPerStitch = v)) },
    SettingField("Costura (segundos por ponto)", { it.estimate.sewnSecondsPerStitch }) { s, v -> s.copy(estimate = s.estimate.copy(sewnSecondsPerStitch = v)) },
    SettingField("Enchimento e acabamento: minutos fixos", { it.estimate.finishingBaseMinutes }) { s, v -> s.copy(estimate = s.estimate.copy(finishingBaseMinutes = v)) },
    SettingField("Enchimento e acabamento: minutos por grama", { it.estimate.finishingMinutesPerGram }) { s, v -> s.copy(estimate = s.estimate.copy(finishingMinutesPerGram = v)) },
)

/** Blank, not a number, below zero, or a deposit above 100 %: marked on the field, and Salvar refuses it. */
private fun settingProblem(f: SettingField, text: String): Boolean {
    val v = parseDecimal(text) ?: return true
    return v.signum() < 0 || (f === settingFields[DEPOSIT] && v > BigDecimal(100))
}

private const val DEPOSIT = 4

@Composable
private fun SettingsPane() {
    val costing = rememberCosting()
    val saved by costing.settings.collectAsState(initial = null)
    val current = saved ?: return
    // Keyed by what is saved, so "Voltar aos padrões" refills the fields.
    androidx.compose.runtime.key(current) { SettingsFields(current, costing) }
}

@Composable
private fun SettingsFields(current: AppSettings, costing: CostingStore) {
    val scope = rememberCoroutineScope()
    val toast = LocalToast.current
    val texts = settingFields.map { f -> rememberSaveable(current) { mutableStateOf(decimalText(f.get(current))) } }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }

    Text("Os valores padrão dos orçamentos. Um orçamento aberto passa a usar o novo valor da hora, a não ser que você tenha digitado outro nele.", color = Palette.body)
    SectionTitle("Preço")
    settingFields.forEachIndexed { i, f ->
        if (i == 5) SectionTitle("Tempo", Modifier.padding(top = Space.xs))
        val text by texts[i]
        TogurumiField(f.label, text, { texts[i].value = it }, Modifier.fillMaxWidth(), keyboardOptions = numbers, isError = settingProblem(f, text))
    }
    Text("Enchimento e acabamento = minutos fixos + minutos por grama × gramas de fio da peça.", color = Palette.body, style = MaterialTheme.typography.bodySmall)
    problem?.let { ErrorNote(it) }
    PrimaryAction("Salvar ajustes") {
        val result = runCatching {
            settingFields.forEachIndexed { i, f -> require(!settingProblem(f, texts[i].value)) { "${f.label}: valor inválido" } }
            settingFields.foldIndexed(AppSettings()) { i, s, f ->
                f.set(s, requireNotNull(parseDecimal(texts[i].value)) { "${f.label}: valor inválido" })
            }.also { require(it.pricing.depositPercent <= BigDecimal(100)) { "O sinal precisa ficar entre 0% e 100%" } }
        }
        result.fold(
            onSuccess = { s -> problem = null; scope.launch { costing.saveSettings(s); toast("Ajustes salvos 🧶") } },
            // The settings' own checks say what is wrong, in Portuguese.
            onFailure = { problem = it.message ?: "Confira os valores" },
        )
    }
    TextButton(onClick = { scope.launch { costing.resetSettings(); toast("Padrões de volta 🧶") } }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.choc2)) {
        Text("Voltar aos padrões")
    }
    Text(
        "Padrões: R$ ${decimalText(PricingSettings().hourlyRate)}/h, taxa R$ ${decimalText(PricingSettings().customFeeFixed)} + " +
            "${decimalText(PricingSettings().customFeePercent)}%, material ${decimalText(PricingSettings().defaultMaterialMultiplier)}×, " +
            "sinal ${decimalText(PricingSettings().depositPercent)}%, junção ${decimalText(EstimateSettings().lowSewSecondsPerStitch)} s, " +
            "costura ${decimalText(EstimateSettings().sewnSecondsPerStitch)} s, acabamento ${decimalText(EstimateSettings().finishingBaseMinutes)} min + " +
            "${decimalText(EstimateSettings().finishingMinutesPerGram)} min/g.",
        color = Palette.body,
        style = MaterialTheme.typography.bodySmall,
    )
}

// ---- Small shared pieces -----------------------------------------------------------------------------------------

/** The main action of a screen: olive, full width. */
@Composable
internal fun PrimaryAction(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        colors = ButtonDefaults.buttonColors(containerColor = Palette.olive, contentColor = Palette.onOlive),
        interactionSource = press,
        modifier = modifier.pressScale(press),
    ) { Text(label) }
}

/** A second action: soft olive. */
@Composable
internal fun TonalAction(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val press = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        colors = ButtonDefaults.filledTonalButtonColors(containerColor = Palette.oliveSoft, contentColor = Palette.oliveDark),
        interactionSource = press,
        modifier = modifier.pressScale(press),
    ) { Text(label) }
}

/** Something to fix: red bold text on the soft pink, never colour alone. */
@Composable
internal fun ErrorNote(text: String) {
    Paper(color = Palette.errorSoft, contentColor = Palette.error, padding = Space.s) {
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}
