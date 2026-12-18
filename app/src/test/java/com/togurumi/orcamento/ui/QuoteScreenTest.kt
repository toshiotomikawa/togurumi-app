package com.togurumi.orcamento.ui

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
class QuoteScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun `an untouched form shows no quote`() {
        compose.onAllNodesWithText("Cálculo interno").assertCountEquals(0)
    }

    @Test
    fun `removing every material row survives recreation`() {
        compose.onNodeWithText("Remover").performClick()
        compose.onAllNodesWithText("Custo (R$)").assertCountEquals(0)

        compose.activityRule.scenario.recreate()

        compose.onAllNodesWithText("Custo (R$)").assertCountEquals(0)
    }

    @Test
    fun `the draft survives activity recreation`() {
        // 4 h x 15 = 60; 10 x 3 = 30; base 90; fee 19; total 109; discount 1.50 -> 107.50 -> 108
        compose.onNodeWithText("Horas").performTextInput("4")
        compose.onNodeWithText("Custo (R$)").performTextInput("10")
        compose.onNodeWithText("Desconto (R$, opcional)").performTextInput("1,50")
        compose.onNodeWithText("R$ 108").assertExists()

        compose.activityRule.scenario.recreate()

        compose.onNodeWithText("R$ 60,00").assertExists()
        compose.onNodeWithText("R$ 30,00").assertExists()
        compose.onNodeWithText("R$ 107,50").assertExists()
        compose.onNodeWithText("R$ 108").assertExists()
        // The discount shows in the internal breakdown and for the customer.
        compose.onAllNodesWithText("− R$ 1,50").assertCountEquals(2)
    }
}
