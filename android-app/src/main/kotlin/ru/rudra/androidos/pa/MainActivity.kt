package ru.rudra.androidos.pa

import android.Manifest
import android.os.Build
import android.os.Bundle
import android.content.Context
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import java.util.UUID
import ru.rudra.androidos.pa.data.EntityRow
import ru.rudra.androidos.pa.data.InboxItemRow
import ru.rudra.androidos.pa.data.PaDatabase
import ru.rudra.androidos.pa.data.ReminderRow
import ru.rudra.androidos.pa.data.RoomLocalStore
import ru.rudra.androidos.pa.data.SherpaTranscriber
import ru.rudra.androidos.pa.data.TranscriptRow
import ru.rudra.androidos.pa.domain.model.Change
import ru.rudra.androidos.pa.domain.model.ChangeOperation
import ru.rudra.androidos.pa.domain.model.Entity
import ru.rudra.androidos.pa.domain.model.EntityStatus
import ru.rudra.androidos.pa.domain.model.EntityType
import ru.rudra.androidos.pa.domain.model.InboxKind
import ru.rudra.androidos.pa.domain.model.InboxState
import ru.rudra.androidos.pa.domain.model.RetentionClass
import ru.rudra.androidos.pa.domain.model.Transcript
import ru.rudra.androidos.pa.domain.model.TranscriptStatus
import ru.rudra.androidos.pa.domain.intent.ClarificationPlanner
import ru.rudra.androidos.pa.domain.intent.ClarificationQuestion
import ru.rudra.androidos.pa.domain.intent.IntentClassifier
import ru.rudra.androidos.pa.domain.intent.IntentKind
import ru.rudra.androidos.pa.domain.intent.PriorityExtractor
import ru.rudra.androidos.pa.domain.intent.ProjectAttachment
import ru.rudra.androidos.pa.domain.intent.ProjectInfo
import ru.rudra.androidos.pa.domain.intent.ProjectResolver
import ru.rudra.androidos.pa.domain.intent.ReminderDecision
import ru.rudra.androidos.pa.domain.intent.RecurrenceRule
import ru.rudra.androidos.pa.domain.intent.ReminderPlanner
import ru.rudra.androidos.pa.domain.port.TranscriberResult
import ru.rudra.androidos.pa.domain.statemachine.CaptureState
import ru.rudra.androidos.pa.recording.RecordingBus
import ru.rudra.androidos.pa.recording.RecordingCommands
import ru.rudra.androidos.pa.recording.RecordingStore
import ru.rudra.androidos.pa.reminder.ReminderScheduler
import ru.rudra.androidos.pa.sync.SyncHooks
import ru.rudra.androidos.pa.ui.InboxScreen
import ru.rudra.androidos.pa.ui.PipBoyTheme
import ru.rudra.androidos.pa.ui.ApprovalSuggestion
import ru.rudra.androidos.pa.ui.ClarifyField
import ru.rudra.androidos.pa.ui.PendingApproval
import ru.rudra.androidos.pa.ui.UiProjectOption
import ru.rudra.androidos.pa.ui.UiInboxAction
import ru.rudra.androidos.pa.ui.UiInboxItem
import ru.rudra.androidos.pa.ui.UiInboxState
import ru.rudra.androidos.pa.ui.UiRecording
import ru.rudra.androidos.pa.ui.TaskBoardScreen
import ru.rudra.androidos.pa.ui.UiTaskBoardState
import ru.rudra.androidos.pa.ui.UiTaskBoardAction
import ru.rudra.androidos.pa.ui.approvedEntitiesToTaskBoard
import ru.rudra.androidos.pa.ui.DailyPlanScreen
import ru.rudra.androidos.pa.ui.UiDailyPlanState
import ru.rudra.androidos.pa.ui.UiDailyPlanAction
import ru.rudra.androidos.pa.ui.dailyPlanToUiState
import ru.rudra.androidos.pa.ui.ProjectsScreen
import ru.rudra.androidos.pa.ui.UiProjectsState
import ru.rudra.androidos.pa.ui.UiProjectsAction
import ru.rudra.androidos.pa.ui.projectsFromBoard
import ru.rudra.androidos.pa.domain.plan.DailyPlanItem
import ru.rudra.androidos.pa.domain.plan.DailyPlanner
import java.io.File
import android.os.Environment

class MainActivity : ComponentActivity() {

