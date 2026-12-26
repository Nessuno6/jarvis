package com.nessuno6.jarvis.privacy

import com.nessuno6.jarvis.data.BesDeviceBattery
import com.nessuno6.jarvis.data.JarvisMessage
import com.nessuno6.jarvis.data.MediaPick
import com.nessuno6.jarvis.data.PrivacyMode
import com.nessuno6.jarvis.data.SiIndexedItem
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Strict on-device privacy firewall, query scoper, PII redactor, and history isolator for Jarvis.
 *
 * Non-negotiable guarantees:
 * 1. Never dumps entire calendars, notification histories, contacts, or unrelated files to any cloud API.
 * 2. Extracts exact date windows and keywords locally on-device BEFORE querying System Intelligence or BES.
 * 3. Sensitive categories (Calendar, Notifications, Contacts, Paired Devices, Photos/Files) remain strictly
 *    on-device unless explicitly enabled by the user per category.
 * 4. Strips PII (emails, phone numbers, 12-20 digit card/secret numbers, IBANs, local storage paths)
 *    before any allowed snippet leaves the device.
 * 5. Private on-device conversation turns (and the prompts that triggered them) are NEVER leaked into
 *    subsequent cloud conversation history.
 */
object JarvisPrivacyEngine {

    data class QueryScope(
        val rawQuestion: String,
        val isCalendarIntent: Boolean,
        val isNotificationContactIntent: Boolean,
        val isFilesPhotosIntent: Boolean,
        val isDevicesBatteryIntent: Boolean,
        val isMediaIntent: Boolean,
        val isNowBriefIntent: Boolean,
        val keywords: List<String>,
        val dateWindow: Pair<Long, Long>?,
        val dateHintToken: String?,
        val narrowSearchQuery: String,
    ) {
        val requestsPersonalDeviceContext: Boolean
            get() = isCalendarIntent ||
                isNotificationContactIntent ||
                isFilesPhotosIntent ||
                isDevicesBatteryIntent ||
                isMediaIntent ||
                isNowBriefIntent
    }

    data class EffectivePrivacyPolicy(
        val mode: PrivacyMode,
        val allowCalendarInCloud: Boolean,
        val allowNotifContactsInCloud: Boolean,
        val allowPhotosFilesInCloud: Boolean,
        val allowDevicesInCloud: Boolean,
        val allowMediaInCloud: Boolean,
        val redactPiiBeforeCloud: Boolean,
        val confirmBeforeCloudSend: Boolean,
    )

    data class RedactionResult(
        val text: String,
        val redactionCount: Int,
    )

    data class ScopedContextPlan(
        val scope: QueryScope,
        val matchedSiItems: List<SiIndexedItem>,
        val matchedDevices: List<BesDeviceBattery>,
        val matchedMedia: List<MediaPick>,
        val cloudSiItems: List<SiIndexedItem>,
        val cloudDevices: List<BesDeviceBattery>,
        val cloudMedia: List<MediaPick>,
        val protectedOnDeviceSiItems: List<SiIndexedItem>,
        val protectedOnDeviceDevices: List<BesDeviceBattery>,
        val shouldAnswerStrictlyOnDevice: Boolean,
        val blockedReason: String,
    ) {
        val cloudSharedSourceLabels: List<String>
            get() = buildList {
                val siTypes = cloudSiItems.map { it.type.uppercase(Locale.US) }.distinct()
                if ("CALENDAR" in siTypes) add("Calendar (${cloudSiItems.count { it.type.equals("CALENDAR", true) }})")
                if ("NOTIFICATION" in siTypes) add("Notifications (${cloudSiItems.count { it.type.equals("NOTIFICATION", true) }})")
                if ("CONTACT" in siTypes) add("Contacts (${cloudSiItems.count { it.type.equals("CONTACT", true) }})")
                if (siTypes.any { it in setOf("PHOTO", "VIDEO", "FILE", "APP") }) {
                    val count = cloudSiItems.count { it.type.uppercase(Locale.US) in setOf("PHOTO", "VIDEO", "FILE", "APP") }
                    add("Indexed files ($count)")
                }
                if (cloudDevices.isNotEmpty()) add("Paired devices (${cloudDevices.size})")
                if (cloudMedia.isNotEmpty()) add("Media picks (${cloudMedia.size})")
            }
    }

