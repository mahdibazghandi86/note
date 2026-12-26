package ir.vandad.note.ocr

import android.graphics.Bitmap
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class OcrJobManagerTest {

    private class FakeOcrEngine : OcrEngine {
        var beforeRecognize: (suspend () -> Unit)? = null
        var result = OcrResult("متن آزمایشی", OcrScript.PERSIAN, 2)
        var failure: Throwable? = null
        val calls = mutableListOf<OcrLanguage>()

        override suspend fun recognize(
            image: Bitmap,
            language: OcrLanguage,
            onProgress: (OcrStage, Float, Int, Int) -> Unit,
        ): OcrResult {
            calls += language
            beforeRecognize?.invoke()
            onProgress(OcrStage.LOADING_MODELS, 0.05f, 0, 0)
            onProgress(OcrStage.DETECTING, 0.2f, 0, 2)
            onProgress(OcrStage.RECOGNIZING, 0.6f, 1, 2)
            onProgress(OcrStage.RECOGNIZING, 0.9f, 2, 2)
            failure?.let { throw it }
            return result
        }
    }

    private fun bitmap(): Bitmap = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888)

    @Test
    fun successfulJobReportsStagesProgressAndDoneThenClears() = runTest {
        val engine = FakeOcrEngine()
        val manager = OcrJobManager({ engine }, StandardTestDispatcher(testScheduler))
        val states = mutableListOf<OcrJobState>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            manager.state.toList(states)
        }

        assertTrue(manager.start(bitmap(), OcrLanguage.AUTO))
        assertEquals(OcrJobState.Working(OcrLanguage.AUTO, OcrStage.PREPARING, 0f), manager.state.value)
        advanceUntilIdle()

        val done = manager.state.value as OcrJobState.Done
        assertEquals(OcrLanguage.AUTO, done.language)
        assertEquals(OcrScript.PERSIAN, done.script)
        assertEquals("متن آزمایشی", done.text)
        assertEquals(listOf(OcrLanguage.AUTO), engine.calls)

        val working = states.filterIsInstance<OcrJobState.Working>()
        assertTrue(working.any { it.stage == OcrStage.LOADING_MODELS })
        assertTrue(working.any { it.stage == OcrStage.DETECTING })
        assertTrue(working.any { it.stage == OcrStage.RECOGNIZING && it.boxCount == 2 && it.boxIndex == 2 })
        val progresses = working.map { it.progress }
        assertTrue(progresses.zipWithNext().all { (a, b) -> b >= a - 0.0001f })

        manager.clearFinished()
        assertEquals(OcrJobState.Idle, manager.state.value)
        collector.cancel()
    }

    @Test
    fun secondStartIsRejectedWhileWorkingAndCancelEndsCancelled() = runTest {
        val engine = FakeOcrEngine()
        val gate = CompletableDeferred<Unit>()
        engine.beforeRecognize = { gate.await() }
        val manager = OcrJobManager({ engine }, StandardTestDispatcher(testScheduler))

        assertTrue(manager.start(bitmap(), OcrLanguage.PERSIAN))
        runCurrent()
        assertEquals(1, engine.calls.size)
        assertFalse(manager.start(bitmap(), OcrLanguage.ENGLISH))

        manager.clearFinished()
        assertTrue(manager.state.value is OcrJobState.Working)

        manager.cancel()
        val cancelling = manager.state.value as OcrJobState.Working
        assertTrue(cancelling.cancelling)
        advanceUntilIdle()
        assertEquals(OcrJobState.Cancelled, manager.state.value)
        assertEquals(1, engine.calls.size)

        manager.clearFinished()
        assertEquals(OcrJobState.Idle, manager.state.value)
    }

    @Test
    fun cancelDuringNonCancellableInferenceWaitsThenEndsCancelledWithoutDone() = runTest {
        val engine = FakeOcrEngine()
        val gate = CompletableDeferred<Unit>()
        engine.beforeRecognize = { withContext(NonCancellable) { gate.await() } }
        val manager = OcrJobManager({ engine }, StandardTestDispatcher(testScheduler))

        assertTrue(manager.start(bitmap(), OcrLanguage.ENGLISH))
        runCurrent()
        manager.cancel()
        assertTrue((manager.state.value as OcrJobState.Working).cancelling)
        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(OcrJobState.Cancelled, manager.state.value)
        assertEquals(listOf(OcrLanguage.ENGLISH), engine.calls)
    }

    @Test
    fun failuresMapToFriendlyMessages() = runTest {
        val engine = FakeOcrEngine()
        val manager = OcrJobManager({ engine }, StandardTestDispatcher(testScheduler))

        engine.failure = IllegalStateException("onnx failed")
        manager.start(bitmap(), OcrLanguage.AUTO)
        advanceUntilIdle()
        assertEquals(
            OcrJobManager.RECOGNIZE_ERROR_MESSAGE,
            (manager.state.value as OcrJobState.Failed).message,
        )

        engine.failure = UnsatisfiedLinkError("libonnxruntime.so")
        manager.start(bitmap(), OcrLanguage.AUTO)
        advanceUntilIdle()
        assertEquals(
            OcrJobManager.ENGINE_UNAVAILABLE_MESSAGE,
            (manager.state.value as OcrJobState.Failed).message,
        )

        engine.failure = null
        engine.result = OcrResult("   ", OcrScript.UNKNOWN, 0)
        manager.start(bitmap(), OcrLanguage.AUTO)
        advanceUntilIdle()
        assertEquals(
            OcrJobManager.EMPTY_TEXT_MESSAGE,
            (manager.state.value as OcrJobState.Failed).message,
        )
    }

    @Test
    fun clearFinishedResetsFailedAndCancelledButNotWorking() = runTest {
        val engine = FakeOcrEngine().apply { failure = IllegalStateException("bad") }
        val manager = OcrJobManager({ engine }, StandardTestDispatcher(testScheduler))
        manager.start(bitmap(), OcrLanguage.AUTO)
        advanceUntilIdle()
        assertTrue(manager.state.value is OcrJobState.Failed)
        manager.clearFinished()
        assertEquals(OcrJobState.Idle, manager.state.value)
    }
}
