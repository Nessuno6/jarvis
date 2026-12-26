package com.nessuno6.jarvis

import com.nessuno6.jarvis.data.BesDeviceBattery
import com.nessuno6.jarvis.data.JarvisMessage
import com.nessuno6.jarvis.data.PrivacyMode
import com.nessuno6.jarvis.data.SiIndexedItem
import com.nessuno6.jarvis.privacy.JarvisPrivacyEngine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JarvisPrivacyEngineTest {

    @Test
    fun redactsEmailsPhonesCardsIbansAndLocalPaths() {
        val raw = "Send receipt /storage/emulated/0/Docs/tax.pdf to alice@example.com or +39 345 123 4567, card 4111 2222 3333 4444, IBAN IT60X0542811101000000123456."
        val res = JarvisPrivacyEngine.redactForCloud(raw)
        assertFalse(res.text.contains("alice@example.com"))
        assertFalse(res.text.contains("345 123 4567"))
        assertFalse(res.text.contains("4111 2222 3333 4444"))
        assertFalse(res.text.contains("IT60X0542811101000000123456"))
        assertFalse(res.text.contains("/storage/emulated/0/Docs/tax.pdf"))
        assertEquals(5, res.redactionCount)
    }

    @Test
    fun calendarQueryStaysStrictlyOnDeviceWhenCalendarCloudIsDisabled() {
        val scope = JarvisPrivacyEngine.analyzeQuery("What's on my calendar tomorrow?")
        assertTrue(scope.isCalendarIntent)
        val policy = JarvisPrivacyEngine.EffectivePrivacyPolicy(
            mode = PrivacyMode.PRIVATE_HYBRID,
            allowCalendarInCloud = false,
            allowNotifContactsInCloud = false,
            allowPhotosFilesInCloud = false,
            allowDevicesInCloud = false,
            allowMediaInCloud = true,
            redactPiiBeforeCloud = true,
            confirmBeforeCloudSend = false,
        )
        val calItem = SiIndexedItem(id = "c1", type = "CALENDAR", title = "Dentist")
        val plan = JarvisPrivacyEngine.buildContextPlan(
            scope = scope,
            matchedSi = listOf(calItem),
            matchedDevices = emptyList(),
            matchedMedia = emptyList(),
            policy = policy,
            hasCloudApiAvailable = true,
        )
        assertTrue(plan.shouldAnswerStrictlyOnDevice)
        assertTrue(plan.cloudSiItems.isEmpty())
    }

    @Test
    fun deviceBatteryQueryStaysStrictlyOnDeviceByDefault() {
        val scope = JarvisPrivacyEngine.analyzeQuery("Check my paired tablet battery")
        assertTrue(scope.isDevicesBatteryIntent)
        val policy = JarvisPrivacyEngine.EffectivePrivacyPolicy(
            mode = PrivacyMode.PRIVATE_HYBRID,
            allowCalendarInCloud = false,
            allowNotifContactsInCloud = false,
            allowPhotosFilesInCloud = false,
            allowDevicesInCloud = false,
            allowMediaInCloud = true,
            redactPiiBeforeCloud = true,
            confirmBeforeCloudSend = false,
        )
        val dev = BesDeviceBattery("p1", "Tab", "Galaxy Tab", "tablet", 72, true, false, "lan")
        val plan = JarvisPrivacyEngine.buildContextPlan(
            scope = scope,
            matchedSi = emptyList(),
            matchedDevices = listOf(dev),
            matchedMedia = emptyList(),
            policy = policy,
            hasCloudApiAvailable = true,
        )
        assertTrue(plan.shouldAnswerStrictlyOnDevice)
        assertTrue(plan.cloudDevices.isEmpty())
    }

    @Test
    fun generalQuestionUsesCloudWithZeroPersonalSourcesInPrivateHybrid() {
        val scope = JarvisPrivacyEngine.analyzeQuery("Explain how AES-GCM authenticated encryption works")
        assertFalse(scope.requestsPersonalDeviceContext)
        val policy = JarvisPrivacyEngine.EffectivePrivacyPolicy(
            mode = PrivacyMode.PRIVATE_HYBRID,
            allowCalendarInCloud = false,
            allowNotifContactsInCloud = false,
            allowPhotosFilesInCloud = false,
            allowDevicesInCloud = false,
            allowMediaInCloud = true,
            redactPiiBeforeCloud = true,
            confirmBeforeCloudSend = false,
        )
        val plan = JarvisPrivacyEngine.buildContextPlan(
            scope = scope,
            matchedSi = emptyList(),
            matchedDevices = emptyList(),
            matchedMedia = emptyList(),
            policy = policy,
            hasCloudApiAvailable = true,
        )
        assertFalse(plan.shouldAnswerStrictlyOnDevice)
        assertTrue(plan.cloudSharedSourceLabels.isEmpty())
    }

    @Test
    fun onDeviceHistoryIsolationNeverLeaksPrivateTurnsIntoCloudHistory() {
        val history = listOf(
            JarvisMessage("1", "s1", isUser = true, text = "When is my doctor appointment?", isPrivateOnDevice = true),
            JarvisMessage("2", "s1", isUser = false, text = "Dr. Rossi tomorrow at 10:00", isPrivateOnDevice = true),
            JarvisMessage("3", "s1", isUser = true, text = "Recommend a sci-fi book", isPrivateOnDevice = true),
            JarvisMessage("4", "s1", isUser = false, text = "Try Project Hail Mary", isPrivateOnDevice = false),
        )
        val safe = JarvisPrivacyEngine.filterCloudSafeHistory(history)
        assertEquals(2, safe.size)
        assertEquals("3", safe[0].id)
        assertEquals("4", safe[1].id)
    }

    @Test
    fun onDeviceOnlyModeBlocksCloudRegardlessOfApiKey() {
        val scope = JarvisPrivacyEngine.analyzeQuery("Tell me a programming joke")
        val policy = JarvisPrivacyEngine.EffectivePrivacyPolicy(
            mode = PrivacyMode.ON_DEVICE_ONLY,
            allowCalendarInCloud = true,
            allowNotifContactsInCloud = true,
            allowPhotosFilesInCloud = true,
            allowDevicesInCloud = true,
            allowMediaInCloud = true,
            redactPiiBeforeCloud = true,
            confirmBeforeCloudSend = false,
        )
        val plan = JarvisPrivacyEngine.buildContextPlan(
            scope = scope,
            matchedSi = emptyList(),
            matchedDevices = emptyList(),
            matchedMedia = emptyList(),
            policy = policy,
            hasCloudApiAvailable = true,
        )
        assertTrue(plan.shouldAnswerStrictlyOnDevice)
    }

    @Test
    fun updaterDetectsNewerSemanticVersions() {
        assertTrue(com.nessuno6.jarvis.updater.GitHubUpdater.isNewerVersion("v1.2.1", "1.2.0"))
        assertTrue(com.nessuno6.jarvis.updater.GitHubUpdater.isNewerVersion("2.0.0", "1.9.9"))
        assertFalse(com.nessuno6.jarvis.updater.GitHubUpdater.isNewerVersion("1.2.0", "1.2.0"))
        assertFalse(com.nessuno6.jarvis.updater.GitHubUpdater.isNewerVersion("1.1.0", "1.2.0"))
    }
}
