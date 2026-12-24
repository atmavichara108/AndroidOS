package ru.rudra.androidos.pa.studio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.rudra.androidos.pa.ui.UiProjectSummary
import ru.rudra.androidos.pa.ui.projectsFromBoard

class StudioReducerTest {
    @Test fun approvalsAreIdempotent() {
        val initial = StudioScenario.CAPTURED.toUiState()
        val action = StudioAction.Approve("demo-1", "task")
        val once = reduceStudio(initial, action)
        assertEquals(once, reduceStudio(once, action))
        assertTrue(once.approvals.contains("task:demo-1"))
    }

    @Test fun retryResolvesError() {
        val recovered = reduceStudio(StudioScenario.ERROR.toUiState(), StudioAction.Retry)
        assertEquals(null, recovered.error)
        assertTrue(recovered.items.isNotEmpty())
        assertEquals(recovered, reduceStudio(recovered, StudioAction.Retry))
        assertEquals(StudioScenario.ERROR.toUiState(), reduceStudio(recovered, StudioAction.Reset))
    }

    @Test fun resetReturnsSelectedFixture() {
        val state = reduceStudio(StudioScenario.CAPTURED.toUiState(), StudioAction.Approve("demo-1", "event"))
        assertEquals(StudioScenario.CAPTURED.toUiState(), reduceStudio(state, StudioAction.Reset))
    }

    @Test fun replayReconstructsSemanticTransitions() {
        val actions = listOf(
            StudioAction.SelectScenario(StudioScenario.ERROR),
            StudioAction.Retry,
            StudioAction.Approve("demo-1", "task"),
            StudioAction.Approve("demo-1", "task"),
            StudioAction.Approve("demo-1", "event"),
        )
        val replayed = replayStudio(StudioScenario.EMPTY, actions)
        assertEquals(setOf("task:demo-1", "event:demo-1"), replayed.approvals)
        assertEquals(null, replayed.error)
        assertEquals(replayed, replayStudio(StudioScenario.EMPTY, actions))
    }

    @Test fun recordingToggleTransitionsAndCapturesOnStop() {
        val initial = StudioScenario.CAPTURED.toUiState()
        val recording = reduceStudio(initial, StudioAction.ToggleRecording)
        assertEquals(StudioRecording.RECORDING, recording.recording)
        val stopped = reduceStudio(recording, StudioAction.ToggleRecording)
        assertEquals(StudioRecording.IDLE, stopped.recording)
        assertTrue(stopped.items.any { it.id == "demo-rec" })
    }

    @Test fun invalidApprovalsDoNotMutateState() {
        val initial = StudioScenario.CAPTURED.toUiState()
        assertEquals(initial, reduceStudio(initial, StudioAction.Approve("missing", "task")))
        assertEquals(initial, reduceStudio(initial, StudioAction.Approve("demo-1", "invalid")))
        assertTrue(initial.approvals.isEmpty())
    }

    @Test fun selectingScenarioClearsPreviousMutations() {
        val approved = reduceStudio(StudioScenario.CAPTURED.toUiState(), StudioAction.Approve("demo-1", "task"))
        StudioScenario.entries.forEach {
            assertEquals(it.toUiState(), reduceStudio(approved, StudioAction.SelectScenario(it)))
        }
        assertEquals(StudioScenario.EMPTY.toUiState(), replayStudio(StudioScenario.EMPTY, emptyList()))
    }

    @Test fun audioCanBeTranscribedAndEdited() {
        val audio = StudioScenario.AUDIO.toUiState()
        val transcribed = reduceStudio(audio, StudioAction.Transcribe("demo-audio"))
        assertEquals("RAW", transcribed.items.single().transcriptStatus)
        assertTrue(transcribed.items.single().transcriptText.orEmpty().isNotBlank())

        val editing = reduceStudio(transcribed, StudioAction.BeginTranscriptEdit("demo-audio"))
        assertEquals("demo-audio", editing.editingTranscriptId)

        val edited = reduceStudio(
            editing,
            StudioAction.SaveTranscriptEdit("demo-audio", "Обсудить встречу завтра"),
        )
        assertEquals("EDITED", edited.items.single().transcriptStatus)
        assertEquals("Обсудить встречу завтра", edited.items.single().transcriptText)
        assertEquals(null, edited.editingTranscriptId)

        val cancelled = reduceStudio(editing, StudioAction.CancelTranscriptEdit("demo-audio"))
        assertEquals(null, cancelled.editingTranscriptId)
    }

