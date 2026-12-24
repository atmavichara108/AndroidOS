package ru.rudra.androidos.pa.ui

import ru.rudra.androidos.pa.domain.intent.RecurrenceRule
import ru.rudra.androidos.pa.domain.model.Entity

/** Maps approved domain entities into the presentation board without persistence concerns. */
fun approvedEntitiesToTaskBoard(
    entities: List<Entity>,
    title: String = "Tasks",
): UiTaskBoardState {
    val columns = linkedMapOf(
        "TODO" to "To do",
        "IN_PROGRESS" to "In progress",
        "DONE" to "Done",
    ).map { (id, label) -> UiTaskColumn(id, label) }.toMutableList()

    // Resolve a task's projectId to the project's human title when the PROJECT
    // entity is present (approval now creates real PROJECT entities), falling
    // back to the raw id so a task attached to an unknown project still reads.
    val projectTitleById = entities.asSequence()
        .filter { it.status.name == "APPROVED" && it.type.name == "PROJECT" }
        .mapNotNull { p -> p.attributes["title"]?.let { p.id to it } }
        .toMap()

    val rows = entities
        .asSequence()
        .filter { it.status.name == "APPROVED" && it.type.name == "TASK" }
        .map { entity ->
            val attrs = entity.attributes
            val status = attrs["status"]?.uppercase() ?: "TODO"
            val projectRef = attrs["projectId"] ?: attrs["project"]
            status to UiTaskCard(
                id = entity.id,
                title = attrs["title"] ?: "Untitled task",
                project = projectRef?.let { projectTitleById[it] ?: it },
                dueLabel = attrs["dueAt"],
                priority = attrs["priority"],
                projectId = projectRef,
                recurringLabel = RecurrenceRule.parse(attrs["recurring"])?.period?.labelRu,
            )
        }
        .toList()

    rows.forEach { (status, card) ->
        val index = columns.indexOfFirst { it.id == status }.let { if (it >= 0) it else 0 }
        columns[index] = columns[index].copy(cards = columns[index].cards + card)
    }

    // Filter chips: distinct projects actually present on the board, labels
    // resolved the same way the cards are.
    val projectOptions = rows.mapNotNull { (_, card) ->
        card.projectId?.let { it to (card.project ?: it) }
    }.distinctBy { it.first }.map { (id, label) -> UiProjectOption(id, label) }

    return UiTaskBoardState(title = title, columns = columns, projectOptions = projectOptions)
}
