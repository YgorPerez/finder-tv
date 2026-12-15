package com.nuvio.tv.finder

import com.nuvio.tv.data.local.PlayerSettingsDataStore
import com.nuvio.tv.finder.api.FinderApi
import com.nuvio.tv.finder.api.FinderDeviceSession
import com.nuvio.tv.finder.api.FinderTvApi
import com.nuvio.tv.finder.play.FinderAutoplayPlayer
import com.nuvio.tv.finder.play.FinderDebridKey
import com.nuvio.tv.finder.play.FinderPlayRoutes
import com.nuvio.tv.finder.play.FinderPlaybackEvents
import com.nuvio.tv.finder.play.FinderQualityPreference
import com.nuvio.tv.finder.play.FinderQualitySettings
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** A film picked on the Finder home reaches the autoplay player with the chooser and the Sessão (#1815). */
@OptIn(ExperimentalCoroutinesApi::class)
class FinderHomePlaybackTest {
    private val server = MockWebServer()
    private val origin = server.url("/").toString()
    private val home = FinderHome(FinderApi.create(origin), { "device" }, {})
    private val settings = mockk<PlayerSettingsDataStore>(relaxed = true)
    private val quality = mockk<FinderQualitySettings> { every { read() } returns FinderQualityPreference() }
    private val device = object : FinderDeviceSession {
        override val origin = this@FinderHomePlaybackTest.origin
        override fun deviceToken() = "device"
    }
    // After setMain: the player's scope is on Dispatchers.Main.
    private val player by lazy { FinderAutoplayPlayer(FinderTvApi(OkHttpClient(), device), settings, quality) }

    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun close() {
        FinderPlaybackEvents.listener = null
        FinderDebridKey.set(null)
        Dispatchers.resetMain()
        server.shutdown()
    }

    private fun reply(body: String) = server.enqueue(MockResponse().setBody(body))

    private fun member(person: String, audio: String) = """{"person":"$person","name":"$person","avatar":{"initial":"P","color":1},
        "playbackProfile":{"preferredAudioLanguage":"$audio","fallbackAudioLanguage":"en","subtitleLanguage":"pt-BR",
        "subtitleSize":"large","subtitleStyle":"yellow","subtitlesOnlyWhenAudioDiffers":true}}"""

    private fun next(action: String): RecordedRequest {
        val request = server.takeRequest(5, TimeUnit.SECONDS) ?: throw AssertionError("no /api/tv/$action")
        assertEquals("/api/tv/$action", request.path)
        assertEquals("Bearer device", request.getHeader("Authorization"))
        return request
    }

    @Test fun aGroupPickPlaysWithTheChoosersProfileAndConfirmsTheSessao() = runBlocking {
        val film = """{"id":"tt1234567","title":"Filme","year":2026}"""
        reply("""{"name":"Casa","profiles":[${member("ana", "ja")},${member("bia", "es")}]}""")
        reply("""{"session":"s1","films":[$film]}""")
        reply("""{"shelves":[]}""")
        reply("""{"shelves":[]}""")
        reply("""{"debrid":null}""")
        reply("""{"session":"s1","film":"tt1234567"}""")

        val casa = home.open { throw AssertionError("already paired") }
        // Bia marked first, so she chose: her audio, not Ana's.
        val picker = FinderState.Picker(casa, casa.profiles.reversed())
        val screen = FinderState.Home(picker, home.rows(picker.chosen))
        repeat(4) { server.takeRequest() }

        val route = async(Dispatchers.Unconfined, start = CoroutineStart.UNDISPATCHED) { FinderPlayRoutes.routes.first() }
        screen.play(screen.rows.first().films.single(), player)
        val opened = withTimeout(5_000) { route.await() }

        assertTrue(opened, opened.startsWith("stream/tt1234567/movie/"))
        assertTrue(opened, "manualSelection=false" in opened)
        next("debrid")
        coVerify { settings.setPreferredAudioLanguage("es") }
        coVerify { settings.setStreamAutoPlayFallbackOnFailure(true) }

        FinderPlaybackEvents.firstFrame("tt1234567")
        FinderPlaybackEvents.firstFrame("tt1234567")
        assertEquals("""{"session":"s1","film":"tt1234567"}""", next("hoje").body.readUtf8())
        assertEquals(null, server.takeRequest(300, TimeUnit.MILLISECONDS))
    }
}
