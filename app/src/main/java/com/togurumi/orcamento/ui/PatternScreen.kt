package com.togurumi.orcamento.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.togurumi.orcamento.pattern.FlagKind
import com.togurumi.orcamento.pattern.ParsedPattern
import com.togurumi.orcamento.pattern.PatternParser
import com.togurumi.orcamento.pattern.PatternPart
import com.togurumi.orcamento.pattern.PatternRound
import com.togurumi.orcamento.pattern.StitchCounts
import com.togurumi.orcamento.pattern.StitchType
import com.togurumi.orcamento.pattern.UnreadLine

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
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            label = { Text("Cole a receita") },
            minLines = 6,
            modifier = Modifier.fillMaxWidth(),
        )
        pattern?.let {
            Summary(it)
            it.parts.forEach { part -> Part(part) }
        }
    }
}

@Composable
internal fun Summary(pattern: ParsedPattern) {
    // A flagged line "R2-4" is three rounds to check.
    val toReview = pattern.roundsToReview.sumOf { it.roundCount }
    val unread = pattern.unreadLines.size
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Total da peça", style = MaterialTheme.typography.titleMedium)
            Text(describe(pattern.totals), fontWeight = FontWeight.Bold)
            Text(
                when {
                    toReview == 0 && unread == 0 -> "Tudo lido, nada para conferir"
                    else -> listOfNotNull(
                        if (toReview > 0) "$toReview ${if (toReview == 1) "volta" else "voltas"} para conferir" else null,
                        if (unread > 0) "$unread ${if (unread == 1) "linha não lida" else "linhas não lidas"}" else null,
                    ).joinToString(" e ")
                },
                color = if (toReview + unread > 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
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
    Text(if (part.repeat > 1) "$name ×${part.repeat}" else name, style = MaterialTheme.typography.titleMedium)
    val lines = (part.rounds.map { it.lineNumber to it } + part.unreadLines.map { it.lineNumber to it }).sortedBy { it.first }
    lines.forEach { (_, line) ->
        when (line) {
            is PatternRound -> Round(line, reading)
            is UnreadLine -> Text(
                "Linha ${line.lineNumber} não lida: ${line.text}",
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.Bold,
            )
        }
    }
    Text(
        "Total da parte: ${describe(part.workedTotal)}",
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun Round(round: PatternRound, reading: Boolean) {
    val flagged = round.needsReview
    val label = if (round.roundCount > 1) "Voltas ${round.first} a ${round.last}" else "Volta ${round.first}"
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { if (flagged) stateDescription = NEEDS_REVIEW },
        colors = if (flagged) {
            CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.errorContainer,
                contentColor = MaterialTheme.colorScheme.onErrorContainer,
            )
        } else {
            CardDefaults.cardColors()
        },
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(label, fontWeight = if (flagged) FontWeight.Bold else FontWeight.Normal)
                Text(round.statedTotal?.let { "total da receita: $it" } ?: "sem total na receita")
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