    private val requestPermissions = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { /* потери отсутствуют: запись просто не начнётся без гранта на микрофон */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Dark Pip-Boy chrome: light status-bar icons over the near-black
        // background (edge-to-edge without scrim).
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        requestRuntimePermissions()
        val db = PaDatabase.get(this)
        val store = RoomLocalStore(db)
        val deviceId = UUID.randomUUID().toString()
        handleSyncIntent(intent, db, store)
        Thread {
            runCatching {
                store.purgeExpired().forEach { name ->
                    val dir = if (Build.VERSION.SDK_INT >= 31) {
                        getExternalFilesDir(Environment.DIRECTORY_RECORDINGS)
                    } else {
                        null
                    } ?: filesDir
                    val f = File(dir, name)
                    if (f.exists()) f.delete()
                }
            }.onFailure { android.util.Log.e("PA_SYNC", "retention purge failed", it) }
        }.start()
        setContent {
            PipBoyTheme {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background,
                ) {
                    InboxScreenHost(db, store, deviceId)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        val db = PaDatabase.get(this)
        handleSyncIntent(intent, db, RoomLocalStore(db))
    }

    /** Scriptable P1-02 sync hook; see SyncHooks for the adb invocation. */
    private fun handleSyncIntent(intent: Intent?, db: PaDatabase, store: RoomLocalStore) {
        val command = intent?.getStringExtra(SyncHooks.EXTRA_COMMAND) ?: return
        val appContext = applicationContext
        Thread {
            runCatching { SyncHooks.run(command, appContext, db, store) }
                .onFailure { android.util.Log.e("PA_SYNC", "sync hook failed", it) }
        }.start()
    }

    private fun requestRuntimePermissions() {
        val perms = buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.READ_CALENDAR)
            add(Manifest.permission.WRITE_CALENDAR)
            if (Build.VERSION.SDK_INT >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
        }.toTypedArray()
        requestPermissions.launch(perms)
    }
}

@Composable
private fun InboxScreenHost(
    db: PaDatabase,
    store: RoomLocalStore,
    deviceId: String,
) {
    var ui by remember { mutableStateOf(UiInboxState(isLoading = true)) }
    var board by remember { mutableStateOf(UiTaskBoardState(title = "Approved tasks")) }
    var dailyPlan by remember { mutableStateOf(UiDailyPlanState(title = "Today")) }
    var projects by remember { mutableStateOf(UiProjectsState()) }
    var selectedScreen by remember { mutableStateOf("INBOX") }
    var recordings by remember { mutableStateOf(emptyList<UiRecording>()) }
    val captureState by RecordingBus.state.collectAsState()
    val context = LocalContext.current
    val player = remember { android.media.MediaPlayer() }
    val transcriber = remember { SherpaTranscriber(context) }

    DisposableEffect(Unit) {
        onDispose {
            player.release()
        }
    }

    fun loadRecordings() {
        Thread {
            recordings = runCatching {
                val extDir = if (android.os.Build.VERSION.SDK_INT >= 31) {
                    context.getExternalFilesDir(android.os.Environment.DIRECTORY_RECORDINGS)
                } else {
                    null
                }
                RecordingStore.list(context.filesDir, extDir).map {
                    UiRecording(
                        path = it.path,
                        label = it.capturedLabel,
                        sizeBytes = it.sizeBytes,
                    )
                }
            }.getOrElse { emptyList() }
        }.start()
    }

    fun play(rec: UiRecording) {
        Thread {
            runCatching {
                player.reset()
                player.setDataSource(rec.path)
                player.prepare()
                player.start()
            }
        }.start()
    }

    var transcribingIds by remember { mutableStateOf(emptySet<String>()) }
    var editingIds by remember { mutableStateOf(emptySet<String>()) }
    var pendingApproval by remember { mutableStateOf<PendingApproval?>(null) }

    fun toUiState(rows: List<InboxItemRow>) = UiInboxState(
        items = rows.map { r ->
            val transcript = r.transcriptId?.let { tid ->
                db.transcriptDao().forInboxItem(r.id).lastOrNull { it.id == tid }
                    ?: db.transcriptDao().forInboxItem(r.id).lastOrNull()
            }
            UiInboxItem(
                id = r.id,
                body = r.body.orEmpty(),
                stateLabel = r.state,
                capturedLabel = r.capturedAt.drop(11).take(8),
                kind = r.kind,
                transcriptText = transcript?.text,
                transcriptStatus = transcript?.status,
                isTranscribing = r.id in transcribingIds,
                isTranscriptEditing = r.id in editingIds,
            )
        },
        pendingApproval = pendingApproval,
    )

    fun reload() {
        loadRecordings()
        Thread {
            ui = runCatching { toUiState(db.inboxDao().all()) }
                .getOrElse { UiInboxState(error = it.message ?: "load failed") }
            // buildTaskBoard is a pure db projection; the board's interaction
            // fields (open detail, project filter) are UI state and must survive
            // every reload — otherwise any background reload closes the dialog
            // and resets the filter.
            board = runCatching {
                val prev = board
                buildTaskBoard(db).copy(
                    projectFilterId = prev.projectFilterId,
                    openDetailId = prev.openDetailId,
                )
            }
                .getOrElse { UiTaskBoardState(title = "Tasks") }
            dailyPlan = runCatching { buildDailyPlanState(db) }
                .getOrElse { UiDailyPlanState(title = "Today") }
            // The projects window derives from the board; keep carries the
            // interaction meta (open project, calendar label/note) across
            // reloads, the same rule as the board's openDetailId above.
            projects = runCatching {
                val label = ru.rudra.androidos.pa.calendar.SystemCalendarSink(context).previewLabel()
                projectsFromBoard(board, projects).copy(calendarLabel = label)
            }
                .getOrElse { projects }
        }.start()
    }

    fun addTaskToCalendar(taskId: String) {
        Thread {
            val row = runCatching { db.entityDao().byId(taskId) }.getOrNull()
            // Only TASK rows carry a due date; a missing row means already
            // deleted (idempotent re-press).
            if (row == null || row.type != "TASK") return@Thread
            val attrs = runCatching { org.json.JSONObject(row.attributesJson) }
                .getOrElse { org.json.JSONObject() }
            val due = attrs.optString("dueAt").takeIf(String::isNotBlank)
                ?.let { d -> runCatching { java.time.LocalDate.parse(d) }.getOrNull() }
                ?: java.time.LocalDate.now()
            val title = attrs.optString("title").ifBlank { "Untitled task" }
            val result = ru.rudra.androidos.pa.calendar.SystemCalendarSink(context)
                .write(ru.rudra.androidos.pa.domain.calendar.CalendarEventPlanner.allDay(title, due))
            projects = projects.copy(
                calendarNote = when (result) {
                    is ru.rudra.androidos.pa.domain.port.CalendarWriteResult.Ok -> "→ календарь: добавлено"
                    is ru.rudra.androidos.pa.domain.port.CalendarWriteResult.Unavailable ->
                        "→ календарь недоступен: ${result.reason}"
                    is ru.rudra.androidos.pa.domain.port.CalendarWriteResult.Error ->
                        "→ ошибка календаря: ${result.reason}"
                },
            )
        }.start()
    }

    LaunchedEffect(Unit) { reload() }

    LaunchedEffect(captureState) {
        if (captureState == CaptureState.IDLE || captureState == CaptureState.STOPPED) reload()
    }

    Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            @Composable
            fun NavButton(key: String, label: String) {
                if (selectedScreen == key) {
                    Button(onClick = { selectedScreen = key }) { Text(label) }
                } else {
                    OutlinedButton(onClick = { selectedScreen = key }) { Text(label) }
                }
            }
            NavButton("INBOX", "Inbox")
            NavButton("TODAY", "Today")
            NavButton("TASKS", "Tasks")
            NavButton("PROJECTS", "Projects")
            Spacer(Modifier.weight(1f))
            val studioIntent = remember(context) {
                Intent().setComponent(
                    android.content.ComponentName(
                        context.packageName,
                        "ru.rudra.androidos.pa.studio.StudioActivity",
                    ),
                )
            }
            if (studioIntent.resolveActivity(context.packageManager) != null) {
                OutlinedButton(onClick = { runCatching { context.startActivity(studioIntent) } }) {
                    Text("Studio")
                }
            }
        }
        if (selectedScreen == "TASKS") {
            // Board and Today render into plain columns; host the vertical scroll
            // here so taller-than-screen content is reachable (TaskBoardScreen's
            // inner Row keeps its own horizontal scroll).
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                TaskBoardScreen(
                    state = board,
                    onAction = { action ->
                        when (action) {
                            is UiTaskBoardAction.MoveTask ->
                                setTaskStatus(db, store, deviceId, action.taskId, action.targetColumnId) { reload() }
                            is UiTaskBoardAction.OpenTaskDetail ->
                                board = board.copy(openDetailId = action.taskId)
                            UiTaskBoardAction.CloseTaskDetail ->
                                board = board.copy(openDetailId = null)
                            is UiTaskBoardAction.SetProjectFilter ->
                                board = board.copy(projectFilterId = action.projectId)
                            is UiTaskBoardAction.DeleteTask ->
                                deleteTask(db, store, deviceId, action.taskId) { reload() }
                            // ARCHIVED is hidden from the board/Today by buildTaskBoard;
                            // the detail dialog closes itself (its card stops resolving).
                            is UiTaskBoardAction.ArchiveTask ->
                                setTaskStatus(db, store, deviceId, action.taskId, "ARCHIVED") { reload() }
                        }
                    },
                )
            }
        } else if (selectedScreen == "TODAY") {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                DailyPlanScreen(
                    state = dailyPlan,
                    onAction = { action ->
                        when (action) {
                            is UiDailyPlanAction.CompleteTask ->
                                setTaskStatus(db, store, deviceId, action.id, "DONE") { reload() }
                        }
                    },
                )
            }
        } else if (selectedScreen == "PROJECTS") {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                ProjectsScreen(
                    state = projects,
                    onTaskAction = { action ->
                        // The same handlers the board uses: one move/delete
                        // applies to both windows because both derive from db.
                        when (action) {
                            is UiTaskBoardAction.MoveTask ->
                                setTaskStatus(db, store, deviceId, action.taskId, action.targetColumnId) { reload() }
                            is UiTaskBoardAction.DeleteTask ->
                                deleteTask(db, store, deviceId, action.taskId) { reload() }
                            // ARCHIVED cards vanish from the board on reload;
                            // the projects window derives from the board, so the
                            // same reload removes them here.
                            is UiTaskBoardAction.ArchiveTask ->
                                setTaskStatus(db, store, deviceId, action.taskId, "ARCHIVED") { reload() }
                            else -> {}
                        }
                    },
                    onAction = { action ->
                        when (action) {
                            is UiProjectsAction.OpenProject ->
                                projects = projects.copy(openProjectId = action.projectId)
                            UiProjectsAction.CloseProject ->
                                projects = projects.copy(openProjectId = null)
                            UiProjectsAction.DismissNote ->
                                projects = projects.copy(calendarNote = null)
                            is UiProjectsAction.AddToCalendar ->
                                addTaskToCalendar(action.taskId)
                        }
                    },
                )
            }
        } else InboxScreen(
        state = ui,
        onAction = { action ->
            android.util.Log.d("PA_ACTION", "action=$action")
            when (action) {
                is UiInboxAction.Capture -> capture(db, store, deviceId, action.text) { reload() }
                is UiInboxAction.ApproveTask -> approve(db, store, context, deviceId, action.id, "TASK") { reload() }
                is UiInboxAction.ApproveEvent -> approve(db, store, context, deviceId, action.id, "EVENT") { reload() }
                is UiInboxAction.BeginTranscriptEdit -> {
                    editingIds = editingIds + action.id
                    reload()
                }
                is UiInboxAction.SaveTranscriptEdit -> {
                    editingIds = editingIds - action.id
                    saveTranscriptEdit(db, action.id, action.text) { reload() }
                }
                is UiInboxAction.CancelTranscriptEdit -> {
                    editingIds = editingIds - action.id
                    reload()
                }
                is UiInboxAction.Transcribe -> {
                    if (action.id in transcribingIds) return@InboxScreen
                    transcribingIds = transcribingIds + action.id
                    reload()
                    val recordingsDir = if (Build.VERSION.SDK_INT >= 31) {
                        context.getExternalFilesDir(Environment.DIRECTORY_RECORDINGS)
                    } else {
                        null
                    } ?: context.filesDir
                    val sttDir = context.getExternalFilesDir(null)?.resolve("stt/t-one")
                    Thread {
                        val row = db.inboxDao().byId(action.id)
                        val audioPath = row?.body?.let { body ->
                            File(recordingsDir, body).takeIf { it.exists() }
                                ?: sttDir?.resolve(body)?.takeIf { it.exists() }
                        }
                        val result = when {
                            row == null -> TranscriberResult.Error("inbox item missing")
                            audioPath == null -> TranscriberResult.Error("audio file not found for ${row.body}")
                            else -> transcriber.transcribe(audioPath.absolutePath, listOf("ru"))
                        }
                        if (result is TranscriberResult.Ok) {
                            storeTranscript(db, store, action.id, result.transcript)
                        }
                        transcribingIds = transcribingIds - action.id
                        reload()
                    }.start()
                }
                is UiInboxAction.Delete -> deleteInboxItem(db, store, deviceId, context, action.id) { reload() }
                is UiInboxAction.RequestApprove -> {
                    val id = action.id
                    val kind = action.kind
                    Thread {
                        val row = db.inboxDao().byId(id)
                        val title = effectiveTitle(db, id, row)
                        val planned = planReminder(title, kind, Instant.now())
                        val extras = buildApprovalExtras(db, title, kind)
                        pendingApproval = PendingApproval(
                            id = id,
                            kind = kind,
                            previewTitle = title,
                            triggerLabel = planned.label,
                            calendarLabel = calendarPreviewLabel(kind, planned.triggerAt),
                            suggestion = extras.suggestion,
                            clarify = extras.clarify,
                            projectOptions = extras.projectOptions,
                            resolvedProjectId = extras.resolvedProjectId,
                            resolvedNewProject = extras.resolvedNewProject,
                        )
                        reload()
                    }.start()
                }
                is UiInboxAction.ConfirmApproval -> {
                    pendingApproval = null
                    approve(
                        db, store, context, deviceId, action.id, action.kind,
                        projectId = action.projectId,
                        newProject = action.newProject,
                        newProjectTitle = action.newProjectTitle,
                        recurring = action.recurring,
                    ) { reload() }
                }
                UiInboxAction.CancelApproval -> {
                    pendingApproval = null
                    reload()
                }
            }
        },
        itemExtra = { item -> ReminderTextRow(db, item.id) },
        recordingLabel = when (captureState) {
            CaptureState.RECORDING -> "Stop"
            CaptureState.PAUSED -> "Resume"
            CaptureState.IDLE, CaptureState.STOPPED -> "Record"
        },
        onRecord = {
            val command = when (captureState) {
                CaptureState.RECORDING -> "stop"
                CaptureState.PAUSED -> "resume"
                CaptureState.IDLE, CaptureState.STOPPED -> "start"
            }
            RecordingCommands.send(context, command)
        },
        recordings = recordings,
        onPlay = { rec -> play(rec) },
        onDeleteRecording = { rec ->
            deleteRecordingFile(context, rec) { reload() }
        },
        )
    }
}

