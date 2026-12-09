package com.santosh.jarvis

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class AlyaDatabase(context: Context) : SQLiteOpenHelper(context, "alya_unlimited.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS chat_history (id INTEGER PRIMARY KEY AUTOINCREMENT, role TEXT, text TEXT, ts INTEGER)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {}

    fun addTurn(role: String, text: String) {
        val cv = ContentValues().apply {
            put("role", role)
            put("text", text)
            put("ts", System.currentTimeMillis())
        }
        writableDatabase.insert("chat_history", null, cv)
    }

    fun getTotalCount(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM chat_history", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun getRecentTurns(limit: Int): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        readableDatabase.rawQuery(
            "SELECT role, text FROM chat_history ORDER BY id DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(Pair(c.getString(0), c.getString(1)))
            }
        }
        return list.reversed()
    }

    fun searchRelevantMemories(query: String): String {
        val words = query.split(" ").filter { it.length >= 3 }.take(4)
        if (words.isEmpty()) return ""
        val sb = StringBuilder()
        for (w in words) {
            readableDatabase.rawQuery(
                "SELECT role, text FROM chat_history WHERE text LIKE ? ORDER BY id DESC LIMIT 3",
                arrayOf("%$w%")
            ).use { c ->
                while (c.moveToNext()) {
                    sb.append(c.getString(0)).append(": ").append(c.getString(1).take(120)).append("\n")
                }
            }
        }
        return sb.toString().take(600)
    }

    fun clearAll() {
        writableDatabase.execSQL("DELETE FROM chat_history")
    }
}
