package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.ui.FotoTiangApp
import com.example.ui.MainViewModel
import com.example.ui.theme.FotoTiangTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val viewModel: MainViewModel = viewModel()
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            FotoTiangTheme(
                themeMode = uiState.settings.themeMode,
                themeAccent = uiState.settings.themeAccent,
            ) {
                FotoTiangApp(viewModel = viewModel)
            }
        }
    }
}
