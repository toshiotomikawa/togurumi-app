package com.togurumi.orcamento.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector

private enum class Destination(val label: String, val icon: ImageVector) {
    QUOTE("Orçamento", Icons.Filled.ShoppingCart),
    PATTERN("Receita", Icons.AutoMirrored.Filled.List),
    LIBRARY("Biblioteca", Icons.Filled.Face),
}

/** The screens behind a bottom bar. Each keeps its own state while another is shown. */
@Composable
fun TogurumiApp() {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val screens = rememberSaveableStateHolder()
    Scaffold(
        bottomBar = {
            NavigationBar {
                Destination.entries.forEachIndexed { index, destination ->
                    NavigationBarItem(
                        selected = index == selected,
                        onClick = { selected = index },
                        icon = { Icon(destination.icon, contentDescription = null) },
                        label = { Text(destination.label) },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.padding(padding)) {
            val destination = Destination.entries[selected]
            screens.SaveableStateProvider(destination.name) {
                when (destination) {
                    Destination.QUOTE -> QuoteScreen()
                    Destination.PATTERN -> PatternScreen()
                    Destination.LIBRARY -> LibraryScreen()
                }
            }
        }
    }
}
