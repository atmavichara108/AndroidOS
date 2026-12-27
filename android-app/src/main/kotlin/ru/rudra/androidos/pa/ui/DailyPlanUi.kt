package ru.rudra.androidos.pa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

data class UiPlanItem(
    val id: String,
    val title: String,
    val dueLabel: String? = null,
    val priority: String? = null,
    /** "TASK" (default) or "EVENT"/"MEETING" — non-tasks render a kind tag, no Done. */
    val kind: String = "TASK",
    /** Start time "HH:mm" for events/meetings. */
    val timeLabel: String? = null,
) {
    val isTask: Boolean get() = kind == "TASK"

    /** Russian tag for non-task kinds; null for tasks (they need no tag). */
    val kindLabel: String?
        get() = when (kind) {
            "TASK" -> null
            "EVENT" -> "СОБЫТИЕ"
            "MEETING" -> "ВСТРЕЧА"
            else -> kind
        }
}

data class UiPlanBucket(
    val id: String,
    val title: String,
    val items: List<UiPlanItem> = emptyList(),
)

data class UiDailyPlanState(
    val title: String = "Today",
    val subtitle: String? = null,
    val buckets: List<UiPlanBucket> = emptyList(),
) {
    val total: Int
        get() = buckets.sumOf { it.items.size }

    val isEmpty: Boolean
        get() = total == 0
}

sealed interface UiDailyPlanAction {
    data class CompleteTask(val id: String) : UiDailyPlanAction
}

/**
 * "Today" projection of the planner: the same tasks the board shows, grouped by
 * due status (overdue / today / upcoming / no due). Pure presentation — the host
 * supplies already-classified buckets, so no date logic or state lives here.
 */
@Composable
fun DailyPlanScreen(
    state: UiDailyPlanState,
    onAction: (UiDailyPlanAction) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    PipBoyTheme {
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column {
            Text(
                state.title.uppercase(),
                style = MaterialTheme.typography.titleLarge,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )
            state.subtitle?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (state.isEmpty) {
            Text(
                "Nothing planned",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            state.buckets.filterNot { it.items.isEmpty() }.forEach { bucket ->
                PlanBucket(bucket, onAction)
            }
        }
    }
    }
    }
}

@Composable
private fun PlanBucket(bucket: UiPlanBucket, onAction: (UiDailyPlanAction) -> Unit) {
    val overdue = bucket.id == "OVERDUE"
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            "${bucket.title.uppercase()} (${bucket.items.size})",
            style = MaterialTheme.typography.titleMedium,
            fontFamily = FontFamily.Monospace,
            color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
        )
        bucket.items.forEach { item ->
            Card(
                Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(item.title, style = MaterialTheme.typography.bodyLarge)
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item.kindLabel?.let { label ->
                                Text(
                                    label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.secondary,
                                )
                            }
                            item.timeLabel?.let { t ->
                                Text(
                                    t,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            item.dueLabel?.let {
                                Text(
                                    "Due: $it",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    color = if (overdue) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            PriorityTag(item.priority)
                        }
                    }
                    if (item.isTask) {
                        OutlinedButton(
                            onClick = { onAction(UiDailyPlanAction.CompleteTask(item.id)) },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                        ) {
                            Text("✓ Done")
                        }
                    }
                }
            }
        }
    }
}