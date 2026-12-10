package com.santosh.alya.personal

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class ChatTurn(val id: Long, val role: String, val text: String, val timestamp: Long)

class AlyaDatabase(context: Context) : SQLiteOpenHelper(context, "alya_personal_memory.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE IF NOT EXISTS memory_turns (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                role TEXT NOT NULL,
                text TEXT NOT NULL,
                timestamp INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun addTurn(role: String, text: String) {
        val db = writableDatabase
        val cv = ContentValues().apply {
            put("role", role)
            put("text", text)
            put("timestamp", System.currentTimeMillis())
        }
        db.insert("memory_turns", null, cv)
    }

    fun getTotalCount(): Int {
        val db = readableDatabase
        db.rawQuery("SELECT COUNT(*) FROM memory_turns", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun getDbSizeBytes(context: Context): Long {
        return try {
            context.getDatabasePath("alya_personal_memory.db").length()
        } catch (_: Exception) {
            0L
        }
    }

    fun getRecentTurns(limit: Int = 14): List<ChatTurn> {
        val list = mutableListOf<ChatTurn>()
        val db = readableDatabase
        db.rawQuery(
            "SELECT id, role, text, timestamp FROM memory_turns ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(ChatTurn(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
            }
        }
        return list.reversed()
    }

    fun searchRelevantMemories(query: String, limit: Int = 6): List<ChatTurn> {
        val words = query.lowercase().split(Regex("\\s+")).filter { it.length >= 3 }.take(4)
        if (words.isEmpty()) return emptyList()
        val list = mutableListOf<ChatTurn>()
        val db = readableDatabase
        val where = words.joinToString(" OR ") { "LOWER(text) LIKE ?" }
        val args = words.map { "%$it%" }.toTypedArray()
        db.rawQuery(
            "SELECT id, role, text, timestamp FROM memory_turns WHERE $where ORDER BY id DESC LIMIT $limit",
            args
        ).use { c ->
            while (c.moveToNext()) {
                list.add(ChatTurn(c.getLong(0), c.getString(1), c.getString(2), c.getLong(3)))
            }
        }
        return list.reversed()
    }

    fun updateTurn(id: Long, newText: String) {
        val db = writableDatabase
        val cv = ContentValues().apply { put("text", newText) }
        db.update("memory_turns", cv, "id = ?", arrayOf(id.toString()))
    }

    fun deleteTurn(id: Long) {
        val db = writableDatabase
        db.delete("memory_turns", "id = ?", arrayOf(id.toString()))
    }

    fun clearAll() {
        writableDatabase.execSQL("DELETE FROM memory_turns")
    }
}
