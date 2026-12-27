package com.example.playlistsync.sync

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadPolicyTest {

    @Test
    fun wlanRuleOnlyBlocksWithoutWifiWhenEnabled() {
        assertTrue(DownloadPolicy.isBlockedByWlanRule(wlanOnly = true, onWifi = false))
        assertFalse(DownloadPolicy.isBlockedByWlanRule(wlanOnly = true, onWifi = true))
        assertFalse(DownloadPolicy.isBlockedByWlanRule(wlanOnly = false, onWifi = false))
    }

    @Test
    fun canStartDownloadRequiresOnlineAndRespectsWlanRule() {
        assertTrue(DownloadPolicy.canStartDownload(wlanOnly = false, online = true, onWifi = false))
        assertFalse(DownloadPolicy.canStartDownload(wlanOnly = false, online = false, onWifi = true))
        assertFalse(DownloadPolicy.canStartDownload(wlanOnly = true, online = true, onWifi = false))
        assertTrue(DownloadPolicy.canStartDownload(wlanOnly = true, online = true, onWifi = true))
    }

    @Test
    fun blockReasonExplainsWlanAndOfflineCases() {
        val wlanReason = DownloadPolicy.blockReason(wlanOnly = true, online = true, onWifi = false)
        assertNotNull(wlanReason)
        assertTrue(wlanReason!!.contains("WLAN"))
        val offlineReason = DownloadPolicy.blockReason(wlanOnly = false, online = false, onWifi = false)
        assertNotNull(offlineReason)
        assertTrue(offlineReason!!.contains("Internet"))
        assertNull(DownloadPolicy.blockReason(wlanOnly = true, online = true, onWifi = true))
        assertNull(DownloadPolicy.blockReason(wlanOnly = false, online = true, onWifi = false))
    }
}
