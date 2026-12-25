package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.SearchQuery
import com.github.ljarka.radarek.core.model.WatchRule
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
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
    fun sendsRulesAndSearches() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        client.putWatches(
            access,
            listOf(WatchRule(id = 3, name = "Malta", origins = listOf("WMI"), maxPricePln = 300.0)),
        )
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        assertTrue("\"maxPricePln\":300.0" in put.body.readUtf8())

        answerWith("changes.json")
        assertEquals(1, client.search(access, SearchQuery()).offers.size)
        assertEquals("POST", server.takeRequest().method)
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
