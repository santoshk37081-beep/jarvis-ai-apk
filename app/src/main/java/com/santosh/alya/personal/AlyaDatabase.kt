package com.santosh.alya.personal

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class ChatTurn(val id: Long, val role: String, val text: String, val timestamp: Long)

class AlyaDatabase(context: Context) : SQLiteOpenHelper(context, "alya_personal_memory.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS memory_turns (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "role TEXT NOT NULL, " +
                "text TEXT NOT NULL, " +
                "timestamp INTEGER NOT NULL)"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS memory_turns")
        onCreate(db)
    }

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
        val cursor = readableDatabase.rawQuery("SELECT COUNT(*) FROM memory_turns", null)
        var count = 0
        if (cursor.moveToFirst()) count = cursor.getInt(0)
        cursor.close()
        return count
    }

    fun getRecentTurns(limit: Int = 14): List<ChatTurn> {
        val list = mutableListOf<ChatTurn>()
        val cursor = readableDatabase.rawQuery(
            "SELECT id, role, text, timestamp FROM memory_turns ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        )
        while (cursor.moveToNext()) {
            list.add(ChatTurn(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3)))
        }
        cursor.close()
        return list.reversed()
    }

    fun searchRelevantMemories(query: String, limit: Int = 6): List<ChatTurn> {
        val words = query.split(" ").filter { it.length >= 3 }.take(3)
        if (words.isEmpty()) return emptyList()
        val list = mutableListOf<ChatTurn>()
        val like = "%${words.first()}%"
        val cursor = readableDatabase.rawQuery(
            "SELECT id, role, text, timestamp FROM memory_turns WHERE text LIKE ? ORDER BY id DESC LIMIT ?",
            arrayOf(like, limit.toString())
        )
        while (cursor.moveToNext()) {
            list.add(ChatTurn(cursor.getLong(0), cursor.getString(1), cursor.getString(2), cursor.getLong(3)))
        }
        cursor.close()
        return list
    }

    fun clearAll() {
        writableDatabase.delete("memory_turns", null, null)
    }
}
