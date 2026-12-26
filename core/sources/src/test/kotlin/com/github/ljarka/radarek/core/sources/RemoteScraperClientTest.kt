package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.DealReason
import com.github.ljarka.radarek.core.model.Idea
import com.github.ljarka.radarek.core.model.IdeaStatus
import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.SocketPolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The JSON in `src/test/resources/server` is also checked by the server's own tests. */
class RemoteScraperClientTest {
    private val server = MockWebServer()
    private val client = HttpRemoteScraperClient(OkHttpClient())
    private lateinit var access: ServerAccess

    @Before
    fun setUp() {
        server.start()
        access = ServerAccess(server.url("/").toString(), "key")
    }

    @After
    fun tearDown() = server.shutdown()

    private fun answerWith(fixture: String) =
        server.enqueue(MockResponse().setBody(checkNotNull(javaClass.getResource("/server/$fixture")).readText()))

    @Test
    fun readsChangesAfterTheCursor() = runBlocking {
        answerWith("changes.json")
        val changes = client.changes(access, "41-7")
        assertEquals("W6", changes.offers.single().airline)
        assertEquals(RunStatus.OK, changes.runs.first().status)
        assertEquals("42-9", changes.next)
        val request = server.takeRequest()
        assertEquals("/v1/changes?after=41-7", request.path)
        assertEquals("Bearer key", request.getHeader("Authorization"))
    }

    @Test
    fun keyThatCannotBeSentIsAnErrorAndNotACrash() {
        val e = assertThrows(RemoteScraperException::class.java) {
            runBlocking { client.health(access.copy(token = "kłucz")) }
        }
        assertEquals(RunStatus.BLOCKED_403, e.status)
    }

    @Test
    fun missingServerIsExplainedInPolish() {
        val e = assertThrows(RemoteScraperException::class.java) {
            runBlocking { client.health(access.copy(url = "http://radarek.invalid")) }
        }
        assertEquals(RunStatus.NETWORK_ERROR, e.status)
        assertTrue(e.message.orEmpty(), e.message.orEmpty().startsWith("Telefon nie może znaleźć serwera."))
    }

    @Test
    fun cancellingEndsTheCallAtOnce() = runBlocking {
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.NO_RESPONSE))
        val startedAt = System.nanoTime()
        assertNull(withTimeoutOrNull(300) { client.search(access, SearchQuery()) })
        assertTrue(System.nanoTime() - startedAt < 5_000_000_000)
    }

    @Test
    fun sendsQueriesAndSearches() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        val query = SearchQuery(origins = listOf("WMI"), destinations = listOf("MLA"))
        client.putQueries(access, listOf(query), home = listOf("POZ"))
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        val body = put.body.readUtf8()
        assertTrue("\"destinations\":[\"MLA\"]" in body)
        assertTrue("\"home\":[\"POZ\"]" in body)

        answerWith("changes.json")
        assertEquals(1, checkNotNull(client.search(access, SearchQuery())).offers.size)
        assertEquals("POST", server.takeRequest().method)
    }

    @Test
    fun longSearchIsAskedAboutUntilItIsReady() = runBlocking {
        repeat(2) { server.enqueue(MockResponse().setResponseCode(202).setBody("{\"searching\": true}")) }
        answerWith("changes.json")
        assertEquals(1, checkNotNull(client.search(access, SearchQuery())).offers.size)
        assertEquals(3, server.requestCount)
        assertEquals("/v1/search?wait=25", server.takeRequest().path)

        server.enqueue(MockResponse().setResponseCode(202).setBody("{\"searching\": true}"))
        assertNull(client.search(access, SearchQuery(), patience = kotlin.time.Duration.ZERO))
    }

    @Test
    fun readsATripJoinedFromSeparateTickets() = runBlocking {
        answerWith("joined.json")
        val trip = checkNotNull(client.search(access, SearchQuery())).offers.single()
        assertTrue(trip.isCached)
        assertEquals(listOf("ryanair", "aviasales"), trip.sourceIds)
        assertEquals(listOf("BGY", "TIA"), trip.ticketsThere.map { it.destination })
        assertEquals(Duration.ofMinutes(210), trip.tickets[0].changeTo(trip.tickets[1]))
        assertEquals(LocalDate.parse("2026-12-23"), trip.foundOn)
    }

    @Test
    fun readsDealsAndTheHistoryOfARoute() = runBlocking {
        answerWith("deals.json")
        val report = client.deals(access)
        assertEquals(DealReason.BELOW_USUAL, report.deals.single().reason)
        assertEquals(84, report.destinations)
        assertEquals("/v1/deals", server.takeRequest().path)

        answerWith("route.json")
        val route = client.route(access, "POZ", "BGY")
        assertEquals(listOf(198.0, 132.0), route.days.map { it.price })
        assertNull(route.usualPrice)
        assertEquals("/v1/routes/POZ/BGY", server.takeRequest().path)
    }

    @Test
    fun exchangesIdeas() = runBlocking {
        answerWith("ideas.json")
        val mine = Idea(id = "a1", text = "Mapa lotów", createdAt = Instant.parse("2026-12-25T12:00:00Z"))
        val all = client.syncIdeas(access, listOf(mine))
        assertEquals(IdeaStatus.PLANNED, all.single().status)
        assertEquals("W wersji 0.2", all.single().reply)
        assertTrue("\"text\":\"Mapa lotów\"" in server.takeRequest().body.readUtf8())
    }

    @Test
    fun explainsAWrongKeyAndAnOddAnswer() {
        server.enqueue(MockResponse().setResponseCode(401))
        val refused = assertThrows(RemoteScraperException::class.java) { runBlocking { client.health(access) } }
        assertEquals(401, refused.httpCode)
        server.enqueue(MockResponse().setBody("<html>"))
        val odd = assertThrows(RemoteScraperException::class.java) { runBlocking { client.health(access) } }
        assertEquals(RunStatus.PARSE_ERROR, odd.status)
    }
}
