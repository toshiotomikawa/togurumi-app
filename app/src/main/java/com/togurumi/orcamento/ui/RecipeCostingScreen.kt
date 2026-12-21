package com.togurumi.orcamento.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import com.togurumi.orcamento.TogurumiApplication
import com.togurumi.orcamento.costing.ExtraRow
import com.togurumi.orcamento.costing.RecipeCosting
import com.togurumi.orcamento.estimate.Estimate
import com.togurumi.orcamento.estimate.Gap
import com.togurumi.orcamento.estimate.JoinType
import com.togurumi.orcamento.estimate.PartSetup
import com.togurumi.orcamento.estimate.decimalText
import com.togurumi.orcamento.estimate.estimate
import com.togurumi.orcamento.estimate.formatDuration
import com.togurumi.orcamento.estimate.formatGrams
import com.togurumi.orcamento.estimate.lineKey
import com.togurumi.orcamento.estimate.partKeys
import com.togurumi.orcamento.library.Recipe
import com.togurumi.orcamento.library.filterRecipes
import com.togurumi.orcamento.pattern.PatternParser
import com.togurumi.orcamento.pricing.formatReais
import com.togurumi.orcamento.pricing.parseDecimal
import com.togurumi.orcamento.ui.theme.Palette
import com.togurumi.orcamento.ui.theme.Size
import com.togurumi.orcamento.ui.theme.Space
import kotlinx.coroutines.launch
import java.math.BigDecimal

/** The library's recipes, in alphabetical order, to price one. */
@Composable
internal fun RecipePicker(onBack: () -> Unit, onPick: (Recipe) -> Unit) {
    val app = LocalContext.current.applicationContext as TogurumiApplication
    val all by remember { app.database.recipes().all() }.collectAsState(initial = null)
    var query by rememberSaveable { mutableStateOf("") }
    BackHandler(onBack = onBack)
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = Space.m, end = Space.m, top = Space.m), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", onBack)
            SectionTitle("Escolha a receita")
        }
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            val list = all ?: return@Column
            if (list.isEmpty()) {
                EmptyState(BunnyWithYarn, "Coelhinho com um novelo", "Cadastre a receita na Biblioteca para calcular por ela 🧶")
                return@Column
            }
            TogurumiField("Buscar por nome ou designer", query, { query = it }, Modifier.fillMaxWidth())
            filterRecipes(list, query, null, false).forEach { r ->
                Paper(Modifier.clickable(role = Role.Button, onClickLabel = "Calcular por esta receita") { onPick(r) }.heightIn(min = Size.touch)) {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text(r.name.ifBlank { "Sem nome" }, style = MaterialTheme.typography.titleMedium, color = Palette.choc)
                        Text(
                            if (r.pattern.isBlank()) "Sem partes e carreiras" else "${categoryEmoji(r.category)} ${r.category.ifBlank { "Sem categoria" }}",
                            color = if (r.pattern.isBlank()) Palette.error else Palette.body,
                        )
                    }
                }
            }
        }
    }
}

/** Everything that goes into one recipe's estimate, read from the database together. */
@Composable
internal fun rememberEstimate(recipe: Recipe): Pair<Estimate, RecipeCosting>? {
    val costing = rememberCosting()
    val yarns by costing.yarns.collectAsState(initial = null)
    val samples by costing.samples.collectAsState(initial = null)
    val settings by costing.settings.collectAsState(initial = null)
    val setup by remember(recipe.uid) { costing.costing(recipe.uid) }.collectAsState(initial = null)
    val broken by costing.unreadableSamples.collectAsState(initial = emptyList())
    val pattern = remember(recipe.pattern) { PatternParser.parse(recipe.pattern) }
    val y = yarns ?: return null
    val s = samples ?: return null
    val st = settings ?: return null
    val c = setup ?: return null
    val defaultYarn = c.defaultYarnId ?: y.singleOrNull()?.id
    return estimate(pattern, c.setups, defaultYarn, y.map { it.toYarn() }, s, c.extraItems, c.checkedLines, st.estimate, c.unpricedExtras, broken) to c
}