    private val CALENDAR_WORDS = setOf(
        "event", "events", "calendar", "appointment", "appointments", "meeting", "meetings",
        "schedule", "scheduled", "agenda", "reminder", "reminders", "dentist", "doctor",
        "flight", "train", "dinner", "lunch", "birthday", "interview", "class",
        "reservation", "booking", "conference", "deadline", "standup", "sync",
        "today", "tomorrow", "tonight", "yesterday", "weekend",
        "monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday",
    )

    private val CALENDAR_PHRASES = listOf(
        "when is", "what time", "do i have", "am i free", "my schedule", "this week",
        "next week", "on my calendar", "coming up", "upcoming event", "my day",
    )

    private val NOTIF_CONTACT_WORDS = setOf(
        "notification", "notifications", "message", "messages", "whatsapp", "telegram", "signal",
        "sms", "texted", "email", "emails", "mail", "contact", "contacts", "phone", "number",
        "missed", "replied", "inbox", "unread",
    )

    private val FILES_PHOTOS_WORDS = setOf(
        "photo", "photos", "picture", "pictures", "image", "images", "screenshot", "screenshots",
        "file", "files", "document", "documents", "pdf", "receipt", "receipts", "passport",
        "ticket", "tickets", "video", "videos", "note", "notes", "collection", "saved",
    )

    private val DEVICES_WORDS = setOf(
        "battery", "batteries", "charging", "charge", "charged", "tablet", "buds", "earbuds",
        "watch", "laptop", "pc", "computer", "device", "devices", "paired", "ecosystem", "bes",
    )

    private val MEDIA_WORDS = setOf(
        "spotify", "youtube", "music", "song", "songs", "playlist", "listen", "video", "videos", "podcast",
    )

    private val BRIEF_PHRASES = listOf(
        "now brief", "nowbrief", "daily brief", "morning brief", "brief me", "briefing", "catch me up",
    )

    private val STOP_WORDS = setOf(
        "a", "an", "the", "is", "are", "was", "were", "be", "been", "am", "do", "does", "did",
        "have", "has", "had", "i", "me", "my", "mine", "you", "your", "we", "our", "it", "its",
        "in", "on", "at", "to", "for", "of", "with", "about", "from", "by", "as", "into", "or",
        "and", "but", "if", "so", "than", "that", "this", "these", "those", "there", "here",
        "when", "what", "where", "who", "which", "how", "why", "can", "could", "would", "should",
        "will", "any", "some", "all", "check", "find", "show", "tell", "give", "get", "list",
        "look", "search", "please", "jarvis", "hey", "hi", "hello", "event", "events", "calendar",
        "schedule", "today", "tomorrow", "tonight", "yesterday", "week", "next", "this", "time", "date",
    )

    private val WEEKDAYS = mapOf(
        "sunday" to Calendar.SUNDAY,
        "monday" to Calendar.MONDAY,
        "tuesday" to Calendar.TUESDAY,
        "wednesday" to Calendar.WEDNESDAY,
        "thursday" to Calendar.THURSDAY,
        "friday" to Calendar.FRIDAY,
        "saturday" to Calendar.SATURDAY,
    )

    private val MONTHS = mapOf(
        "jan" to Calendar.JANUARY, "january" to Calendar.JANUARY,
        "feb" to Calendar.FEBRUARY, "february" to Calendar.FEBRUARY,
        "mar" to Calendar.MARCH, "march" to Calendar.MARCH,
        "apr" to Calendar.APRIL, "april" to Calendar.APRIL,
        "may" to Calendar.MAY,
        "jun" to Calendar.JUNE, "june" to Calendar.JUNE,
        "jul" to Calendar.JULY, "july" to Calendar.JULY,
        "aug" to Calendar.AUGUST, "august" to Calendar.AUGUST,
        "sep" to Calendar.SEPTEMBER, "sept" to Calendar.SEPTEMBER, "september" to Calendar.SEPTEMBER,
        "oct" to Calendar.OCTOBER, "october" to Calendar.OCTOBER,
        "nov" to Calendar.NOVEMBER, "november" to Calendar.NOVEMBER,
        "dec" to Calendar.DECEMBER, "december" to Calendar.DECEMBER,
    )

