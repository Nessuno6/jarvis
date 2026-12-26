package com.nessuno6.jarvis.apps

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.AlarmClock
import android.provider.CalendarContract
import com.nessuno6.jarvis.data.BesConnectionStatus
import com.nessuno6.jarvis.data.BesDevicesSnapshot
import com.nessuno6.jarvis.data.EcosystemAppInfo
import com.nessuno6.jarvis.data.JarvisAction
import com.nessuno6.jarvis.data.JarvisActionType
import com.nessuno6.jarvis.data.SiAiConfig
import com.nessuno6.jarvis.data.SiConnectionStatus
import com.nessuno6.jarvis.data.SiStats
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Discovers, connects, and safely executes confirmation-gated actions across all of
 * the user's personal ecosystem apps and Android/Samsung system apps.
 */
object EcosystemAppHub {

    const val PKG_SYSTEM_INTELLIGENCE = "com.nessuno6.systemintelligence"
    const val PKG_MY_COLLECTION = "com.nessuno6.mycollection"
    const val PKG_COLLECTION_CAPTURE = "com.nessuno6.collectioncapture"
    const val PKG_SPOTLIGHT = "com.nessuno6.spotlight"
    const val PKG_BES = "com.deangelis.betterecosystemservices"
    const val PKG_NOW_BRIEF = "com.kakao.taxi"
    const val PKG_PHOTO_GUESSER = "com.deang.photoguesser"
    const val PKG_CHROMA_REF = "com.nessuno6.chromaref"
    const val PKG_OPEN_NUDGE = "io.github.nessuno6.opennudge"
    const val PKG_SAMSUNG_NOTES = "com.samsung.android.app.notes"
    const val PKG_SPOTIFY = "com.spotify.music"

    const val ACTION_NOW_BRIEF_OPEN = "com.kakao.taxi.OPEN_BRIEF"
    const val ACTION_MY_COLLECTION_VOICE_OVERLAY = "com.nessuno6.mycollection.ACTION_VOICE_OVERLAY"

    fun isInstalled(context: Context, packageName: String): Boolean = runCatching {
        context.packageManager.getPackageInfo(packageName, 0)
        true
    }.getOrDefault(false)

