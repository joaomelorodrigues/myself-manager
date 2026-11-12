package com.myself.app.mente

import androidx.test.core.app.ApplicationProvider
import com.myself.app.platform.filesPath
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = android.app.Application::class)
class MenteFinishTest {
    private fun model(): MenteViewModel {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        MenteStore(app.filesPath).write(MenteFile())
        return MenteViewModel(app)
    }

    @Test
    fun aResultFromAnotherRoundIsIgnored() {
        val model = model()
        model.play("stroop")
        model.finish("nback", 0, PlayResult(1.0, "N 1", 1))
        assertEquals("play", model.ui.value.page)
        assertEquals(0, model.ui.value.file.attempts.size)
        model.finish("stroop", 0, PlayResult(120.0, "18/20 · efeito 120 ms", 1500))
        assertEquals("hub", model.ui.value.page)
        assertEquals("stroop", model.ui.value.file.attempts.single().exercise)
    }

    @Test
    fun nothingIsSavedWhileTheLeaveDialogIsOpen() {
        val model = model()
        model.play("gono")
        model.engage()
        model.back()
        assertEquals(true, model.ui.value.confirmLeave)
        model.finish("gono", 0, PlayResult(0.0, "Erros no vermelho 0", 900))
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