    private val EMAIL_REGEX = Regex("""[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\.[A-Za-z]{2,}""")
    private val PHONE_REGEX = Regex("""(?<!\d)(?:\+?\d{1,3}[\s.-]?)?\(?\d{3}\)?[\s.-]?\d{3}[\s.-]?\d{4}(?!\d)""")
    private val LONG_SECRET_NUMBER_REGEX = Regex("""(?<!\d)\d(?:[\s-]?\d){11,19}(?!\d)""")
    private val IBAN_REGEX = Regex("""\b[A-Z]{2}\d{2}[A-Z0-9]{11,30}\b""")
    private val FILE_PATH_REGEX = Regex("""(?:/storage|/sdcard|/data)/[^\s,;]+""")

    fun analyzeQuery(question: String, nowMs: Long = System.currentTimeMillis()): QueryScope {
        val clean = question.trim()
        val lower = clean.lowercase(Locale.US)
        val rawTokens = lower.split(Regex("[^\\p{L}\\p{N}_-]+")).filter { it.isNotBlank() }

        val dateInfo = extractDateWindow(lower, rawTokens, nowMs)
        val isCalendar = dateInfo != null ||
            rawTokens.any { it in CALENDAR_WORDS } ||
            CALENDAR_PHRASES.any { lower.contains(it) }
        val isNotifContact = rawTokens.any { it in NOTIF_CONTACT_WORDS }
        val isFilesPhotos = rawTokens.any { it in FILES_PHOTOS_WORDS }
        val isDevices = rawTokens.any { it in DEVICES_WORDS }
        val isMedia = rawTokens.any { it in MEDIA_WORDS }
        val isBrief = BRIEF_PHRASES.any { lower.contains(it) }

        val keywords = rawTokens
            .filter { token ->
                token.length >= 2 &&
                    token !in STOP_WORDS &&
                    token !in WEEKDAYS &&
                    token !in MONTHS &&
                    !token.all { it.isDigit() }
            }
            .distinct()
            .take(5)

        val narrowParts = buildList {
            addAll(keywords)
            if (dateInfo?.second != null) add(dateInfo.second!!)
        }
        val narrowQuery = narrowParts.joinToString(" ").ifBlank { clean.take(64) }

        return QueryScope(
            rawQuestion = clean,
            isCalendarIntent = isCalendar,
            isNotificationContactIntent = isNotifContact,
            isFilesPhotosIntent = isFilesPhotos,
            isDevicesBatteryIntent = isDevices,
            isMediaIntent = isMedia,
            isNowBriefIntent = isBrief,
            keywords = keywords,
            dateWindow = dateInfo?.first,
            dateHintToken = dateInfo?.second,
            narrowSearchQuery = narrowQuery,
        )
    }

    /**
     * Strictly narrows System Intelligence hits on-device so Jarvis NEVER forwards
     * full calendars, raw notification dumps, or low-relevance files.
     */
    fun filterSiHits(
        hits: List<SiIndexedItem>,
        scope: QueryScope,
        nowMs: Long = System.currentTimeMillis(),
        maxCalendarHits: Int = 5,
        maxOtherHits: Int = 5,
    ): List<SiIndexedItem> {
        val calendarHits = hits.filter { it.type.equals("CALENDAR", ignoreCase = true) }
        val otherHits = hits.filterNot { it.type.equals("CALENDAR", ignoreCase = true) }

        val filteredCal = calendarHits
            .filter { item ->
                val inWindow = scope.dateWindow?.let { (start, end) ->
                    item.timestampMs in start..end
                } ?: true
                val matchesKeyword = if (scope.keywords.isEmpty()) {
                    scope.dateWindow != null ||
                        (item.timestampMs >= startOfDayMs(nowMs) && item.timestampMs <= nowMs + 7L * DAY_MS)
                } else {
                    val hay = "${item.title} ${item.subtitle} ${item.bodyText} ${item.tags}".lowercase(Locale.US)
                    scope.keywords.any { kw -> hay.contains(kw) } || item.score >= 0.70
                }
                inWindow && matchesKeyword
            }
            .sortedBy { kotlin.math.abs(it.timestampMs - nowMs) }
            .take(maxCalendarHits)

        val filteredOther = otherHits
            .filter { item ->
                if (scope.keywords.isEmpty()) {
                    item.score >= 0.55
                } else {
                    val hay = "${item.title} ${item.subtitle} ${item.shortDescription} ${item.bodyText} ${item.tags}".lowercase(Locale.US)
                    scope.keywords.any { kw -> hay.contains(kw) } || item.score >= 0.65
                }
            }
            .sortedByDescending { it.score }
            .take(maxOtherHits)

        return (filteredCal + filteredOther).distinctBy { it.id }
    }

