package com.togurumi.orcamento.ui

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.togurumi.orcamento.MainActivity
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class PatternScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val flagged = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, NEEDS_REVIEW)

    private fun paste(pattern: String) {
        compose.onNodeWithText("Receita").performClick()
        compose.onNodeWithText("Cole a receita").performTextInput(pattern)
    }

    @Test
    fun `a clean pattern shows counts and totals with nothing to check`() {
        paste("Head\nR1: 6 sc in MR (6)\nR2: inc around (12)\nArm x2\nR1: 5 sc in MR (5)")

        compose.onNodeWithText("Tudo lido, nada para conferir").assertExists()
        compose.onNodeWithText("Volta 2").assertExists()
        compose.onNodeWithText("12 pb").assertExists()
        compose.onNodeWithText("total da receita: 12").assertExists()
        compose.onNodeWithText("Total da parte: 18 pb").assertExists()
        compose.onNodeWithText("Arm ×2").assertExists()
        compose.onNodeWithText("Total da parte: 10 pb").assertExists()
        compose.onNodeWithText("28 pb").assertExists()
        compose.onAllNodes(flagged).assertCountEquals(0)
    }

    @Test
    fun `a flagged round stands out with its line and the reason`() {
        paste("R1: 6 sc in MR (6)\nR2: inc around (10)")

        compose.onAllNodes(flagged).assertCountEquals(1)
        compose.onNodeWithText("1 volta para conferir").assertExists()
        compose.onNodeWithText("Linha 2: R2: inc around (10)").assertExists()
        compose.onNodeWithText("A volta produz 12 pontos, mas o total indicado é 10").assertExists()
    }

    @Test
    fun `an unread line is shown with its number`() {
        paste("R1: 6 sc in MR (6)\nuse a soft yarn here\nR2: inc around (12)")

        compose.onNodeWithText("1 linha não lida").assertExists()
        compose.onNodeWithText("Linha 2 não lida: use a soft yarn here").assertExists()
    }

    @Test
    fun `each screen keeps what was typed when switching`() {
        compose.onNodeWithText("Horas").performTextInput("4")
        paste("R1: 6 sc in MR (6)")

        compose.onNodeWithText("Orçamento").performClick()
        compose.onNodeWithText("4").assertExists()
        compose.onAllNodesWithText("Cole a receita").assertCountEquals(0)

        compose.onNodeWithText("Receita").performClick()
        compose.onNodeWithText("R1: 6 sc in MR (6)").assertExists()
    }

    @Test
    fun `the pasted pattern survives rotation`() {
        paste("R1: 6 sc in MR (6)\nR2: inc around (10)")

        compose.activityRule.scenario.recreate()

        compose.onNodeWithText("R1: 6 sc in MR (6)\nR2: inc around (10)").assertExists()
        compose.onAllNodes(flagged).assertCountEquals(1)
    }

    @Test
    fun `S1 a range whose rounds differ shows its sum, not one round as each`() {
        paste("Arm x2\nR1: 6 sc (6)\nR2-3: inc around (24)")

        compose.onAllNodesWithText("Cada volta: 12 pb").assertCountEquals(0)
        compose.onNodeWithText("Total das voltas: 36 pb").assertExists()
        compose.onNodeWithText("Volta 2: 12 pb").assertExists()
    }

    @Test
    fun `S2 a flagged range counts every round in it`() {
        paste("R1: 6 sc in MR (6)\nR2-4: inc around")

        compose.onNodeWithText("3 voltas para conferir").assertExists()
    }

    @Test
    fun `S3 increases and decreases are shown apart from worked stitches`() {
        paste("R1: 6 sc in MR (6)\nR2: inc around (12)\nR3: dec around (6)")

        compose.onNodeWithText("6 aum").assertExists()
        compose.onNodeWithText("6 dim").assertExists()
        compose.onNodeWithText("total da receita: 12").assertExists()
    }
}
