package ru.rudra.androidos.pa.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

data class UiInboxItem(
    val id: String,
    val body: String,
    val stateLabel: String,
    val capturedLabel: String,
    val kind: String = "TEXT",
    val transcriptText: String? = null,
    val transcriptStatus: String? = null,
    val isTranscribing: Boolean = false,
    val isTranscriptEditing: Boolean = false,
)

data class UiInboxState(
    val items: List<UiInboxItem> = emptyList(),
    val error: String? = null,
    val isLoading: Boolean = false,
    val pendingApproval: PendingApproval? = null,
)

data class PendingApproval(
    val id: String,
    val kind: String,
    val previewTitle: String,
    val triggerLabel: String? = null,
    val calendarLabel: String? = null,
    val suggestion: ApprovalSuggestion? = null,
    val clarify: List<ClarifyField> = emptyList(),
    val projectOptions: List<UiProjectOption> = emptyList(),
    // The resolver's answer (P2-03c): seeds the PROJECT question so Confirm
    // without changes keeps the resolved attachment instead of dropping it.
    val resolvedProjectId: String? = null,
    val resolvedNewProject: Boolean = false,
)

/**
 * Non-binding hint shown above Confirm, populated by the host from the domain
 * IntentClassifier/ProjectResolver (P2-03). It never blocks: the user still
 * presses Confirm. This is also the surface a future on-device model (Laya,
 * WS-B) feeds once its device feasibility is proven — the UI contract is the
 * same, only the source behind it changes.
 */
data class ApprovalSuggestion(
    val kindLabel: String,        // "Задача" / "Событие" / "Идея" / "Заметка"
    val confidence: Int,          // 0..100
    val projectLabel: String? = null, // "проект «Ремонт»" | "новый проект" | null
    val recurring: Boolean = false,
    val recommended: Boolean = false, // highlight the recommended kind button
)

/**
 * A clarifying question the host wants answered before approval (P2-03c),
 * computed by the domain ClarificationPlanner. The panel renders only the
 * questions in [PendingApproval.clarify]; Confirm stays enabled throughout
 * (answers default to the host's best guess), so clarification never blocks.
 */
enum class ClarifyField { KIND, PROJECT, RECURRING }

/** A selectable known project for the PROJECT clarifying question. */
data class UiProjectOption(val id: String, val label: String)

sealed interface UiInboxAction {
    data class ApproveTask(val id: String) : UiInboxAction
    data class ApproveEvent(val id: String) : UiInboxAction
    data class Capture(val text: String) : UiInboxAction
    data class Transcribe(val id: String) : UiInboxAction
    data class BeginTranscriptEdit(val id: String) : UiInboxAction
    data class SaveTranscriptEdit(val id: String, val text: String) : UiInboxAction
    data class CancelTranscriptEdit(val id: String) : UiInboxAction
    data class Delete(val id: String) : UiInboxAction
    data class RequestApprove(val id: String, val kind: String) : UiInboxAction
    data class ConfirmApproval(
        val id: String,
        val kind: String,
        val projectId: String? = null,
        val newProject: Boolean = false,
        val newProjectTitle: String? = null,
        /** Recurrence period attr value ("daily"/"weekly"/"monthly"); null = not asked. */
        val recurring: String? = null,
    ) : UiInboxAction
    data object CancelApproval : UiInboxAction
}

/** Clean UI record of a finished recording; hosts map their store type into it. */
data class UiRecording(
    val path: String,
    val label: String,
    val sizeBytes: Long,
)

