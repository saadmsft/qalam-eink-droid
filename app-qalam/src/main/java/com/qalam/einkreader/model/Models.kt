package com.qalam.einkreader.model

enum class DomainPillar(
    val code: String,
    val shortTag: String,
    val label: String,
    val defaultQuota: Int
) {
    MS_AZURE("MS_AZURE", "MS·AI", "Microsoft & Azure", 3),
    AI_RESEARCH("AI_RESEARCH", "AI·RES", "AI Engineering", 3),
    ARCHITECTURE("ARCHITECTURE", "ARCH", "Systems & Tech", 2),
    ISLAM("ISLAM", "ISLAM", "Islam & Learning", 2),
    SUFISM("SUFISM", "SUFISM", "Sufism & Spirit", 2),
    BOOKS("BOOKS", "BOOKS", "Books & OPDS", 0);

    companion object {
        fun fromCode(code: String?): DomainPillar =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: AI_RESEARCH
    }
}

enum class ReaderFontFamily(val label: String) {
    SERIF("SERIF"),
    SANS("SANS"),
    MONO("MONO"),
    AMIRI("AMIRI")
}

data class FeedSource(
    val id: String,
    val name: String,
    val domain: DomainPillar,
    val categoryLabel: String,
    val website: String,
    val feedUrl: String,
    val notes: String,
    val highVolume: Boolean = false,
    val enabled: Boolean = true,
    val lastStatus: String = "PENDING",
    val lastItemCount: Int = 0,
    val lastSyncedAt: Long = 0L,
    val lastError: String = ""
)

data class Article(
    val id: String,
    val feedId: String,
    val feedName: String,
    val domain: DomainPillar,
    val title: String,
    val link: String,
    val author: String = "",
    val publishedAt: Long = 0L,
    val summary: String = "",
    val contentText: String = "",
    val fullText: String = "",
    val isFullFetched: Boolean = false,
    val readTimeMin: Int = 2,
    val isRead: Boolean = false,
    val isSaved: Boolean = false,
    val readProgress: Float = 0f,
    val marginNote: String = "",
    val briefDate: String = "",
    val briefRank: Int = 0,
    val briefScore: Double = 0.0,
    val briefReason: String = ""
) {
    val bestBodyText: String
        get() = when {
            fullText.length > contentText.length + 180 -> fullText
            contentText.isNotBlank() -> contentText
            fullText.isNotBlank() -> fullText
            else -> summary
        }
}

data class OpdsCatalog(
    val id: String,
    val name: String,
    val website: String,
    val url: String,
    val protocol: String = "OPDS1",
    val notes: String = "",
    val requiresAuth: Boolean = false,
    val username: String = "",
    val password: String = "",
    val enabled: Boolean = true
)

data class OpdsAcquisitionLink(
    val href: String,
    val mimeType: String,
    val label: String
)

data class OpdsEntry(
    val id: String,
    val title: String,
    val authors: String = "",
    val summary: String = "",
    val updated: String = "",
    val isNavigation: Boolean = false,
    val navigationUrl: String = "",
    val acquisitionLinks: List<OpdsAcquisitionLink> = emptyList()
)

data class OpdsPage(
    val title: String,
    val selfUrl: String,
    val searchTemplateUrl: String? = null,
    val nextUrl: String? = null,
    val entries: List<OpdsEntry> = emptyList(),
    val protocolUsed: String = "OPDS1"
)

data class WebPortal(
    val id: String,
    val name: String,
    val domain: DomainPillar,
    val categoryLabel: String,
    val url: String,
    val notes: String
)

data class ReaderSettings(
    val fontFamily: ReaderFontFamily = ReaderFontFamily.SERIF,
    val fontSizeSp: Int = 19,
    val lineSpacing: Float = 1.55f,
    val marginDp: Int = 20,
    val darkInk: Boolean = false,
    val invertHardwareButtons: Boolean = false,
    val enableTapZones: Boolean = true,
    val autoCleanEveryPages: Int = 8,
    val dailyBriefCount: Int = 12,
    val autoPrefetchOffline: Boolean = true,
    val backgroundSyncEnabled: Boolean = true,
    val showExecutiveDigest: Boolean = true,
    val msQuota: Int = 3,
    val aiQuota: Int = 3,
    val archQuota: Int = 2,
    val islamQuota: Int = 2,
    val sufismQuota: Int = 2
) {
    fun quotaFor(pillar: DomainPillar): Int = when (pillar) {
        DomainPillar.MS_AZURE -> msQuota
        DomainPillar.AI_RESEARCH -> aiQuota
        DomainPillar.ARCHITECTURE -> archQuota
        DomainPillar.ISLAM -> islamQuota
        DomainPillar.SUFISM -> sufismQuota
        DomainPillar.BOOKS -> 0
    }
}

data class DailyBriefStats(
    val dateKey: String = "",
    val gregorianLabel: String = "",
    val hijriLabel: String = "",
    val totalBrief: Int = 0,
    val completedBrief: Int = 0,
    val remainingMinutes: Int = 0,
    val streakDays: Int = 0,
    val totalArticles: Int = 0,
    val enabledFeeds: Int = 0,
    val healthyFeeds: Int = 0,
    val lastSyncAt: Long = 0L
)

data class SyncProgress(
    val isRunning: Boolean = false,
    val completed: Int = 0,
    val total: Int = 0,
    val currentLabel: String = "",
    val newArticles: Int = 0,
    val failedFeeds: Int = 0,
    val statusBanner: String = ""
)

data class ExecutiveSummary(
    val keyPoints: List<String>,
    val concepts: List<String>,
    val wordCount: Int,
    val readTimeMin: Int
)
