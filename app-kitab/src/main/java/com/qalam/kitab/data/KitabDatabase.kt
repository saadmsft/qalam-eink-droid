package com.qalam.kitab.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

data class LibraryBook(
    val id: String,
    val title: String,
    val author: String,
    val format: String,
    val localPath: String,
    val chapterIdx: Int = 0,
    val pageIdx: Int = 0,
    val totalChapters: Int = 1,
    val progressFraction: Float = 0f,
    val marginNote: String = "",
    val lastOpenedAt: Long = 0L
)

class KitabDatabase(context: Context) : SQLiteOpenHelper(context, "kitab_library.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE books (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                author TEXT NOT NULL,
                format TEXT NOT NULL,
                local_path TEXT NOT NULL UNIQUE,
                chapter_idx INTEGER NOT NULL DEFAULT 0,
                page_idx INTEGER NOT NULL DEFAULT 0,
                total_chapters INTEGER NOT NULL DEFAULT 1,
                progress REAL NOT NULL DEFAULT 0,
                margin_note TEXT NOT NULL DEFAULT '',
                last_opened_at INTEGER NOT NULL DEFAULT 0
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun getAllBooks(): List<LibraryBook> {
        val list = mutableListOf<LibraryBook>()
        readableDatabase.rawQuery("SELECT * FROM books ORDER BY last_opened_at DESC, title COLLATE NOCASE ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    LibraryBook(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        author = c.getString(c.getColumnIndexOrThrow("author")),
                        format = c.getString(c.getColumnIndexOrThrow("format")),
                        localPath = c.getString(c.getColumnIndexOrThrow("local_path")),
                        chapterIdx = c.getInt(c.getColumnIndexOrThrow("chapter_idx")),
                        pageIdx = c.getInt(c.getColumnIndexOrThrow("page_idx")),
                        totalChapters = c.getInt(c.getColumnIndexOrThrow("total_chapters")),
                        progressFraction = c.getFloat(c.getColumnIndexOrThrow("progress")),
                        marginNote = c.getString(c.getColumnIndexOrThrow("margin_note")),
                        lastOpenedAt = c.getLong(c.getColumnIndexOrThrow("last_opened_at"))
                    )
                )
            }
        }
        return list
    }

    fun upsertBook(book: LibraryBook) {
        val cv = ContentValues().apply {
            put("id", book.id)
            put("title", book.title)
            put("author", book.author)
            put("format", book.format)
            put("local_path", book.localPath)
            put("chapter_idx", book.chapterIdx)
            put("page_idx", book.pageIdx)
            put("total_chapters", book.totalChapters)
            put("progress", book.progressFraction)
            put("margin_note", book.marginNote)
            put("last_opened_at", book.lastOpenedAt)
        }
        writableDatabase.insertWithOnConflict("books", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun updateProgress(bookId: String, chapterIdx: Int, pageIdx: Int, progress: Float) {
        val cv = ContentValues().apply {
            put("chapter_idx", chapterIdx)
            put("page_idx", pageIdx)
            put("progress", progress.coerceIn(0f, 1f))
            put("last_opened_at", System.currentTimeMillis())
        }
        writableDatabase.update("books", cv, "id = ?", arrayOf(bookId))
    }

    fun saveNote(bookId: String, note: String) {
        val cv = ContentValues().apply { put("margin_note", note.trim()) }
        writableDatabase.update("books", cv, "id = ?", arrayOf(bookId))
    }

    fun deleteBook(bookId: String) {
        writableDatabase.delete("books", "id = ?", arrayOf(bookId))
    }
}
