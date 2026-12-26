package com.github.ljarka.radarek.core.data

import com.github.ljarka.radarek.core.model.BrokenConnection
import com.github.ljarka.radarek.core.model.ConnectionProblem
import com.github.ljarka.radarek.core.model.DataMode
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.SourceRun
import com.github.ljarka.radarek.core.model.WatchRule
import com.github.ljarka.radarek.core.sources.RemoteScraperException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class ConnectionDoctorTest {
    private val fixture = Fixture()

    @After
    fun tearDown() = fixture.database.close()

    private suspend fun connect() =
        fixture.settings.update { it.copy(dataMode = DataMode.SELF_HOSTED, serverUrl = "http://server") }

    private fun run(status: RunStatus, source: String = "server", code: Int? = null) =
        SourceRun(source, status, httpCode = code, ranAt = fixture.clock.instant())

    private suspend fun problem(vararg runs: SourceRun) = fixture.doctor.diagnose(runs.toList())?.problem

    @Test
    fun `no flights is an answer and not a problem`() = runTest {
        assertNull(problem(run(RunStatus.EMPTY, "ryanair")))
        assertNull(problem(run(RunStatus.STILL_SEARCHING)))
        assertNull(
            "one source answered",
            problem(run(RunStatus.EMPTY, "ryanair"), run(RunStatus.NETWORK_ERROR, "ignav")),
        )
        fixture.connectivity.online.value = false
        assertNull(problem(run(RunStatus.EMPTY, "ryanair")))
    }

    @Test
    fun `says which part of the way is broken`() = runTest {
        assertEquals(ConnectionProblem.SERVER_SILENT, problem(run(RunStatus.NETWORK_ERROR)))
        assertEquals(ConnectionProblem.SERVER_FAILED, problem(run(RunStatus.NETWORK_ERROR, code = 500)))
        assertEquals(ConnectionProblem.SERVER_REFUSES_KEY, problem(run(RunStatus.BLOCKED_403, code = 401)))
        assertEquals(ConnectionProblem.SOURCES_SILENT, problem(run(RunStatus.NETWORK_ERROR, "ryanair")))
        fixture.connectivity.online.value = false
        assertEquals(ConnectionProblem.NO_INTERNET, problem(run(RunStatus.NETWORK_ERROR)))
        assertEquals(ConnectionProblem.NO_INTERNET, problem(run(RunStatus.NETWORK_ERROR, "ryanair")))
        assertEquals(ConnectionProblem.SOURCES_SILENT, problem(run(RunStatus.BLOCKED_403, "ryanair")))
        connect()
        val throughServer = fixture.doctor.diagnose(listOf(run(RunStatus.NETWORK_ERROR, "ryanair")))
        assertEquals(BrokenConnection(ConnectionProblem.SOURCES_SILENT), throughServer)
    }

    /** What a screen shows while the connection changes. */
    private fun TestScope.answers(seen: MutableStateFlow<Boolean> = MutableStateFlow(true)): List<Boolean> {
        val answers = mutableListOf<Boolean>()
        backgroundScope.launch {
            fixture.doctor.untilConnected(seen, broken = { ok: Boolean ->
                if (ok) null else fixture.doctor.diagnose(RemoteScraperException(RunStatus.NETWORK_ERROR, null, "down"))
            }) { !fixture.server.down }.toList(answers)
        }
        runCurrent()
        return answers
    }

    @Test
    fun `asks again as soon as the internet is back`() = runTest {
        fixture.server.down = true
        fixture.connectivity.online.value = false
        val answers = answers()
        advanceTimeBy(3_600_000)
        assertEquals(listOf(false), answers)
        fixture.server.down = false
        fixture.connectivity.online.value = true
        runCurrent()
        assertEquals(listOf(false, true), answers)
    }

    @Test
    fun `asks again when the server answers, but only while somebody looks`() = runTest {
        connect()
        fixture.server.down = true
        val seen = MutableStateFlow(true)
        val answers = answers(seen)
        advanceTimeBy(60_000)
        assertEquals("a silent server is not given more searches", listOf(false), answers)
        seen.value = false
        fixture.server.down = false
        advanceTimeBy(600_000)
        assertEquals(listOf(false), answers)
        seen.value = true
        advanceTimeBy(30_000)
        assertEquals(listOf(false, true), answers)
    }

    @Test
    fun `a rule keeps the time of its last real check when the server is silent`() = runTest {
        connect()
        val id = fixture.watches.save(WatchRule(name = "Barcelona", origins = listOf("POZ"), maxPricePln = 200.0))
        fixture.scan.scan()
        val checked = fixture.watches.all().single().lastCheckedAt
        assertNull(fixture.doctor.outage.first())
        fixture.clock.now = fixture.clock.now.plusSeconds(7_200)
        fixture.server.down = true
        assertTrue("worth coming back soon", fixture.scan.scan())
        val rule = fixture.watches.all().single { it.id == id }
        assertEquals(checked, rule.lastCheckedAt)
        assertEquals(RunStatus.NETWORK_ERROR, rule.lastStatus)
        assertEquals(ConnectionProblem.SERVER_SILENT, fixture.doctor.outage.first()?.broken?.problem)
    }

    @Test
    fun `prices read before are found for the same search`() = runTest {
        fixture.prices.record(listOf(fixture.offer(300.0), fixture.offer(200.0, "BGY")))
        fixture.clock.now = fixture.clock.now.plusSeconds(3_600)
        fixture.prices.record(listOf(fixture.offer(250.0)))
        val query = SearchQuery(origins = listOf("POZ"), destinations = listOf("BCN"))
        assertEquals(listOf(250.0), fixture.prices.remembered(query).map { it.price })
        assertEquals(emptyList<Double>(), fixture.prices.remembered(query.copy(maxPricePln = 100.0)).map { it.price })
        assertEquals(2, fixture.prices.remembered(SearchQuery(origins = listOf("POZ"))).size)
    }
}