private val numbers = KeyboardOptions(keyboardType = KeyboardType.Decimal)
private val wholeNumbers = KeyboardOptions(keyboardType = KeyboardType.Number)

/**
 * One recipe set up for pricing: what is still missing, the yarn and join of each part, the extra materials, and
 * the time and grams worked out. "Usar no orçamento" is there only when nothing is missing.
 */
@Composable
internal fun RecipeCostingScreen(recipe: Recipe, onBack: () -> Unit, onUse: (Estimate) -> Unit, onAtelier: (AtelierStart) -> Unit) {
    val costing = rememberCosting()
    val scope = rememberCoroutineScope()
    val yarns by costing.yarns.collectAsState(initial = emptyList())
    val settings by costing.settings.collectAsState(initial = null)
    val pattern = remember(recipe.pattern) { PatternParser.parse(recipe.pattern) }
    val keys = remember(pattern) { partKeys(pattern.parts) }
    val result = rememberEstimate(recipe)
    BackHandler(onBack = onBack)

    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(start = Space.m, end = Space.m, top = Space.m), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.AutoMirrored.Filled.ArrowBack, "Voltar", onBack)
            SectionTitle(recipe.name.ifBlank { "Sem nome" })
        }
        val scroll = rememberScrollState()
        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(scroll).imePadding().padding(Space.m),
            verticalArrangement = Arrangement.spacedBy(Space.s),
        ) {
            val (e, c) = result ?: return@Column
            Totals(e)
            val onlyNoSew = pattern.parts.size > 1 && e.parts.all { it.join == JoinType.NO_SEW }
            if (onlyNoSew) Text("Todas as partes estão sem costura. Se alguma é costurada ou crochetada, marque abaixo.", color = Palette.choc, fontWeight = FontWeight.SemiBold)
            if (e.gaps.isNotEmpty()) Gaps(e.gaps, recipe.uid, c.setups, onAtelier)

            SectionTitle("Fio principal", Modifier.padding(top = Space.xs))
            val defaultYarn = c.defaultYarnId ?: yarns.singleOrNull()?.id
            if (yarns.isEmpty()) Text("Nenhum fio cadastrado.", color = Palette.error, fontWeight = FontWeight.Bold)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                yarns.forEach { y -> Chip(y.toYarn().label, selected = defaultYarn == y.id, onClick = { scope.launch { costing.setDefaultYarn(recipe.uid, y.id) } }) {} }
                Chip("+ Novo fio", selected = false, onClick = { onAtelier(AtelierStart(AtelierPane.YARNS, editYarn = 0L)) }) {}
            }

            SectionTitle("Partes", Modifier.padding(top = Space.xs))
            pattern.parts.forEachIndexed { i, part ->
                val key = keys[i]
                val setup = c.setups[key] ?: PartSetup()
                val pe = e.parts[i]
                Paper {
                    Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                        Text(pe.name + if (part.repeat > 1) " ×${part.repeat}" else "", style = MaterialTheme.typography.titleMedium, color = Palette.choc)
                        Text(
                            if (pe.stitchesByType.isEmpty()) "Nenhum ponto lido"
                            else pe.stitchesByType.entries.joinToString(" · ") { (t, n) -> "$n ${shortStitch(t)}" } +
                                " · ${formatDuration(pe.crochetSeconds)} · ${formatGrams(pe.grams)}",
                            color = Palette.body,
                        )
                        // With one yarn there is nothing to choose per part.
                        if (yarns.size > 1) Text("Fio", color = Palette.choc2, fontWeight = FontWeight.SemiBold)
                        if (yarns.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            Chip("Principal" + (yarns.firstOrNull { it.id == defaultYarn }?.let { " (${it.toYarn().label})" } ?: ""), selected = setup.yarnId == null, onClick = { scope.launch { costing.savePartSetup(recipe.uid, key, setup.copy(yarnId = null)) } }) {}
                            yarns.forEach { y ->
                                Chip(y.toYarn().label, selected = setup.yarnId == y.id, onClick = { scope.launch { costing.savePartSetup(recipe.uid, key, setup.copy(yarnId = y.id)) } }) {}
                            }
                        }
                        Text("Junção", color = Palette.choc2, fontWeight = FontWeight.SemiBold)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(Space.xs), verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                            JoinType.entries.forEach { j ->
                                Chip(joinName(j), selected = setup.join == j, onClick = { scope.launch { costing.savePartSetup(recipe.uid, key, setup.copy(join = j)) } }) {}
                            }
                        }
                        if (setup.join != JoinType.NO_SEW) {
                            JoinStitches(key, setup.joinStitches) { n -> scope.launch { costing.savePartSetup(recipe.uid, key, setup.copy(joinStitches = n)) } }
                            Text(
                                "Junção: ${formatDuration(pe.joinSeconds)}" + if (part.repeat > 1) " (as ${part.repeat} peças)" else "",
                                color = Palette.body,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }

            Extras(recipe.uid, c.extras, settings?.pricing?.defaultMaterialMultiplier ?: BigDecimal("3")) {
                // The new material's fields appear at the end: bring them into view.
                scope.launch {
                    // Two frames: the new fields are laid out before the end of the page is measured.
                    repeat(2) { androidx.compose.runtime.withFrameNanos { } }
                    scroll.scrollTo(scroll.maxValue)
                }
            }

            if (e.checked.isNotEmpty()) {
                SectionTitle("Linhas conferidas", Modifier.padding(top = Space.xs))
                e.checked.forEach { line ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(line, Modifier.weight(1f), color = Palette.body)
                        TextButton(onClick = { scope.launch { costing.setLineChecked(recipe.uid, lineKey(line), false) } }, colors = ButtonDefaults.textButtonColors(contentColor = Palette.choc2)) {
                            Text("Desfazer")
                        }
                    }
                }
            }
        }
        // The total and the button stay in reach however far the setup scrolls, under a hairline so cards do not end flush.
        result?.first?.let { e ->
            HorizontalDivider(color = Palette.line)
            Spacer(Modifier.height(Space.xs))
            UseBar(e, onUse)
        }
    }
}