    fun buildContextPlan(
        scope: QueryScope,
        matchedSi: List<SiIndexedItem>,
        matchedDevices: List<BesDeviceBattery>,
        matchedMedia: List<MediaPick>,
        policy: EffectivePrivacyPolicy,
        hasCloudApiAvailable: Boolean,
    ): ScopedContextPlan {
        if (policy.mode == PrivacyMode.ON_DEVICE_ONLY || !hasCloudApiAvailable) {
            val reason = if (policy.mode == PrivacyMode.ON_DEVICE_ONLY) {
                "Privacy mode is On-device only"
            } else {
                "No Google Gemini API key configured"
            }
            return ScopedContextPlan(
                scope = scope,
                matchedSiItems = matchedSi,
                matchedDevices = matchedDevices,
                matchedMedia = matchedMedia,
                cloudSiItems = emptyList(),
                cloudDevices = emptyList(),
                cloudMedia = emptyList(),
                protectedOnDeviceSiItems = matchedSi,
                protectedOnDeviceDevices = matchedDevices,
                shouldAnswerStrictlyOnDevice = true,
                blockedReason = reason,
            )
        }

        val (cloudSi, protectedSi) = matchedSi.partition { isSiTypeAllowedInCloud(it.type, policy) }
        val cloudDevices = if (policy.allowDevicesInCloud) matchedDevices else emptyList()
        val protectedDevices = if (policy.allowDevicesInCloud) emptyList() else matchedDevices
        val cloudMedia = if (policy.allowMediaInCloud) matchedMedia else emptyList()

        // Core privacy firewall:
        // If the user explicitly asked about a sensitive device category that is NOT opted into Cloud,
        // keep the ENTIRE turn strictly on-device so the question itself never leaks personal intent.
        val calendarBlocked = scope.isCalendarIntent && !policy.allowCalendarInCloud
        val notifContactBlocked = scope.isNotificationContactIntent && !policy.allowNotifContactsInCloud
        val devicesBlocked = scope.isDevicesBatteryIntent && !policy.allowDevicesInCloud
        val onlyProtectedHits = (protectedSi.isNotEmpty() || protectedDevices.isNotEmpty()) &&
            cloudSi.isEmpty() && cloudDevices.isEmpty() && cloudMedia.isEmpty()

        val strictlyOnDevice = calendarBlocked || notifContactBlocked || devicesBlocked || onlyProtectedHits
        val reason = when {
            calendarBlocked -> "Calendar stays strictly on-device"
            notifContactBlocked -> "Notifications & contacts stay strictly on-device"
            devicesBlocked -> "Paired device status stays strictly on-device"
            onlyProtectedHits -> "Matched personal items are restricted to on-device"
            else -> ""
        }

        return ScopedContextPlan(
            scope = scope,
            matchedSiItems = matchedSi,
            matchedDevices = matchedDevices,
            matchedMedia = matchedMedia,
            cloudSiItems = if (strictlyOnDevice) emptyList() else cloudSi,
            cloudDevices = if (strictlyOnDevice) emptyList() else cloudDevices,
            cloudMedia = if (strictlyOnDevice) emptyList() else cloudMedia,
            protectedOnDeviceSiItems = protectedSi,
            protectedOnDeviceDevices = protectedDevices,
            shouldAnswerStrictlyOnDevice = strictlyOnDevice,
            blockedReason = reason,
        )
    }

