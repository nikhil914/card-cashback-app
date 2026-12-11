package com.nikhil914.cashback.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class AppVersionTest {
    private fun rel(tag: String, apk: Boolean = true, pre: Boolean = false) = ReleaseInfo(tag, false, pre, if (apk) "https://x/$tag.apk" else null)

    @Test fun compare() {
        assertTrue(AppVersion.compare("v1.0.1", "1.0.0") > 0)
        assertEquals(0, AppVersion.compare("v1.0", "1.0.0"))
        assertTrue(AppVersion.compare("1.10.0", "1.9.9") > 0)
        assertTrue(AppVersion.compare("1.0.0", "0.3.120") > 0)
        assertTrue(AppVersion.compare("debug", "0.1") < 0)
    }

    @Test fun `picks newest release with an apk`() {
        val list = listOf(rel("v1.0.0"), rel("V1.01", apk = false), rel("debug", pre = true), rel("v1.0.2"), rel("v2.0.0", pre = true))
        assertEquals("v1.0.2", AppVersion.newer("1.0.0", list)?.tag)
        assertNull(AppVersion.newer("1.0.2", list))
        assertEquals("v1.0.2", AppVersion.newer("0.3.57", list)?.tag)
    }
}