@Composable
fun InboxScreen(
    state: UiInboxState,
    onAction: (UiInboxAction) -> Unit,
    itemExtra: @Composable (UiInboxItem) -> Unit = {},
    recordingLabel: String? = null,
    onRecord: (() -> Unit)? = null,
    recordings: List<UiRecording> = emptyList(),
    onPlay: ((UiRecording) -> Unit)? = null,
    onDeleteRecording: ((UiRecording) -> Unit)? = null,
) {
    var text by remember { mutableStateOf("") }
    val hasRecord = recordingLabel != null && onRecord != null

    PipBoyTheme {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("New note") },
                modifier = Modifier.weight(1f),
            )
            if (hasRecord) {
                OutlinedButton(
                    onClick = { onRecord?.invoke() },
                    modifier = Modifier.padding(top = 8.dp),
                ) {
                    Text(recordingLabel)
                }
            }
        }
        Button(
            onClick = {
                val t = text
                if (t.isNotBlank()) {
                    text = ""
                    onAction(UiInboxAction.Capture(t))
                }
            },
            modifier = Modifier.padding(top = 8.dp),
        ) {
            Text("Capture")
        }
        if (state.isLoading) {
            Text("Loading…", Modifier.padding(top = 8.dp))
        }
        state.error?.let { err ->
            Text(err, Modifier.padding(top = 8.dp), color = MaterialTheme.colorScheme.error)
        }
        if (state.pendingApproval != null) {
            state.pendingApproval?.let { approval ->
                ApprovalPanel(approval, onAction)
            }
        }
        if (!state.isLoading && state.error == null && state.items.isEmpty()) {
            Text("No items yet", Modifier.padding(top = 8.dp))
        }
        state.items.forEach { item ->
            Card(
                Modifier.padding(top = 6.dp).fillMaxWidth(),
                shape = RoundedCornerShape(10.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            ) {
            Row(Modifier.padding(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.capturedLabel,
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    Text(item.body, style = MaterialTheme.typography.bodyMedium)
                    if (item.kind == "AUDIO") {
                        item.transcriptText?.let { transcript ->
                            TranscriptEditor(item, transcript, onAction)
                        } ?: if (item.isTranscribing) {
                            Text("Transcribing…", style = MaterialTheme.typography.bodySmall)
                        } else {
                            OutlinedButton(
                                onClick = { onAction(UiInboxAction.Transcribe(item.id)) },
                            ) { Text("Transcribe") }
                        }
                    }
                    itemExtra(item)
                }
                TextButton(
                    { onAction(UiInboxAction.RequestApprove(item.id, "TASK")) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                ) { Text("→Task") }
                TextButton(
                    { onAction(UiInboxAction.RequestApprove(item.id, "EVENT")) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                ) { Text("→Event") }
                TextButton(
                    { onAction(UiInboxAction.Delete(item.id)) },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete") }
            }
            }
        }
        if (recordings.isNotEmpty()) {
            Text(
                "RECORDINGS",
                Modifier.padding(top = 16.dp),
                style = MaterialTheme.typography.titleSmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )
            recordings.forEach { rec ->
                TextButton(
                    onClick = { onPlay?.invoke(rec) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = onPlay != null,
                ) {
                    val kb = rec.sizeBytes / 1024
                    Text("${rec.label} · ${kb} KB", Modifier.fillMaxWidth(1f))
                }
                TextButton(
                    onClick = { onDeleteRecording?.invoke(rec) },
                    enabled = onDeleteRecording != null,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                ) { Text("Delete") }
            }
        }
    }
    }
}
}

@Composable
private fun ApprovalPanel(
    approval: PendingApproval,
    onAction: (UiInboxAction) -> Unit,
) {
    // Local answers to the clarifying questions (P2-03c), seeded from the host's
    // guess so Confirm is meaningful even if the user changes nothing.
    var kind by remember(approval.id) { mutableStateOf(approval.kind) }
    var projectId by remember(approval.id) { mutableStateOf(approval.resolvedProjectId) }
    var newProject by remember(approval.id) { mutableStateOf(approval.resolvedNewProject) }
    var newProjectTitle by remember(approval.id) { mutableStateOf(approval.previewTitle) }
    // Recurrence: period attr value; legacy suggestion (isRecurring) defaults
    // to weekly, otherwise "не повторять" (null).
    var recurring by remember(approval.id) {
        mutableStateOf(if (approval.suggestion?.recurring == true) "weekly" else null)
    }

    androidx.compose.material3.AlertDialog(
        onDismissRequest = { onAction(UiInboxAction.CancelApproval) },
        title = {
            Text(
                "APPROVAL REQUIRED",
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.primary,
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                approval.suggestion?.let { s ->
                    val parts = buildList {
                        add(s.kindLabel)
                        add("${s.confidence}%")
                        s.projectLabel?.let { add(it) }
                        if (s.recurring) add("повторяющаяся")
                    }
                    Text(
                        "Похоже на: ${parts.joinToString(" · ")}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Text("Create ${kind.lowercase()}: ${approval.previewTitle}")
                approval.triggerLabel?.let { label ->
                    Text(label, style = MaterialTheme.typography.titleSmall)
                }
                approval.calendarLabel?.let { label ->
                    Text(label, style = MaterialTheme.typography.bodySmall)
                }

                if (approval.clarify.isNotEmpty()) {
                    Text(
                        "УТОЧНИТЕ:",
                        style = MaterialTheme.typography.titleSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    approval.clarify.forEach { q ->
                        when (q) {
                            ClarifyField.KIND -> ClarifyRow(
                                label = "Что это?",
                            ) {
                                val recommendedKind = approval.suggestion?.let { s ->
                                    KIND_OPTIONS.firstOrNull { it.second == s.kindLabel }?.first
                                }
                                KIND_OPTIONS.forEach { (value, labelRu) ->
                                    val selected = kind == value
                                    FilterChip(
                                        selected = selected,
                                        onClick = { kind = value },
                                        leadingIcon = {
                                            when {
                                                selected -> Text("✓", color = MaterialTheme.colorScheme.primary)
                                                value == recommendedKind -> Text("★", color = MaterialTheme.colorScheme.primary)
                                            }
                                        },
                                        label = { Text(labelRu) },
                                    )
                                }
                            }
                            ClarifyField.PROJECT -> {
                                ClarifyRow(label = "Проект:") {
                                    FilterChip(
                                        selected = projectId == null && !newProject,
                                        onClick = { projectId = null; newProject = false },
                                        leadingIcon = {
                                            if (projectId == null && !newProject) {
                                                Text("✓", color = MaterialTheme.colorScheme.primary)
                                            }
                                        },
                                        label = { Text("Без проекта") },
                                    )
                                    FilterChip(
                                        selected = newProject,
                                        onClick = { newProject = true; projectId = null },
                                        leadingIcon = {
                                            if (newProject) Text("✓", color = MaterialTheme.colorScheme.primary)
                                        },
                                        label = { Text("Новый") },
                                    )
                                    approval.projectOptions.forEach { p ->
                                        FilterChip(
                                            selected = projectId == p.id,
                                            onClick = { projectId = p.id; newProject = false },
                                            leadingIcon = {
                                                if (projectId == p.id) {
                                                    Text("✓", color = MaterialTheme.colorScheme.primary)
                                                }
                                            },
                                            label = { Text(p.label) },
                                        )
                                    }
                                }
                                if (approval.resolvedProjectId != null || approval.resolvedNewProject) {
                                    val resolvedLabel = if (approval.resolvedNewProject) {
                                        "новый проект"
                                    } else {
                                        approval.projectOptions.firstOrNull { it.id == approval.resolvedProjectId }?.label
                                            ?: approval.resolvedProjectId
                                    }
                                    Text(
                                        "ПРЕДВЫБОР: $resolvedLabel",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontFamily = FontFamily.Monospace,
                                        color = MaterialTheme.colorScheme.secondary,
                                    )
                                }
                                if (newProject) {
                                    TextField(
                                        value = newProjectTitle,
                                        onValueChange = { newProjectTitle = it },
                                        label = { Text("Название проекта") },
                                        modifier = Modifier.fillMaxWidth(),
                                    )
                                }
                            }
                            ClarifyField.RECURRING -> ClarifyRow(label = "Повторять?") {
                                RECURRING_OPTIONS.forEach { (value, label) ->
                                    val selected = recurring == value
                                    FilterChip(
                                        selected = selected,
                                        onClick = { recurring = value },
                                        leadingIcon = {
                                            if (selected) {
                                                Text("✓", color = MaterialTheme.colorScheme.primary)
                                            }
                                        },
                                        label = { Text(label) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                onAction(
                    UiInboxAction.ConfirmApproval(
                        id = approval.id,
                        kind = kind,
                        projectId = projectId,
                        newProject = newProject,
                        newProjectTitle = if (newProject) newProjectTitle.trim().ifBlank { approval.previewTitle } else null,
                        recurring = if (approval.clarify.contains(ClarifyField.RECURRING)) recurring else null,
                    ),
                )
            }) {
                Text("Confirm")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = { onAction(UiInboxAction.CancelApproval) }) {
                Text("Cancel")
            }
        },
    )
}

/** Russian kind choices for the KIND clarifying question (value → label). */
private val KIND_OPTIONS = listOf(
    "TASK" to "Задача",
    "EVENT" to "Событие",
    "MEETING" to "Встреча",
    "IDEA" to "Идея",
    "NOTE" to "Заметка",
)

/** Recurrence periods for the RECURRING question (attr value → label); null = no repeat. */
private val RECURRING_OPTIONS = listOf<Pair<String?, String>>(
    null to "Не повторять",
    "daily" to "Каждый день",
    "weekly" to "Каждую неделю",
    "monthly" to "Каждый месяц",
)

/** A labelled, horizontally scrollable row of selectable chips. */
@Composable
private fun ClarifyRow(
    label: String,
    chips: @Composable () -> Unit,
) {
    Text(
        label,
        style = MaterialTheme.typography.bodySmall,
        fontFamily = FontFamily.Monospace,
        color = MaterialTheme.colorScheme.secondary,
    )
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        chips()
    }
}

@Composable
private fun TranscriptEditor(
    item: UiInboxItem,
    transcript: String,
    onAction: (UiInboxAction) -> Unit,
) {
    var draft by remember(item.id, transcript) { mutableStateOf(transcript) }
    if (item.isTranscriptEditing) {
        TextField(
            value = draft,
            onValueChange = { draft = it },
            label = { Text("Transcript ${item.transcriptStatus ?: ""}".trim()) },
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { onAction(UiInboxAction.SaveTranscriptEdit(item.id, draft)) }) {
                Text("Save")
            }
            OutlinedButton(onClick = { onAction(UiInboxAction.CancelTranscriptEdit(item.id)) }) {
                Text("Cancel")
            }
        }
    } else {
        Text("Transcript ${item.transcriptStatus ?: ""}: $transcript")
        TextButton({ onAction(UiInboxAction.BeginTranscriptEdit(item.id)) }) {
            Text("Edit transcript")
        }
    }
}
