package com.togurumi.orcamento

import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import com.togurumi.orcamento.ui.TogurumiApp
import com.togurumi.orcamento.ui.theme.Palette
import com.togurumi.orcamento.ui.theme.TogurumiTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Cream behind the app too, so no white shows while it opens or a screen changes.
        window.setBackgroundDrawable(ColorDrawable(Palette.cream.toArgb()))
        setContent {
            TogurumiTheme {
                Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = Palette.cream) {
                    TogurumiApp()
                }
            }
        }
    }
}
