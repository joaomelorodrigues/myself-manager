package com.myselfmanager.app.workout

import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WorkoutStoreTest {
    @AfterTest
    fun tearDown() {
        restoreFileSystem()
    }

    @Test
    fun discardRemovesOnlyAnUnfinishedSession() {
        val root = useFakeFileSystem()
        val store = WorkoutStore(root)
        val open = WorkoutSession(date = "2026-11-11", week = 1, day = "A", startedAt = "2026-11-11T18:00:00Z")
        val done = WorkoutSession(date = "2026-11-10", week = 1, day = "B", finishedAt = "2026-11-10T19:00:00Z")
        store.save(open)
        store.save(done)
        store.discard(open)
        store.discard(done)
        assertNull(store.find("2026-11-11", "A"))
        assertNotNull(store.find("2026-11-10", "B"))
    }
}
