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

    // Filter chips / projects window: every approved PROJECT (even with zero
    // tasks — an empty project must still be visible), plus project ids on
    // cards that no PROJECT entity resolves (raw-id label from the card).
    val optionsById = LinkedHashMap(projectTitleById)
    rows.forEach { (_, card) ->
        card.projectId?.let { pid -> optionsById.putIfAbsent(pid, card.project ?: pid) }
    }
    val projectOptions = optionsById.map { (id, label) -> UiProjectOption(id, label) }

    return UiTaskBoardState(title = title, columns = columns, projectOptions = projectOptions)
}
