package io.github.jonassjoh.kronaby.android.modules.timing

import io.github.jonassjoh.kronaby.android.app.LabState
import io.github.jonassjoh.kronaby.android.dial.TimingDisplay
import io.github.jonassjoh.kronaby.android.modules.ModuleEnvironment
import io.github.jonassjoh.kronaby.android.modules.WatchModule
import io.github.jonassjoh.kronaby.android.persistence.ModuleConfiguration
import io.github.jonassjoh.kronaby.android.persistence.TestPreferences
import io.github.jonassjoh.kronaby.android.persistence.WatchActionStore
import io.github.jonassjoh.kronaby.core.actions.ActionAssignment
import io.github.jonassjoh.kronaby.core.actions.ActionTrigger
import io.github.jonassjoh.kronaby.core.actions.WatchAction
import io.github.jonassjoh.kronaby.core.compatibility.DeviceInformation
import io.github.jonassjoh.kronaby.core.connection.SessionState
import io.github.jonassjoh.kronaby.core.connection.WatchSession
import io.github.jonassjoh.kronaby.core.connection.WatchTransport
import io.github.jonassjoh.kronaby.core.dial.HandAngles
import io.github.jonassjoh.kronaby.core.protocol.MessagePack
import io.github.jonassjoh.kronaby.core.protocol.WatchButton
import io.github.jonassjoh.kronaby.core.protocol.WatchButtonEvent
import io.github.jonassjoh.kronaby.core.protocol.WatchGesture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class StopwatchModuleTest {
    @Test
    fun aPressPausesAndTheNextOneGoesOnFromThere() = runTest {
        val fixture = connected(press = "PAUSE")
        fixture.press()
        advanceTimeBy(65_000)
        fixture.press()
        assertFalse(fixture.stopwatch.running)
        advanceTimeBy(20_000)
        assertEquals(listOf(HandAngles(6, 30)), fixture.display.shown.single())
        assertEquals(1, fixture.display.restored)

        fixture.press()
        advanceTimeBy(5_000)
        assertEquals(70_000, fixture.stopwatch.elapsed)
        fixture.press()
        advanceTimeBy(20_000)
        assertEquals(listOf(HandAngles(6, 60)), fixture.display.shown.last())
    }

    @Test
    fun withStopTheNextPressStartsAtZero() = runTest {
        val fixture = connected()
        fixture.press()
        advanceTimeBy(65_000)
        fixture.press()
        advanceTimeBy(20_000)
        fixture.press()
        advanceTimeBy(5_000)
        assertEquals(5_000, fixture.stopwatch.elapsed)
    }

    @Test
    fun aQuickPauseAndResumeKeepsTheLiveHands() = runTest {
        val fixture = connected(press = "PAUSE", live = true)
        fixture.press()
        advanceTimeBy(10_000)
        fixture.press()
        advanceTimeBy(100)
        fixture.press()
        advanceTimeBy(5_000)
        val before = fixture.display.shown.size
        advanceTimeBy(30_000)
        assertTrue(fixture.display.shown.size >= before + 20)
        fixture.press()
        advanceTimeBy(60_000)
        assertFalse(fixture.stopwatch.working)
    }

    @Test
    fun resetDuringTheLiveDisplaysOwnWriteCountsAndShowsTheTimeItHad() = runTest {
        val fixture = connected(press = "PAUSE", live = true)
        fixture.press()
        advanceTimeBy(125_000)
        while (!fixture.display.working) advanceTimeBy(10)
        val had = fixture.stopwatch.elapsed
        fixture.pressReset()
        assertFalse(fixture.stopwatch.running)
        assertEquals(0, fixture.stopwatch.elapsed)
        val shownBefore = fixture.display.shown.size
        advanceTimeBy(60_000)
        val seconds = (had / 1000 % 60).toInt()
        assertEquals(listOf(listOf(HandAngles(12, seconds * 6))), fixture.display.shown.drop(shownBefore))
        assertFalse(fixture.stopwatch.working)

        // Zero again: the next press starts a new run.
        fixture.press()
        advanceTimeBy(1_000)
        assertEquals(1_000, fixture.stopwatch.elapsed)
        fixture.stopwatch.deactivate()
    }

    @Test
    fun aWatchBusyWithSomethingElseTakesNoReset() = runTest {
        val fixture = connected()
        fixture.press()
        advanceTimeBy(5_000)
        fixture.busy = true
        fixture.pressReset()
        assertTrue(fixture.stopwatch.running)
    }

    @Test
    fun wholeHoursGoToTheSmallDialOnlyWhenWantedAndPossible() = runTest {
        val fixture = connected(hours = true)
        fixture.display.hourHand = HandAngles(12, 12)
        fixture.press()
        advanceTimeBy(3_600_000)
        fixture.press()
        advanceTimeBy(20_000)
        assertEquals(listOf(HandAngles(0, 0), HandAngles(12, 12)), fixture.display.shown.last())

        fixture.display.hourHand = null
        fixture.press()
        advanceTimeBy(5_000)
        fixture.press()
        advanceTimeBy(20_000)
        assertEquals(listOf(HandAngles(0, 30)), fixture.display.shown.last())
    }

    @Test
    fun aDisabledStopwatchIsNotReset() = runTest {
        val fixture = connected()
        fixture.press()
        advanceTimeBy(5_000)
        fixture.disabled += WatchAction.STOPWATCH
        fixture.pressReset()
        assertTrue(fixture.stopwatch.running)
        assertEquals(listOf("Stopwatch not reset: the action Stopwatch is disabled"), fixture.logged)
    }

    @Test
    fun onlyTheRunningStopwatchConfirmsTheReset() {
        val group = StopwatchGroup()
        val stopped = FakeStopwatch(WatchAction.STOPWATCH, running = false, elapsed = 5)
        val running = FakeStopwatch(WatchAction.STOPWATCH.instance(2), running = true, elapsed = 3)
        val gone = FakeStopwatch(WatchAction.STOPWATCH.instance(3), running = true, elapsed = 9)
        listOf(gone, stopped, running).forEach(group::add)
        assertTrue(group.reset { it != gone.action })
        assertEquals(listOf(false), stopped.resets)
        assertEquals(listOf(true), running.resets)
        assertEquals(emptyList(), gone.resets)
        assertFalse(group.reset { false })
    }

    private class FakeStopwatch(
        override val action: WatchAction,
        override val running: Boolean,
        override val elapsed: Long,
    ) : ResettableStopwatch {
        override val writing = false
        val resets = mutableListOf<Boolean>()

        override fun reset(confirm: Boolean) {
            resets += confirm
        }
    }

    private suspend fun TestScope.connected(
        press: String = "STOP",
        live: Boolean = false,
        hours: Boolean = false,
    ): Fixture = Fixture(backgroundScope, { testScheduler.currentTime }, press, live, hours).also {
        it.connect()
        it.settle = { runCurrent() }
    }

    private class Fixture(scope: CoroutineScope, now: () -> Long, press: String, live: Boolean, hours: Boolean) {
        val display = Display()
        val logged = mutableListOf<String>()
        val disabled = mutableSetOf<WatchAction>()
        var busy = false
        var settle: () -> Unit = {}
        private val stopwatchTrigger = ActionTrigger(WatchButton.CROWN, WatchGesture.PRESS)
        private val resetTrigger = ActionTrigger(WatchButton.CROWN, WatchGesture.DOUBLE_PRESS)
        private val environment = ModuleEnvironment(
            state = MutableStateFlow(LabState(connection = SessionState.READY)),
            scope = scope,
            busy = { busy || display.working },
            disconnecting = { false },
            execute = { action, block ->
                (action !in disabled).also { if (it) block() }
            },
            changed = {},
            report = {},
            reportResource = {},
            log = { logged += it },
            failConnection = {},
        )
        val stopwatch = StopwatchModule(environment, display, now = now)
        private val reset = StopwatchResetModule(environment)
        private val session = WatchSession(Transport()) {}

        init {
            val store = WatchActionStore(TestPreferences().instance)
            store.edit(
                write = ModuleConfiguration {
                    it.string("stopwatch.press", press)
                    it.boolean("stopwatch.live", live)
                    it.boolean("stopwatch.hours", hours)
                },
            )
            stopwatch.load(store)
        }

        suspend fun connect() {
            session.connect()
            stopwatch.bind(session)
            reset.bind(session)
        }

        fun press() = press(stopwatch, stopwatchTrigger)

        fun pressReset() = press(reset, resetTrigger)

        private fun press(module: WatchModule, trigger: ActionTrigger) {
            module.onEvent(
                WatchButtonEvent(trigger.button.wireId, trigger.gesture.wireId),
                ActionAssignment(trigger, module.action),
            )
            settle()
        }
    }

    /** Writes take a while, like on the watch. */
    private class Display : TimingDisplay {
        override val mainDialWritable = true
        override var working = false
        var hourHand: HandAngles? = null
        val shown = mutableListOf<List<HandAngles>>()
        var restored = 0

        override fun hourHand(millis: Long): HandAngles? = hourHand

        override suspend fun showMainHands(hands: HandAngles, owner: WatchAction) = showHands(listOf(hands), owner)

        override suspend fun showHands(hands: List<HandAngles>, owner: WatchAction): Boolean {
            working = true
            try {
                delay(WRITE_MILLIS)
                shown += hands
            } finally {
                working = false
            }
            return true
        }

        override suspend fun restore(owner: WatchAction, cleanup: Boolean): Boolean {
            delay(WRITE_MILLIS)
            restored++
            return true
        }

        override fun keepTemporaryDisplayAwake(owner: WatchAction, seconds: Int) = true
    }

    private class Transport : WatchTransport {
        override var isConnected = false
        override val deviceInformation = DeviceInformation(null, null)
        private val responses = ArrayDeque(
            listOf(
                MessagePack.encode(mapOf(0 to mapOf(200 to "button"))),
                MessagePack.encode(mapOf(0 to null)),
            ),
        )

        override suspend fun connect() {
            isConnected = true
        }

        override suspend fun writeCommand(bytes: ByteArray) {}

        override suspend fun readCommand() = responses.removeFirst()

        override fun close() {
            isConnected = false
        }
    }

    private companion object {
        const val WRITE_MILLIS = 200L
    }
}