private fun capture(
    db: PaDatabase,
    store: RoomLocalStore,
    deviceId: String,
    text: String,
    onDone: () -> Unit,
) {
    Thread {
        val now = Instant.now().toString()
        val id = UUID.randomUUID().toString()
        db.runInTransaction {
            db.inboxDao().insert(
                InboxItemRow(
                    id = id,
                    kind = InboxKind.TEXT.name,
                    state = InboxState.CAPTURED.name,
                    transcriptId = null,
                    body = text,
                    sourceDeviceId = deviceId,
                    capturedAt = now,
                    createdAt = now,
                    updatedAt = now,
                    retentionClass = RetentionClass.PERMANENT.name,
                    version = 1,
                    deletedAt = null,
                )
            )
            store.applyChange(
                Change(
                    id = UUID.randomUUID().toString(),
                    entityId = id,
                    operation = ChangeOperation.CREATE,
                    patch = mapOf(
                        "kind" to InboxKind.TEXT.name,
                        "state" to InboxState.CAPTURED.name,
                        "body" to text,
                        "sourceDeviceId" to deviceId,
                        "capturedAt" to now,
                        "createdAt" to now,
                        "updatedAt" to now,
                        "retentionClass" to RetentionClass.PERMANENT.name,
                    ),
                    actorDeviceId = deviceId,
                    baseVersion = null,
                    occurredAt = now,
                    logicalClock = null,
                    idempotencyKey = UUID.randomUUID().toString(),
                    provenance = emptyList(),
                    retentionClass = RetentionClass.PERMANENT,
                )
            )
        }
        onDone()
    }.start()
}

