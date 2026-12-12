package com.gymfit.app

import com.gymfit.app.core.SemVer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SemVerTest {

    @Test
    fun parsesReleaseTags() {
        assertEquals(SemVer(1, 2, 3), SemVer.parse("v1.2.3"))
        assertEquals(SemVer(2, 0, 0), SemVer.parse("2"))
        assertEquals(SemVer(1, 4, 0, "beta.1"), SemVer.parse("V1.4.0-beta.1+build7"))
        assertNull(SemVer.parse("latest"))
        assertNull(SemVer.parse(""))
    }

    @Test
    fun comparesVersions() {
        assertTrue(SemVer.isNewer("v1.0.1", "1.0.0"))
        assertTrue(SemVer.isNewer("1.10.0", "1.9.9"))
        assertTrue(SemVer.isNewer("2.0.0", "1.99.99"))
        assertTrue(SemVer.isNewer("1.0.0", "1.0.0-rc.1"))
        assertFalse(SemVer.isNewer("1.0.0", "1.0.0"))
        assertFalse(SemVer.isNewer("1.0.0-rc.1", "1.0.0"))
        assertFalse(SemVer.isNewer("0.9.0", "1.0.0"))
        assertFalse(SemVer.isNewer("garbage", "1.0.0"))
    }
}