    @Test fun syncConflictCanBeResolved() {
        val conflicted = reduceStudio(StudioScenario.CAPTURED.toUiState(), StudioAction.StartSync)
        assertEquals("CONFLICT", conflicted.sync.status)
        assertTrue(conflicted.sync.conflicts.isNotEmpty())
        val resolved = reduceStudio(
            conflicted,
            StudioAction.ResolveConflict("conflict-1", useRemote = true),
        )
        assertEquals("SYNCED", resolved.sync.status)
        assertTrue(resolved.sync.conflicts.isEmpty())
    }

    @Test fun approvalRequiresExplicitConfirmation() {
        val requested = reduceStudio(
            StudioScenario.CAPTURED.toUiState(),
            StudioAction.RequestApprove("demo-1", "TASK"),
        )
        assertEquals("demo-1", requested.pendingApproval?.id)
        assertTrue(requested.approvals.isEmpty())

        val cancelled = reduceStudio(requested, StudioAction.CancelApproval)
        assertEquals(null, cancelled.pendingApproval)
        assertTrue(cancelled.approvals.isEmpty())

        val confirmed = reduceStudio(
            requested,
            StudioAction.ConfirmApproval("demo-1", "TASK"),
        )
        assertEquals(null, confirmed.pendingApproval)
        assertTrue(confirmed.approvals.contains("task:demo-1"))
    }

    @Test fun kanbanMoveKeepsTaskUnique() {
        val moved = reduceStudio(StudioScenario.CAPTURED.toUiState(), StudioAction.MoveTask("task-1", "TODO"))
        assertEquals(1, moved.board.columns.sumOf { column -> column.cards.count { it.id == "task-1" } })
        assertTrue(moved.board.columns.first { it.id == "TODO" }.cards.any { it.id == "task-1" })
        assertTrue(moved.board.columns.first { it.id == "IN_PROGRESS" }.cards.none { it.id == "task-1" })
    }

    @Test fun completingPlanTaskLeavesThePlanAndIsIdempotent() {
        val initial = StudioScenario.CAPTURED.toUiState()
        val allIds = initial.dailyPlan.buckets.flatMap { bucket -> bucket.items.map { it.id } }
        assertTrue(allIds.contains("plan-2"))

        val completed = reduceStudio(initial, StudioAction.CompleteTask("plan-2"))
        val remaining = completed.dailyPlan.buckets.flatMap { bucket -> bucket.items.map { it.id } }
        assertTrue(remaining.none { it == "plan-2" })
        assertEquals(initial.dailyPlan.total - 1, completed.dailyPlan.total)
        assertEquals(completed, reduceStudio(completed, StudioAction.CompleteTask("plan-2")))
    }

    @Test fun openDetailIsDerivedFromBoardAndTracksStatus() {
        val opened = reduceStudio(StudioScenario.CAPTURED.toUiState(), StudioAction.OpenTaskDetail("task-1"))
        val detail = opened.board.openDetail()
        assertEquals("task-1", detail?.id)
        assertEquals("IN_PROGRESS", detail?.status)
        assertEquals("каждую неделю", detail?.recurringLabel)

        // A status chip in the detail is a MoveTask: the derived detail shows
        // the new status on the next frame without extra bookkeeping.
        val moved = reduceStudio(opened, StudioAction.MoveTask("task-1", "TODO"))
        assertEquals("TODO", moved.board.openDetail()?.status)

        val closed = reduceStudio(moved, StudioAction.CloseTaskDetail)
        assertEquals(null, closed.board.openDetail())
        assertEquals(null, reduceStudio(closed, StudioAction.OpenTaskDetail("missing")).board.openDetail())
    }

    @Test fun deleteAndArchiveRemoveCardsAndCloseTheirDetail() {
        val opened = reduceStudio(StudioScenario.CAPTURED.toUiState(), StudioAction.OpenTaskDetail("task-1"))
        val deleted = reduceStudio(opened, StudioAction.DeleteTask("task-1"))
        assertTrue(deleted.board.columns.none { c -> c.cards.any { it.id == "task-1" } })
        assertEquals(null, deleted.board.openDetail())
        // Idempotent: a second delete changes nothing.
        assertEquals(deleted, reduceStudio(deleted, StudioAction.DeleteTask("task-1")))

        val archived = reduceStudio(opened, StudioAction.ArchiveTask("task-1"))
        assertTrue(archived.board.columns.none { c -> c.cards.any { it.id == "task-1" } })
        assertEquals(null, archived.board.openDetail())
    }