@Composable
private fun ReminderTextRow(db: PaDatabase, targetId: String) {
    var reminderText by remember(targetId) { mutableStateOf<String?>(null) }
    LaunchedEffect(targetId) {
        reminderText = withContext(Dispatchers.IO) {
            runCatching {
                val r = db.reminderDao().active().firstOrNull { it.targetId == targetId }
                r?.let { "⏰ ${it.triggerAt} (${it.timezone})" }
            }.getOrNull()
        }
    }
    reminderText?.let { Text(it) }
}

private fun storeTranscript(
    db: PaDatabase,
    store: RoomLocalStore,
    inboxItemId: String,
    transcript: Transcript,
) {
    val now = Instant.now().toString()
    val baseVersion = db.inboxDao().byId(inboxItemId)?.version
    db.runInTransaction {
        db.transcriptDao().insert(
            TranscriptRow(
                id = transcript.id,
                inboxItemId = inboxItemId,
                text = transcript.text,
                engineId = transcript.engineId,
                modelId = transcript.modelId,
                status = transcript.status.name,
                editedAt = null,
                retentionClass = transcript.retentionClass.name,
                version = 1,
                deletedAt = null,
            )
        )
        db.inboxDao().updateState(inboxItemId, InboxState.TRANSCRIBED.name, now)
        db.inboxDao().setTranscriptId(inboxItemId, transcript.id)
        store.applyChange(
            Change(
                id = UUID.randomUUID().toString(),
                entityId = inboxItemId,
                operation = ChangeOperation.UPDATE,
                patch = mapOf(
                    "transcriptId" to transcript.id,
                    "transcriptText" to transcript.text,
                    "transcriptStatus" to transcript.status.name,
                    "state" to InboxState.TRANSCRIBED.name,
                ),
                actorDeviceId = transcript.provenance.firstOrNull()?.actor ?: "unknown",
                baseVersion = baseVersion,
                occurredAt = now,
                logicalClock = null,
                idempotencyKey = UUID.randomUUID().toString(),
                provenance = emptyList(),
                retentionClass = RetentionClass.TEMPORARY_TRANSCRIPT,
            )
        )
    }
}

