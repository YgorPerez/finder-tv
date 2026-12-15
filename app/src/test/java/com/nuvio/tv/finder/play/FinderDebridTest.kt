package com.nuvio.tv.finder.play

import com.nuvio.tv.core.debrid.DebridProviders
import com.nuvio.tv.domain.model.DebridSettings
import com.nuvio.tv.finder.api.FinderDebridCredential
import com.nuvio.tv.finder.api.parseFinderDebrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinderDebridTest {
    @Test fun readsTheCasaCredential() {
        assertEquals(
            FinderDebridCredential("real-debrid", "k3y"),
            parseFinderDebrid("""{"debrid":{"service":"real-debrid","key":"k3y"}}""")
        )
        assertNull(parseFinderDebrid("""{"debrid":null}"""))
        assertNull(parseFinderDebrid("""{"debrid":{"service":"torbox","key":""}}"""))
    }

    @Test fun theKeyNeverShowsInText() {
        val credential = FinderDebridCredential("torbox", "very-secret-key")
        assertFalse(credential.toString().contains("very-secret-key"))
    }

    @Test fun servicesNuvioResolves() {
        assertEquals(DebridProviders.REAL_DEBRID_ID, finderDebridProviderId("real-debrid"))
        assertEquals(DebridProviders.TORBOX_ID, finderDebridProviderId("torbox"))
        assertEquals(DebridProviders.PREMIUMIZE_ID, finderDebridProviderId("premiumize"))
        assertNull(finderDebridProviderId("alldebrid"))
    }

    @Test fun theCasaKeyResolvesWithoutTouchingTheStoredOnes() {
        val stored = DebridSettings(torboxApiKey = "mine", preferredResolverProviderId = "torbox")
        val withCasa = stored.withFinderDebrid(FinderDebridCredential("real-debrid", "casa"))
        assertTrue(withCasa.canResolvePlayableLinks)
        assertEquals(DebridProviders.REAL_DEBRID_ID, withCasa.activeResolverProviderId)
        assertEquals("casa", withCasa.realDebridApiKey)
        assertEquals("mine", withCasa.torboxApiKey)
        assertEquals(stored, stored.withFinderDebrid(null))
        assertEquals(stored, stored.withFinderDebrid(FinderDebridCredential("alldebrid", "x")))
    }
}