@Composable
private fun UseBar(e: Estimate, onUse: (Estimate) -> Unit) {
    // Inset like every screen edge; with large text the button goes under the totals so no word breaks.
    Paper(Modifier.padding(start = Space.m, end = Space.m, bottom = Space.m), color = if (e.complete) Palette.oliveSoft else Palette.cream2, padding = Space.s) {
        if (!e.complete) {
            Text(
                "Falta conferir ${e.gaps.size} ${if (e.gaps.size == 1) "item" else "itens"} para usar no orçamento",
                color = Palette.error,
                fontWeight = FontWeight.Bold,
            )
        } else if (largeText()) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                Text(formatDuration(e.totalSeconds) + " · " + formatGrams(e.shownGrams), color = Palette.oliveDark, fontWeight = FontWeight.Bold)
                PrimaryAction("Usar no orçamento", Modifier.fillMaxWidth()) { onUse(e) }
            }
        } else {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Space.s)) {
                Column(Modifier.weight(1f)) {
                    Text(formatDuration(e.totalSeconds), color = Palette.oliveDark, fontWeight = FontWeight.Bold)
                    Text(formatGrams(e.shownGrams) + " de fio", color = Palette.oliveDark)
                }
                PrimaryAction("Usar no orçamento") { onUse(e) }
            }
        }
    }
}

internal fun joinName(j: JoinType) = when (j) {
    JoinType.NO_SEW -> "Sem costura"
    JoinType.LOW_SEW -> "Crochetada"
    JoinType.SEWN -> "Costurada"
}