private fun saveTranscriptEdit(
    db: PaDatabase,
    inboxItemId: String,
    newText: String,
    onDone: () -> Unit,
) {
    Thread {
        val now = Instant.now().toString()
        db.runInTransaction {
            val current = db.transcriptDao().forInboxItem(inboxItemId).lastOrNull()
            current?.let {
                db.transcriptDao().updateTextAndStatus(
                    id = it.id,
                    text = newText,
                    status = TranscriptStatus.EDITED.name,
                    editedAt = now,
                )
            }
        }
        onDone()
    }.start()
}

private fun deleteInboxItem(
    db: PaDatabase,
    store: RoomLocalStore,
    deviceId: String,
    context: Context,
    id: String,
    onDone: () -> Unit,
) {
    Thread {
        val now = Instant.now().toString()
        db.runInTransaction {
            val row = db.inboxDao().byId(id)
            db.inboxDao().tombstone(id, now)
            store.applyChange(
                Change(
                    id = UUID.randomUUID().toString(),
                    entityId = id,
                    operation = ChangeOperation.TOMBSTONE,
                    patch = mapOf("deletedAt" to now),
                    actorDeviceId = deviceId,
                    baseVersion = row?.version,
                    occurredAt = now,
                    logicalClock = null,
                    idempotencyKey = UUID.randomUUID().toString(),
                    provenance = emptyList(),
                    retentionClass = RetentionClass.PERMANENT,
                )
            )
            if (row?.kind == InboxKind.AUDIO.name) {
                row.body?.let { name ->
                    val dir = if (Build.VERSION.SDK_INT >= 31) {
                        context.getExternalFilesDir(Environment.DIRECTORY_RECORDINGS)
                    } else {
                        null
                    } ?: context.filesDir
                    val f = File(dir, name)
                    if (f.exists()) f.delete()
                }
            }
        }
        onDone()
    }.start()
}

/** Entity tombstone for the board's Удалить; mirrors deleteInboxItem minus audio. */
private fun deleteTask(
    db: PaDatabase,
    store: RoomLocalStore,
    deviceId: String,
    id: String,
    onDone: () -> Unit,
) {
    Thread {
        try {
            val now = Instant.now().toString()
            db.runInTransaction {
                val row = db.entityDao().byId(id)
                // Only TASK rows are deletable from the board; a missing row
                // means already deleted (idempotent re-press).
                if (row == null || row.type != "TASK") return@runInTransaction
                db.entityDao().tombstone(id, now)
                store.applyChange(
                Change(
                    id = UUID.randomUUID().toString(),
                    entityId = id,
                    operation = ChangeOperation.TOMBSTONE,
                    patch = mapOf("deletedAt" to now),
                    actorDeviceId = deviceId,
                    baseVersion = row?.version,
                    occurredAt = now,
                    logicalClock = null,
                    idempotencyKey = UUID.randomUUID().toString(),
                    provenance = emptyList(),
                    retentionClass = RetentionClass.PERMANENT,
                )
            )
        }
        } catch (e: Exception) {
            android.util.Log.e("PA_APPROVE", "deleteTask($id) failed", e)
        }
        onDone()
    }.start()
}

private fun deleteRecordingFile(context: Context, rec: UiRecording, onDone: () -> Unit) {
    Thread {
        runCatching {
            val f = File(rec.path)
            if (f.exists()) f.delete()
        }
        onDone()
    }.start()
}

