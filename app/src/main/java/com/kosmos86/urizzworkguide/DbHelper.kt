package com.kosmos86.urizzworkguide

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class DbHelper(context: Context) :
    SQLiteOpenHelper(context, "workguide.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE works (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                code TEXT NOT NULL,
                name TEXT NOT NULL,
                hours REAL NOT NULL,
                is_favorite INTEGER NOT NULL DEFAULT 0,
                sort_order INTEGER NOT NULL DEFAULT 0
            )"""
        )
        db.execSQL(
            """CREATE TABLE days (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                date TEXT NOT NULL UNIQUE,
                status TEXT NOT NULL,
                note TEXT,
                total_hours REAL NOT NULL DEFAULT 0,
                earnings REAL NOT NULL DEFAULT 0
            )"""
        )
        db.execSQL(
            """CREATE TABLE day_works (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                day_id INTEGER NOT NULL,
                work_id INTEGER NOT NULL,
                qty REAL NOT NULL DEFAULT 0,
                FOREIGN KEY(day_id) REFERENCES days(id),
                FOREIGN KEY(work_id) REFERENCES works(id)
            )"""
        )
        seedWorks(db)
    }

    private fun seedWorks(db: SQLiteDatabase) {
        val seed = listOf(
            Triple("ФЛ.01", "Экспресс проверка ПУ", 0.24),
            Triple("ФЛ.02", "Проверка (допуск) ПУ электроэнергии (ИЖФ)", 0.89),
            Triple("ФЛ.03", "Проверка (допуск, ограничение по заявке) ПУ электроэнергии (МКД)", 0.71),
            Triple("ФЛ.04", "Снятие контрольных показаний (ИЖФ)", 0.4),
            Triple("ФЛ.05.01", "Снятие контрольных показаний (МКД)", 0.18)
        )
        seed.forEachIndexed { index, (code, name, hours) ->
            val cv = ContentValues().apply {
                put("code", code)
                put("name", name)
                put("hours", hours)
                put("sort_order", index)
            }
            db.insert("works", null, cv)
        }
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // пока пусто: версия базы 1
    }

    fun getAllWorks(): List<Work> {
        val list = mutableListOf<Work>()
        readableDatabase.rawQuery(
            "SELECT id, code, name, hours, is_favorite, sort_order FROM works ORDER BY is_favorite DESC, sort_order ASC",
            null
        ).use { cursor ->
            while (cursor.moveToNext()) {
                list.add(
                    Work(
                        id = cursor.getLong(0),
                        code = cursor.getString(1),
                        name = cursor.getString(2),
                        hours = cursor.getDouble(3),
                        isFavorite = cursor.getInt(4) == 1,
                        sortOrder = cursor.getInt(5)
                    )
                )
            }
        }
        return list
    }

    fun setFavorite(workId: Long, favorite: Boolean) {
        val cv = ContentValues().apply {
            put("is_favorite", if (favorite) 1 else 0)
        }
        writableDatabase.update("works", cv, "id = ?", arrayOf(workId.toString()))
    }

    fun getDayQuantities(date: String): Map<Long, Double> {
        val map = mutableMapOf<Long, Double>()
        readableDatabase.rawQuery(
            "SELECT dw.work_id, dw.qty FROM day_works dw JOIN days d ON d.id = dw.day_id WHERE d.date = ?",
            arrayOf(date)
        ).use { cursor ->
            while (cursor.moveToNext()) {
                map[cursor.getLong(0)] = cursor.getDouble(1)
            }
        }
        return map
    }

    fun getDay(date: String): DayRecord? {
        readableDatabase.rawQuery(
            "SELECT id, date, status, note, total_hours, earnings FROM days WHERE date = ?",
            arrayOf(date)
        ).use { cursor ->
            if (cursor.moveToFirst()) {
                return DayRecord(
                    id = cursor.getLong(0),
                    date = cursor.getString(1),
                    status = cursor.getString(2),
                    note = cursor.getString(3) ?: "",
                    totalHours = cursor.getDouble(4),
                    earnings = cursor.getDouble(5)
                )
            }
        }
        return null
    }

    fun saveDay(
        date: String,
        status: String,
        note: String,
        quantities: Map<Long, Double>,
        totalHours: Double,
        earnings: Double
    ): Long {
        val db = writableDatabase
        db.beginTransaction()
        try {
            val existingId = readableDatabase.rawQuery(
                "SELECT id FROM days WHERE date = ?", arrayOf(date)
            ).use { if (it.moveToFirst()) it.getLong(0) else -1L }

            val dayId: Long
            if (existingId != -1L) {
                val cv = ContentValues().apply {
                    put("status", status)
                    put("note", note)
                    put("total_hours", totalHours)
                    put("earnings", earnings)
                }
                db.update("days", cv, "id = ?", arrayOf(existingId.toString()))
                db.delete("day_works", "day_id = ?", arrayOf(existingId.toString()))
                dayId = existingId
            } else {
                val cv = ContentValues().apply {
                    put("date", date)
                    put("status", status)
                    put("note", note)
                    put("total_hours", totalHours)
                    put("earnings", earnings)
                }
                dayId = db.insert("days", null, cv)
            }

            quantities.forEach { (workId, qty) ->
                if (qty > 0) {
                    val cv = ContentValues().apply {
                        put("day_id", dayId)
                        put("work_id", workId)
                        put("qty", qty)
                    }
                    db.insert("day_works", null, cv)
                }
            }
            db.setTransactionSuccessful()
            return dayId
        } finally {
            db.endTransaction()
        }
    }

}