@Composable
private fun JoinStitches(partKey: String, saved: Int, onChange: (Int) -> Unit) {
    // Read from the database once; after that the field shows what she types, so a save landing never moves the text.
    var text by rememberSaveable(partKey) { mutableStateOf(if (saved == 0) "" else saved.toString()) }
    TogurumiField(
        "Pontos para juntar cada peça",
        text,
        { typed ->
            text = typed
            // Blank or not a whole number saves 0, so the join is a gap until she types it right; the old value never stays.
            onChange(typed.trim().toIntOrNull()?.takeIf { it > 0 } ?: 0)
        },
        Modifier.fillMaxWidth(),
        keyboardOptions = wholeNumbers,
        isError = text.trim().toIntOrNull()?.takeIf { it > 0 } == null,
    )
}

/** Time and grams on top, then the button that fills the quote. */
@Composable
private fun Totals(e: Estimate) {
    Paper(color = if (e.complete) Palette.oliveSoft else Palette.errorSoft) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            if (e.complete) {
                Text("Tempo total: ${formatDuration(e.totalSeconds)}", style = MaterialTheme.typography.titleMedium, color = Palette.oliveDark)
            } else {
                Text(
                    "Falta conferir ${e.gaps.size} ${if (e.gaps.size == 1) "item" else "itens"}",
                    style = MaterialTheme.typography.titleMedium,
                    color = Palette.error,
                )
                Text("Por enquanto, o tempo e o fio contam só o que já foi lido.", color = Palette.error, fontWeight = FontWeight.SemiBold)
            }
            TotalLine("Crochê", formatDuration(e.crochetSeconds))
            if (e.lowSewSeconds.signum() > 0) TotalLine("Junções crochetadas", formatDuration(e.lowSewSeconds))
            if (e.sewnSeconds.signum() > 0) TotalLine("Costuras", formatDuration(e.sewnSeconds))
            TotalLine("Enchimento e acabamento", formatDuration(e.finishingSeconds))
            e.yarns.forEach { u ->
                TotalLine(
                    "${u.yarn.label}: ${formatGrams(u.grams)}" + (u.meters?.let { " · ${decimalText(it.setScale(1, java.math.RoundingMode.HALF_UP))} m" } ?: ""),
                    u.cost?.let(::formatReais) ?: "sem preço",
                )
            }
            e.extras.forEach { x -> TotalLine(x.name, formatReais(x.cost)) }
        }
    }
}

@Composable
private fun TotalLine(label: String, value: String) {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, color = Palette.body)
        Text(value, color = Palette.choc, fontWeight = FontWeight.SemiBold)
    }
}

