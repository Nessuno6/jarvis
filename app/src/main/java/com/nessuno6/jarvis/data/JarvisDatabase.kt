package com.nessuno6.jarvis.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * Local-only SQLite store for Jarvis conversations and the Privacy Audit Log.
 * Ephemeral / Private Chat sessions are kept strictly in memory and never written here.
 */
class JarvisDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DB_NAME, null, DB_VERSION) {

    private val json = Json { ignoreUnknownKeys = true }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE sessions (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                updated_at_ms INTEGER NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL(
            """
            CREATE TABLE messages (
                id TEXT PRIMARY KEY,
                session_id TEXT NOT NULL,
                is_user INTEGER NOT NULL,
                text TEXT NOT NULL,
                timestamp_ms INTEGER NOT NULL,
                is_private_on_device INTEGER NOT NULL,
                engine_label TEXT NOT NULL,
                privacy_badge TEXT NOT NULL,
                redacted_count INTEGER NOT NULL,
                shared_sources_json TEXT NOT NULL,
                actions_json TEXT NOT NULL,
                audit_preview TEXT NOT NULL
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_messages_session ON messages(session_id, timestamp_ms)")

        db.execSQL(
            """
            CREATE TABLE privacy_audit (
                id TEXT PRIMARY KEY,
                timestamp_ms INTEGER NOT NULL,
                destination TEXT NOT NULL,
                engine_label TEXT NOT NULL,
                is_on_device INTEGER NOT NULL,
                shared_sources_json TEXT NOT NULL,
                redacted_count INTEGER NOT NULL,
                preview TEXT NOT NULL
            )
            """.trimIndent(),
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun upsertSession(session: ChatSession) {
        if (session.isEphemeral) return
        val cv = ContentValues().apply {
            put("id", session.id)
            put("title", session.title)
            put("updated_at_ms", session.updatedAtMs)
        }
        writableDatabase.insertWithOnConflict("sessions", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getSessions(limit: Int = 30): List<ChatSession> {
        val list = mutableListOf<ChatSession>()
        readableDatabase.rawQuery(
            """
            SELECT s.id, s.title, s.updated_at_ms, COUNT(m.id)
            FROM sessions s
            LEFT JOIN messages m ON m.session_id = s.id
            GROUP BY s.id
            ORDER BY s.updated_at_ms DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ChatSession(
                        id = c.getString(0),
                        title = c.getString(1),
                        updatedAtMs = c.getLong(2),
                        messageCount = c.getInt(3),
                    ),
                )
            }
        }
        return list
    }

    fun insertMessage(msg: JarvisMessage) {
        val cv = ContentValues().apply {
            put("id", msg.id)
            put("session_id", msg.sessionId)
            put("is_user", if (msg.isUser) 1 else 0)
            put("text", msg.text)
            put("timestamp_ms", msg.timestampMs)
            put("is_private_on_device", if (msg.isPrivateOnDevice) 1 else 0)
            put("engine_label", msg.engineLabel)
            put("privacy_badge", msg.privacyBadge)
            put("redacted_count", msg.redactedCount)
            put("shared_sources_json", json.encodeToString(msg.sharedSources))
            put("actions_json", json.encodeToString(msg.actions))
            put("audit_preview", msg.auditPayloadPreview.take(1200))
        }
        writableDatabase.insertWithOnConflict("messages", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getMessages(sessionId: String): List<JarvisMessage> {
        val list = mutableListOf<JarvisMessage>()
        readableDatabase.rawQuery(
            """
            SELECT id, session_id, is_user, text, timestamp_ms, is_private_on_device,
                   engine_label, privacy_badge, redacted_count, shared_sources_json,
                   actions_json, audit_preview
            FROM messages
            WHERE session_id = ?
            ORDER BY timestamp_ms ASC
            """.trimIndent(),
            arrayOf(sessionId),
        ).use { c ->
            while (c.moveToNext()) {
                val sources = runCatching {
                    json.decodeFromString<List<String>>(c.getString(9))
                }.getOrDefault(emptyList())
                val actions = runCatching {
                    json.decodeFromString<List<JarvisAction>>(c.getString(10))
                }.getOrDefault(emptyList())
                list.add(
                    JarvisMessage(
                        id = c.getString(0),
                        sessionId = c.getString(1),
                        isUser = c.getInt(2) == 1,
                        text = c.getString(3),
                        timestampMs = c.getLong(4),
                        isPrivateOnDevice = c.getInt(5) == 1,
                        engineLabel = c.getString(6),
                        privacyBadge = c.getString(7),
                        redactedCount = c.getInt(8),
                        sharedSources = sources,
                        actions = actions,
                        auditPayloadPreview = c.getString(11),
                    ),
                )
            }
        }
        return list
    }

    fun deleteSession(sessionId: String) {
        writableDatabase.delete("messages", "session_id = ?", arrayOf(sessionId))
        writableDatabase.delete("sessions", "id = ?", arrayOf(sessionId))
    }

    fun recordAudit(entry: PrivacyAuditEntry) {
        val cv = ContentValues().apply {
            put("id", entry.id)
            put("timestamp_ms", entry.timestampMs)
            put("destination", entry.destination)
            put("engine_label", entry.engineLabel)
            put("is_on_device", if (entry.isOnDevice) 1 else 0)
            put("shared_sources_json", json.encodeToString(entry.sharedSources))
            put("redacted_count", entry.redactedCount)
            put("preview", entry.preview.take(400))
        }
        writableDatabase.insertWithOnConflict("privacy_audit", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
        // Keep only the latest 100 audit entries locally
        writableDatabase.execSQL(
            """
            DELETE FROM privacy_audit WHERE id NOT IN (
                SELECT id FROM privacy_audit ORDER BY timestamp_ms DESC LIMIT 100
            )
            """.trimIndent(),
        )
    }

    fun getAuditLog(limit: Int = 50): List<PrivacyAuditEntry> {
        val list = mutableListOf<PrivacyAuditEntry>()
        readableDatabase.rawQuery(
            """
            SELECT id, timestamp_ms, destination, engine_label, is_on_device,
                   shared_sources_json, redacted_count, preview
            FROM privacy_audit
            ORDER BY timestamp_ms DESC
            LIMIT ?
            """.trimIndent(),
            arrayOf(limit.toString()),
        ).use { c ->
            while (c.moveToNext()) {
                val sources = runCatching {
                    json.decodeFromString<List<String>>(c.getString(5))
                }.getOrDefault(emptyList())
                list.add(
                    PrivacyAuditEntry(
                        id = c.getString(0),
                        timestampMs = c.getLong(1),
                        destination = c.getString(2),
                        engineLabel = c.getString(3),
                        isOnDevice = c.getInt(4) == 1,
                        sharedSources = sources,
                        redactedCount = c.getInt(6),
                        preview = c.getString(7),
                    ),
                )
            }
        }
        return list
    }

    fun wipeAllData() {
        writableDatabase.delete("messages", null, null)
        writableDatabase.delete("sessions", null, null)
        writableDatabase.delete("privacy_audit", null, null)
    }

    companion object {
        private const val DB_NAME = "jarvis_local.db"
        private const val DB_VERSION = 1

        @Volatile
        private var instance: JarvisDatabase? = null

        fun getInstance(context: Context): JarvisDatabase =
            instance ?: synchronized(this) {
                instance ?: JarvisDatabase(context).also { instance = it }
            }
    }
}
