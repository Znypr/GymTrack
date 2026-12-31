package com.example.gymtrack.feature.updates

import org.junit.Assert.*
import org.junit.Test

class TesterUpdatesTest {
    private val name = "ZnyprFit-releaseCheck-123.apk"
    private val link = "https://github.com/Znypr/GymTrack/releases/download/test-123/$name"
    private val hash = "sha256:" + "a".repeat(64)

    @Test fun onlyAcceptsNewerTesterPackagesFromThisRepository() {
        assertEquals(123, TesterUpdates.candidate(name, link, 100, hash, 122)?.code)
        assertNull(TesterUpdates.candidate(name, link, 100, hash, 123))
        assertNull(TesterUpdates.candidate(name, link, 100, hash, 124))
        assertNull(TesterUpdates.candidate(name, link.replace("Znypr", "other"), 100, hash, 1))
        assertNull(TesterUpdates.candidate(name, link.replace("https:", "http:"), 100, hash, 1))
        assertNull(TesterUpdates.candidate("app-debug.apk", link, 100, hash, 1))
    }

    @Test fun publishedTesterFeedUsesTagForDisplayAndCodeForEligibility() {
        val url = link.replace("/test-123/", "/tester-24/")
        val feed = """[{"draft":false,"prerelease":true,"assets":[{"name":"$name","browser_download_url":"$url","size":100,"digest":"$hash"}]}]"""
        assertEquals("Test 24", TesterUpdates.latest(feed, 122)?.label)
        assertNull(TesterUpdates.latest(feed, 123))
        assertNull(TesterUpdates.latest(feed.replace("false", "true"), 122))
        assertEquals("Tester update", TesterUpdates.latest(feed.replace("tester-24", "other"), 122)?.label)
    }

    @Test fun rejectsMissingIntegrityDataOrExcessiveSize() {
        assertNull(TesterUpdates.candidate(name, link, 1, "", 1))
        assertNull(TesterUpdates.candidate(name, link, 0, hash, 1))
        assertNull(TesterUpdates.candidate(name, link, 151_000_000, hash, 1))
    }
}
