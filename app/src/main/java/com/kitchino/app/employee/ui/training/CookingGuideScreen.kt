package com.kitchino.app.employee.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun TrainingScreen(viewModel: TrainingViewModel) {
    val state by viewModel.uiState.collectAsState()

    Column(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        when {
            state.loading -> CircularProgressIndicator()

            state.message != null -> {
                Text(state.message!!, style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { viewModel.load() }) { Text("Обновить") }
            }

            state.finished -> {
                Text("Обучение завершено!", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(8.dp))
                Text("Карточки вернутся в следующие сроки по SM-2", style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                Button(onClick = { viewModel.load() }) { Text("Проверить снова") }
            }

            else -> {
                val card = state.current ?: return@Column
                Text(
                    "Осталось: ${state.remaining}",
                    style = MaterialTheme.typography.labelLarge
                )
                Spacer(Modifier.height(8.dp))

                Card(
                    modifier = Modifier.fillMaxWidth().height(200.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(card.question, style = MaterialTheme.typography.headlineSmall)
                        if (state.showAnswer) {
                            Spacer(Modifier.height(16.dp))
                            Text(
                                card.answer,
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(Modifier.height(24.dp))

                if (!state.showAnswer) {
                    Button(onClick = { viewModel.showAnswer() }, modifier = Modifier.fillMaxWidth()) {
                        Text("Показать ответ")
                    }
                } else {
                    Text("Насколько уверенно ответили?", style = MaterialTheme.typography.labelLarge)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        (0..5).forEach { quality ->
                            OutlinedButton(
                                onClick = { viewModel.answer(quality) },
                                modifier = Modifier.weight(1f)
                            ) { Text("$quality") }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("0 — не помню, 5 — уверенно", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}