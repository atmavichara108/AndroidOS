package ru.rudra.androidos.pa.board

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import ru.rudra.androidos.pa.data.EntityRow
import ru.rudra.androidos.pa.data.PaDatabase
import ru.rudra.androidos.pa.data.RoomLocalStore
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Register M-2 first cut: the host write path (status moves, delete, recurring
 * spawn) tested without an Activity, over in-memory Room — the regression
 * shield the 2026-12-24 review asked for.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BoardControllerTest {

    private lateinit var db: PaDatabase
    private lateinit var controller: BoardController

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, PaDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        controller = BoardController(db, RoomLocalStore(db), deviceId = "test-device")
    }

    @After
    fun tearDown() {
        db.close()
    }

    private fun insertTask(id: String, recurring: String? = null, dueAt: String? = "2026-12-21", status: String = "TODO") {
        val attrs = JSONObject().apply {
            put("title", "Задача $id")
            put("status", status)
            dueAt?.let { put("dueAt", it) }
            recurring?.let { put("recurring", it) }
        }
        db.entityDao().insert(
            EntityRow(
                id = id,
                type = "TASK",
                schemaVersion = 1,
                attributesJson = attrs.toString(),
                status = "APPROVED",
                version = 1,
                deletedAt = null,
            )
        )
    }

    /** Runs [op]; the op must hand its [CountDownLatch] to the controller's onDone. */
    private fun run(op: (CountDownLatch) -> Unit) {
        val done = CountDownLatch(1)
        op(done)
        assertTrue(done.await(10, TimeUnit.SECONDS))
    }

    @Test
    fun `DONE on recurring task spawns next occurrence anchored on its own dueAt`() {
        insertTask("t1", recurring = "weekly", dueAt = "2026-12-21")
        run { done -> controller.setTaskStatus("t1", "DONE") { done.countDown() } }

        val spawned = db.entityDao().approved().filter { it.id != "t1" }
        assertEquals(1, spawned.size)
        val attrs = JSONObject(spawned.single().attributesJson)
        assertEquals("TODO", attrs.optString("status"))
        // Anchored on the completed occurrence's dueAt (2026-12-21 + 7d), not
        // on the run date — register M-8.
        assertEquals("2026-12-28", attrs.optString("dueAt"))
        assertEquals("weekly", attrs.optString("recurring"))
        val completed = db.entityDao().byId("t1")!!
        assertEquals("DONE", JSONObject(completed.attributesJson).optString("status"))
        assertEquals(2, completed.version)
    }

    @Test
    fun `DONE on non-recurring task spawns nothing`() {
        insertTask("t2", recurring = null, dueAt = "2026-12-21")
        run { done -> controller.setTaskStatus("t2", "DONE") { done.countDown() } }
        assertEquals(1, db.entityDao().approved().size)
    }

    @Test
    fun `delete tombstones only TASK rows`() {
        insertTask("t3")
        db.entityDao().insert(
            EntityRow(
                id = "p1",
                type = "PROJECT",
                schemaVersion = 1,
                attributesJson = JSONObject().put("title", "Проект").toString(),
                status = "APPROVED",
                version = 1,
                deletedAt = null,
            )
        )
        run { done -> controller.deleteTask("p1") { done.countDown() } }
        // A PROJECT row is not deletable from the board: untouched.
        assertNull(db.entityDao().byId("p1")!!.deletedAt)
        run { done -> controller.deleteTask("t3") { done.countDown() } }
        assertNotNull(db.entityDao().byId("t3")!!.deletedAt)
    }
}