    @Test fun projectFilterShowsOnlyCardsOfThatProject() {
        val initial = StudioScenario.CAPTURED.toUiState()
        val filtered = reduceStudio(initial, StudioAction.SetProjectFilter("proj-androidos"))
        val shownIds = filtered.board.visibleColumns().flatMap { it.cards }.map { it.id }
        assertTrue(shownIds.contains("task-1"))
        assertTrue("task-2" !in shownIds)
        assertTrue("task-4" !in shownIds)

        val other = reduceStudio(initial, StudioAction.SetProjectFilter("proj-remont"))
        assertEquals(listOf("task-2"), other.board.visibleColumns().flatMap { it.cards }.map { it.id })

        val cleared = reduceStudio(other, StudioAction.SetProjectFilter(null))
        assertEquals(cleared.board.visibleColumns(), cleared.board.columns)
    }

    @Test fun projectsWindowDerivesFromBoardAndCounts() {
        val state = StudioScenario.CAPTURED.toUiState()
        val projects = projectsFromBoard(state.board, state.projectsMeta)
        assertEquals(
            listOf("proj-androidos", "proj-remont", UiProjectSummary.UNASSIGNED_ID),
            projects.summaries.map { it.id },
        )
        // Meta survives derivation: label comes from keep, summaries from board.
        assertEquals("Демо-календарь", projects.calendarLabel)

        val androidos = projects.summaries.first { it.id == "proj-androidos" }
        assertEquals(2, androidos.tasks.size)
        assertEquals(1, androidos.inProgressCount)
        assertEquals(1, androidos.doneCount)
        assertEquals(1, androidos.openCount)
        assertEquals(0, androidos.todoCount)

        val unassigned = projects.summaries.first { it.id == UiProjectSummary.UNASSIGNED_ID }
        assertEquals(listOf("task-4"), unassigned.tasks.map { it.id })
        assertEquals("Без проекта", unassigned.title)
    }

    @Test fun projectDetailTracksBoardMovesWithoutItsOwnStore() {
        fun projects(s: StudioUiState) = projectsFromBoard(s.board, s.projectsMeta)

        var state = reduceStudio(StudioScenario.CAPTURED.toUiState(), StudioAction.OpenProject("proj-remont"))
        assertEquals(listOf("task-2"), projects(state).openProject()?.tasks?.map { it.id })
        assertEquals("TODO", projects(state).openProject()?.tasks?.single()?.status)

        // A status change made through the project detail is the board's
        // MoveTask: the derived detail and counts follow it on the next frame.
        state = reduceStudio(state, StudioAction.MoveTask("task-2", "DONE"))
        assertEquals("DONE", projects(state).openProject()?.tasks?.single()?.status)
        val remont = projects(state).summaries.first { it.id == "proj-remont" }
        assertEquals(0, remont.todoCount)
        assertEquals(1, remont.doneCount)

        // Deleting the open project's only task closes the detail by derivation.
        state = reduceStudio(state, StudioAction.DeleteTask("task-2"))
        assertEquals(listOf(UiProjectSummary("proj-remont", "Ремонт")), projects(state).summaries.filter { it.id == "proj-remont" })

        state = reduceStudio(state, StudioAction.CloseProject)
        assertEquals(null, projects(state).openProject())
        assertEquals(state, reduceStudio(state, StudioAction.OpenProject("missing")))
    }

    @Test fun calendarNoteFlowsThroughProjectsMeta() {
        val state = StudioScenario.CAPTURED.toUiState()
        val noted = reduceStudio(state, StudioAction.AddToCalendar("task-2"))
        assertTrue(noted.projectsMeta.calendarNote.orEmpty().contains("task-2"))
        assertEquals("Демо-календарь", noted.projectsMeta.calendarLabel)
        assertEquals(null, reduceStudio(noted, StudioAction.DismissNote).projectsMeta.calendarNote)
    }
}
