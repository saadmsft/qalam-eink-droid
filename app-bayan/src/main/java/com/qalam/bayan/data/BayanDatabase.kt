package com.qalam.bayan.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

class BayanDatabase(context: Context) : SQLiteOpenHelper(context, "bayan_eink.db", null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE verses (
                verse_key TEXT PRIMARY KEY,
                surah_number INTEGER NOT NULL,
                ayah_number INTEGER NOT NULL,
                arabic_uthmani TEXT NOT NULL,
                english_translation TEXT NOT NULL,
                urdu_translation TEXT NOT NULL DEFAULT '',
                tafsir_text TEXT NOT NULL DEFAULT '',
                tafsir_is_urdu INTEGER NOT NULL DEFAULT 0,
                word_glosses_json TEXT NOT NULL DEFAULT '',
                tadabbur_note TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_verses_surah ON verses(surah_number, ayah_number)")

        db.execSQL(
            """
            CREATE TABLE local_works (
                id TEXT PRIMARY KEY,
                author TEXT NOT NULL,
                title TEXT NOT NULL,
                era TEXT NOT NULL,
                arabic_excerpt TEXT NOT NULL,
                english_translation TEXT NOT NULL,
                commentary TEXT NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            runCatching { db.execSQL("ALTER TABLE verses ADD COLUMN urdu_translation TEXT NOT NULL DEFAULT ''") }
            runCatching { db.execSQL("ALTER TABLE verses ADD COLUMN tafsir_is_urdu INTEGER NOT NULL DEFAULT 0") }
            runCatching { db.execSQL("ALTER TABLE verses ADD COLUMN word_glosses_json TEXT NOT NULL DEFAULT ''") }
            reseedOfflineUrdu(db)
        }
    }

    private fun reseedOfflineUrdu(db: SQLiteDatabase) {
        db.beginTransaction()
        try {
            for ((_, verses) in ClassicalAnthology.offlineSeedVerses) {
                for (v in verses) {
                    val urCv = ContentValues().apply {
                        put("urdu_translation", v.urduTranslation)
                        put("tafsir_text", v.tafsirText)
                        put("tafsir_is_urdu", if (v.tafsirIsUrdu) 1 else 0)
                    }
                    db.update("verses", urCv, "verse_key = ? AND urdu_translation = ''", arrayOf(v.verseKey))

                    val enCv = ContentValues().apply {
                        put("english_translation", v.englishTranslation)
                    }
                    db.update("verses", enCv, "verse_key = ? AND english_translation = ''", arrayOf(v.verseKey))

                    db.insertWithOnConflict("verses", null, v.toCv(), SQLiteDatabase.CONFLICT_IGNORE)
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun seedOfflineSurahsIfNeeded() {
        reseedOfflineUrdu(writableDatabase)
    }

    fun getSurahVerses(surahNumber: Int): List<VerseItem> {
        val list = mutableListOf<VerseItem>()
        readableDatabase.rawQuery(
            "SELECT * FROM verses WHERE surah_number = ? ORDER BY ayah_number ASC",
            arrayOf(surahNumber.toString())
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    VerseItem(
                        surahNumber = c.getInt(c.getColumnIndexOrThrow("surah_number")),
                        ayahNumber = c.getInt(c.getColumnIndexOrThrow("ayah_number")),
                        verseKey = c.getString(c.getColumnIndexOrThrow("verse_key")),
                        arabicUthmani = c.getString(c.getColumnIndexOrThrow("arabic_uthmani")),
                        englishTranslation = c.getString(c.getColumnIndexOrThrow("english_translation")),
                        urduTranslation = c.getString(c.getColumnIndexOrThrow("urdu_translation")),
                        tafsirText = c.getString(c.getColumnIndexOrThrow("tafsir_text")),
                        tafsirIsUrdu = c.getInt(c.getColumnIndexOrThrow("tafsir_is_urdu")) == 1,
                        wordGlossesJson = c.getString(c.getColumnIndexOrThrow("word_glosses_json")),
                        tadabburNote = c.getString(c.getColumnIndexOrThrow("tadabbur_note"))
                    )
                )
            }
        }
        return list
    }

    fun upsertSurahVerses(verses: List<VerseItem>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (v in verses) {
                val existingNote = db.rawQuery(
                    "SELECT tadabbur_note FROM verses WHERE verse_key = ?",
                    arrayOf(v.verseKey)
                ).use { if (it.moveToFirst()) it.getString(0) else "" }

                val merged = v.copy(tadabburNote = existingNote.ifBlank { v.tadabburNote })
                db.insertWithOnConflict("verses", null, merged.toCv(), SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getCachedSurahNumbers(): Set<Int> {
        val set = mutableSetOf<Int>()
        readableDatabase.rawQuery("SELECT DISTINCT surah_number FROM verses", null).use { c ->
            while (c.moveToNext()) set.add(c.getInt(0))
        }
        return set
    }

    fun saveTadabburNote(verseKey: String, note: String) {
        val cv = ContentValues().apply { put("tadabbur_note", note.trim()) }
        writableDatabase.update("verses", cv, "verse_key = ?", arrayOf(verseKey))
    }

    fun getAnnotatedVerses(): List<VerseItem> {
        val list = mutableListOf<VerseItem>()
        readableDatabase.rawQuery(
            "SELECT * FROM verses WHERE tadabbur_note != '' ORDER BY surah_number ASC, ayah_number ASC",
            null
        ).use { c ->
            while (c.moveToNext()) {
                list.add(
                    VerseItem(
                        surahNumber = c.getInt(c.getColumnIndexOrThrow("surah_number")),
                        ayahNumber = c.getInt(c.getColumnIndexOrThrow("ayah_number")),
                        verseKey = c.getString(c.getColumnIndexOrThrow("verse_key")),
                        arabicUthmani = c.getString(c.getColumnIndexOrThrow("arabic_uthmani")),
                        englishTranslation = c.getString(c.getColumnIndexOrThrow("english_translation")),
                        urduTranslation = c.getString(c.getColumnIndexOrThrow("urdu_translation")),
                        tafsirText = c.getString(c.getColumnIndexOrThrow("tafsir_text")),
                        tafsirIsUrdu = c.getInt(c.getColumnIndexOrThrow("tafsir_is_urdu")) == 1,
                        wordGlossesJson = c.getString(c.getColumnIndexOrThrow("word_glosses_json")),
                        tadabburNote = c.getString(c.getColumnIndexOrThrow("tadabbur_note"))
                    )
                )
            }
        }
        return list
    }

    fun saveLocalWork(work: ClassicalWork) {
        val cv = ContentValues().apply {
            put("id", work.id)
            put("author", work.author)
            put("title", work.title)
            put("era", work.era)
            put("arabic_excerpt", work.arabicExcerpt)
            put("english_translation", work.englishTranslation)
            put("commentary", work.commentary)
        }
        writableDatabase.insertWithOnConflict("local_works", null, cv, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun getLocalWorks(): List<ClassicalWork> {
        val list = mutableListOf<ClassicalWork>()
        readableDatabase.rawQuery("SELECT * FROM local_works ORDER BY title COLLATE NOCASE ASC", null).use { c ->
            while (c.moveToNext()) {
                list.add(
                    ClassicalWork(
                        id = c.getString(c.getColumnIndexOrThrow("id")),
                        author = c.getString(c.getColumnIndexOrThrow("author")),
                        title = c.getString(c.getColumnIndexOrThrow("title")),
                        era = c.getString(c.getColumnIndexOrThrow("era")),
                        arabicExcerpt = c.getString(c.getColumnIndexOrThrow("arabic_excerpt")),
                        englishTranslation = c.getString(c.getColumnIndexOrThrow("english_translation")),
                        commentary = c.getString(c.getColumnIndexOrThrow("commentary")),
                        isLocalImport = true
                    )
                )
            }
        }
        return list
    }

    private fun VerseItem.toCv() = ContentValues().apply {
        put("verse_key", verseKey)
        put("surah_number", surahNumber)
        put("ayah_number", ayahNumber)
        put("arabic_uthmani", arabicUthmani)
        put("english_translation", englishTranslation)
        put("urdu_translation", urduTranslation)
        put("tafsir_text", tafsirText)
        put("tafsir_is_urdu", if (tafsirIsUrdu) 1 else 0)
        put("word_glosses_json", wordGlossesJson)
        put("tadabbur_note", tadabburNote)
    }
}
