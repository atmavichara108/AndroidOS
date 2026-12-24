@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package ru.rudra.androidos.pa.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/** One task as seen inside a project's detail: status is its kanban column. */
data class UiProjectTask(
    val id: String,
    val title: String,
    val status: String,
    val dueLabel: String? = null,
    val priority: String? = null,
    val recurringLabel: String? = null,
)

/** A project with its aggregated tasks; counts are derived, never stored. */
data class UiProjectSummary(
    val id: String,
    val title: String,
    val tasks: List<UiProjectTask> = emptyList(),
) {
    val openCount: Int get() = tasks.count { it.status != "DONE" }
    val todoCount: Int get() = tasks.count { it.status == "TODO" }
    val inProgressCount: Int get() = tasks.count { it.status == "IN_PROGRESS" }
    val doneCount: Int get() = tasks.count { it.status == "DONE" }

    companion object {
        /** Pseudo-id of the "Без проекта" group (cards with no projectId). */
        const val UNASSIGNED_ID = "@unassigned"
    }
}

/** The opened project's detail, derived from summaries every frame. */
data class UiProjectDetail(
    val id: String,
    val title: String,
    val tasks: List<UiProjectTask>,
)

data class UiProjectsState(
    val title: String = "Projects",
    val summaries: List<UiProjectSummary> = emptyList(),
    val openProjectId: String? = null,
    val calendarLabel: String? = null,
    val calendarNote: String? = null,
) {
    fun openProject(): UiProjectDetail? = summaries
        .firstOrNull { it.id == openProjectId }
        ?.let { UiProjectDetail(it.id, it.title, it.tasks) }
}

sealed interface UiProjectsAction {
    data class OpenProject(val projectId: String) : UiProjectsAction
    data object CloseProject : UiProjectsAction
    data class AddToCalendar(val taskId: String) : UiProjectsAction
    data object DismissNote : UiProjectsAction
}

/**
 * Derives the projects window from the board — the board is the single source
 * of task truth, so a move/archive/delete shows up here without its own store
 * and the two screens can never disagree. [keep] carries the interaction meta
 * (open project, calendar label/note) that must survive host reloads, the same
 * pattern as the board's openDetailId/projectFilterId preservation.
 */
fun projectsFromBoard(
    board: UiTaskBoardState,
    keep: UiProjectsState = UiProjectsState(),
): UiProjectsState {
    val rowsByProject = board.columns
        .flatMap { column -> column.cards.map { card -> column.id to card } }
        .groupBy({ (_, card) -> card.projectId }, { it })

    fun tasksOf(rows: List<Pair<String, UiTaskCard>>): List<UiProjectTask> = rows.map { (status, card) ->
        UiProjectTask(
            id = card.id,
            title = card.title,
            status = status,
            dueLabel = card.dueLabel,
            priority = card.priority,
            recurringLabel = card.recurringLabel,
        )
    }

    val knownIds = board.projectOptions.map { it.id }.toSet()
    val summaries = buildList {
        // Every known project, even with zero tasks (empty projects must be visible).
        board.projectOptions.forEach { option ->
            add(UiProjectSummary(option.id, option.label, tasksOf(rowsByProject[option.id].orEmpty())))
        }
        // Cards attached to a project id no PROJECT entity resolves (raw-id label).
        rowsByProject.forEach { (projectId, rows) ->
            if (projectId != null && projectId !in knownIds) {
                add(UiProjectSummary(projectId, rows.first().second.project ?: projectId, tasksOf(rows)))
            }
        }
        rowsByProject[null]?.let { rows ->
            add(UiProjectSummary(UiProjectSummary.UNASSIGNED_ID, "Без проекта", tasksOf(rows)))
        }
    }
    return keep.copy(summaries = summaries)
}

@Composable
fun ProjectsScreen(
    state: UiProjectsState,
    onTaskAction: (UiTaskBoardAction) -> Unit = {},
    onAction: (UiProjectsAction) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    PipBoyTheme {
    Surface(Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.background) {
    // No verticalScroll here: the host wraps this screen in one scroll
    // container (same rule as the board — nested scrollers crash on the
    // infinity-width measurement path).
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            state.title.uppercase(),
            style = MaterialTheme.typography.titleLarge,
            fontFamily = FontFamily.Monospace,
            color = MaterialTheme.colorScheme.primary,
        )
        if (state.calendarLabel != null || state.calendarNote != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                state.calendarLabel?.let { PipBoyChipLabel("CAL: $it") }
                state.calendarNote?.let { note ->
                    Text(
                        note,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onAction(UiProjectsAction.DismissNote) }) { Text("✕") }
                }
            }
        }
        if (state.summaries.isEmpty()) {
            Text(
                "No projects",
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        state.summaries.forEach { summary ->
            Card(
                Modifier.fillMaxWidth().clickable { onAction(UiProjectsAction.OpenProject(summary.id)) },
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            summary.title.uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${summary.openCount} OPEN",
                            style = MaterialTheme.typography.labelSmall,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        PipBoyChipLabel("TODO ${summary.todoCount}")
                        PipBoyChipLabel("WIP ${summary.inProgressCount}")
                        PipBoyChipLabel("DONE ${summary.doneCount}")
                    }
                }
            }
        }
        state.openProject()?.let { detail ->
            AlertDialog(
                onDismissRequest = { onAction(UiProjectsAction.CloseProject) },
                title = {
                    Text("ПРОЕКТ", fontFamily = FontFamily.Monospace, color = MaterialTheme.colorScheme.primary)
                },
                text = {
                    // The dialog is its own window with bounded height, so it
                    // owns its single scroll container for long task lists.
                    Column(
                        Modifier.verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(detail.title, style = MaterialTheme.typography.titleMedium)
                        if (detail.tasks.isEmpty()) {
                            Text(
                                "No tasks",
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = FontFamily.Monospace,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        detail.tasks.forEach { task ->
                            ProjectTaskRow(task, onTaskAction)
                        }
                    }
                },
                confirmButton = {
                    Button(onClick = { onAction(UiProjectsAction.CloseProject) }) { Text("Закрыть") }
                },
            )
        }
    }
    }
    }
}

@Composable
private fun ProjectTaskRow(
    task: UiProjectTask,
    onTaskAction: (UiTaskBoardAction) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(8.dp)
            .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(8.dp)),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Text(task.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2)
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            task.dueLabel?.let { PipBoyChipLabel("DUE $it") }
            task.recurringLabel?.let { PipBoyChipLabel("↻ $it") }
            PriorityTag(task.priority)
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            UiTaskDetail.STATUSES.forEach { (statusId, label) ->
                val selected = task.status == statusId
                FilterChip(
                    selected = selected,
                    onClick = { onTaskAction(UiTaskBoardAction.MoveTask(task.id, statusId)) },
                    leadingIcon = {
                        if (selected) Text("✓", color = MaterialTheme.colorScheme.primary)
                    },
                    label = { Text(label) },
                )
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(
                onClick = { onTaskAction(UiTaskBoardAction.ArchiveTask(task.id)) },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.secondary,
                ),
            ) { Text("Архив") }
            TextButton(
                onClick = { onTaskAction(UiTaskBoardAction.DeleteTask(task.id)) },
                colors = ButtonDefaults.textButtonColors(
                    contentColor = MaterialTheme.colorScheme.error,
                ),
            ) { Text("Удалить") }
        }
    }
}