private fun approve(
    db: PaDatabase,
    store: RoomLocalStore,
    context: Context,
    deviceId: String,
    inboxItemId: String,
    kind: String,
    projectId: String? = null,
    newProject: Boolean = false,
    newProjectTitle: String? = null,
    // Recurrence period attr value from the clarify chips ("daily"/"weekly"/
    // "monthly"); null = the question wasn't asked (or "не повторять").
    recurring: String? = null,
    onDone: () -> Unit,
) {
    Thread {
        try {
            val now = Instant.now().toString()
            val entityId = UUID.randomUUID().toString()
            val item = db.inboxDao().byId(inboxItemId)
            val title = effectiveTitle(db, inboxItemId, item)
            val planned = planReminder(title, kind, Instant.now())
            val triggerAt = planned.triggerAt
                ?: Instant.now().plusMillis(REMINDER_DELAY_MS).toString()
            val needsReminder = planned.triggerAt != null || kind in KIND_START_KEYS
            val registry = ru.rudra.androidos.pa.domain.entity.EntityRegistry(
                ru.rudra.androidos.pa.domain.entity.DefaultEntitySchemas.all()
            )

            // P2-03c: a chosen clarification answer may create a project and
            // attach the task to it. A new project is created from the capture
            // title; attachment (projectId) only applies to TASK, whose schema
            // carries projectId. recurring is marked on the task's attributes.
            val attachProjectId: String? = when {
                newProject -> {
                    val projId = UUID.randomUUID().toString()
                    val projectName = newProjectTitle?.trim()?.takeIf { it.isNotBlank() } ?: title
                    val projAttrs = mapOf("title" to projectName, "status" to "ACTIVE")
                    val projProblems = registry.validate(
                        ru.rudra.androidos.pa.domain.model.EntityType("pa", "PROJECT"),
                        projAttrs,
                    )
                    if (projProblems.isEmpty()) {
                        db.entityDao().insert(
                            EntityRow(
                                id = projId,
                                type = "PROJECT",
                                schemaVersion = 1,
                                attributesJson = org.json.JSONObject(projAttrs).toString(),
                                status = "APPROVED",
                                version = 1,
                                deletedAt = null,
                            )
                        )
                        projId
                    } else null
                }
                else -> projectId
            }

            // Schema-validated proposal (docs/architecture.md): only a known
            // entity type with its required attributes may be approved. The
            // reminder trigger doubles as startsAt for time-scoped kinds, NOTE
            // keeps its text, and task-only extras (project/recurring) are added
            // for TASK alone, where the schema allows them.
            val attrs = buildMap {
                if (kind == "NOTE") {
                    put("text", title)
                } else {
                    put("title", title)
                }
                if (kind in KIND_START_KEYS) put("startsAt", triggerAt)
                if (kind == "TASK") {
                    attachProjectId?.let { put("projectId", it) }
                    recurring?.takeIf { it.isNotBlank() }?.let { put("recurring", it) }
                    // New tasks start in the TODO kanban column.
                    put("status", "TODO")
                    // Rule-first priority from urgency cues in the text.
                    PriorityExtractor.extract(title)?.let { put("priority", it) }
                    // A recognised time cue gives the task a due date, so it can
                    // be grouped in the Today view (overdue/today/upcoming).
                    planned.triggerAt?.let { ta ->
                        val due = Instant.parse(ta)
                            .atZone(java.time.ZoneId.systemDefault())
                            .toLocalDate()
                        put("dueAt", due.toString())
                    }
                }
            }
            val problems = registry.validate(
                ru.rudra.androidos.pa.domain.model.EntityType("pa", kind),
                attrs,
            )
            if (problems.isNotEmpty()) {
                throw IllegalArgumentException("cannot approve: ${problems.joinToString("; ")}")
            }
            val attrsJson = org.json.JSONObject(attrs).toString()
            val reminderId = if (needsReminder) UUID.randomUUID().toString() else null
            db.runInTransaction {
                db.entityDao().insert(
                    EntityRow(
                        id = entityId,
                        type = kind,
                        schemaVersion = 1,
                        attributesJson = attrsJson,
                        status = "APPROVED",
                        version = 1,
                        deletedAt = null,
                    )
                )
                if (needsReminder && reminderId != null) {
                    db.reminderDao().insert(
                        ReminderRow(
                            id = reminderId,
                            targetId = entityId,
                            triggerAt = triggerAt,
                            timezone = java.util.TimeZone.getDefault().id,
                            state = "ACTIVE",
                            version = 1,
                        )
                    )
                }
                db.inboxDao().updateState(inboxItemId, InboxState.STRUCTURED.name, now)
                store.applyChange(
                    Change(
                        id = UUID.randomUUID().toString(),
                        entityId = entityId,
                        operation = ChangeOperation.CREATE,
                        patch = mapOf(
                            "kind" to kind,
                            "title" to title,
                            "status" to "APPROVED",
                        ),
                        actorDeviceId = deviceId,
                        baseVersion = null,
                        occurredAt = now,
                        logicalClock = null,
                        idempotencyKey = UUID.randomUUID().toString(),
                        provenance = emptyList(),
                        retentionClass = RetentionClass.PERMANENT,
                    )
                )
            }
            if (needsReminder && reminderId != null) {
                ReminderScheduler.schedule(
                    context, reminderId, entityId, Instant.parse(triggerAt).toEpochMilli(),
                )
            }
            if (kind in KIND_START_KEYS) {
                val sinkResult = ru.rudra.androidos.pa.calendar.SystemCalendarSink(context).write(
                    ru.rudra.androidos.pa.domain.calendar.CalendarEventPlanner.single(title, triggerAt),
                )
                android.util.Log.d("PA_APPROVE", "calendar write for $entityId: $sinkResult")
            }
            android.util.Log.d(
                "PA_APPROVE",
                "created $kind entity=$entityId title='$title' reminder=$reminderId at $triggerAt",
            )
        } catch (e: Exception) {
            android.util.Log.e("PA_APPROVE", "approve failed for $inboxItemId", e)
        }
        onDone()
    }.start()
}

// Time-scoped kinds always carry a reminder; their trigger doubles as the
// event/meeting start time so the entity schema passes validation.
private val KIND_START_KEYS = setOf("EVENT", "MEETING")

// Fallback trigger when a time-scoped kind has no parseable time cue: the
// transcript gave no clock/offset/weekday, so we defer one hour rather than
// guess a specific moment. A TASK with no cue gets no reminder at all.
private const val REMINDER_DELAY_MS = 60L * 60L * 1000L

private data class PlannedReminder(
    val triggerAt: String?,
    val label: String?,
)

/**
 * Human-readable preview of the system-calendar write that Confirm will attempt,
 * or null for kinds that never hit a calendar. Time-scoped kinds without a parsed
 * trigger still get one — they fall back to the default delay on approve.
 */
private fun calendarPreviewLabel(kind: String, triggerAt: String?): String? {
    if (kind !in KIND_START_KEYS) return null
    if (triggerAt != null) {
        val local = Instant.parse(triggerAt).atZone(java.time.ZoneId.systemDefault())
        return "➜ в календарь: ${local.toLocalDate()} ${local.toLocalTime().withSecond(0).withNano(0)}"
    }
    return "➜ в календарь: время по умолчанию (+1ч)"
}

/**
 * Turns an approval title into a reminder trigger via the domain ReminderPlanner.
 * Time cues in the text ("через 30 минут", "завтра в 9", "в пятницу") produce an
 * absolute instant; a time-scoped kind (EVENT/MEETING) without a cue falls back to
 * the one-hour default; a plain TASK without a cue yields no reminder at all.
 */
private fun planReminder(title: String, kind: String, now: Instant): PlannedReminder {
    val intentKind = when (kind) {
        "EVENT" -> IntentKind.EVENT
        "MEETING" -> IntentKind.MEETING
        "HABIT" -> IntentKind.HABIT
        else -> IntentKind.TASK
    }
    val decision: ReminderDecision = ReminderPlanner.decide(
        text = title,
        intentKind = intentKind,
        now = now,
        zone = java.time.ZoneId.systemDefault(),
    )
    val triggerAt = decision.triggerAt
    val label = when {
        triggerAt != null -> {
            val local = Instant.parse(triggerAt).atZone(java.time.ZoneId.systemDefault())
            "⏰ ${local.toLocalDate()} ${local.toLocalTime()}"
        }
        decision.needsReminder -> "⏰ время не распознано — через час по умолчанию"
        else -> null
    }
    return PlannedReminder(triggerAt, label)
}

