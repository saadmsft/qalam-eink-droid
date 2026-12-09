package com.qalam.einkreader.data

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.qalam.einkreader.domain.DailyBriefEngine
import com.qalam.einkreader.model.Article
import com.qalam.einkreader.model.DomainPillar
import com.qalam.einkreader.model.FeedSource
import com.qalam.einkreader.model.OpdsCatalog
import com.qalam.einkreader.model.WebPortal

class QalamDatabase(context: Context) : SQLiteOpenHelper(context, DB_NAME, null, DB_VERSION) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE feeds (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                domain TEXT NOT NULL,
                category_label TEXT NOT NULL,
                website TEXT NOT NULL,
                feed_url TEXT NOT NULL UNIQUE,
                notes TEXT NOT NULL,
                high_volume INTEGER NOT NULL DEFAULT 0,
                enabled INTEGER NOT NULL DEFAULT 1,
                last_status TEXT NOT NULL DEFAULT 'PENDING',
                last_item_count INTEGER NOT NULL DEFAULT 0,
                last_synced_at INTEGER NOT NULL DEFAULT 0,
                last_error TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE articles (
                id TEXT PRIMARY KEY,
                feed_id TEXT NOT NULL,
                feed_name TEXT NOT NULL,
                domain TEXT NOT NULL,
                title TEXT NOT NULL,
                link TEXT NOT NULL,
                author TEXT NOT NULL DEFAULT '',
                published_at INTEGER NOT NULL DEFAULT 0,
                summary TEXT NOT NULL DEFAULT '',
                content_text TEXT NOT NULL DEFAULT '',
                full_text TEXT NOT NULL DEFAULT '',
                is_full_fetched INTEGER NOT NULL DEFAULT 0,
                read_time_min INTEGER NOT NULL DEFAULT 2,
                is_read INTEGER NOT NULL DEFAULT 0,
                is_saved INTEGER NOT NULL DEFAULT 0,
                read_progress REAL NOT NULL DEFAULT 0,
                margin_note TEXT NOT NULL DEFAULT '',
                brief_date TEXT NOT NULL DEFAULT '',
                brief_rank INTEGER NOT NULL DEFAULT 0,
                brief_score REAL NOT NULL DEFAULT 0,
                brief_reason TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_articles_published ON articles(published_at DESC)")
        db.execSQL("CREATE INDEX idx_articles_brief ON articles(brief_date, brief_rank)")
        db.execSQL("CREATE INDEX idx_articles_feed ON articles(feed_id)")
        db.execSQL("CREATE INDEX idx_articles_saved ON articles(is_saved)")

        db.execSQL(
            """
            CREATE TABLE opds_catalogs (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                website TEXT NOT NULL,
                url TEXT NOT NULL UNIQUE,
                protocol TEXT NOT NULL DEFAULT 'OPDS1',
                notes TEXT NOT NULL DEFAULT '',
                requires_auth INTEGER NOT NULL DEFAULT 0,
                username TEXT NOT NULL DEFAULT '',
                password TEXT NOT NULL DEFAULT '',
                enabled INTEGER NOT NULL DEFAULT 1
            )
            """.trimIndent()
        )

        db.execSQL(
            """
            CREATE TABLE web_portals (
                id TEXT PRIMARY KEY,
                name TEXT NOT NULL,
                domain TEXT NOT NULL,
                category_label TEXT NOT NULL,
                url TEXT NOT NULL UNIQUE,
                notes TEXT NOT NULL DEFAULT ''
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        // Initial v1 schema
    }

    fun isSeeded(): Boolean {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM feeds", null).use { c ->
            return c.moveToFirst() && c.getInt(0) > 0
        }
    }

    fun seedCatalog(catalog: BundledCatalog) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            for (feed in catalog.rssFeeds) {
                db.insertWithOnConflict("feeds", null, feed.toContentValues(), SQLiteDatabase.CONFLICT_IGNORE)
            }
            for (opds in catalog.opdsCatalogs) {
                db.insertWithOnConflict("opds_catalogs", null, opds.toContentValues(), SQLiteDatabase.CONFLICT_IGNORE)
            }
            for (portal in catalog.webPortals) {
                db.insertWithOnConflict("web_portals", null, portal.toContentValues(), SQLiteDatabase.CONFLICT_IGNORE)
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    // ---- Feeds ----

    fun getAllFeeds(): List<FeedSource> {
        val list = mutableListOf<FeedSource>()
        readableDatabase.rawQuery(
            """
            SELECT * FROM feeds
            ORDER BY
              CASE domain
                WHEN 'MS_AZURE' THEN 1
                WHEN 'AI_RESEARCH' THEN 2
                WHEN 'ARCHITECTURE' THEN 3
                WHEN 'ISLAM' THEN 4
                WHEN 'SUFISM' THEN 5
                ELSE 6
              END ASC,
              high_volume ASC,
              name COLLATE NOCASE ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) list.add(c.toFeedSource())
        }
        return list
    }

    fun upsertFeed(feed: FeedSource) {
        writableDatabase.insertWithOnConflict(
            "feeds",
            null,
            feed.toContentValues(),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun insertFeedsIgnore(feeds: List<FeedSource>): Int {
        val db = writableDatabase
        var inserted = 0
        db.beginTransaction()
        try {
            for (feed in feeds) {
                val res = db.insertWithOnConflict(
                    "feeds",
                    null,
                    feed.toContentValues(),
                    SQLiteDatabase.CONFLICT_IGNORE
                )
                if (res != -1L) inserted++
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return inserted
    }

    fun setFeedEnabled(feedId: String, enabled: Boolean) {
        val cv = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        writableDatabase.update("feeds", cv, "id = ?", arrayOf(feedId))
    }

    fun setDomainFeedsEnabled(domain: DomainPillar, enabled: Boolean) {
        val cv = ContentValues().apply { put("enabled", if (enabled) 1 else 0) }
        writableDatabase.update("feeds", cv, "domain = ?", arrayOf(domain.code))
    }

    fun deleteFeed(feedId: String) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            db.delete("articles", "feed_id = ? AND is_saved = 0", arrayOf(feedId))
            db.delete("feeds", "id = ?", arrayOf(feedId))
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateFeedSyncResult(
        feedId: String,
        status: String,
        itemCount: Int,
        syncedAt: Long,
        errorMsg: String
    ) {
        val cv = ContentValues().apply {
            put("last_status", status)
            put("last_item_count", itemCount)
            put("last_synced_at", syncedAt)
            put("last_error", errorMsg.take(160))
        }
        writableDatabase.update("feeds", cv, "id = ?", arrayOf(feedId))
    }

    // ---- Articles ----

    fun upsertFetchedArticles(articles: List<Article>): Int {
        if (articles.isEmpty()) return 0
        val db = writableDatabase
        var newCount = 0
        db.beginTransaction()
        try {
            for (article in articles) {
                val exists = db.rawQuery(
                    "SELECT id FROM articles WHERE id = ?",
                    arrayOf(article.id)
                ).use { it.moveToFirst() }

                if (!exists) {
                    val res = db.insertWithOnConflict(
                        "articles",
                        null,
                        article.toInsertValues(),
                        SQLiteDatabase.CONFLICT_IGNORE
                    )
                    if (res != -1L) newCount++
                } else {
                    // Refresh title/summary/content without clobbering user state (read, saved, note, full_text)
                    val cv = ContentValues().apply {
                        put("title", article.title)
                        put("summary", article.summary)
                        if (article.contentText.isNotBlank()) {
                            put("content_text", article.contentText)
                        }
                        if (article.publishedAt > 0L) {
                            put("published_at", article.publishedAt)
                        }
                    }
                    db.update("articles", cv, "id = ?", arrayOf(article.id))
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
        return newCount
    }

    fun getRecentArticles(limit: Int = 600): List<Article> {
        val list = mutableListOf<Article>()
        readableDatabase.rawQuery(
            "SELECT * FROM articles ORDER BY published_at DESC LIMIT ?",
            arrayOf(limit.toString())
        ).use { c ->
            while (c.moveToNext()) list.add(c.toArticle())
        }
        return list
    }

    fun getDailyBriefArticles(dateKey: String): List<Article> {
        val list = mutableListOf<Article>()
        readableDatabase.rawQuery(
            "SELECT * FROM articles WHERE brief_date = ? ORDER BY brief_rank ASC",
            arrayOf(dateKey)
        ).use { c ->
            while (c.moveToNext()) list.add(c.toArticle())
        }
        return list
    }

    fun saveDailyBriefPicks(dateKey: String, picks: List<DailyBriefEngine.CuratedPick>) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            // Clear existing assignments for this dateKey before saving fresh edition
            val clearCv = ContentValues().apply {
                put("brief_date", "")
                put("brief_rank", 0)
                put("brief_score", 0.0)
                put("brief_reason", "")
            }
            db.update("articles", clearCv, "brief_date = ?", arrayOf(dateKey))

            for (pick in picks) {
                val cv = ContentValues().apply {
                    put("brief_date", dateKey)
                    put("brief_rank", pick.rank)
                    put("brief_score", pick.score)
                    put("brief_reason", pick.reason)
                }
                db.update("articles", cv, "id = ?", arrayOf(pick.articleId))
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun getArticleById(articleId: String): Article? {
        readableDatabase.rawQuery("SELECT * FROM articles WHERE id = ?", arrayOf(articleId)).use { c ->
            return if (c.moveToFirst()) c.toArticle() else null
        }
    }

    fun getSavedArticles(): List<Article> {
        val list = mutableListOf<Article>()
        readableDatabase.rawQuery(
            "SELECT * FROM articles WHERE is_saved = 1 OR margin_note != '' ORDER BY published_at DESC",
            null
        ).use { c ->
            while (c.moveToNext()) list.add(c.toArticle())
        }
        return list
    }

    fun countAllArticles(): Int {
        readableDatabase.rawQuery("SELECT COUNT(*) FROM articles", null).use { c ->
            return if (c.moveToFirst()) c.getInt(0) else 0
        }
    }

    fun markRead(articleId: String, isRead: Boolean) {
        val cv = ContentValues().apply {
            put("is_read", if (isRead) 1 else 0)
            if (isRead) put("read_progress", 1.0f)
        }
        writableDatabase.update("articles", cv, "id = ?", arrayOf(articleId))
    }

    fun toggleSaved(articleId: String, saved: Boolean) {
        val cv = ContentValues().apply { put("is_saved", if (saved) 1 else 0) }
        writableDatabase.update("articles", cv, "id = ?", arrayOf(articleId))
    }

    fun updateReadProgress(articleId: String, progress: Float) {
        val clamped = progress.coerceIn(0f, 1f)
        val cv = ContentValues().apply {
            put("read_progress", clamped)
            if (clamped >= 0.92f) put("is_read", 1)
        }
        writableDatabase.update("articles", cv, "id = ?", arrayOf(articleId))
    }

    fun updateMarginNote(articleId: String, note: String) {
        val cv = ContentValues().apply { put("margin_note", note.trim()) }
        writableDatabase.update("articles", cv, "id = ?", arrayOf(articleId))
    }

    fun saveFullText(articleId: String, fullText: String, readTimeMin: Int) {
        val cv = ContentValues().apply {
            put("full_text", fullText)
            put("is_full_fetched", 1)
            put("read_time_min", readTimeMin)
        }
        writableDatabase.update("articles", cv, "id = ?", arrayOf(articleId))
    }

    fun pruneOldArticles(olderThanMillis: Long) {
        writableDatabase.delete(
            "articles",
            "published_at > 0 AND published_at < ? AND is_saved = 0 AND margin_note = '' AND brief_date = ''",
            arrayOf(olderThanMillis.toString())
        )
    }

    // ---- OPDS Catalogs ----

    fun getAllOpdsCatalogs(): List<OpdsCatalog> {
        val list = mutableListOf<OpdsCatalog>()
        readableDatabase.rawQuery(
            """
            SELECT * FROM opds_catalogs
            ORDER BY
              CASE
                WHEN name LIKE 'Project Gutenberg%' THEN 1
                WHEN name LIKE 'Open Library%' THEN 2
                WHEN name LIKE 'OpenEdition%' THEN 3
                WHEN name LIKE 'Standard Ebooks%' THEN 4
                WHEN name LIKE 'Ebooks libres%' THEN 5
                WHEN name LIKE 'Gallica%' THEN 6
                ELSE 10
              END ASC,
              name COLLATE NOCASE ASC
            """.trimIndent(),
            null
        ).use { c ->
            while (c.moveToNext()) list.add(c.toOpdsCatalog())
        }
        return list
    }

    fun upsertOpdsCatalog(catalog: OpdsCatalog) {
        writableDatabase.insertWithOnConflict(
            "opds_catalogs",
            null,
            catalog.toContentValues(),
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun updateOpdsCredentials(catalogId: String, username: String, password: String) {
        val cv = ContentValues().apply {
            put("username", username.trim())
            put("password", password)
        }
        writableDatabase.update("opds_catalogs", cv, "id = ?", arrayOf(catalogId))
    }

    fun deleteOpdsCatalog(catalogId: String) {
        writableDatabase.delete("opds_catalogs", "id = ?", arrayOf(catalogId))
    }

    // ---- Web Portals ----

    fun getAllWebPortals(): List<WebPortal> {
        val list = mutableListOf<WebPortal>()
        readableDatabase.rawQuery(
            "SELECT * FROM web_portals ORDER BY domain ASC, name COLLATE NOCASE ASC",
            null
        ).use { c ->
            while (c.moveToNext()) list.add(c.toWebPortal())
        }
        return list
    }

    // ---- Mappers ----

    private fun FeedSource.toContentValues() = ContentValues().apply {
        put("id", id)
        put("name", name)
        put("domain", domain.code)
        put("category_label", categoryLabel)
        put("website", website)
        put("feed_url", feedUrl)
        put("notes", notes)
        put("high_volume", if (highVolume) 1 else 0)
        put("enabled", if (enabled) 1 else 0)
        put("last_status", lastStatus)
        put("last_item_count", lastItemCount)
        put("last_synced_at", lastSyncedAt)
        put("last_error", lastError)
    }

    private fun Article.toInsertValues() = ContentValues().apply {
        put("id", id)
        put("feed_id", feedId)
        put("feed_name", feedName)
        put("domain", domain.code)
        put("title", title)
        put("link", link)
        put("author", author)
        put("published_at", publishedAt)
        put("summary", summary)
        put("content_text", contentText)
        put("full_text", fullText)
        put("is_full_fetched", if (isFullFetched) 1 else 0)
        put("read_time_min", readTimeMin)
        put("is_read", if (isRead) 1 else 0)
        put("is_saved", if (isSaved) 1 else 0)
        put("read_progress", readProgress)
        put("margin_note", marginNote)
        put("brief_date", briefDate)
        put("brief_rank", briefRank)
        put("brief_score", briefScore)
        put("brief_reason", briefReason)
    }

    private fun OpdsCatalog.toContentValues() = ContentValues().apply {
        put("id", id)
        put("name", name)
        put("website", website)
        put("url", url)
        put("protocol", protocol)
        put("notes", notes)
        put("requires_auth", if (requiresAuth) 1 else 0)
        put("username", username)
        put("password", password)
        put("enabled", if (enabled) 1 else 0)
    }

    private fun WebPortal.toContentValues() = ContentValues().apply {
        put("id", id)
        put("name", name)
        put("domain", domain.code)
        put("category_label", categoryLabel)
        put("url", url)
        put("notes", notes)
    }

    private fun Cursor.toFeedSource() = FeedSource(
        id = getString(getColumnIndexOrThrow("id")),
        name = getString(getColumnIndexOrThrow("name")),
        domain = DomainPillar.fromCode(getString(getColumnIndexOrThrow("domain"))),
        categoryLabel = getString(getColumnIndexOrThrow("category_label")),
        website = getString(getColumnIndexOrThrow("website")),
        feedUrl = getString(getColumnIndexOrThrow("feed_url")),
        notes = getString(getColumnIndexOrThrow("notes")),
        highVolume = getInt(getColumnIndexOrThrow("high_volume")) == 1,
        enabled = getInt(getColumnIndexOrThrow("enabled")) == 1,
        lastStatus = getString(getColumnIndexOrThrow("last_status")),
        lastItemCount = getInt(getColumnIndexOrThrow("last_item_count")),
        lastSyncedAt = getLong(getColumnIndexOrThrow("last_synced_at")),
        lastError = getString(getColumnIndexOrThrow("last_error"))
    )

    private fun Cursor.toArticle() = Article(
        id = getString(getColumnIndexOrThrow("id")),
        feedId = getString(getColumnIndexOrThrow("feed_id")),
        feedName = getString(getColumnIndexOrThrow("feed_name")),
        domain = DomainPillar.fromCode(getString(getColumnIndexOrThrow("domain"))),
        title = getString(getColumnIndexOrThrow("title")),
        link = getString(getColumnIndexOrThrow("link")),
        author = getString(getColumnIndexOrThrow("author")),
        publishedAt = getLong(getColumnIndexOrThrow("published_at")),
        summary = getString(getColumnIndexOrThrow("summary")),
        contentText = getString(getColumnIndexOrThrow("content_text")),
        fullText = getString(getColumnIndexOrThrow("full_text")),
        isFullFetched = getInt(getColumnIndexOrThrow("is_full_fetched")) == 1,
        readTimeMin = getInt(getColumnIndexOrThrow("read_time_min")),
        isRead = getInt(getColumnIndexOrThrow("is_read")) == 1,
        isSaved = getInt(getColumnIndexOrThrow("is_saved")) == 1,
        readProgress = getFloat(getColumnIndexOrThrow("read_progress")),
        marginNote = getString(getColumnIndexOrThrow("margin_note")),
        briefDate = getString(getColumnIndexOrThrow("brief_date")),
        briefRank = getInt(getColumnIndexOrThrow("brief_rank")),
        briefScore = getDouble(getColumnIndexOrThrow("brief_score")),
        briefReason = getString(getColumnIndexOrThrow("brief_reason"))
    )

    private fun Cursor.toOpdsCatalog() = OpdsCatalog(
        id = getString(getColumnIndexOrThrow("id")),
        name = getString(getColumnIndexOrThrow("name")),
        website = getString(getColumnIndexOrThrow("website")),
        url = getString(getColumnIndexOrThrow("url")),
        protocol = getString(getColumnIndexOrThrow("protocol")),
        notes = getString(getColumnIndexOrThrow("notes")),
        requiresAuth = getInt(getColumnIndexOrThrow("requires_auth")) == 1,
        username = getString(getColumnIndexOrThrow("username")),
        password = getString(getColumnIndexOrThrow("password")),
        enabled = getInt(getColumnIndexOrThrow("enabled")) == 1
    )

    private fun Cursor.toWebPortal() = WebPortal(
        id = getString(getColumnIndexOrThrow("id")),
        name = getString(getColumnIndexOrThrow("name")),
        domain = DomainPillar.fromCode(getString(getColumnIndexOrThrow("domain"))),
        categoryLabel = getString(getColumnIndexOrThrow("category_label")),
        url = getString(getColumnIndexOrThrow("url")),
        notes = getString(getColumnIndexOrThrow("notes"))
    )

    companion object {
        private const val DB_NAME = "qalam_eink.db"
        private const val DB_VERSION = 1
    }
}
