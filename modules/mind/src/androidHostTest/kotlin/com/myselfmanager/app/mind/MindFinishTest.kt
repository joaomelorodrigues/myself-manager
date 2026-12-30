package com.myselfmanager.app.mind

import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.platform.filesPath
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class MindFinishTest {
    private fun model(): MindViewModel {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        MindStore(app.filesPath).write(MindFile())
        return MindViewModel(app)
    }

    @Test
    fun aResultFromAnotherRoundIsIgnored() {
        val model = model()
        model.play("stroop")
        model.finish("nback", 0, PlayResult(1.0, "N 1", 1))
        assertEquals("play", model.ui.value.page)
        assertEquals(0, model.ui.value.file.attempts.size)
        model.finish("stroop", 0, PlayResult(120.0, "18/20 · effect 120 ms", 1500))
        assertEquals("hub", model.ui.value.page)
        assertEquals("stroop", model.ui.value.file.attempts.single().exercise)
    }

    @Test
    fun whatASyncBroughtBackMeanwhileStays() {
        val model = model()
        val store = MindStore(ApplicationProvider.getApplicationContext<android.app.Application>().filesPath)
        val back = MindAttempt("nback", "2026-12-13T10:00:00Z", 2.0, "N 2", 2)
        model.play("stroop")
        store.update { it.copy(attempts = listOf(back)) }
        model.finish("stroop", 0, PlayResult(120.0, "18/20 · effect 120 ms", 1500))
        assertEquals(listOf("nback", "stroop"), store.read().attempts.map { it.exercise })
        model.savePlaces(listOf("Kitchen"))
        assertEquals(2, store.read().attempts.size)
    }

    @Test
    fun nothingIsSavedWhileTheLeaveDialogIsOpen() {
        val model = model()
        model.play("gono")
        model.engage()
        model.back()
        assertEquals(true, model.ui.value.confirmLeave)
        model.finish("gono", 0, PlayResult(0.0, "Red taps 0", 900))
        assertEquals(0, model.ui.value.file.attempts.size)
    }

    @Test
    fun aSecondTapInTheSameSessionStepIsNotSavedUnderTheNextExercise() {
        val model = model()
        model.startSession()
        val first = model.ui.value.exerciseId
        val step = model.ui.value.step
        model.finish(first, step, PlayResult(3.0, "3 min", 3))
        val saved = model.ui.value.file.attempts.size
        model.finish(first, step, PlayResult(3.0, "3 min", 3))
        assertEquals(saved, model.ui.value.file.attempts.size)
    }
}