    fun discoverEcosystemApps(
        context: Context,
        siStatus: SiConnectionStatus,
        siStats: SiStats?,
        siConfig: SiAiConfig?,
        besSnapshot: BesDevicesSnapshot,
    ): List<EcosystemAppInfo> {
        val siInstalled = isInstalled(context, PKG_SYSTEM_INTELLIGENCE)
        val besInstalled = isInstalled(context, PKG_BES)
        val mcInstalled = isInstalled(context, PKG_MY_COLLECTION)
        val nbInstalled = isInstalled(context, PKG_NOW_BRIEF)
        val spInstalled = isInstalled(context, PKG_SPOTLIGHT)
        val ccInstalled = isInstalled(context, PKG_COLLECTION_CAPTURE)
        val pgInstalled = isInstalled(context, PKG_PHOTO_GUESSER)
        val crInstalled = isInstalled(context, PKG_CHROMA_REF)
        val onInstalled = isInstalled(context, PKG_OPEN_NUDGE)

        val siSummary = when (siStatus) {
            SiConnectionStatus.CONNECTED -> buildString {
                append("${siStats?.totalItems ?: 0} indexed items")
                if (siConfig?.localLlmReady == true) append(" · ${siConfig.localLlmName}")
                if (siConfig?.hasApiKeys == true) append(" · ${siConfig.activeKeyCount} API key(s)")
            }
            SiConnectionStatus.PERMISSION_REQUIRED -> "Tap Connect to grant Access indexed files"
            SiConnectionStatus.LOCKED_IN_SI -> "Approve Jarvis in System Intelligence → Privacy"
            SiConnectionStatus.NOT_INSTALLED -> "Not installed"
        }

        val besSummary = when (besSnapshot.status) {
            BesConnectionStatus.CONNECTED ->
                "${besSnapshot.devices.size} device(s) · ${besSnapshot.onlinePeerCount} peer(s) online"
            BesConnectionStatus.PERMISSION_REQUIRED -> "Tap Connect to share paired device batteries"
            BesConnectionStatus.SETUP_REQUIRED_IN_BES -> "Pair a device in Better Ecosystem Services"
            BesConnectionStatus.PAUSED -> "Battery sharing paused in BES"
            BesConnectionStatus.NOT_INSTALLED -> "Not installed"
        }

        return listOf(
            EcosystemAppInfo(
                id = "system_intelligence",
                name = "System Intelligence",
                packageName = PKG_SYSTEM_INTELLIGENCE,
                role = "Zero-Trust index, local AI, Whisper & key broker",
                installed = siInstalled,
                connected = siStatus == SiConnectionStatus.CONNECTED,
                statusSummary = siSummary,
                capabilities = listOf("Semantic search", "Local LLM", "Whisper STT", "Actions queue", "Media accounts"),
            ),
            EcosystemAppInfo(
                id = "bes",
                name = "Better Ecosystem Services",
                packageName = PKG_BES,
                role = "Paired Galaxy devices, batteries & PC GPU offload",
                installed = besInstalled,
                connected = besSnapshot.status == BesConnectionStatus.CONNECTED,
                statusSummary = besSummary,
                capabilities = listOf("Device batteries", "Charging status", "Peer offload"),
            ),
            EcosystemAppInfo(
                id = "my_collection",
                name = "My Collection",
                packageName = PKG_MY_COLLECTION,
                role = "Personal vault for notes, links, screenshots & voice memos",
                installed = mcInstalled,
                connected = mcInstalled,
                statusSummary = if (mcInstalled) "Ready · Save notes & summaries directly" else "Not installed",
                capabilities = listOf("Save answers", "Voice overlay", "Quick capture"),
            ),
            EcosystemAppInfo(
                id = "now_brief",
                name = "NowBrief",
                packageName = PKG_NOW_BRIEF,
                role = "On-device daily brief, weather, news & vitals in Now Bar",
                installed = nbInstalled,
                connected = nbInstalled,
                statusSummary = if (nbInstalled) "Ready · Deep-link to Today's Brief" else "Not installed",
                capabilities = listOf("Daily brief", "Weather", "Vitals"),
            ),
            EcosystemAppInfo(
                id = "spotlight",
                name = "Spotlight",
                packageName = PKG_SPOTLIGHT,
                role = "Fast universal on-device launcher & search",
                installed = spInstalled,
                connected = spInstalled,
                statusSummary = if (spInstalled) "Installed · Quick launch ready" else "Not installed",
                capabilities = listOf("Quick launch"),
            ),
            EcosystemAppInfo(
                id = "collection_capture",
                name = "Save to Collection",
                packageName = PKG_COLLECTION_CAPTURE,
                role = "One-gesture screenshot capture into My Collection",
                installed = ccInstalled,
                connected = ccInstalled,
                statusSummary = if (ccInstalled) "Installed · Companion capture aid" else "Not installed",
                capabilities = listOf("Screen capture"),
            ),
            EcosystemAppInfo(
                id = "photo_guesser",
                name = "Photo Guesser",
                packageName = PKG_PHOTO_GUESSER,
                role = "GeoGuessr-style party game with your own photos",
                installed = pgInstalled,
                connected = pgInstalled,
                statusSummary = if (pgInstalled) "Installed · Launch from Jarvis" else "Not installed",
                capabilities = listOf("Party game"),
            ),
            EcosystemAppInfo(
                id = "open_nudge",
                name = "OpenNudge",
                packageName = PKG_OPEN_NUDGE,
                role = "Privacy-first Now Nudge keyboard & local context",
                installed = onInstalled,
                connected = onInstalled,
                statusSummary = if (onInstalled) "Installed · Local privacy companion" else "Not installed",
                capabilities = listOf("Privacy IME"),
            ),
            EcosystemAppInfo(
                id = "chroma_ref",
                name = "ChromaRef",
                packageName = PKG_CHROMA_REF,
                role = "Camera-guided OLED monitor calibration",
                installed = crInstalled,
                connected = crInstalled,
                statusSummary = if (crInstalled) "Installed · Calibration utility" else "Not installed",
                capabilities = listOf("Display calibration"),
            ),
        )
    }

