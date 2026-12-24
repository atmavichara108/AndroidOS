package ru.rudra.androidos.pa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

data class UiTaskCard(
    val id: String,
    val title: String,
    val project: String? = null,
    val dueLabel: String? = null,
    val priority: String? = null,
)

data class UiTaskColumn(
    val id: String,
    val title: String,
    val cards: List<UiTaskCard> = emptyList(),
)

data class UiTaskBoardState(
    val title: String = "Board",
    val columns: List<UiTaskColumn> = emptyList(),
)

sealed interface UiTaskBoardAction {
    data class MoveTask(val taskId: String, val targetColumnId: String) : UiTaskBoardAction
}

@Composable
fun TaskBoardScreen(
    state: UiTaskBoardState,
    onAction: (UiTaskBoardAction) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    PipBoyTheme {
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            state.title.uppercase(),
            style = MaterialTheme.typography.titleLarge,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
        )
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.columns.forEach { column ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            column.title.uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        if (column.cards.isEmpty()) {
                            Text(
                                "No tasks",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        column.cards.forEach { task ->
                            TaskCard(task)
                            // No horizontalScroll here: this Row is measured
                            // inside the board's own horizontal scroller, and a
                            // nested one would get infinite max width (crash).
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                state.columns.filter { it.id != column.id }.forEach { target ->
                                    OutlinedButton(
                                        onClick = { onAction(UiTaskBoardAction.MoveTask(task.id, target.id)) },
                                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                                    ) {
                                        Text("→ ${target.title}")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    }
    }
}

@Composable
private fun TaskCard(task: UiTaskCard) {
    Card(
        Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(8.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                task.title.take(30) + if (task.title.length > 30) "…" else "",
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                task.project?.let {
                    Text(
                        "Project: $it",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                task.dueLabel?.let {
                    Text(
                        "Due: $it",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
            }
            PriorityTag(task.priority)
        }
    }
}
