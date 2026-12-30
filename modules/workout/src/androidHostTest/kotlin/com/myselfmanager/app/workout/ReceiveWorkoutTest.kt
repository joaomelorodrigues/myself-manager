package com.myselfmanager.app.workout

import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.platform.deleteRecursively
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.watch.receiveWorkout
import com.myselfmanager.app.wearlink.WearJson
import com.myselfmanager.app.wearlink.WearSession
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** A workout from the watch leaves the Data Layer only once the phone has it: the watch reads that as "arrived". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class ReceiveWorkoutTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private var deleted = 0

    private fun receive(text: String) = runBlocking { receiveWorkout(app, text.encodeToByteArray()) { deleted++ } }

    @Before
    fun setUp() {
        (app.filesPath / "workouts").deleteRecursively()
    }

    @Test
    fun oneThePhoneCantReadStays() {
        assertFalse(receive("""{"from":"a newer watch app"}"""))
        assertEquals(0, deleted)
    }

    @Test
    fun aSavedOneGoesAndSoDoesTheSameAgain() {
        val session = WearJson.encodeSession(
            WearSession("2026-11-25", "UA", "my-watch1", startedAt = "2026-11-25T18:00:10+00:00", finishedAt = "2026-11-25T18:52:30+00:00"),
        )
        assertTrue(receive(session))
        assertEquals(1, deleted)
        assertEquals("2026-11-25", WorkoutStore(app.filesPath).list().single().date)
        assertFalse(receive(session))
        assertEquals(2, deleted)
    }
}