    fun launchPackage(context: Context, packageName: String): Boolean = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun openNowBrief(context: Context): Boolean {
        val deep = runCatching {
            val intent = Intent(ACTION_NOW_BRIEF_OPEN).apply {
                setPackage(PKG_NOW_BRIEF)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        return deep || launchPackage(context, PKG_NOW_BRIEF)
    }

    fun openMyCollectionVoiceOverlay(context: Context): Boolean {
        val overlay = runCatching {
            val intent = Intent(ACTION_MY_COLLECTION_VOICE_OVERLAY).apply {
                setPackage(PKG_MY_COLLECTION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        return overlay || launchPackage(context, PKG_MY_COLLECTION)
    }

    fun saveTextToMyCollection(context: Context, title: String, text: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            setPackage(PKG_MY_COLLECTION)
            putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "Saved from Jarvis" })
            putExtra(Intent.EXTRA_TEXT, text)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun saveTextToSamsungNotes(context: Context, title: String, text: String): Boolean {
        val targeted = runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                setPackage(PKG_SAMSUNG_NOTES)
                putExtra(Intent.EXTRA_SUBJECT, title.ifBlank { "Jarvis Note" })
                putExtra(Intent.EXTRA_TEXT, text)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        if (targeted) return true
        return runCatching {
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_SUBJECT, title)
                putExtra(Intent.EXTRA_TEXT, text)
            }
            val chooser = Intent.createChooser(share, "Save note").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
            true
        }.getOrDefault(false)
    }

    /**
     * Executes a single user-tapped action card. Never invoked automatically by untrusted text.
     */
    suspend fun executeAction(
        context: Context,
        action: JarvisAction,
        siBridge: SystemIntelligenceBridge,
    ): String {
        return when (action.type) {
            JarvisActionType.OPEN_APP -> {
                val target = action.value.trim()
                val ok = launchAppByNameOrPackage(context, target)
                if (ok) "Opened $target" else "Could not find app \"$target\""
            }
            JarvisActionType.SAVE_TO_MY_COLLECTION -> {
                val content = action.extra.ifBlank { action.value }
                val ok = saveTextToMyCollection(context, action.value.take(80), content)
                if (ok) "Sent to My Collection" else "My Collection is not installed"
            }
            JarvisActionType.SAVE_TO_SAMSUNG_NOTES -> {
                val content = action.extra.ifBlank { action.value }
                val ok = saveTextToSamsungNotes(context, action.value.take(80), content)
                if (ok) "Opened Samsung Notes" else "Unable to share note"
            }
            JarvisActionType.OPEN_NOW_BRIEF -> {
                if (openNowBrief(context)) "Opened NowBrief" else "NowBrief is not installed"
            }
            JarvisActionType.PROPOSE_SI_ACTION -> {
                val count = siBridge.proposeActions(action.extra.ifBlank { action.value }, action.label).getOrDefault(0)
                if (count > 0) "Added $count action(s) to System Intelligence queue"
                else "Sent to System Intelligence"
            }
            JarvisActionType.ADD_CALENDAR_EVENT -> {
                val ok = openCalendarInsert(context, action.value, action.extra)
                if (ok) "Opened Calendar event draft" else "No Calendar app found"
            }
            JarvisActionType.SET_ALARM -> {
                val ok = setAlarmFromText(context, action.value, action.extra)
                if (ok) "Opened Clock alarm" else "Could not open Clock"
            }
            JarvisActionType.SET_TIMER -> {
                val secs = parseSeconds(action.value)
                val ok = runCatching {
                    val intent = Intent(AlarmClock.ACTION_SET_TIMER).apply {
                        putExtra(AlarmClock.EXTRA_LENGTH, secs)
                        putExtra(AlarmClock.EXTRA_MESSAGE, action.extra.ifBlank { "Jarvis timer" })
                        putExtra(AlarmClock.EXTRA_SKIP_UI, false)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (ok) "Started timer setup" else "Could not open Clock"
            }
            JarvisActionType.OPEN_URL -> {
                val url = normalizeUrl(action.value)
                val ok = runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                }.getOrDefault(false)
                if (ok) "Opened link" else "Invalid link"
            }
            JarvisActionType.OPEN_MAPS -> {
                val q = Uri.encode(action.value)
                val ok = runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=$q")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    true
                }.getOrDefault(false)
                if (ok) "Opened Maps" else "No Maps app found"
            }
            JarvisActionType.CALL_PHONE -> {
                val clean = action.value.replace(Regex("[^+0-9*#]"), "")
                val ok = runCatching {
                    context.startActivity(
                        Intent(Intent.ACTION_DIAL, Uri.parse("tel:$clean")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                    true
                }.getOrDefault(false)
                if (ok) "Opened dialer" else "Could not open dialer"
            }
            JarvisActionType.SEND_EMAIL -> {
                val ok = runCatching {
                    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${action.value}")).apply {
                        if (action.extra.isNotBlank()) putExtra(Intent.EXTRA_SUBJECT, action.extra)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                    true
                }.getOrDefault(false)
                if (ok) "Opened email composer" else "No email app found"
            }
            JarvisActionType.PLAY_SPOTIFY -> {
                val ok = runCatching {
                    val uri = if (action.value.startsWith("spotify:") || action.value.startsWith("http")) {
                        Uri.parse(action.value)
                    } else {
                        Uri.parse("spotify:search:${Uri.encode(action.value)}")
                    }
                    context.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                }.getOrDefault(false)
                if (ok) "Opened Spotify" else "Spotify is not installed"
            }
            JarvisActionType.COPY_TEXT -> {
                val cb = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                cb?.setPrimaryClip(ClipData.newPlainText("Jarvis", action.value))
                "Copied to clipboard"
            }
        }
    }

    private fun launchAppByNameOrPackage(context: Context, query: String): Boolean {
        val q = query.trim()
        if (q.contains('.') && launchPackage(context, q)) return true

        val lower = q.lowercase(Locale.US)
        val knownMap = mapOf(
            "system intelligence" to PKG_SYSTEM_INTELLIGENCE,
            "my collection" to PKG_MY_COLLECTION,
            "collection" to PKG_MY_COLLECTION,
            "nowbrief" to PKG_NOW_BRIEF,
            "now brief" to PKG_NOW_BRIEF,
            "better ecosystem services" to PKG_BES,
            "bes" to PKG_BES,
            "spotlight" to PKG_SPOTLIGHT,
            "photo guesser" to PKG_PHOTO_GUESSER,
            "chromaref" to PKG_CHROMA_REF,
            "opennudge" to PKG_OPEN_NUDGE,
            "samsung notes" to PKG_SAMSUNG_NOTES,
            "notes" to PKG_SAMSUNG_NOTES,
            "spotify" to PKG_SPOTIFY,
        )
        knownMap[lower]?.let { pkg ->
            if (pkg == PKG_NOW_BRIEF) return openNowBrief(context)
            if (launchPackage(context, pkg)) return true
        }

        // Dynamic lookup across all installed launcher apps
        val pm = context.packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolved = pm.queryIntentActivities(mainIntent, 0)
        val match = resolved.firstOrNull { info ->
            val label = info.loadLabel(pm).toString().lowercase(Locale.US)
            label == lower || label.contains(lower) || info.activityInfo.packageName.lowercase(Locale.US).contains(lower)
        }
        return if (match != null) launchPackage(context, match.activityInfo.packageName) else false
    }

    private fun openCalendarInsert(context: Context, title: String, extraDateHint: String): Boolean = runCatching {
        val intent = Intent(Intent.ACTION_INSERT).apply {
            data = CalendarContract.Events.CONTENT_URI
            putExtra(CalendarContract.Events.TITLE, title.ifBlank { "New event" })
            if (extraDateHint.isNotBlank()) {
                putExtra(CalendarContract.Events.DESCRIPTION, extraDateHint)
                parseIsoDateMillis(extraDateHint)?.let { startMs ->
                    putExtra(CalendarContract.EXTRA_EVENT_BEGIN_TIME, startMs)
                    putExtra(CalendarContract.EXTRA_EVENT_END_TIME, startMs + 60L * 60L * 1000L)
                }
            }
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun setAlarmFromText(context: Context, timeStr: String, label: String): Boolean = runCatching {
        val match = Regex("""(\d{1,2})[:.](\d{2})""").find(timeStr)
        val hour = match?.groupValues?.get(1)?.toIntOrNull()?.coerceIn(0, 23) ?: 8
        val min = match?.groupValues?.get(2)?.toIntOrNull()?.coerceIn(0, 59) ?: 0
        val intent = Intent(AlarmClock.ACTION_SET_ALARM).apply {
            putExtra(AlarmClock.EXTRA_HOUR, hour)
            putExtra(AlarmClock.EXTRA_MINUTES, min)
            putExtra(AlarmClock.EXTRA_MESSAGE, label.ifBlank { "Jarvis alarm" })
            putExtra(AlarmClock.EXTRA_SKIP_UI, false)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    private fun parseSeconds(raw: String): Int {
        val lower = raw.lowercase(Locale.US)
        val num = Regex("""(\d+)""").find(lower)?.groupValues?.get(1)?.toIntOrNull() ?: 300
        return when {
            lower.contains("hour") || lower.contains("hr") -> (num * 3600).coerceIn(60, 86400)
            lower.contains("min") -> (num * 60).coerceIn(10, 86400)
            else -> num.coerceIn(5, 86400)
        }
    }

    private fun parseIsoDateMillis(raw: String): Long? {
        val patterns = listOf("yyyy-MM-dd HH:mm", "yyyy-MM-dd'T'HH:mm", "yyyy-MM-dd")
        for (p in patterns) {
            val d = runCatching { SimpleDateFormat(p, Locale.US).parse(raw.trim()) }.getOrNull()
            if (d != null) return d.time
        }
        val cal = Calendar.getInstance()
        cal.add(Calendar.HOUR_OF_DAY, 1)
        cal.set(Calendar.MINUTE, 0)
        return null
    }

    private fun normalizeUrl(raw: String): String {
        val clean = raw.trim()
        return if (clean.startsWith("http://") || clean.startsWith("https://")) clean else "https://$clean"
    }
}
