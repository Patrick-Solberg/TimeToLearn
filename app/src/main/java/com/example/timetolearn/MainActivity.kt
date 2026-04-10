package com.example.timetolearn

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.timetolearn.ui.TimeToLearnApp
import com.example.timetolearn.ui.theme.TimeToLearnTheme
import com.example.timetolearn.viewmodel.MainViewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TimeToLearnTheme {
                val viewModel: MainViewModel = viewModel(factory = MainViewModel.factory(application))
                TimeToLearnApp(viewModel = viewModel)
            }
        }
    }
}