package ir.vandad.note.whisper

import android.net.Uri
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WhisperJobManagerTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val uri: Uri = Uri.parse("content://notes.test/audio/lecture.mp3")
    private val model = WhisperModelInfo(
        name = "ggml-small.bin",
        sizeBytes = 487L * 1024 * 1024,
        path = "/data/user/0/ir.vandad.note/files/whisper/ggml-model.bin",
    )

    private class Env(
        val manager: WhisperJobManager,
        val engine: FakeWhisperEngine,
        val decoder: FakeAudioDecoder,
        val notifier: FakeNotifier,
        val workRoot: File,
    )

    private fun TestScope.newEnv(
        modelProvider: () -> WhisperModelInfo? = { model },
        engine: FakeWhisperEngine = FakeWhisperEngine(),
        decoder: FakeAudioDecoder = FakeAudioDecoder(),
        notifier: FakeNotifier = FakeNotifier(),
        copier: suspend (Uri, File) -> Unit = { _, dest ->
            dest.parentFile?.mkdirs()
            dest.writeText("fake audio bytes")
        },
    ): Env {
        val workRoot = temp.newFolder()
        val manager = WhisperJobManager(
            modelInfoProvider = modelProvider,
            engineProvider = { engine },
            decoder = decoder,
            audioCopier = copier,
            workDirProvider = { workRoot },
            notifier = notifier,
            jobDispatcher = StandardTestDispatcher(testScheduler),
        )
        return Env(manager, engine, decoder, notifier, workRoot)
    }

    private fun assertWorkDirClean(env: Env) {
        val leftovers = env.workRoot.listFiles()?.map { it.name }.orEmpty()
        assertTrue("work directories were not cleaned: $leftovers", leftovers.isEmpty())
    }

    @Test
    fun successfulJobRunsAllStagesReportsProgressAndCleansUp() = runTest {
        val env = newEnv()
        val gate = CompletableDeferred<Unit>()
        env.engine.beforeTranscribe = { index -> if (index == 0) gate.await() }
        val states = mutableListOf<WhisperJobState>()
        val collector = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            env.manager.state.toList(states)
        }

        assertTrue(env.manager.start(uri, "voice.mp3", WhisperLanguage.PERSIAN))

        val working = env.manager.state.value as WhisperJobState.Working
        assertEquals("voice.mp3", working.audioName)
        assertEquals(WhisperLanguage.PERSIAN, working.language)
        assertEquals(WhisperStage.TRANSCRIBING, working.stage)
        assertEquals(1, working.chunkIndex)
        assertEquals(2, working.chunkCount)
        assertEquals(0.15f, working.progress, 0.0001f)
        assertEquals(1, env.notifier.starts)
        assertEquals(0, env.notifier.stops)

        gate.complete(Unit)
        advanceUntilIdle()

        val done = env.manager.state.value as WhisperJobState.Done
        assertEquals("voice.mp3", done.audioName)
        assertEquals(WhisperLanguage.PERSIAN, done.language)
        assertEquals("chunk-1 متن chunk-2 متن", done.text)

        assertEquals(1, env.engine.openCount)
        assertEquals(listOf(model.path), env.engine.openedModels)
        assertEquals(
            listOf("chunk-1.wav" to "fa", "chunk-2.wav" to "fa"),
            env.engine.transcribeCalls,
        )
        assertEquals(1, env.engine.closedCount)
        assertEquals(1, env.notifier.stops)
        assertEquals(1, env.decoder.decodeCalls)
        assertEquals("fake audio bytes".length.toLong(), env.decoder.lastInputLength)
        assertWorkDirClean(env)

        val workingStates = states.filterIsInstance<WhisperJobState.Working>()
        assertTrue(workingStates.any { it.stage == WhisperStage.COPYING })
        assertTrue(workingStates.any { it.stage == WhisperStage.DECODING })
        assertTrue(workingStates.any { it.stage == WhisperStage.LOADING_MODEL })
        assertTrue(workingStates.any { it.stage == WhisperStage.TRANSCRIBING })
        val progresses = workingStates.map { it.progress }
        assertTrue(progresses.zipWithNext().all { (a, b) -> b >= a - 0.0001f })
        assertTrue(progresses.last() == 1f)

        env.manager.clearFinished()
        assertEquals(WhisperJobState.Idle, env.manager.state.value)
        collector.cancel()
    }

    @Test
    fun cancelDuringNativeChunkWaitsForChunkThenEndsCancelledWithoutNextChunk() = runTest {
        val env = newEnv()
        val gate = CompletableDeferred<Unit>()
        env.engine.beforeTranscribe = { index ->
            if (index == 0) withContext(NonCancellable) { gate.await() }
        }

        assertTrue(env.manager.start(uri, "lecture.m4a", WhisperLanguage.ENGLISH))
        env.manager.cancel()

        val cancelling = env.manager.state.value as WhisperJobState.Working
        assertTrue(cancelling.cancelling)
        assertEquals(1, env.engine.transcribeCalls.size)
        assertEquals(0, env.notifier.stops)

        gate.complete(Unit)
        advanceUntilIdle()

        assertEquals(WhisperJobState.Cancelled("lecture.m4a"), env.manager.state.value)
        assertEquals(1, env.engine.transcribeCalls.size)
        assertEquals("en", env.engine.transcribeCalls.single().second)
        assertEquals(1, env.engine.closedCount)
        assertEquals(1, env.notifier.stops)
        assertWorkDirClean(env)
    }

    @Test
    fun cancelBetweenChunksStopsBeforeTheNextChunkStarts() = runTest {
        val env = newEnv()
        val gate = CompletableDeferred<Unit>()
        env.engine.beforeTranscribe = { index ->
            if (index == 1) withContext(NonCancellable) { gate.await() }
        }

        assertTrue(env.manager.start(uri, "two-parts.wav", WhisperLanguage.AUTO))
        advanceUntilIdle()
        // First chunk finished and the second is now suspended in the engine.
        assertEquals(2, env.engine.transcribeCalls.size)
        env.manager.cancel()
        gate.complete(Unit)
        advanceUntilIdle()

        assertTrue(env.manager.state.value is WhisperJobState.Cancelled)
        assertEquals(2, env.engine.transcribeCalls.size)
        assertEquals(1, env.engine.closedCount)
        assertEquals(1, env.notifier.stops)
        assertWorkDirClean(env)
    }

    @Test
    fun missingModelFailsWithoutServiceOrEngine() = runTest {
        val env = newEnv(modelProvider = { null })

        assertFalse(env.manager.start(uri, "voice.mp3", WhisperLanguage.AUTO))

        val failed = env.manager.state.value as WhisperJobState.Failed
        assertEquals(WhisperJobManager.MISSING_MODEL_MESSAGE, failed.message)
        assertEquals("voice.mp3", failed.audioName)
        assertEquals(0, env.notifier.starts)
        assertEquals(0, env.engine.openCount)
        assertEquals(0, env.decoder.decodeCalls)
    }

    @Test
    fun foregroundServiceStartFailureFailsTheJobBeforeWorkStarts() = runTest {
        val notifier = FakeNotifier(startFailure = IllegalStateException("FGS denied"))
        val env = newEnv(notifier = notifier)

        assertFalse(env.manager.start(uri, "voice.mp3", WhisperLanguage.AUTO))

        val failed = env.manager.state.value as WhisperJobState.Failed
        assertEquals(WhisperJobManager.SERVICE_ERROR_MESSAGE, failed.message)
        assertEquals(1, notifier.starts)
        assertEquals(0, notifier.stops)
        assertEquals(0, env.engine.openCount)
        assertEquals(0, env.decoder.decodeCalls)
    }

    @Test
    fun secondStartIsRejectedWhileAJobIsWorking() = runTest {
        val env = newEnv()
        val gate = CompletableDeferred<Unit>()
        env.engine.beforeTranscribe = { gate.await() }

        assertTrue(env.manager.start(uri, "first.mp3", WhisperLanguage.PERSIAN))
        assertFalse(env.manager.start(uri, "second.mp3", WhisperLanguage.ENGLISH))
        assertEquals("first.mp3", (env.manager.state.value as WhisperJobState.Working).audioName)
        assertEquals(1, env.notifier.starts)

        env.manager.clearFinished()
        assertTrue(env.manager.state.value is WhisperJobState.Working)

        env.manager.cancel()
        gate.complete(Unit)
        advanceUntilIdle()
        assertTrue(env.manager.state.value is WhisperJobState.Cancelled)
        assertEquals(1, env.notifier.stops)
        assertWorkDirClean(env)
    }

    @Test
    fun audioCopierFailureReportsAudioErrorAndCleansUp() = runTest {
        val env = newEnv(copier = { _, _ -> throw IOException("cannot read uri") })

        assertTrue(env.manager.start(uri, "voice.mp3", WhisperLanguage.AUTO))
        advanceUntilIdle()

        val failed = env.manager.state.value as WhisperJobState.Failed
        assertEquals(WhisperJobManager.AUDIO_ERROR_MESSAGE, failed.message)
        assertEquals(0, env.engine.openCount)
        assertEquals(1, env.notifier.stops)
        assertWorkDirClean(env)
    }

    @Test
    fun decoderFailureReportsAudioErrorAndCleansUp() = runTest {
        val decoder = FakeAudioDecoder(failure = IOException("unsupported codec"))
        val env = newEnv(decoder = decoder)

        assertTrue(env.manager.start(uri, "voice.ogg", WhisperLanguage.AUTO))
        advanceUntilIdle()

        val failed = env.manager.state.value as WhisperJobState.Failed
        assertEquals(WhisperJobManager.AUDIO_ERROR_MESSAGE, failed.message)
        assertEquals(1, decoder.decodeCalls)
        assertEquals(0, env.engine.openCount)
        assertEquals(1, env.notifier.stops)
        assertWorkDirClean(env)
    }

    @Test
    fun engineLoadFailureReportsModelErrorAndCleansUp() = runTest {
        val engine = FakeWhisperEngine().apply { openError = IllegalStateException("bad ggml") }
        val env = newEnv(engine = engine)

        assertTrue(env.manager.start(uri, "voice.mp3", WhisperLanguage.AUTO))
        advanceUntilIdle()

        val failed = env.manager.state.value as WhisperJobState.Failed
        assertEquals(WhisperJobManager.MODEL_LOAD_ERROR_MESSAGE, failed.message)
        assertEquals(1, engine.openCount)
        assertEquals(0, engine.closedCount)
        assertEquals(1, env.notifier.stops)
        assertWorkDirClean(env)
    }

    @Test
    fun missingNativeLibraryReportsEngineUnavailable() = runTest {
        val engine = FakeWhisperEngine().apply { openError = UnsatisfiedLinkError("libwhisper.so") }
        val env = newEnv(engine = engine)

        env.manager.start(uri, "voice.mp3", WhisperLanguage.AUTO)
        advanceUntilIdle()

        val failed = env.manager.state.value as WhisperJobState.Failed
        assertEquals(WhisperJobManager.ENGINE_UNAVAILABLE_MESSAGE, failed.message)
        assertEquals(1, env.notifier.stops)
        assertWorkDirClean(env)
    }

    @Test
    fun emptyTranscriptAndTranscriptionErrorsFailWithFriendlyMessages() = runTest {
        val emptyEngine = FakeWhisperEngine().apply { transcript = { _, _ -> "   " } }
        val emptyEnv = newEnv(engine = emptyEngine)
        emptyEnv.manager.start(uri, "silent.wav", WhisperLanguage.AUTO)
        advanceUntilIdle()
        assertEquals(
            WhisperJobManager.EMPTY_TEXT_MESSAGE,
            (emptyEnv.manager.state.value as WhisperJobState.Failed).message,
        )
        assertEquals(1, emptyEngine.closedCount)
        assertWorkDirClean(emptyEnv)

        val failingEngine = FakeWhisperEngine().apply { transcript = { _, _ -> throw IllegalStateException("decode failed") } }
        val failingEnv = newEnv(engine = failingEngine)
        failingEnv.manager.start(uri, "voice.mp3", WhisperLanguage.AUTO)
        advanceUntilIdle()
        assertEquals(
            WhisperJobManager.TRANSCRIBE_ERROR_MESSAGE,
            (failingEnv.manager.state.value as WhisperJobState.Failed).message,
        )
        assertEquals(1, failingEngine.closedCount)
        assertEquals(1, failingEnv.notifier.stops)
        assertWorkDirClean(failingEnv)
    }

    @Test
    fun clearFinishedResetsFailedAndCancelledStatesToIdle() = runTest {
        val env = newEnv(modelProvider = { null })
        env.manager.start(uri, "voice.mp3", WhisperLanguage.AUTO)
        assertTrue(env.manager.state.value is WhisperJobState.Failed)
        env.manager.clearFinished()
        assertEquals(WhisperJobState.Idle, env.manager.state.value)
    }
}
