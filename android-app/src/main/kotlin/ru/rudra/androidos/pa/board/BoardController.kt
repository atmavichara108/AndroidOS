package ru.rudra.androidos.pa.board

import ru.rudra.androidos.pa.data.EntityRow
import ru.rudra.androidos.pa.data.PaDatabase
import ru.rudra.androidos.pa.data.RoomLocalStore
import ru.rudra.androidos.pa.domain.intent.RecurrenceRule
import ru.rudra.androidos.pa.domain.model.Change
import ru.rudra.androidos.pa.domain.model.ChangeOperation
import ru.rudra.androidos.pa.domain.model.RetentionClass
import java.time.Instant
import java.util.UUID

/**
 * The board's write path, extracted from the activity (register M-1, first
 * cut): workflow status moves with a version bump and a change log record,
 * tombstone delete, and the recurring spawn on DONE. Owns its background
 * thread like the host functions it replaces, so composable UI code stays
 * free of persistence logic and this class is testable without an Activity.
 */
class BoardController(
    private val db: PaDatabase,
    private val store: RoomLocalStore,
    private val deviceId: String,
) {

    /**
     * Sets an approved TASK's workflow `status` attribute (TODO / IN_PROGRESS /
     * DONE) and records the change, bumping the entity version. Used by the
     * board's MoveTask and by Today's complete-task (status=DONE). Calls
     * [onDone] on the worker thread when the transaction is settled.
     */
    fun setTaskStatus(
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
                                        // Self-describing patch: the full next-occurrence
                                        // attrs plus entityStatus, so materialization
                                        // reproduces the row instead of clobbering it.
                                        patch = buildMap {
                                            put("kind", "TASK")
                                            put("entityStatus", "APPROVED")
                                            nextAttrs.keys().asSequence().forEach { k ->
                                                put(k, nextAttrs.optString(k))
                                            }
                                        },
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

    /** Entity tombstone for the board's Удалить; mirrors deleteInboxItem minus audio. */
    fun deleteTask(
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
}
