package com.nuvio.tv.finder

import com.nuvio.tv.data.local.PlayerSettings
import com.nuvio.tv.data.local.DebridSettingsDataStore
import com.nuvio.tv.domain.model.DebridSettings
import com.nuvio.tv.finder.play.playbackSettings
import kotlinx.coroutines.flow.flowOf
import com.nuvio.tv.finder.api.FinderApi
import com.nuvio.tv.finder.api.FinderDeviceSession
import com.nuvio.tv.finder.api.FinderTvApi
import com.nuvio.tv.finder.play.FinderAutoplayPlayer
import com.nuvio.tv.finder.play.FinderPlayback
import com.nuvio.tv.finder.play.FinderPlayRoutes
import com.nuvio.tv.finder.play.FinderQualityPreference
import com.nuvio.tv.finder.play.FinderQualitySettings
import com.nuvio.tv.ui.screens.player.audiosync.AudioSyncSettings
import com.nuvio.tv.ui.screens.player.audiosync.AudioSamplingMode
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
    private val stored = PlayerSettings(preferredAudioLanguage = "fr")
    private val quality = mockk<FinderQualitySettings> { every { read() } returns FinderQualityPreference() }
    private val device = object : FinderDeviceSession {
        override val origin = this@FinderHomePlaybackTest.origin
        override fun deviceToken() = "device"
    }
    // After setMain: the player's scope is on Dispatchers.Main.
    private val player by lazy { FinderAutoplayPlayer(FinderTvApi(OkHttpClient(), device), quality) }

    @Before fun main() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After fun close() {
        FinderPlayback.end()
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
        reply("""{"debrid":{"service":"torbox","key":"house"}}""")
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
        FinderPlayback.destination("tt1234567")
        val effective = FinderPlayback.settings(stored)
        val debrid = mockk<DebridSettingsDataStore> {
            every { settings } returns flowOf(DebridSettings(torboxApiKey = "personal"))
        }
        val resolver = debrid.playbackSettings()
        assertEquals("house", resolver.first().torboxApiKey)
        assertEquals("es", effective.preferredAudioLanguage)
        assertEquals(130, effective.subtitleStyle.size)
        assertTrue(effective.streamAutoPlayFallbackOnFailure)
        assertEquals("house", FinderPlayback.current.value?.credential?.key)
        assertTrue(AudioSyncSettings.fallbackEnabled.value)
        assertEquals(AudioSamplingMode.OFF, AudioSyncSettings.samplingMode.value)

        FinderPlayback.firstFrame("tt1234567")
        FinderPlayback.firstFrame("tt1234567")
        assertEquals("""{"session":"s1","film":"tt1234567"}""", next("hoje").body.readUtf8())
        FinderPlayback.destination("tt999")
        assertEquals(null, FinderPlayback.current.value)
        assertEquals("personal", resolver.first().torboxApiKey)
        assertEquals(stored, FinderPlayback.settings(stored))
        assertEquals(false, AudioSyncSettings.fallbackEnabled.value)
        assertEquals(AudioSamplingMode.LOW, AudioSyncSettings.samplingMode.value)
        assertEquals(null, server.takeRequest(300, TimeUnit.MILLISECONDS))
    }
}
