package com.example.timetolearn.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val colorScheme = darkColorScheme(
    primary = Sky400,
    secondary = BlueGray200,
    background = Blue950,
    surface = Blue900
)

@Composable
fun TimeToLearnTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = colorScheme,
        content = content
    )
}
