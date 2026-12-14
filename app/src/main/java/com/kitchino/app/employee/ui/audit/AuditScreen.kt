package com.kitchino.app.employee.ui.audit

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.kitchino.app.employee.data.AuditLogEntity
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val timeFormat = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())

@Composable
fun AuditScreen(
    uiState: AuditUiState,
    onSendMessage: (String) -> Unit,
    onExportFile: (simulateError: Boolean) -> Unit,
    onRefresh: () -> Unit = {}
) {
    if (!uiState.canView) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text("Доступ только для менеджера")
        }
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ChainStatusCard(
            tamperedId = uiState.tamperedId,
            logsCount = uiState.logs.size,
            onRefresh = onRefresh
        )

        ServiceActionsCard(
            onSendMessage = onSendMessage,
            onExportFile = onExportFile
        )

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
private fun ChainStatusCard(
    tamperedId: Long?,
    logsCount: Int,
    onRefresh: () -> Unit
) {
    val intact = tamperedId == null
    val accent = if (intact) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        shape = RoundedCornerShape(20.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, top = 16.dp, bottom = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.Top
        ) {
            Icon(
                imageVector = if (intact) Icons.Filled.CheckCircle else Icons.Filled.Warning,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (intact) "Цепочка журнала цела"
                    else "Нарушена запись #$tamperedId",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (intact) {
                        "Проверено записей: $logsCount. Хеши и ссылки на предыдущую запись совпадают."
                    } else {
                        "Запись #$tamperedId не совпадает с цепочкой. Журналу нельзя доверять."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = onRefresh,
                colors = ButtonDefaults.textButtonColors(contentColor = accent)
            ) {
                Text("Проверить")
            }
        }
    }
}

@Composable
private fun ServiceActionsCard(
    onSendMessage: (String) -> Unit,
    onExportFile: (simulateError: Boolean) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = "Сервисные действия",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { onSendMessage("Событие аудита: ${System.currentTimeMillis()}") },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("В сокет")
                }
                OutlinedButton(
                    onClick = { onExportFile(false) },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Экспорт")
                }
                OutlinedButton(
                    onClick = { onExportFile(true) },
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    ),
                    border = BorderStroke(
                        1.dp,
                        MaterialTheme.colorScheme.error.copy(alpha = 0.4f)
                    ),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Сбой")
                }
            }
        }
    }
}

@Composable
private fun AuditLogCard(log: AuditLogEntity, actorName: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                "#${log.id}  ${timeFormat.format(Date(log.timestamp))}",
                fontWeight = FontWeight.Bold
            )
            Text("Сотрудник: ${actorName ?: "id=${log.actorId}"}")
            Text("Действие: ${log.action}")
            Text(log.payload)
        }
    }
}