/**
 * Effective human-readable title for an inbox item: edited transcript first,
 * then raw transcript (AUDIO rows), then the body (TEXT rows). AUDIO body
 * holds only the m4a file name, never a usable title.
 */
private fun effectiveTitle(db: PaDatabase, inboxItemId: String, item: InboxItemRow?): String {
    if (item?.kind == InboxKind.AUDIO.name) {
        val transcripts = runCatching { db.transcriptDao().forInboxItem(inboxItemId) }.getOrDefault(emptyList())
        transcripts.lastOrNull { it.status == TranscriptStatus.EDITED.name }?.text
            ?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        transcripts.lastOrNull { it.status == TranscriptStatus.RAW.name }?.text
            ?.takeIf { it.isNotBlank() }?.let { return it.trim() }
        return item.body.orEmpty().trim()
    }
    return item?.body.orEmpty().trim()
}

/**
 * Everything the approval dialog needs beyond the title/trigger: the advisory
 * [ApprovalSuggestion] strip (P2-03a), the clarifying questions to ask when the
 * classifier/resolver is unsure (P2-03c), and the known projects to offer for
 * the PROJECT question. Computed once from the rule-based domain over the
 * capture title so RequestApprove makes a single pass. This is the same surface
 * a future on-device model (Laya, WS-B) feeds; only the source changes.
 */
private class ApprovalExtras(
    val suggestion: ApprovalSuggestion?,
    val clarify: List<ClarifyField>,
    val projectOptions: List<UiProjectOption>,
    val resolvedProjectId: String? = null,
    val resolvedNewProject: Boolean = false,
)

private fun buildApprovalExtras(db: PaDatabase, title: String, kind: String): ApprovalExtras {
    if (title.isBlank()) return ApprovalExtras(null, emptyList(), emptyList())
    return runCatching {
        val guess = IntentClassifier().classify(title)
        val projectInfos = db.entityDao().approved()
            .filter { it.type == "PROJECT" }
            .mapNotNull { row ->
                val projectTitle = runCatching {
                    org.json.JSONObject(row.attributesJson).optString("title", "")
                }.getOrDefault("")
                if (projectTitle.isBlank()) null else ProjectInfo(row.id, projectTitle)
            }
        val resolution = ProjectResolver.resolve(title, guess.kind, projectInfos)

        val suggestion = if (guess.kind == IntentKind.NO_INTENT) null else {
            val recommendedKey = when (guess.kind) {
                IntentKind.EVENT, IntentKind.MEETING -> "EVENT"
                else -> "TASK"
            }
            ApprovalSuggestion(
                kindLabel = kindLabelRu(guess.kind),
                confidence = (guess.confidence * 100).toInt().coerceIn(0, 100),
                projectLabel = when (resolution.attachment) {
                    ProjectAttachment.KNOWN -> "проект «${resolution.matchedTitle}»"
                    ProjectAttachment.NEW -> "новый проект"
                    ProjectAttachment.NONE -> null
                },
                recurring = ProjectResolver.isRecurring(guess.kind),
                recommended = recommendedKey == kind,
            )
        }

        val clarify = ClarificationPlanner.plan(guess, resolution).map { q ->
            when (q) {
                ClarificationQuestion.KIND -> ClarifyField.KIND
                ClarificationQuestion.PROJECT -> ClarifyField.PROJECT
                ClarificationQuestion.RECURRING -> ClarifyField.RECURRING
            }
        }
        val projectOptions = projectInfos.map { UiProjectOption(it.id, it.title) }
        val resolvedProjectId =
            if (resolution.attachment == ProjectAttachment.KNOWN) resolution.projectId else null
        val resolvedNewProject = resolution.attachment == ProjectAttachment.NEW

        ApprovalExtras(suggestion, clarify, projectOptions, resolvedProjectId, resolvedNewProject)
    }.getOrDefault(ApprovalExtras(null, emptyList(), emptyList()))
}

/** Russian label for a classified intent kind, for the suggestion strip. */
private fun kindLabelRu(kind: IntentKind): String = when (kind) {
    IntentKind.TASK -> "Задача"
    IntentKind.EVENT -> "Событие"
    IntentKind.MEETING -> "Встреча"
    IntentKind.PROJECT -> "Проект"
    IntentKind.HABIT -> "Привычка"
    IntentKind.IDEA -> "Идея"
    IntentKind.NOTE -> "Заметка"
    IntentKind.NO_INTENT -> "Заметка"
}

/**
 * Builds the "Today" projection from approved TASK entities: parses each task's
 * stored dueAt into a [java.time.LocalDate], resolves its project name from the
 * approved PROJECT entities, groups via the domain [DailyPlanner], and maps to
 * the presentation state. Tasks marked done (attribute status=DONE) are
 * excluded. Pure read over Room; safe to call on a background thread.
 */
private fun buildDailyPlanState(db: PaDatabase): UiDailyPlanState {
    val zone = java.time.ZoneId.systemDefault()
    val today = java.time.LocalDate.now(zone)
    val approved = db.entityDao().approved()
    val projectNames: Map<String, String> = approved
        .filter { it.type == "PROJECT" }
        .mapNotNull { row ->
            val name = runCatching { org.json.JSONObject(row.attributesJson).optString("title", "") }
                .getOrDefault("")
            if (name.isBlank()) null else row.id to name
        }
        .toMap()
    val items = approved
        .asSequence()
        .filter { it.type == "TASK" }
        .mapNotNull { row ->
            runCatching {
                val attrs = org.json.JSONObject(row.attributesJson)
                val taskStatus = attrs.optString("status")
                // Today shows the active plan only: completed and archived are out.
                if (taskStatus == "DONE" || taskStatus == "ARCHIVED") return@mapNotNull null
                val dueAt = attrs.optString("dueAt").takeIf(String::isNotBlank)
                    ?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
                val projectId = attrs.optString("projectId").takeIf(String::isNotBlank)
                DailyPlanItem(
                    id = row.id,
                    title = attrs.optString("title").ifBlank { "Untitled task" },
                    dueAt = dueAt,
                    priority = attrs.optString("priority").takeIf(String::isNotBlank),
                    projectId = projectId,
                    project = projectId?.let { projectNames[it] },
                )
            }.getOrNull()
        }
        .toList()
    val plan = DailyPlanner.plan(items, today)
    val fmt = java.time.format.DateTimeFormatter.ofPattern("dd.MM")
    return dailyPlanToUiState(
        plan,
        title = "Today",
        subtitle = today.toString(),
        dueFormat = { it.format(fmt) },
    )
}

