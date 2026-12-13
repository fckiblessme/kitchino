package com.kitchino.app.employee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack

import androidx.compose.ui.unit.dp

@Composable
fun CookingGuideScreen(viewModel: CookingGuideViewModel, onFinished: () -> Unit = {}) {
    val state by viewModel.uiState.collectAsState()

    LaunchedEffect(state.finished) {
        if (state.finished) onFinished()
    }

    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        when {
            state.loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            state.steps.isEmpty() -> {
                Text(state.message ?: "Нет шагов", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { viewModel.load() }) { Text("Обновить") }
            }

            else -> {
                Text("Приготовление по шагам", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                Text(
                    if (state.reviewing) "Повторное прохождение"
                    else "Выполнено ${state.completed} из ${state.total}",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { state.progress },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(16.dp))

                if (!state.allStepsDone || state.reviewing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = { viewModel.previousStep() },
                            enabled = state.index > 0
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Предыдущий шаг"
                            )
                        }
                        Text(
                            "Шаг ${state.index + 1} из ${state.total}",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Card(modifier = Modifier.fillMaxWidth().height(200.dp)) {
                        Box(
                            modifier = Modifier.fillMaxSize().padding(16.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                state.current?.text ?: "",
                                style = MaterialTheme.typography.bodyLarge
                            )
                        }
                    }
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Button(
                            onClick = { viewModel.completeStep() },
                            modifier = Modifier.weight(1.5f)
                        ) { Text("Далее") }
                        OutlinedButton(
                            onClick = { viewModel.skipStep() },
                            modifier = Modifier.weight(1f)
                        ) { Text("Пропустить") }
                    }
                    Spacer(Modifier.height(24.dp))
                } else {
                    Text(
                        "Рецепт пройден: ${state.completed} из ${state.total} шагов.",
                        style = MaterialTheme.typography.bodyLarge
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = { viewModel.startOver() },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Начать сначала")
                    }
                    Spacer(Modifier.height(16.dp))
                }

                Text("Сколько порций готовим?", style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { viewModel.changeBatchSize(-1) }) { Text("−") }
                    Text("${state.batchSize}", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { viewModel.changeBatchSize(+1) }) { Text("+") }
                }

                Button(
                    onClick = { viewModel.finishCooking() },
                    enabled = !state.submitting,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (state.submitting) "Списываем…" else "Завершить приготовление")
                }

                state.message?.let { message ->
                    Spacer(Modifier.height(16.dp))
                    Text(
                        message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (state.error) MaterialTheme.colorScheme.error
                        else MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }
}