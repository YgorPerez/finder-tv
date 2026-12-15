package com.nuvio.tv.finder

import com.nuvio.tv.finder.api.FinderApi
import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.*
import org.junit.Test

class FinderHomeTest {
    private val server = MockWebServer()
    private var saved: String? = "device"
    private val home = FinderHome(FinderApi.create(server.url("/").toString()), { saved }, { saved = it })

    @After fun close() = server.shutdown()

    private fun reply(body: String, status: Int = 200) {
        server.enqueue(MockResponse().setResponseCode(status).setBody(body))
    }

    private fun code(id: String) = """{"code":"$id","qrSvg":"<svg/>","url":"https://finder.test/tv?codigo=$id","pollToken":"poll-$id","interval":5}"""
    private val members = (1..7).joinToString(",") {
        """{"person":"p$it","name":"Pessoa $it","avatar":{"initial":"P","color":1},
           "playbackProfile":{"preferredAudioLanguage":"ja","fallbackAudioLanguage":"en",
           "subtitleLanguage":"pt-BR","subtitleSize":"large","subtitleStyle":"yellow","subtitlesOnlyWhenAudioDiffers":true}}"""
    }
    private val profiles = """{"name":"Casa","household":"casa","profiles":[$members]}"""
    private val film = """{"id":"tt1234567","title":"Filme","year":2026,"poster":null}"""
    private val shelves = """{"shelves":[{"slug":"novos","title":"Novos","films":[$film]}]}"""

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    @Test fun pendingThenExpiredReplacesCodeBeforeCollectingGrant() = runTest {
        saved = null
        reply(code("ABCDEFGH"))
        reply("""{"status":"pending"}""", 202)
        reply("{}", 410)
        reply(code("JKLMNPQR"))
        reply("""{"deviceToken":"new","id":"1234"}""")
        reply(profiles)
        val codes = mutableListOf<String>()
        val casa = home.open { codes.add(it.code) }
        assertEquals(listOf("ABCDEFGH", "JKLMNPQR"), codes)
        assertEquals(15000L, testScheduler.currentTime)
        assertEquals("new", saved)
        assertEquals(7, casa.profiles.size)
        assertEquals("yellow", casa.profiles.first().playbackProfile.subtitleStyle)
        request("codigo", null)
        request("token", "poll-ABCDEFGH")
        request("token", "poll-ABCDEFGH")
        request("codigo", null)
        request("token", "poll-JKLMNPQR")
        request("perfis", "new")
    }

    @Test fun revokedGrantOnOpenCanPairWithAnotherHousehold() = runTest {
        reply("{}", 401)
        assertTrue(runCatching { home.open { fail() } }.exceptionOrNull() is Revoked)
        assertNull(saved)
        reply(code("ABCDEFGH"))
        reply("""{"deviceToken":"replacement"}""")
        reply(profiles)
        home.open { assertEquals("ABCDEFGH", it.code) }
        request("perfis", "device")
        request("codigo", null)
        request("token", "poll-ABCDEFGH")
        request("perfis", "replacement")
        assertEquals("replacement", saved)
    }

    @Test fun singleViewerOnlyGetsTheirShelves() = runTest {
        reply(profiles)
        reply(shelves)
        val rows = home.rows(home.open { fail() }.profiles.take(1))
        assertEquals("Novos", rows.single().title)
        assertNull(rows.single().films.single().session)
        request("perfis", "device")
        assertEquals("""{"person":"p1"}""", request("prateleiras", "device"))
    }

    @Test fun groupKeepsSelectionOrderAndSessionOnEligibleFilms() = runTest {
        reply(profiles)
        reply("""{"session":"s1","films":[$film]}""")
        reply(shelves)
        reply(shelves.replace("tt1234567", "tt9876543"))
        val people = home.open { fail() }.profiles
        val rows = home.rows(listOf(people.last(), people.first()))
        assertEquals(listOf("Sessão em grupo", "Pessoa 7 · Novos", "Pessoa 1 · Novos"), rows.map { it.title })
        assertEquals("s1", rows.first().films.single().session)
        assertEquals("s1", rows[1].films.single().session)
        assertNull(rows.last().films.single().session)
        request("perfis", "device")
        assertEquals("""{"attendees":["p7","p1"]}""", request("sessao", "device"))
        assertEquals("""{"person":"p7"}""", request("prateleiras", "device"))
        assertEquals("""{"person":"p1"}""", request("prateleiras", "device"))
    }

    @Test fun revokedDuringShelfLoadClearsGrantButServiceFailureDoesNot() = runTest {
        reply(profiles)
        reply("{}", 503)
        reply("{}", 401)
        val people = home.open { fail() }.profiles.take(1)
        assertTrue(runCatching { home.rows(people) }.isFailure)
        assertEquals("device", saved)
        assertTrue(runCatching { home.rows(people) }.exceptionOrNull() is Revoked)
        assertNull(saved)
    }

    private fun request(action: String, token: String?): String {
        val request = server.takeRequest()
        assertEquals("/api/tv/$action", request.path)
        assertEquals(if (action == "perfis") "GET" else "POST", request.method)
        assertEquals(token?.let { "Bearer $it" }, request.getHeader("Authorization"))
        return request.body.readUtf8()
    }
}
