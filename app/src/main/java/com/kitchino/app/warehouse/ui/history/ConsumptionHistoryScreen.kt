package com.kitchino.app.warehouse.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kitchino.app.warehouse.data.dao.HistoryRow
import com.kitchino.app.warehouse.domain.REASON_EXPIRED
import com.kitchino.app.warehouse.domain.REASON_SUPPLY
import com.kitchino.app.warehouse.domain.formatSignedQuantity
import com.kitchino.app.warehouse.domain.reasonLabel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val KIND_SUPPLY = 0

@Composable
fun ConsumptionHistoryScreen(rows: List<HistoryRow>) {
    if (rows.isEmpty()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "Движений по складу пока нет",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        return
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items(rows, key = { "${it.kind}-${it.rowId}" }) { row ->
            HistoryCard(row)
        }
    }
}

@Composable
private fun HistoryCard(row: HistoryRow) {
    val isSupply = row.kind == KIND_SUPPLY
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = row.ingredientName,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = formatSignedQuantity(row.signedAmount, row.unit),
                    fontWeight = FontWeight.Medium,
                    color = if (isSupply) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = formatTimestamp(row.timestamp),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = reasonLabel(row.reason),
                    fontSize = 12.sp,
                    color = chipContentColor(row.reason),
                    modifier = Modifier
                        .background(
                            color = chipBackground(row.reason),
                            shape = RoundedCornerShape(6.dp)
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }

            val author = row.employeeName
            val dish = row.dishName
            if (author != null || dish != null) {
                Text(
                    text = listOfNotNull(author, dish).joinToString(" · "),
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

private fun formatTimestamp(millis: Long): String {
    val format = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru"))
    return format.format(Date(millis))
}

@Composable
private fun chipBackground(reason: String): Color {
    return when (reason) {
        REASON_EXPIRED -> MaterialTheme.colorScheme.tertiaryContainer
        REASON_SUPPLY -> MaterialTheme.colorScheme.secondaryContainer
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
}

@Composable
private fun chipContentColor(reason: String): Color {
    return when (reason) {
        REASON_EXPIRED -> MaterialTheme.colorScheme.onTertiaryContainer
        REASON_SUPPLY -> MaterialTheme.colorScheme.onSecondaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
}