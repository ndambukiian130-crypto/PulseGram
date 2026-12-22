package com.example

import androidx.test.core.app.ApplicationProvider
import com.example.data.CallRelayConfig
import com.example.data.WebRtcCallManager
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class WebRtcCallManagerTest {

    @Test
    fun defaultConfigIncludesStunAndOpenRelayTurnFallback() {
        val manager = WebRtcCallManager(ApplicationProvider.getApplicationContext())
        try {
            val servers = manager.buildIceServers(CallRelayConfig())
            val urls = servers.flatMap { it.urls }
            assertTrue(urls.any { it.startsWith("stun:stun.l.google.com") })
            assertTrue(urls.any { it.startsWith("turn:openrelay.metered.ca") })
            assertTrue(urls.any { it.startsWith("turns:openrelay.metered.ca") })
        } finally {
            manager.release()
        }
    }

    @Test
    fun customTurnRelayIsPrioritizedOverPublicFallback() {
        val manager = WebRtcCallManager(ApplicationProvider.getApplicationContext())
        try {
            val custom = CallRelayConfig(
                turnUrl = "turn:custom.example.org:3478",
                turnUsername = "alice",
                turnCredential = "secret"
            )
            val servers = manager.buildIceServers(custom)
            val urls = servers.flatMap { it.urls }
            assertTrue(urls.firstOrNull() == "turn:custom.example.org:3478")
            assertTrue(urls.any { it.startsWith("stun:stun.l.google.com") })
            assertFalse(urls.any { it.contains("openrelay.metered.ca") })
        } finally {
            manager.release()
        }
    }
}