    private fun isSiTypeAllowedInCloud(type: String, policy: EffectivePrivacyPolicy): Boolean {
        if (policy.mode == PrivacyMode.ON_DEVICE_ONLY) return false
        return when (type.uppercase(Locale.US)) {
            "CALENDAR" -> policy.allowCalendarInCloud
            "NOTIFICATION", "CONTACT" -> policy.allowNotifContactsInCloud
            "PHOTO", "VIDEO", "FILE", "APP" -> policy.allowPhotosFilesInCloud
            else -> false
        }
    }

    /**
     * Strips emails, phone numbers, 12-20 digit numeric identifiers, IBANs, and raw local paths
     * before sending any allowed text to Google Gemini API.
     */
    fun redactForCloud(text: String): RedactionResult {
        if (text.isBlank()) return RedactionResult(text, 0)
        var count = 0
        var out = text

        fun replaceCounting(regex: Regex, placeholder: String) {
            out = regex.replace(out) {
                count++
                placeholder
            }
        }

        replaceCounting(EMAIL_REGEX, "[email]")
        replaceCounting(IBAN_REGEX, "[iban]")
        replaceCounting(LONG_SECRET_NUMBER_REGEX, "[redacted-id]")
        replaceCounting(PHONE_REGEX, "[phone]")
        replaceCounting(FILE_PATH_REGEX, "[local-file]")

        return RedactionResult(out, count)
    }

    /**
     * Isolates private on-device turns (and the user questions that triggered them)
     * so sensitive exchanges never leak into later cloud API requests.
     */
    fun filterCloudSafeHistory(history: List<JarvisMessage>, maxTurns: Int = 6): List<JarvisMessage> {
        val safe = buildList {
            for (i in history.indices) {
                val msg = history[i]
                if (!msg.isUser && msg.isPrivateOnDevice) continue
                val next = history.getOrNull(i + 1)
                if (msg.isUser && next != null && next.isPrivateOnDevice) continue
                add(msg)
            }
        }
        return safe.takeLast(maxTurns)
    }

    fun buildDeterministicOnDeviceAnswer(
        scope: QueryScope,
        siItems: List<SiIndexedItem>,
        devices: List<BesDeviceBattery>,
        media: List<MediaPick>,
    ): String {
        val calHits = siItems.filter { it.type.equals("CALENDAR", ignoreCase = true) }
        val otherSi = siItems.filterNot { it.type.equals("CALENDAR", ignoreCase = true) }

        if (calHits.isEmpty() && otherSi.isEmpty() && devices.isEmpty() && media.isEmpty()) {
            return when {
                scope.isCalendarIntent && scope.keywords.isEmpty() && scope.dateWindow == null ->
                    "To protect your privacy, Jarvis never scans your whole calendar. Mention a day (like \"today\", \"tomorrow\", or \"Friday\") or an event keyword (like \"dentist\" or \"flight\")."
                scope.isCalendarIntent ->
                    "No matching calendar events were found on-device for \"${scope.narrowSearchQuery}\"."
                scope.isDevicesBatteryIntent ->
                    "No paired device battery data is currently available from Better Ecosystem Services. Connect BES in the Apps tab first."
                else ->
                    "Kept strictly on-device. No local model is active in System Intelligence right now, and no matching local records were found for \"${scope.narrowSearchQuery}\"."
            }
        }

        return buildString {
            if (calHits.isNotEmpty()) {
                appendLine(if (calHits.size == 1) "Matching event (on-device):" else "${calHits.size} matching events (on-device):")
                calHits.forEach { ev ->
                    val detail = ev.subtitle.ifBlank { formatEventDate(ev.timestampMs) }
                    append("• ${ev.title}")
                    if (detail.isNotBlank()) append(" — $detail")
                    if (ev.bodyText.isNotBlank()) append("\n  ${ev.bodyText.take(120)}")
                    appendLine()
                }
            }
            if (devices.isNotEmpty()) {
                if (isNotEmpty()) appendLine()
                appendLine("Connected devices (on-device via BES):")
                devices.forEach { d ->
                    val chargeLabel = if (d.charging) "charging" else "on battery"
                    val caseInfo = if (d.casePercent in 0..100) " · case ${d.casePercent}%" else ""
                    appendLine("• ${d.deviceName}: ${d.percent}% ($chargeLabel$caseInfo)")
                }
            }
            if (otherSi.isNotEmpty()) {
                if (isNotEmpty()) appendLine()
                appendLine("From System Intelligence (on-device):")
                otherSi.take(5).forEach { si ->
                    val snippet = si.shortDescription.ifBlank { si.subtitle.ifBlank { si.bodyText.take(100) } }
                    append("• [${si.type}] ${si.title}")
                    if (snippet.isNotBlank()) append(" — $snippet")
                    appendLine()
                }
            }
            if (media.isNotEmpty()) {
                if (isNotEmpty()) appendLine()
                appendLine("Your personalized picks:")
                media.take(3).forEach { pick ->
                    appendLine("• [${pick.source}] ${pick.title} — ${pick.subtitle}")
                }
            }
        }.trim()
    }

