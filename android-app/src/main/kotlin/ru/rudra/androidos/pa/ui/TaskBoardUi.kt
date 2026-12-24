@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ru.rudra.androidos.pa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
    val projectId: String? = null,
    val recurringLabel: String? = null,
)

data class UiTaskColumn(
    val id: String,
    val title: String,
    val cards: List<UiTaskCard> = emptyList(),
)

data class UiTaskBoardState(
    val title: String = "Board",
    val columns: List<UiTaskColumn> = emptyList(),
    val projectOptions: List<UiProjectOption> = emptyList(),
    val projectFilterId: String? = null,
    val openDetailId: String? = null,
) {
    /** Columns after the project filter; the detail reads the unfiltered board. */
    fun visibleColumns(): List<UiTaskColumn> =
        if (projectFilterId == null) columns
        else columns.map { column ->
            column.copy(cards = column.cards.filter { it.projectId == projectFilterId })
        }

    /**
     * The open task's detail view, derived from the columns every frame — so
     * a move updates the shown status and an archive/close needs no extra
     * bookkeeping (it simply stops resolving).
     */
    fun openDetail(): UiTaskDetail? {
        val id = openDetailId ?: return null
        columns.forEach { column ->
            column.cards.firstOrNull { it.id == id }?.let { return UiTaskDetail.from(it, column.id) }
        }
        return null
    }
}

/**
 * Full view of one task: the field presentation and the status transitions the
 * detail panel offers live with the object, instead of a data bag plus helper
 * functions elsewhere (mechanics as a class — the project's OOP rule).
 */
class UiTaskDetail private constructor(
    val id: String,
    val title: String,
    val status: String,
    val projectLabel: String?,
    val dueLabel: String?,
    val priority: String?,
    val recurringLabel: String?,
) {
    fun isAt(statusId: String): Boolean = status == statusId

    fun statusLabel(statusId: String): String =
        STATUSES.firstOrNull { it.first == statusId }?.second ?: statusId

    companion object {
        /** The kanban statuses the detail panel can switch between. */
        val STATUSES: List<Pair<String, String>> = listOf(
            "TODO" to "To do",
            "IN_PROGRESS" to "In progress",
            "DONE" to "Done",
        )

        fun from(card: UiTaskCard, status: String): UiTaskDetail = UiTaskDetail(
            id = card.id,
            title = card.title,
            status = status,
            projectLabel = card.project,
            dueLabel = card.dueLabel,
            priority = card.priority,
            recurringLabel = card.recurringLabel,
        )
    }
}

sealed interface UiTaskBoardAction {
    data class MoveTask(val taskId: String, val targetColumnId: String) : UiTaskBoardAction
    data class OpenTaskDetail(val taskId: String) : UiTaskBoardAction
    data object CloseTaskDetail : UiTaskBoardAction
    data class DeleteTask(val taskId: String) : UiTaskBoardAction
    data class ArchiveTask(val taskId: String) : UiTaskBoardAction
    data class SetProjectFilter(val projectId: String?) : UiTaskBoardAction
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
        if (state.projectOptions.isNotEmpty()) {
            FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilterChip(
                    selected = state.projectFilterId == null,
                    onClick = { onAction(UiTaskBoardAction.SetProjectFilter(null)) },
                    leadingIcon = {
                        if (state.projectFilterId == null) {
                            Text("✓", color = MaterialTheme.colorScheme.primary)
                        }
                    },
                    label = { Text("Все проекты") },
                )
                state.projectOptions.forEach { option ->
                    FilterChip(
                        selected = state.projectFilterId == option.id,
                        onClick = { onAction(UiTaskBoardAction.SetProjectFilter(option.id)) },
                        leadingIcon = {
                            if (state.projectFilterId == option.id) {
                                Text("✓", color = MaterialTheme.colorScheme.primary)
                            }
                        },
                        label = { Text(option.label) },
                    )
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            state.visibleColumns().forEach { column ->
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
                            TaskCard(
                                task = task,
                                onOpen = { onAction(UiTaskBoardAction.OpenTaskDetail(task.id)) },
                                onArchive = { onAction(UiTaskBoardAction.ArchiveTask(task.id)) },
                                onDelete = { onAction(UiTaskBoardAction.DeleteTask(task.id)) },
                            )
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
        state.openDetail()?.let { detail ->
            TaskDetailDialog(
                detail = detail,
                onStatus = { statusId -> onAction(UiTaskBoardAction.MoveTask(detail.id, statusId)) },
                onArchive = { onAction(UiTaskBoardAction.ArchiveTask(detail.id)) },
                onDelete = { onAction(UiTaskBoardAction.DeleteTask(detail.id)) },
                onClose = { onAction(UiTaskBoardAction.CloseTaskDetail) },
            )
        }
    }
    }
    }
}

@Composable
private fun TaskCard(
    task: UiTaskCard,
    onOpen: () -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(
        Modifier.fillMaxWidth().clickable(onClick = onOpen),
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
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(
                    onClick = onArchive,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.secondary,
                    ),
                ) { Text("Архив") }
                TextButton(
                    onClick = onDelete,
                    colors = ButtonDefaults.textButtonColors(
                        contentColor = MaterialTheme.colorScheme.error,
                    ),
                ) { Text("Удалить") }
            }
        }
    }
}

@Composable
private fun TaskDetailDialog(
    detail: UiTaskDetail,
    onStatus: (String) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    onClose: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onClose,
        title = {
            Text(
                "ЗАДАЧА",
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(detail.title, style = MaterialTheme.typography.titleMedium)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    detail.projectLabel?.let { PipBoyChipLabel("PROJ: $it") }
                    detail.dueLabel?.let { PipBoyChipLabel("DUE $it") }
                    detail.recurringLabel?.let { PipBoyChipLabel("↻ $it") }
                }
                PriorityTag(detail.priority)
                Text(
                    "СТАТУС",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = FontFamily.Monospace,
                    color = MaterialTheme.colorScheme.secondary,
                )
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UiTaskDetail.STATUSES.forEach { (statusId, label) ->
                        val selected = detail.isAt(statusId)
                        FilterChip(
                            selected = selected,
                            onClick = { onStatus(statusId) },
                            leadingIcon = {
                                if (selected) Text("✓", color = MaterialTheme.colorScheme.primary)
                            },
                            label = { Text(label) },
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onDelete,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text("Удалить") }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onArchive) { Text("Архив") }
                OutlinedButton(onClick = onClose) { Text("Закрыть") }
            }
        },
    )
}
