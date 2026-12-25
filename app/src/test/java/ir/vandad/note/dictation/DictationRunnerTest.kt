package ir.vandad.note.dictation

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationRunnerTest {

    private fun runner(engine: FakeSpeechEngine, audio: FakeAudioInput) = DictationRunner(
        engineProvider = { engine },
        audioProvider = { audio },
        workerDispatcher = Dispatchers.Unconfined,
        callbackDispatcher = Dispatchers.Unconfined,
    )

    @Test
    fun streamsFramesAndSendsFinalWordsOnStop() {
        val engine = FakeSpeechEngine()
        val audio = FakeAudioInput()
        val session = engine.session
        session.finishUpdate = SpeechUpdate("پایان", isEndpoint = true)
        session.response = { frame ->
            SpeechUpdate(if (frame[0] > 0.15f) "سلام دنیا" else "سلام", isEndpoint = false)
        }
        val phases = mutableListOf<DictationPhase>()
        val updates = mutableListOf<SpeechUpdate>()
        val runner = runner(engine, audio)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        runner.start(scope, onUpdate = { updates += it }, onPhase = { phases += it })

        assertEquals(1, engine.openCount)
        assertTrue(audio.started)
        assertEquals(listOf(DictationPhase.LOADING, DictationPhase.LISTENING), phases)

        audio.emit(FloatArray(1600) { 0.1f })
        audio.emit(FloatArray(1600) { 0.2f })
        assertEquals(listOf(SpeechUpdate("سلام", false), SpeechUpdate("سلام دنیا", false)), updates)
        assertEquals(2, session.accepted.size)
        assertEquals(1600, session.accepted[0].size)

        runner.stop()
        scope.cancel()

        assertTrue(audio.stopped)
        assertTrue(audio.released)
        assertTrue(session.closed)
        assertEquals(SpeechUpdate("پایان", true), updates.last())
        assertEquals(DictationPhase.IDLE, phases.last())
        assertTrue(phases.indexOf(DictationPhase.LOADING) < phases.indexOf(DictationPhase.LISTENING))
    }

    @Test
    fun stopWithoutFramesStillFlushesEngineAndReturnsToIdle() {
        val engine = FakeSpeechEngine()
        val audio = FakeAudioInput()
        engine.session.finishUpdate = null
        val phases = mutableListOf<DictationPhase>()
        val updates = mutableListOf<SpeechUpdate>()
        val runner = runner(engine, audio)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        runner.start(scope, onUpdate = { updates += it }, onPhase = { phases += it })
        assertTrue(audio.started)
        runner.stop()
        scope.cancel()

        assertTrue(audio.stopped)
        assertTrue(audio.released)
        assertTrue(engine.session.closed)
        assertTrue(updates.isEmpty())
        assertEquals(
            listOf(DictationPhase.LOADING, DictationPhase.LISTENING, DictationPhase.IDLE),
            phases,
        )
        assertFalse(phases.contains(DictationPhase.ERROR))
    }

    @Test
    fun engineOpenFailureReportsErrorAndReleasesInput() {
        val engine = FakeSpeechEngine().apply { failOnOpen = IllegalStateException("model missing") }
        val audio = FakeAudioInput()
        val phases = mutableListOf<DictationPhase>()
        val updates = mutableListOf<SpeechUpdate>()
        val runner = runner(engine, audio)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        runner.start(scope, onUpdate = { updates += it }, onPhase = { phases += it })
        scope.cancel()

        assertEquals(1, engine.openCount)
        assertTrue(updates.isEmpty())
        assertEquals(DictationPhase.ERROR, phases.last())
        assertFalse(phases.contains(DictationPhase.IDLE))
        assertFalse(audio.started)
        assertTrue(audio.released)
    }

    @Test
    fun microphoneErrorStopsTheRunWithErrorAndClosesSession() {
        val engine = FakeSpeechEngine()
        val audio = FakeAudioInput()
        val phases = mutableListOf<DictationPhase>()
        val runner = runner(engine, audio)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)

        runner.start(scope, onUpdate = {}, onPhase = { phases += it })
        assertTrue(audio.started)
        audio.fail(IllegalStateException("read failed"))
        scope.cancel()

        assertEquals(DictationPhase.ERROR, phases.last())
        assertTrue(engine.session.closed)
        assertTrue(audio.released)
    }
}