/** Each gap with what fixes it. */
@Composable
private fun Gaps(gaps: List<Gap>, uid: String, setups: Map<String, PartSetup>, onAtelier: (AtelierStart) -> Unit) {
    val costing = rememberCosting()
    val scope = rememberCoroutineScope()
    val unread = gaps.filterIsInstance<Gap.UnreadLine>()
    if (unread.size > 1) {
        // Notes like "Encha bem a cabeça." are common: one tap marks them all once she has read them.
        Text("${unread.size} linhas não foram lidas. Leia cada uma abaixo.", color = Palette.choc, fontWeight = FontWeight.SemiBold)
        TonalAction("Todas são só instrução") { scope.launch { unread.forEach { costing.setLineChecked(uid, lineKey(it.text), true) } } }
    }
    gaps.forEach { gap ->
        Paper(color = Palette.noteSoft, contentColor = Palette.choc, padding = Space.s) {
            Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                when (gap) {
                    is Gap.UnreadLine -> {
                        Text("Linha ${gap.lineNumber} não foi lida", color = Palette.error, fontWeight = FontWeight.Bold)
                        Text(gap.text, color = Palette.choc)
                        Text("Se ela tem pontos, corrija a receita na Biblioteca. Se não tem, marque aqui.", color = Palette.body, style = MaterialTheme.typography.bodySmall)
                        TonalAction("É só instrução, sem pontos") { scope.launch { costing.setLineChecked(uid, lineKey(gap.text), true) } }
                    }
                    is Gap.RoundToCheck -> {
                        Text("Linha ${gap.lineNumber}: conferir", color = Palette.error, fontWeight = FontWeight.Bold)
                        Text(gap.text, color = Palette.choc)
                        gap.reasons.forEach { Text(it, color = Palette.body, style = MaterialTheme.typography.bodySmall) }
                        TonalAction("Conferi, está certa") { scope.launch { costing.setLineChecked(uid, lineKey(gap.text), true) } }
                    }
                    is Gap.NoSample -> {
                        Text("Falta amostra de ${shortStitch(gap.stitch)} em ${gap.yarn.label}", color = Palette.error, fontWeight = FontWeight.Bold)
                        Text("${gap.part}: ${gap.stitches} ${shortStitch(gap.stitch)} sem tempo.", color = Palette.choc)
                        TonalAction("Fazer amostra") { onAtelier(AtelierStart(AtelierPane.SAMPLES, gap.stitch.name, gap.yarn.id)) }
                    }
                    is Gap.NoPrice -> {
                        Text("Falta preço ou peso de ${gap.yarn.label}", color = Palette.error, fontWeight = FontWeight.Bold)
                        TonalAction("Completar o fio") { onAtelier(AtelierStart(AtelierPane.YARNS, editYarn = gap.yarn.id)) }
                    }
                    is Gap.NoYarn -> {
                        Text("Escolha o fio principal", color = Palette.error, fontWeight = FontWeight.Bold)
                        Text("Sem fio: ${gap.parts.joinToString(", ")}. Escolha logo abaixo; cada parte pode ter o seu.", color = Palette.body, style = MaterialTheme.typography.bodySmall)
                    }
                    is Gap.NoJoinStitches -> {
                        Text("${gap.part}: faltam os pontos da junção (${joinName(gap.join)})", color = Palette.error, fontWeight = FontWeight.Bold)
                        Text("Digite quantos pontos a junção tem, na parte abaixo. Se a parte não é presa assim, marque sem costura.", color = Palette.body, style = MaterialTheme.typography.bodySmall)
                        TonalAction("Sem costura nesta parte") {
                            scope.launch { costing.savePartSetup(uid, gap.key, (setups[gap.key] ?: PartSetup()).copy(join = JoinType.NO_SEW)) }
                        }
                    }
                    is Gap.UnreadableSample -> {
                        Text("A amostra mais recente de ${shortStitch(gap.stitch)} em ${gap.yarn.label} não pôde ser lida", color = Palette.error, fontWeight = FontWeight.Bold)
                        Text("A amostra anterior não é usada no lugar dela. Registre de novo.", color = Palette.body, style = MaterialTheme.typography.bodySmall)
                        TonalAction("Fazer amostra") { onAtelier(AtelierStart(AtelierPane.SAMPLES, gap.stitch.name, gap.yarn.id)) }
                    }
                    is Gap.NoExtraCost -> {
                        Text("Falta ou está errado o custo de: ${gap.names.joinToString(", ")}", color = Palette.error, fontWeight = FontWeight.Bold)
                        Text("Confira quantidade, custo unitário e multiplicador (sem números negativos) em Outros materiais, ou remova o item.", color = Palette.body, style = MaterialTheme.typography.bodySmall)
                    }
                    Gap.NoStitches -> {
                        Text("Esta receita não tem carreiras", color = Palette.error, fontWeight = FontWeight.Bold)
                        Text("Cole as partes e carreiras na receita, na Biblioteca.", color = Palette.body)
                    }
                }
            }
        }
    }
}

/** One extra material, as typed: kept as text so a half-typed number is never lost. */
private class ExtraDraft(val id: Long, name: String, quantity: String, unitCost: String, multiplier: String, notes: String) {
    var notes by mutableStateOf(notes)
    var name by mutableStateOf(name)
    var quantity by mutableStateOf(quantity)
    var unitCost by mutableStateOf(unitCost)
    var multiplier by mutableStateOf(multiplier)
}

