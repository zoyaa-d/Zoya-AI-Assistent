package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import com.example.ui.theme.ZoyaTheme
import com.example.zoya.ui.ZoyaViewModel
import com.example.zoya.ui.screens.ZoyaHomeScreen

class MainActivity : ComponentActivity() {

    private val viewModel: ZoyaViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            ZoyaTheme {
                ZoyaHomeScreen(viewModel = viewModel)
            }
        }
    }
}
