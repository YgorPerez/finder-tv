package com.nuvio.tv.finder

import com.nuvio.tv.finder.api.FinderApi
import com.nuvio.tv.finder.watch.*
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class FinderWatchTest {
    private val group = listOf(Viewer("ana"), Viewer("bia"))
    private val watched = Viewing("tt1", group, "2026-12-14")
    private val rated = Viewing("tt1", listOf(Viewer("bia", 10)), "2026-12-14")
    private val reports = mutableListOf<Viewing>()
    private val watch = FinderWatch("tt1", group, reports::add) { "2026-12-14" }

    @Test fun onlyTheChosenFilmPastNinetyPercentCountsOnceEvenAfterSeeking() {
        watch.progress("tt2", 100.0, null)
        watch.progress("tt1", 90.0, null)
        assertTrue(reports.isEmpty())
        assertNull(watch.next)
        watch.progress("tt1", 90.01, 95.0)
        watch.progress("tt1", 20.0, null)
        watch.progress("tt1", 100.0, null)
        assertEquals(listOf(watched), reports)
    }

    @Test fun creditsStartTheQuestionsAndSkipDoesNotWrite() {
        watch.progress("tt1", 81.99, 82.0)
        assertNull(watch.next)
        watch.progress("tt1", 82.0, 82.0)
        assertEquals("ana", watch.next)
        watch.answer("ana", null)
        watch.answer("ana", 1)
        assertEquals("bia", watch.next)
        watch.answer("bia", 10)
        assertNull(watch.next)
        assertEquals(listOf(watched, rated), reports)
    }

    @Test fun offlineGroupSurvivesRestartAheadOfItsRatingAndSuccessIsRemoved() = runTest {
        var saved = emptyList<Viewing>()
        val queue = WatchQueue(saved) { saved = it }
        queue.add(watched)
        queue.add(rated)
        assertFalse(queue.drain { throw IOException() })
        val restored = WatchQueue(saved) { saved = it }
        assertFalse(restored.drain { if (it == watched) 200 else 503 })
        assertEquals(listOf(rated), saved)
        assertTrue(restored.drain { reports.add(it); 200 })
        assertTrue(restored.drain { fail(); 200 })
        assertEquals(listOf(rated), reports)
        assertTrue(saved.isEmpty())
    }

    @Test fun apiSendsTheGroupThenOnlyTheAnswerWithTheDeviceBearer() = runTest {
        MockWebServer().use { server ->
            val api = FinderApi.create(server.url("/").toString())
            val queue = WatchQueue(emptyList()) {}
            var today = "2026-12-14"
            val playback = FinderWatch("tt1", group, queue::add) { today }
            playback.progress("tt1", 91.0, null)
            today = "2026-12-15"
            playback.answer("ana", 1)
            playback.answer("bia", null)
            repeat(2) { server.enqueue(MockResponse().setBody("{}")) }
            assertTrue(queue.drain { api.watched("Bearer device", it).code() })
            assertEquals(2, server.requestCount)
            fun body(): String {
                val request = server.takeRequest()
                assertEquals("POST", request.method)
                assertEquals("/api/tv/assistida", request.path)
                assertEquals("Bearer device", request.getHeader("Authorization"))
                return request.body.readUtf8()
            }
            assertEquals("""{"film":"tt1","viewers":[{"person":"ana"},{"person":"bia"}],"day":"2026-12-14"}""", body())
            assertEquals("""{"film":"tt1","viewers":[{"person":"ana","rating":1}],"day":"2026-12-14"}""", body())
        }
    }

    @Test fun rejectedReportDoesNotBlockTheRest() = runTest {
        val queue = WatchQueue(emptyList()) {}
        queue.add(watched)
        queue.add(rated)
        assertTrue(queue.drain { reports.add(it); if (it == watched) 403 else 200 })
        assertEquals(listOf(watched, rated), reports)
    }
}
