package com.togurumi.orcamento.ui

import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import com.togurumi.orcamento.ui.theme.LocalMotion
import com.togurumi.orcamento.ui.theme.Palette
import com.togurumi.orcamento.ui.theme.Space
import com.togurumi.orcamento.ui.theme.navLabelStyle
import kotlinx.coroutines.launch

private enum class Destination(val label: String, val icon: ImageVector) {
    QUOTE("Orçamento", TagIcon),
    PATTERN("Receita", YarnIcon),
    LIBRARY("Biblioteca", BunnyIcon),
}

/** The screens behind a bottom bar. Each keeps its own state while another is shown. */
@Composable
fun TogurumiApp() {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val screens = rememberSaveableStateHolder()
    val motion = LocalMotion.current
    val toasts = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val toast: (String) -> Unit = remember {
        { message ->
            scope.launch {
                toasts.currentSnackbarData?.dismiss()
                toasts.showSnackbar(message)
            }
        }
    }
    CompositionLocalProvider(LocalToast provides toast) {
        Scaffold(
            containerColor = Palette.cream,
            bottomBar = {
                NavigationBar(containerColor = Palette.card) {
                    Destination.entries.forEachIndexed { index, destination ->
                        NavigationBarItem(
                            selected = index == selected,
                            onClick = { selected = index },
                            // decorative: the label under it names the screen.
                            icon = { Icon(destination.icon, contentDescription = null) },
                            label = { Text(destination.label, style = navLabelStyle(LocalDensity.current.fontScale), maxLines = 1, softWrap = false) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = Palette.oliveDark,
                                selectedTextColor = Palette.oliveDark,
                                indicatorColor = Palette.oliveSoft,
                                unselectedIconColor = Palette.body,
                                unselectedTextColor = Palette.body,
                            ),
                        )
                    }
                }
            },
        ) { padding ->
            Box(Modifier.padding(padding).fillMaxSize()) {
                Swap(
                    target = Destination.entries[selected],
                    key = { it },
                    label = "screen",
                    transition = {
                        (fadeIn(motion.standard()) + scaleIn(motion.standard(), initialScale = motion.enterScale)) togetherWith
                            fadeOut(motion.quick())
                    },
                ) { destination, _ ->
                    screens.SaveableStateProvider(destination.name) {
                        when (destination) {
                            Destination.QUOTE -> QuoteScreen()
                            Destination.PATTERN -> PatternScreen()
                            Destination.LIBRARY -> LibraryScreen()
                        }
                    }
                }
                SnackbarHost(toasts, Modifier.align(Alignment.BottomCenter).padding(Space.m)) { ToastPill(it.visuals.message) }
            }
        }
    }
}
