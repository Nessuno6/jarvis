package com.nessuno6.jarvis.apps

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.nessuno6.jarvis.data.MediaPick
import com.nessuno6.jarvis.data.PrivacyMode
import com.nessuno6.jarvis.data.SiAiConfig
import com.nessuno6.jarvis.data.SiConnectionStatus
import com.nessuno6.jarvis.data.SiIndexedItem
import com.nessuno6.jarvis.data.SiStats
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/**
 * Zero-Trust client bridge into System Intelligence (`com.nessuno6.systemintelligence`).
 * Guarded by `com.nessuno6.systemintelligence.permission.ACCESS_INDEXED_FILES` and
 * System Intelligence's per-app privacy allowlist.
 */
class SystemIntelligenceBridge(private val context: Context) {

    fun isInstalled(): Boolean = runCatching {
        context.packageManager.getPackageInfo(PACKAGE_NAME, 0)
        true
    }.getOrDefault(false)

    fun hasRuntimePermission(): Boolean =
        ContextCompat.checkSelfPermission(context, PERMISSION_ACCESS_INDEXED_FILES) ==
            PackageManager.PERMISSION_GRANTED

    fun openSystemIntelligenceApp(): Boolean = runCatching {
        val intent = context.packageManager.getLaunchIntentForPackage(PACKAGE_NAME)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        } ?: return false
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    fun openAiSettings(section: String = ""): Boolean {
        val targeted = runCatching {
            val intent = Intent(ACTION_OPEN_AI_SETTINGS).apply {
                setPackage(PACKAGE_NAME)
                if (section.isNotBlank()) putExtra("section", section)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            true
        }.getOrDefault(false)
        return targeted || openSystemIntelligenceApp()
    }

    suspend fun probeStatusAndStats(): Pair<SiConnectionStatus, SiStats?> = withContext(Dispatchers.IO) {
        if (!isInstalled()) return@withContext SiConnectionStatus.NOT_INSTALLED to null
        if (!hasRuntimePermission()) return@withContext SiConnectionStatus.PERMISSION_REQUIRED to null

        try {
            val uri = Uri.parse("content://$AUTHORITY/stats")
            context.contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val stats = SiStats(
                        totalItems = c.getIntOrDefault("total_items", 0),
                        embeddedItems = c.getIntOrDefault("embedded_items", 0),
                        lastRunMs = c.getLongOrDefault("last_run_ms", 0L),
                        lastRunSummary = c.getStringOrEmpty("last_run_summary"),
                        modelSignature = c.getStringOrEmpty("model_signature"),
                    )
                    return@withContext SiConnectionStatus.CONNECTED to stats
                }
            }
            SiConnectionStatus.CONNECTED to SiStats()
        } catch (_: SecurityException) {
            SiConnectionStatus.LOCKED_IN_SI to null
        } catch (_: Throwable) {
            SiConnectionStatus.LOCKED_IN_SI to null
        }
    }

    suspend fun fetchAiConfig(): SiAiConfig? = withContext(Dispatchers.IO) {
        if (!isInstalled() || !hasRuntimePermission()) return@withContext null
        runCatching {
            val b = context.contentResolver.call(
                Uri.parse("content://$AUTHORITY"),
                METHOD_AI_CONFIG_STATUS,
                null,
                null,
            ) ?: return@runCatching null
            SiAiConfig(
                hasApiKeys = b.getBoolean("has_api_keys", false),
                activeKeyCount = b.getInt("active_key_count", 0),
                geminiModel = b.getString("gemini_model").orEmpty().ifBlank { "gemini-helium" },
                geminiModelDisplay = b.getString("gemini_model_display").orEmpty().ifBlank { "Gemini Helium" },
                thinkingLevel = b.getString("thinking_level").orEmpty().ifBlank { "AUTO" },
                thinkingLabel = b.getString("thinking_label").orEmpty().ifBlank { "Auto" },
                privacyMode = PrivacyMode.fromKey(b.getString("privacy_mode")),
                allowCollectionInCloud = b.getBoolean("allow_collection_cloud", true),
                allowCalendarInCloud = b.getBoolean("allow_calendar_cloud", false),
                allowNotifContactsInCloud = b.getBoolean("allow_notif_contacts_cloud", false),
                allowPhotosFilesInCloud = b.getBoolean("allow_photos_files_cloud", false),
                redactPii = b.getBoolean("redact_pii", true),
                confirmBeforeSend = b.getBoolean("confirm_before_send", false),
                localLlmReady = b.getBoolean("local_llm_ready", false),
                localLlmName = b.getString("local_llm_name").orEmpty(),
            )
        }.getOrNull()
    }

    suspend fun search(
        query: String,
        type: String? = null,
        semantic: Boolean = true,
        limit: Int = 20,
    ): List<SiIndexedItem> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2 || !isInstalled() || !hasRuntimePermission()) return@withContext emptyList()
        runCatching {
            val builder = Uri.parse("content://$AUTHORITY/search").buildUpon()
                .appendQueryParameter("q", clean)
                .appendQueryParameter("semantic", if (semantic) "true" else "false")
                .appendQueryParameter("limit", limit.coerceIn(1, 50).toString())
            if (!type.isNullOrBlank()) builder.appendQueryParameter("type", type)
            queryItemsCursor(builder.build())
        }.getOrDefault(emptyList())
    }

    suspend fun fetchRecentByType(type: String, limit: Int = 12): List<SiIndexedItem> =
        withContext(Dispatchers.IO) {
            if (!isInstalled() || !hasRuntimePermission()) return@withContext emptyList()
            runCatching {
                val uri = Uri.parse("content://$AUTHORITY/items").buildUpon()
                    .appendQueryParameter("type", type)
                    .appendQueryParameter("limit", limit.coerceIn(1, 40).toString())
                    .build()
                queryItemsCursor(uri)
            }.getOrDefault(emptyList())
        }

    suspend fun runLocalLlm(
        system: String,
        prompt: String,
        preferPeerOffload: Boolean = true,
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        if (!isInstalled()) return@withContext Result.failure(IllegalStateException("System Intelligence is not installed"))
        if (!hasRuntimePermission()) return@withContext Result.failure(SecurityException("Permission required"))
        runCatching {
            val extras = Bundle().apply {
                putString("system", system)
                putString("prompt", prompt)
                putBoolean("prefer_overnight", false)
                putBoolean("prefer_peer_offload", preferPeerOffload)
                putBoolean("allow_local_fallback", true)
                putBoolean("allow_internet_offload", true)
            }
            val bundle = context.contentResolver.call(
                Uri.parse("content://$AUTHORITY"),
                METHOD_RUN_LOCAL_LLM,
                prompt,
                extras,
            ) ?: throw IllegalStateException("No response from System Intelligence local AI")
            val ok = bundle.getBoolean("ok", false)
            val reply = bundle.getString("reply").orEmpty().trim()
            val modelName = bundle.getString("model_name").orEmpty().ifBlank { "On-device AI" }
            if (!ok || reply.isBlank()) {
                throw IllegalStateException(bundle.getString("error").orEmpty().ifBlank { "Local AI unavailable" })
            }
            reply to modelName
        }
    }

    suspend fun runCloudGeminiBroker(
        prompt: String,
        maxOutputTokens: Int? = 2048,
    ): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        if (!isInstalled()) return@withContext Result.failure(IllegalStateException("System Intelligence is not installed"))
        if (!hasRuntimePermission()) return@withContext Result.failure(SecurityException("Connect System Intelligence first"))
        runCatching {
            val extras = Bundle().apply {
                putString("prompt", prompt)
                if (maxOutputTokens != null && maxOutputTokens > 0) {
                    putInt("max_output_tokens", maxOutputTokens)
                }
            }
            val bundle = context.contentResolver.call(
                Uri.parse("content://$AUTHORITY"),
                METHOD_RUN_CLOUD_GEMINI,
                prompt,
                extras,
            ) ?: throw IllegalStateException("No response from System Intelligence broker")
            val ok = bundle.getBoolean("ok", false)
            val reply = bundle.getString("reply").orEmpty().trim()
            val modelId = bundle.getString("model_id").orEmpty().ifBlank { "Gemini" }
            if (!ok || reply.isBlank()) {
                throw IllegalStateException(bundle.getString("error").orEmpty().ifBlank { "System Intelligence Cloud AI failed" })
            }
            reply to "$modelId (SI Vault)"
        }
    }

    suspend fun transcribeAudioOnDevice(mediaUri: Uri): Result<String> = withContext(Dispatchers.IO) {
        if (!isInstalled() || !hasRuntimePermission()) {
            return@withContext Result.failure(IllegalStateException("System Intelligence Whisper is not connected"))
        }
        runCatching {
            runCatching {
                context.grantUriPermission(PACKAGE_NAME, mediaUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val extras = Bundle().apply { putString("media_uri", mediaUri.toString()) }
            val bundle = context.contentResolver.call(
                Uri.parse("content://$AUTHORITY"),
                METHOD_TRANSCRIBE_AUDIO,
                mediaUri.toString(),
                extras,
            ) ?: throw IllegalStateException("No response from Whisper transcriber")
            val ok = bundle.getBoolean("ok", false)
            val transcript = bundle.getString("transcript").orEmpty().trim()
            if (!ok || transcript.isBlank()) {
                throw IllegalStateException(bundle.getString("error").orEmpty().ifBlank { "No speech detected" })
            }
            transcript
        }
    }

    suspend fun proposeActions(text: String, sourceTitle: String): Result<Int> = withContext(Dispatchers.IO) {
        if (!isInstalled() || !hasRuntimePermission() || text.isBlank()) {
            return@withContext Result.success(0)
        }
        runCatching {
            val extras = Bundle().apply {
                putString("text", text.take(2200))
                putString("source_id", "jarvis_${System.currentTimeMillis()}")
                putString("source_title", sourceTitle.ifBlank { "Jarvis" })
            }
            val bundle = context.contentResolver.call(
                Uri.parse("content://$AUTHORITY"),
                METHOD_PROPOSE_ACTIONS,
                text.take(2200),
                extras,
            )
            bundle?.getInt("created", 0) ?: 0
        }
    }

    suspend fun fetchMediaPicks(): List<MediaPick> = withContext(Dispatchers.IO) {
        if (!isInstalled() || !hasRuntimePermission()) return@withContext emptyList()
        val picks = mutableListOf<MediaPick>()
        runCatching {
            val sp = context.contentResolver.call(
                Uri.parse("content://$AUTHORITY"),
                METHOD_GET_SPOTIFY_PICK,
                null,
                null,
            )
            val raw = sp?.getString("json").orEmpty()
            if (sp?.getBoolean("ok", false) == true && raw.isNotBlank()) {
                val obj = JSONObject(raw)
                val title = obj.optString("title").ifBlank { obj.optString("name") }
                val artist = obj.optString("artist").ifBlank { obj.optString("subtitle") }
                val url = obj.optString("uri").ifBlank { obj.optString("url") }
                if (title.isNotBlank()) {
                    picks.add(MediaPick("Spotify", title, artist, url))
                }
            }
        }
        runCatching {
            val yt = context.contentResolver.call(
                Uri.parse("content://$AUTHORITY"),
                METHOD_GET_YOUTUBE_PICKS,
                null,
                Bundle().apply { putInt("limit", 3) },
            )
            val raw = yt?.getString("json").orEmpty()
            if (yt?.getBoolean("ok", false) == true && raw.isNotBlank()) {
                val arr = JSONArray(raw)
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val title = obj.optString("title")
                    val channel = obj.optString("channel").ifBlank { obj.optString("subtitle") }
                    val url = obj.optString("url")
                    if (title.isNotBlank()) {
                        picks.add(MediaPick("YouTube", title, channel, url))
                    }
                }
            }
        }
        picks
    }

    private fun queryItemsCursor(uri: Uri): List<SiIndexedItem> {
        val list = mutableListOf<SiIndexedItem>()
        context.contentResolver.query(uri, null, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getStringOrEmpty("id")
                if (id.isBlank()) continue
                list.add(
                    SiIndexedItem(
                        id = id,
                        type = c.getStringOrEmpty("type").ifBlank { "FILE" },
                        title = c.getStringOrEmpty("title"),
                        subtitle = c.getStringOrEmpty("subtitle"),
                        shortDescription = c.getStringOrEmpty("short_description"),
                        bodyText = c.getStringOrEmpty("body_text"),
                        tags = c.getStringOrEmpty("tags"),
                        uri = c.getStringOrEmpty("uri"),
                        mimeType = c.getStringOrEmpty("mime_type"),
                        path = c.getStringOrEmpty("path"),
                        sizeBytes = c.getLongOrDefault("size_bytes", 0L),
                        timestampMs = c.getLongOrDefault("timestamp_ms", 0L),
                        score = c.getDoubleOrDefault("score", 0.5),
                        matchSource = c.getStringOrEmpty("match_source"),
                    ),
                )
            }
        }
        return list
    }

    private fun Cursor.getStringOrEmpty(col: String): String {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getString(idx).orEmpty() else ""
    }

    private fun Cursor.getIntOrDefault(col: String, fallback: Int): Int {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getInt(idx) else fallback
    }

    private fun Cursor.getLongOrDefault(col: String, fallback: Long): Long {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getLong(idx) else fallback
    }

    private fun Cursor.getDoubleOrDefault(col: String, fallback: Double): Double {
        val idx = getColumnIndex(col)
        return if (idx >= 0 && !isNull(idx)) getDouble(idx) else fallback
    }

    companion object {
        const val PACKAGE_NAME = "com.nessuno6.systemintelligence"
        const val AUTHORITY = "com.nessuno6.systemintelligence.provider"
        const val PERMISSION_ACCESS_INDEXED_FILES =
            "com.nessuno6.systemintelligence.permission.ACCESS_INDEXED_FILES"
        const val ACTION_OPEN_AI_SETTINGS = "com.nessuno6.systemintelligence.ACTION_OPEN_AI_SETTINGS"

        private const val METHOD_AI_CONFIG_STATUS = "ai_config_status"
        private const val METHOD_RUN_LOCAL_LLM = "run_local_llm"
        private const val METHOD_RUN_CLOUD_GEMINI = "run_cloud_gemini"
        private const val METHOD_TRANSCRIBE_AUDIO = "transcribe_audio"
        private const val METHOD_PROPOSE_ACTIONS = "propose_actions"
        private const val METHOD_GET_SPOTIFY_PICK = "get_spotify_pick"
        private const val METHOD_GET_YOUTUBE_PICKS = "get_youtube_picks"
    }
}