/** Keeps what she typed across rotation and process death: six texts per material, the id first. */
private val draftsSaver = listSaver<SnapshotStateList<ExtraDraft>, String>(
    save = { list -> list.flatMap { listOf(it.id.toString(), it.name, it.quantity, it.unitCost, it.multiplier, it.notes) } },
    restore = { saved -> saved.chunked(6) { ExtraDraft(it[0].toLong(), it[1], it[2], it[3], it[4], it[5]) }.toMutableStateList() },
)

/** Blank, not a number, or below zero: the same rule the estimate uses, so a red field is always the reason for the gap. */
private fun badAmount(text: String): Boolean = parseDecimal(text)?.let { it.signum() < 0 } ?: true

/** Stuffing, eyes, a key ring: each with its quantity, unit cost and own multiplier. Saved as she types. */
@Composable
private fun Extras(uid: String, saved: List<ExtraRow>, defaultMultiplier: BigDecimal, onAdded: () -> Unit) {
    val costing = rememberCosting()
    val scope = rememberCoroutineScope()
    val drafts = rememberSaveable(uid, saver = draftsSaver) { mutableStateListOf() }
    // Read from the database once; after that, and after rotation, the fields show what she typed.
    var loaded by rememberSaveable(uid) { mutableStateOf(false) }
    LaunchedEffect(saved) {
        if (!loaded) {
            fun shown(t: String) = t.toBigDecimalOrNull()?.let(::decimalText) ?: t
            drafts.addAll(saved.map { ExtraDraft(it.id, it.name, shown(it.quantity), shown(it.unitCost), shown(it.multiplier), it.notes) })
            loaded = true
        }
    }

    // Every keystroke is saved as typed; a blank or wrong number makes the item a gap, never a free material.
    // The position is looked up when saving, so a row removed above never leaves a stale one.
    fun save(d: ExtraDraft) {
        fun stored(t: String) = parseDecimal(t)?.toPlainString() ?: t.trim()
        val position = drafts.indexOf(d).coerceAtLeast(0)
        scope.launch {
            costing.saveExtra(ExtraRow(d.id, uid, position, d.name.trim(), stored(d.quantity), stored(d.unitCost), stored(d.multiplier), d.notes.trim()))
        }
    }

    SectionTitle("Outros materiais", Modifier.padding(top = Space.xs))
    Text("Enchimento, olhos, chaveiro, embalagem: o que não é fio.", color = Palette.body)
    drafts.forEach { d ->
        key(d.id) {
            Paper {
                Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        TogurumiField("Material", d.name, { d.name = it; save(d) }, Modifier.weight(1f))
                        IconAction(Icons.Filled.Delete, "Remover ${d.name.ifBlank { "material" }}", onClick = {
                            drafts.remove(d)
                            scope.launch { costing.deleteExtra(d.id) }
                        })
                    }
                    TogurumiField("Quantidade", d.quantity, { d.quantity = it; save(d) }, Modifier.fillMaxWidth(), keyboardOptions = numbers, isError = badAmount(d.quantity))
                    TogurumiField("Custo unitário (R$)", d.unitCost, { d.unitCost = it; save(d) }, Modifier.fillMaxWidth(), keyboardOptions = numbers, isError = badAmount(d.unitCost))
                    TogurumiField("Multiplicador", d.multiplier, { d.multiplier = it; save(d) }, Modifier.fillMaxWidth(), keyboardOptions = numbers, isError = badAmount(d.multiplier))
                    TogurumiField("Observações (opcional)", d.notes, { d.notes = it; save(d) }, Modifier.fillMaxWidth())
                }
            }
        }
    }
    TonalAction("Adicionar material") {
        scope.launch {
            val position = drafts.size
            val id = costing.saveExtra(ExtraRow(0, uid, position, "", "1", "", defaultMultiplier.toPlainString()))
            drafts.add(ExtraDraft(id, "", "1", "", decimalText(defaultMultiplier), ""))
            onAdded()
        }
    }
}
