package com.dicelive.app

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.dicelive.app.ui.DiceScreen
import com.dicelive.app.ui.DiceViewModel
import com.dicelive.app.ui.theme.DiceLiveTheme

class MainActivity : ComponentActivity() {

    private val viewModel: DiceViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        setContent {
            // Use dark overlay palette over the full-screen emerald/walnut 3D board
            DiceLiveTheme(darkTheme = true) {
                DiceScreen(viewModel = viewModel)
            }
        }
    }
}
