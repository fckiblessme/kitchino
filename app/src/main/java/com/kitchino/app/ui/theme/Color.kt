package com.kitchino.app.ui.theme

import androidx.compose.ui.graphics.Color

// Совместимые имена для экранов: значения всегда берутся из текущей темы.
val LightGreen: Color
    @androidx.compose.runtime.Composable get() = androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer
val LightOrange: Color
    @androidx.compose.runtime.Composable get() = androidx.compose.material3.MaterialTheme.colorScheme.tertiaryContainer
val LightRed: Color
    @androidx.compose.runtime.Composable get() = androidx.compose.material3.MaterialTheme.colorScheme.errorContainer
val DishButtonColor: Color
    @androidx.compose.runtime.Composable get() = androidx.compose.material3.MaterialTheme.colorScheme.primary
val StartScreenColor: Color
    @androidx.compose.runtime.Composable get() = androidx.compose.material3.MaterialTheme.colorScheme.background
val StartScreenButtons: Color
    @androidx.compose.runtime.Composable get() = androidx.compose.material3.MaterialTheme.colorScheme.primary