/**
 * Builds the kanban board from approved TASK entities via the shared
 * [approvedEntitiesToTaskBoard] mapper (peer UI lane), which lays them into the
 * TODO / IN_PROGRESS / DONE columns by each task's `status` attribute (missing
 * status -> TODO). DONE tasks stay on the board as a column; only the Today view
 * filters them. Pure read over Room; safe on a background thread.
 */
private fun buildTaskBoard(db: PaDatabase): UiTaskBoardState {
    val entities = db.entityDao().approved().mapNotNull { row ->
        runCatching {
            val attrs = org.json.JSONObject(row.attributesJson)
            // Archived tasks stay in storage but must not occupy board columns.
            if (row.type == "TASK" && attrs.optString("status") == "ARCHIVED") return@mapNotNull null
            val map = attrs.keys().asSequence().associateWith { k -> attrs.optString(k) }
            Entity(
                id = row.id,
                type = EntityType("pa", row.type),
                schemaVersion = row.schemaVersion,
                attributes = map,
                provenance = emptyList(),
                status = EntityStatus.valueOf(row.status),
                version = row.version,
                deletedAt = row.deletedAt,
            )
        }.getOrNull()
    }
    return approvedEntitiesToTaskBoard(entities, title = "Tasks")
}

/**
 * Sets an approved TASK's workflow `status` attribute (TODO / IN_PROGRESS /
 * DONE) and records the change, bumping the entity version. Used by the board's
 * MoveTask and by Today's complete-task (status=DONE). Runs on a background
 * thread.
 */
private fun setTaskStatus(
    db: PaDatabase,
    store: RoomLocalStore,
    deviceId: String,
    taskId: String,
    newStatus: String,
    onDone: () -> Unit,
) {
    Thread {
        try {
            val row = db.entityDao().byId(taskId)
            if (row != null) {
                val attrs = org.json.JSONObject(row.attributesJson)
                attrs.put("status", newStatus)
                val newVersion = row.version + 1
                val now = Instant.now().toString()
                db.runInTransaction {
                    db.entityDao().updateFields(taskId, row.type, attrs.toString(), row.status, newVersion)
                    store.applyChange(
                        Change(
                            id = UUID.randomUUID().toString(),
                            entityId = taskId,
                            operation = ChangeOperation.UPDATE,
                            patch = mapOf("status" to newStatus),
                            actorDeviceId = deviceId,
                            baseVersion = row.version,
                            occurredAt = now,
                            logicalClock = null,
                            idempotencyKey = UUID.randomUUID().toString(),
                            provenance = emptyList(),
                            retentionClass = RetentionClass.PERMANENT,
                        )
                    )
                }
                // A recurring task that reaches DONE immediately spawns its next
                // occurrence: same attributes, status TODO, due date advanced by
                // the rule's period. The completed one stays in DONE as history.
                if (newStatus == "DONE" && row.type == "TASK") {
                    RecurrenceRule.parse(attrs.optString("recurring"))?.let { rule ->
                        val nextAttrs = org.json.JSONObject(attrs.toString())
                        nextAttrs.put("status", "TODO")
                        // The recurrence anchor is the occurrence's own dueAt,
                        // not the completion date: a task done late must not
                        // drift the whole series forward (register M-8).
                        val anchor = attrs.optString("dueAt").takeIf(String::isNotBlank)
                            ?.let { d -> runCatching { java.time.LocalDate.parse(d) }.getOrNull() }
                            ?: java.time.LocalDate.now()
                        nextAttrs.put("dueAt", rule.nextDue(anchor).toString())
                        nextAttrs.put("recurring", rule.toAttrValue())
                        val nextId = UUID.randomUUID().toString()
                        val spawnNow = Instant.now().toString()
                        db.runInTransaction {
                            db.entityDao().insert(
                                EntityRow(
                                    id = nextId,
                                    type = "TASK",
                                    schemaVersion = 1,
                                    attributesJson = nextAttrs.toString(),
                                    status = "APPROVED",
                                    version = 1,
                                    deletedAt = null,
                                )
                            )
                            store.applyChange(
                                Change(
                                    id = UUID.randomUUID().toString(),
                                    entityId = nextId,
                                    operation = ChangeOperation.CREATE,
                                    patch = mapOf(
                                        "kind" to "TASK",
                                        "title" to nextAttrs.optString("title"),
                                        "status" to "APPROVED",
                                    ),
                                    actorDeviceId = deviceId,
                                    baseVersion = null,
                                    occurredAt = spawnNow,
                                    logicalClock = null,
                                    idempotencyKey = UUID.randomUUID().toString(),
                                    provenance = emptyList(),
                                    retentionClass = RetentionClass.PERMANENT,
                                )
                            )
                        }
                        android.util.Log.i("PA_APPROVE", "recurring task spawned next $nextId (${rule.toAttrValue()})")
                    }
                }
            }
        } catch (e: Exception) {
            android.util.Log.e("PA_APPROVE", "setTaskStatus($newStatus) failed for $taskId", e)
        }
        onDone()
    }.start()
}
