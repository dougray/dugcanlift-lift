package com.dugcanlift.macrocalc

import org.robolectric.RobolectricTestRunner
import org.junit.runner.RunWith
import com.dugcanlift.macrocalc.data.AddedHeartRateDevice
import com.dugcanlift.macrocalc.data.HeartRateSetting
import com.dugcanlift.macrocalc.watchlink.WatchHeartRateLink
import com.dugcanlift.macrocalc.watchlink.WatchHeartRateRules
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A radio that throws where it is told to, and otherwise behaves as [FakeCentral]. */
class ThrowingCentral(
    private val inner: FakeCentral = FakeCentral(),
    var throwInRange: Boolean = false,
    var throwConnect: Boolean = false,
) : HeartRateConnecting {
    val connects get() = inner.connects
    val disconnects get() = inner.disconnects
    var inRangeAnswer by inner::inRangeAnswer
    var probe by inner::probe

    override suspend fun inRange(added: List<AddedHeartRateDevice>, withinMs: Long): List<AddedHeartRateDevice> {
        val answer = inner.inRange(added, withinMs)
        if (throwInRange) throw IllegalStateException("scan failed")
        return answer
    }

    override fun connect(address: String, allowed: List<AddedHeartRateDevice>?, onReading: (Int, Long) -> Unit) {
        inner.connect(address, allowed, onReading)
        if (throwConnect) throw SecurityException("BLUETOOTH_CONNECT revoked")
    }

    override fun disconnect() = inner.disconnect()

    fun deliver(bpm: Int, at: Long) = inner.deliver(bpm, at)
}

/** A watch link whose start or keepalive throws. */
class ThrowingWatch(
    private val inner: FakeWatch = FakeWatch(),
    var throwBegin: Boolean = false,
    var throwRefresh: Boolean = false,
) : WatchHeartRateLink {
    val begins get() = inner.begins
    val refreshes get() = inner.refreshes
    val ends get() = inner.ends
    var refreshCalls = 0

    override fun linkedName(): String? = inner.linkedName()
    override fun begin(onReading: (bpm: Int, atEpochSec: Long) -> Unit): Boolean {
        if (throwBegin) throw IllegalStateException("link closed")
        return inner.begin(onReading)
    }
    override fun refresh(): Boolean {
        refreshCalls++
        if (throwRefresh) throw IllegalStateException("send failed")
        return inner.refresh()
    }
    override fun end() = inner.end()

    fun deliver(bpm: Int, atEpochSec: Long) = inner.deliver(bpm, atEpochSec)
}

/**
 * A throw from the radio, the watch link or a reading never crashes a run: it is logged, the run
 * goes on, and a pick that throws leaves no live source (Health Connect fills the summary). Every
 * test runs in `backgroundScope`, which fails the test on any throw that escapes the controller.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RunHeartRateStrayErrorTest {
    private val polar = AddedHeartRateDevice("AA:BB:CC:DD:EE:01", "Polar H10")
    private val t0 = 1_762_800_000_000L
    private var now = t0
    private var clockThrows = false
    private val logged = ArrayList<Pair<String, Throwable>>()

    private fun controller(
        scope: CoroutineScope,
        central: HeartRateConnecting,
        watch: WatchHeartRateLink = WatchHeartRateLink.None,
        setting: HeartRateSetting = HeartRateSetting.Automatic,
        added: List<AddedHeartRateDevice> = listOf(polar),
    ) = RunHeartRateController(
        central, { setting }, { added }, watch, scope,
        clock = { if (clockThrows) throw IllegalStateException("clock") else now },
        log = { message, e -> logged.add(message to e) },
    )

    /** What Finish would take: no source and no readings is what sends it to Health Connect. */
    private fun assertNoLiveSource(c: RunHeartRateController) {
        assertNull(c.liveHeartRate(t0 + 1_000))
        val figures = c.beginFinish(t0)
        assertNotNull(figures) // Finish is not blocked
        assertNull(figures!!.sourceName)
        assertTrue(figures.readings.isEmpty())
        c.endFinish(t0)
    }

    @Test
    fun `a look that throws leaves the run with no live source and is logged`() = runTest {
        val central = ThrowingCentral(throwInRange = true).apply { inRangeAnswer = listOf(polar) }
        val c = controller(backgroundScope, central)
        c.onRunStarted(t0)
        runCurrent()
        assertEquals(1, logged.size)
        assertTrue(logged.single().second is IllegalStateException)
        assertTrue(central.connects.isEmpty())
        assertNoLiveSource(c)
        c.onRunStopped(t0) // the run still ends the ordinary way
    }

    @Test
    fun `a connect that throws is let go rather than left half connected`() = runTest {
        val central = ThrowingCentral(throwConnect = true).apply { inRangeAnswer = listOf(polar) }
        val c = controller(backgroundScope, central)
        c.onRunStarted(t0)
        runCurrent()
        assertEquals(listOf(polar.id), central.connects)
        assertEquals(1, central.disconnects) // the half-made connection is let go
        assertEquals(1, logged.size)
        central.deliver(140, t0 + 500) // a late reading from the radio reaches nothing
        assertNoLiveSource(c)
    }

    @Test
    fun `a watch start that throws leaves no live source, no keepalive and nothing to stop`() = runTest {
        val watch = ThrowingWatch(throwBegin = true)
        val c = controller(backgroundScope, ThrowingCentral(), watch, added = emptyList())
        c.onRunStarted(t0)
        runCurrent()
        assertEquals(1, logged.size)
        advanceTimeBy(5 * WatchHeartRateRules.KEEPALIVE_MS)
        assertEquals(0, watch.refreshCalls)
        assertNoLiveSource(c)
        c.onRunStopped(t0)
        assertEquals(0, watch.ends)
    }

    @Test
    fun `a keepalive that throws is skipped and the next minute asks again`() = runTest {
        val watch = ThrowingWatch(throwRefresh = true)
        val c = controller(backgroundScope, ThrowingCentral(), watch, added = emptyList())
        c.onRunStarted(t0)
        runCurrent()
        advanceTimeBy(WatchHeartRateRules.KEEPALIVE_MS + 1)
        assertEquals(1, watch.refreshCalls)
        assertEquals(1, logged.size)
        watch.throwRefresh = false
        advanceTimeBy(WatchHeartRateRules.KEEPALIVE_MS)
        assertEquals(2, watch.refreshCalls)
        assertEquals(1, watch.refreshes)
        // The watch is still the run's source, and readings still arrive.
        watch.deliver(150, now / 1000)
        assertEquals("150 bpm", c.liveHeartRate(now)?.number)
        c.onRunStopped(t0)
        assertEquals(1, watch.ends)
    }

    @Test
    fun `a reading that throws is dropped and the next one shows`() = runTest {
        val watch = ThrowingWatch()
        val c = controller(backgroundScope, ThrowingCentral(), watch, added = emptyList())
        c.onRunStarted(t0)
        runCurrent()
        clockThrows = true
        watch.deliver(150, now / 1000) // does not throw into the link
        assertEquals(1, logged.size)
        clockThrows = false
        watch.deliver(152, now / 1000)
        assertEquals("152 bpm", c.liveHeartRate(now)?.number)
    }

    @Test
    fun `a pick cancelled by the run ending is not logged as an error`() = runTest {
        val central = ThrowingCentral().apply { probe = CompletableDeferred() }
        val c = controller(backgroundScope, central)
        c.onRunStarted(t0)
        runCurrent()
        c.onRunStopped(t0) // Cancel during the three second look
        runCurrent()
        assertTrue(logged.toString(), logged.isEmpty())
    }
}