    private fun extractDateWindow(
        lower: String,
        tokens: List<String>,
        nowMs: Long,
    ): Pair<Pair<Long, Long>, String?>? {
        val dateFmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)

        if ("today" in tokens || "tonight" in tokens) {
            val start = startOfDayMs(nowMs)
            return (start to (start + DAY_MS - 1L)) to dateFmt.format(Date(start))
        }
        if ("tomorrow" in tokens) {
            val start = startOfDayMs(nowMs) + DAY_MS
            return (start to (start + DAY_MS - 1L)) to dateFmt.format(Date(start))
        }
        if ("yesterday" in tokens) {
            val start = startOfDayMs(nowMs) - DAY_MS
            return (start to (start + DAY_MS - 1L)) to dateFmt.format(Date(start))
        }
        if (lower.contains("this week")) {
            val start = startOfDayMs(nowMs)
            return (start to (start + 7L * DAY_MS - 1L)) to null
        }
        if (lower.contains("next week")) {
            val start = startOfDayMs(nowMs) + 7L * DAY_MS
            return (start to (start + 7L * DAY_MS - 1L)) to null
        }

        Regex("""\b(\d{4})-(\d{2})-(\d{2})\b""").find(lower)?.let { m ->
            val y = m.groupValues[1].toIntOrNull()
            val mo = m.groupValues[2].toIntOrNull()
            val d = m.groupValues[3].toIntOrNull()
            if (y != null && mo in 1..12 && d in 1..31) {
                val cal = Calendar.getInstance().apply {
                    timeInMillis = nowMs
                    set(y, mo!! - 1, d!!, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val start = cal.timeInMillis
                return (start to (start + DAY_MS - 1L)) to dateFmt.format(Date(start))
            }
        }

        for (i in tokens.indices) {
            val month = MONTHS[tokens[i]] ?: continue
            val dayAfter = tokens.getOrNull(i + 1)?.toIntOrNull()?.takeIf { it in 1..31 }
            val dayBefore = tokens.getOrNull(i - 1)?.toIntOrNull()?.takeIf { it in 1..31 }
            val day = dayAfter ?: dayBefore ?: continue
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.MONTH, month)
                set(Calendar.DAY_OF_MONTH, day)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val start = cal.timeInMillis
            return (start to (start + DAY_MS - 1L)) to dateFmt.format(Date(start))
        }

        for (tok in tokens) {
            val targetDow = WEEKDAYS[tok] ?: continue
            val cal = Calendar.getInstance().apply {
                timeInMillis = nowMs
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            val currentDow = cal.get(Calendar.DAY_OF_WEEK)
            var delta = (targetDow - currentDow + 7) % 7
            if (delta == 0 && lower.contains("next $tok")) delta = 7
            cal.add(Calendar.DAY_OF_YEAR, delta)
            val start = cal.timeInMillis
            return (start to (start + DAY_MS - 1L)) to dateFmt.format(Date(start))
        }

        return null
    }

    private fun startOfDayMs(ts: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ts
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun formatEventDate(ts: Long): String {
        if (ts <= 0L) return ""
        return SimpleDateFormat("EEE, MMM d · HH:mm", Locale.getDefault()).format(Date(ts))
    }

    private const val DAY_MS = 24L * 60L * 60L * 1000L
}
