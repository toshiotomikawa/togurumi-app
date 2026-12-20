package com.togurumi.orcamento.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import com.togurumi.orcamento.pattern.FlagKind
import com.togurumi.orcamento.pattern.ParsedPattern
import com.togurumi.orcamento.pattern.PatternParser
import com.togurumi.orcamento.pattern.PatternPart
import com.togurumi.orcamento.pattern.PatternRound
import com.togurumi.orcamento.pattern.StitchCounts
import com.togurumi.orcamento.pattern.StitchType
import com.togurumi.orcamento.pattern.UnreadLine
import com.togurumi.orcamento.ui.theme.Palette
import com.togurumi.orcamento.ui.theme.Space

/** What a flagged round says to screen readers, since its colour does not reach them. */
internal const val NEEDS_REVIEW = "Conferir"

/** The maker's short names for the stitch types. */
private val shortName = mapOf(
    StitchType.SINGLE_CROCHET to "pb",
    StitchType.HALF_DOUBLE_CROCHET to "mpa",
    StitchType.DOUBLE_CROCHET to "pa",
    StitchType.TREBLE_CROCHET to "pad",
    StitchType.SLIP_STITCH to "pbx",
    StitchType.CHAIN to "corr",
)

private fun describe(counts: StitchCounts): String =
    if (counts.isEmpty()) "nenhum ponto" else counts.asMap().entries.joinToString(" · ") { (type, n) -> "$n ${shortName[type]}" }

@Composable
fun PatternScreen() {
    var text by rememberSaveable { mutableStateOf("") }
    val pattern = remember(text) { if (text.isBlank()) null else PatternParser.parse(text) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .imePadding()
            .padding(Space.m),
        verticalArrangement = Arrangement.spacedBy(Space.s),
    ) {
        TogurumiField("Cole a receita", text, { text = it }, Modifier.fillMaxWidth(), multiline = true, minLines = 6)
        if (pattern == null) {
            EmptyState(YarnAndHook, "Novelo com agulha de crochê", "Cole uma receita para ver os pontos de cada volta 🧶")
        } else {
            Summary(pattern)
            pattern.parts.forEach { part -> Part(part) }
        }
    }
}

@Composable
internal fun Summary(pattern: ParsedPattern) {
    // A flagged line "R2-4" is three rounds to check.
    val toReview = pattern.roundsToReview.sumOf { it.roundCount }
    val unread = pattern.unreadLines.size
    // Olive when all is read and right; the flagged pink when something needs checking.
    val trouble = toReview + unread > 0
    Paper(color = if (trouble) Palette.errorSoft else Palette.oliveSoft) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            SectionTitle("Total da peça")
            Text(describe(pattern.totals), fontWeight = FontWeight.Bold, color = Palette.choc)
            Text(
                when {
                    toReview == 0 && unread == 0 -> "Tudo lido, nada para conferir"
                    else -> listOfNotNull(
                        if (toReview > 0) "$toReview ${if (toReview == 1) "volta" else "voltas"} para conferir" else null,
                        if (unread > 0) "$unread ${if (unread == 1) "linha não lida" else "linhas não lidas"}" else null,
                    ).joinToString(" e ")
                },
                color = if (toReview + unread > 0) Palette.error else Palette.oliveDark,
                fontWeight = if (toReview + unread > 0) FontWeight.Bold else FontWeight.SemiBold,
            )
        }
    }
}

/**
 * One part with its rounds and unread lines in the order they were pasted.
 * [reading] shows every round's own instruction, for following the recipe; otherwise only flagged rounds show it.
 */
@Composable
internal fun Part(part: PatternPart, reading: Boolean = false) {
    val name = part.name ?: "Sem nome de parte"
    SectionTitle(if (part.repeat > 1) "$name ×${part.repeat}" else name, Modifier.padding(top = Space.xs))
    val lines = (part.rounds.map { it.lineNumber to it } + part.unreadLines.map { it.lineNumber to it }).sortedBy { it.first }
    lines.forEach { (_, line) ->
        when (line) {
            is PatternRound -> Round(line, reading)
            // A line the reader could not read: its own warm ground, apart from plain rounds and wrong counts.
            is UnreadLine -> Paper(color = Palette.noteSoft, contentColor = Palette.error, padding = Space.s) {
                Text("Linha ${line.lineNumber} não lida: ${line.text}", fontWeight = FontWeight.Bold)
            }
        }
    }
    Text(
        "Total da parte: ${describe(part.workedTotal)}",
        fontWeight = FontWeight.Bold,
        color = Palette.oliveDark,
    )
}

@Composable
private fun Round(round: PatternRound, reading: Boolean) {
    val flagged = round.needsReview
    val label = if (round.roundCount > 1) "Voltas ${round.first} a ${round.last}" else "Volta ${round.first}"
    Paper(
        modifier = Modifier.semantics { if (flagged) stateDescription = NEEDS_REVIEW },
        color = if (flagged) Palette.errorSoft else Palette.cream2,
        contentColor = if (flagged) Palette.error else Palette.choc,
        padding = Space.s,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(Space.xs)) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                itemVerticalAlignment = Alignment.CenterVertically,
            ) {
                Text(label, fontWeight = if (flagged) FontWeight.Bold else FontWeight.SemiBold)
                Text(
                    round.statedTotal?.let { "total da receita: $it" } ?: "sem total na receita",
                    color = if (flagged) Palette.error else Palette.body,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            if (reading) Text(round.text, style = MaterialTheme.typography.bodyLarge)
            // A range whose rounds differ is shown as its sum, and its first round named as such.
            val differ = round.flags.any { it.kind == FlagKind.ROUNDS_DIFFER }
            val scope = when {
                round.roundCount == 1 -> ""
                differ -> "Volta ${round.first}: "
                else -> "Cada volta: "
            }
            if (differ) Text("Total das voltas: ${describe(round.worked)}")
            Text(scope + describe(if (round.roundCount == 1) round.worked else round.workedPerRound))
            val shaping = listOfNotNull(
                round.increases.takeIf { it > 0 }?.let { "$it aum" },
                round.decreases.takeIf { it > 0 }?.let { "$it dim" },
            )
            if (shaping.isNotEmpty()) Text(scope + shaping.joinToString(" · "))
            if (flagged) {
                if (!reading) Text("Linha ${round.lineNumber}: ${round.text}", style = MaterialTheme.typography.bodySmall)
                round.flags.forEach { Text(it.detail, fontWeight = FontWeight.Bold) }
            }
        }
    }
}
