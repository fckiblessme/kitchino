package com.kitchino.app.employee.ui.audit

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kitchino.app.employee.data.AuditLogEntity
import com.kitchino.app.ui.theme.LightGreen
import com.kitchino.app.ui.theme.LightRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val timeFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())

@Composable
fun AuditScreen(uiState: AuditUiState,  onSendMessage: (String) -> Unit, onExportFile: (simulateError: Boolean) -> Unit) {
    if (!uiState.canView) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Доступ только для менеджера")
        }
        return
    }

    Column {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(
                containerColor = if (uiState.tamperedId == null) LightGreen else LightRed,
                contentColor = if (uiState.tamperedId == null) {
                    MaterialTheme.colorScheme.onSecondaryContainer
                } else {
                    MaterialTheme.colorScheme.onErrorContainer
                }
            )
        ) {
            Text(
                text = if (uiState.tamperedId == null) "Цепочка журнала цела"
                else "Нарушена запись #${uiState.tamperedId}",
                modifier = Modifier.padding(16.dp),
                fontWeight = FontWeight.Bold
            )
            Button(
                onClick = { onSendMessage("Событие аудита: ${System.currentTimeMillis()}") },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Text("Отправить данные в сокет")
            }

            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { onExportFile(false) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Экспорт (Успех)")
                }

                Button(
                    onClick = { onExportFile(true) }, // true = с ошибкой
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Экспорт (Ошибка)")
                }
            }
        }

        if (uiState.logs.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Text("Журнал пуст")
            }
            return@Column
        }

        LazyColumn(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(uiState.logs) { log ->
                AuditLogCard(log, uiState.employeeNames[log.actorId])
            }

        }

    }
}

@Composable
private fun AuditLogCard(log: AuditLogEntity, actorName: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text("#${log.id}  ${timeFormat.format(Date(log.timestamp))}", fontWeight = FontWeight.Bold)
            Text("Сотрудник: ${actorName ?: "id=${log.actorId}"}")
            Text("Действие: ${log.action}")
            Text(log.payload)

        }

    }
}