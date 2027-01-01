package com.github.ljarka.radarek.core.sources

import com.github.ljarka.radarek.core.model.RunStatus
import com.github.ljarka.radarek.core.model.StayAmenity
import com.github.ljarka.radarek.core.model.StayParty
import com.github.ljarka.radarek.core.model.StayReason
import com.github.ljarka.radarek.core.model.StayWatch
import com.github.ljarka.radarek.core.model.StayWatchKind
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** The JSON in `src/test/resources/server` is also checked by the server's own tests. */
class StayClientTest {
    private val server = MockWebServer()
    private val client = HttpStayClient(ServerHttp(OkHttpClient()))
    private val party = StayParty(LocalDate.parse("2027-03-05"), nights = 2, adults = 2, children = listOf(4))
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
    fun readsDeals() = runBlocking {
        answerWith("stay_deals.json")
        val deals = client.deals(access)
        assertEquals("/v1/stays/deals", server.takeRequest().path)
        assertEquals("Noclegownik", deals.source.name)
        assertEquals(4, deals.daysCollected)
        val deal = deals.deals.single()
        assertEquals(StayReason.BELOW_USUAL, deal.reason)
        assertEquals(listOf(StayAmenity.PARKING), deal.amenities)
        assertEquals(LocalDate.parse("2027-03-07"), deal.checkOut)
        assertEquals(168.0, deal.perNight!!, 0.0)
        assertEquals("tatry", deals.weekends.first().area)
        assertTrue("a weekend without anything free", deals.weekends.any { it.stay == null })
    }

    @Test
    fun waitsForTheSearchToEnd() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(202).setBody("""{"searching":true}"""))
        answerWith("stay_search.json")
        val found = checkNotNull(client.search(access, listOf("tatry"), party))
        assertEquals(Instant.parse("2027-01-01T13:10:00Z"), found.checkedAt)
        assertEquals("Willa Testowa", found.stays.first().name)
        assertNull(found.error)
        assertEquals(RunStatus.BLOCKED_403, found.instead?.status)
        assertTrue(found.source.history)
        val question = server.takeRequest()
        assertEquals("POST", question.method)
        val body = question.body.readUtf8()
        assertTrue(body, "\"areas\":[\"tatry\"]" in body && "\"checkIn\":\"2027-03-05\"" in body)
        assertTrue(body, "\"nights\":2" in body && "\"children\":[4]" in body)
    }

    @Test
    fun readsOnePlaceWithItsHistory() = runBlocking {
        answerWith("stay_place.json")
        val place = client.place(access, "prop_00000001", party)
        val request = server.takeRequest()
        assertEquals("/v1/stays/places/prop_00000001", request.path)
        val body = request.body.readUtf8()
        assertTrue("defaults are sent too: $body", "\"nights\":2" in body && "\"adults\":2" in body)
        assertNull("live prices have no page to open", place.offers.single().url)
        assertFalse(place.source.history)
        val twin = checkNotNull(place.twin)
        assertEquals("https://booking.example/1", twin.offers.single().url)
        assertEquals("prop_00000001" to 262.0, twin.stay?.id to twin.stay?.usualPerNight)
        assertEquals("Dom Obok", place.similar.single().name)
        assertEquals(262.0, place.history.first().price, 0.0)
    }

    @Test
    fun sendsWatchesAndReadsWhatIsKnown() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(204))
        client.putWatches(access, listOf(StayWatch("r", StayWatchKind.AREA, "Tatry", area = "tatry")))
        val put = server.takeRequest()
        assertEquals("PUT", put.method)
        val body = put.body.readUtf8()
        assertTrue(body, "\"kind\":\"AREA\"" in body && "\"area\":\"tatry\"" in body && "\"nights\":2" in body)
        answerWith("stay_watched.json")
        val watched = client.watched(access)
        assertEquals("r", watched.watches.first().id)
        assertEquals(1, watched.watches.first().history.size)
    }

    @Test
    fun serverWithoutStaysIsToldApart() {
        server.enqueue(MockResponse().setResponseCode(StayClient.OFF))
        val e = assertThrows(RemoteScraperException::class.java) { runBlocking { client.deals(access) } }
        assertEquals(StayClient.OFF, e.httpCode)
        server.enqueue(MockResponse().setResponseCode(401))
        val locked = assertThrows(RemoteScraperException::class.java) { runBlocking { client.deals(access) } }
        assertEquals(RunStatus.BLOCKED_403, locked.status)
    }
}
