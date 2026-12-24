package ru.rudra.androidos.pa.domain.intent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ClarificationPlannerTest {

    private val noProject = ProjectResolution(ProjectAttachment.NONE)

    @Test
    fun `unknown kind asks what it is`() {
        val guess = IntentGuess(IntentKind.NO_INTENT, 0.0, emptySet())
        val q = ClarificationPlanner.plan(guess, noProject)
        assertEquals(listOf(ClarificationQuestion.KIND), q)
    }

    @Test
    fun `low confidence unattached task asks project and recurring`() {
        val guess = IntentGuess(IntentKind.TASK, 0.5, setOf("купить"))
        val q = ClarificationPlanner.plan(guess, noProject)
        assertTrue(ClarificationQuestion.PROJECT in q)
        assertTrue(ClarificationQuestion.RECURRING in q)
    }

    @Test
    fun `task attached to known project still asks project and recurring`() {
        // Attachment is a user choice: the resolver's answer only seeds the panel.
        val guess = IntentGuess(IntentKind.TASK, 0.5, setOf("купить"))
        val attached = ProjectResolution(ProjectAttachment.KNOWN, projectId = "p1")
        val q = ClarificationPlanner.plan(guess, attached)
        assertTrue(ClarificationQuestion.PROJECT in q)
        assertTrue(ClarificationQuestion.RECURRING in q)
    }

    @Test
    fun `high confidence task asks project and recurring`() {
        // Rule-based classifier is usually confident; project/recurrence remain
        // interactive choices, so a task always asks both (device request).
        val guess = IntentGuess(IntentKind.TASK, 0.9, setOf("купить"))
        val q = ClarificationPlanner.plan(guess, noProject)
        assertTrue(ClarificationQuestion.PROJECT in q)
        assertTrue(ClarificationQuestion.RECURRING in q)
    }

    @Test
    fun `new project task asks project and recurring`() {
        val guess = IntentGuess(IntentKind.TASK, 0.5, setOf("сделать"))
        val newProject = ProjectResolution(ProjectAttachment.NEW)
        val q = ClarificationPlanner.plan(guess, newProject)
        assertTrue(ClarificationQuestion.PROJECT in q)
        assertTrue(ClarificationQuestion.RECURRING in q)
    }

    @Test
    fun `low confidence habit asks only kind`() {
        // Low confidence for any kind asks to confirm the kind; HABIT is not
        // task-like, so no PROJECT/RECURRING question is added.
        val guess = IntentGuess(IntentKind.HABIT, 0.4, setOf("ежедневно"))
        val q = ClarificationPlanner.plan(guess, noProject)
        assertEquals(listOf(ClarificationQuestion.KIND), q)
    }

    @Test
    fun `high confidence non-task asks nothing`() {
        // A confidently-classified EVENT above threshold needs no confirmation.
        val guess = IntentGuess(IntentKind.EVENT, 0.9, setOf("встреча"))
        val q = ClarificationPlanner.plan(guess, noProject)
        assertTrue(q.isEmpty())
    }

    @Test
    fun `low confidence event asks kind`() {
        // The device finding: a low-confidence EVENT should offer to confirm
        // its type instead of silently committing the guess.
        val guess = IntentGuess(IntentKind.EVENT, 0.5, setOf("встреча"))
        val q = ClarificationPlanner.plan(guess, noProject)
        assertEquals(listOf(ClarificationQuestion.KIND), q)
    }

    @Test
    fun `custom threshold changes kind gating only`() {
        val guess = IntentGuess(IntentKind.EVENT, 0.7, setOf("встреча"))
        val strict = ClarificationPlanner.plan(guess, noProject, threshold = 0.8)
        assertTrue(ClarificationQuestion.KIND in strict)
        val loose = ClarificationPlanner.plan(guess, noProject, threshold = 0.5)
        assertTrue(loose.isEmpty())
    }

    @Test
    fun `task project and recurring asked regardless of threshold`() {
        val confident = IntentGuess(IntentKind.TASK, 0.9, setOf("купить"))
        assertTrue(ClarificationPlanner.plan(confident, noProject, threshold = 0.5).isNotEmpty())
        assertTrue(ClarificationPlanner.plan(confident, noProject, threshold = 0.95).isNotEmpty())
    }
}