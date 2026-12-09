package com.qalam.core.eink.vault

import android.content.ContentValues
import android.content.Context
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import com.qalam.core.eink.astro.HijriCalendar
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Shared local Markdown Vault writer across all QALAM E-Ink Suite apps.
 * Exports clean YAML-frontmatter Markdown files to Documents/QalamVault/<folder>/
 * ready for Obsidian, Syncthing, or Git sync on Boox Go 7.
 */
object MarkdownVault {

    suspend fun saveMarkdownNote(
        context: Context,
        subFolder: String,
        slug: String,
        title: String,
        tags: List<String>,
        sourceUrl: String = "",
        bodyMarkdown: String
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val dateKey = HijriCalendar.todayKey()
            val safeSlug = slug
                .lowercase()
                .replace(Regex("[^a-z0-9\\u0600-\\u06FF_-]+"), "-")
                .trim('-')
                .take(48)
                .ifBlank { "note" }
            val fileName = "${dateKey}_${safeSlug}.md"

            val fullMarkdown = buildString {
                appendLine("---")
                appendLine("title: \"${title.replace("\"", "'")}\"")
                appendLine("date: $dateKey")
                appendLine("hijri: \"${HijriCalendar.hijriHeader()}\"")
                if (sourceUrl.isNotBlank()) appendLine("source: \"$sourceUrl\"")
                if (tags.isNotEmpty()) {
                    appendLine("tags: [${tags.joinToString(", ") { it.lowercase() }}]")
                }
                appendLine("suite: qalam-eink-droid")
                appendLine("---")
                appendLine()
                appendLine("# $title")
                appendLine()
                appendLine(bodyMarkdown.trim())
                appendLine()
            }

            // Always mirror a copy in app-internal vault as well for guaranteed offline access
            val localDir = File(context.filesDir, "QalamVault/$subFolder").apply { mkdirs() }
            File(localDir, fileName).writeText(fullMarkdown, Charsets.UTF_8)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val relPath = "${Environment.DIRECTORY_DOCUMENTS}/QalamVault/$subFolder"
                val resolver = context.contentResolver
                val collection = MediaStore.Files.getContentUri("external")

                // Delete any prior file with exact same display name in this folder to avoid (1) dupes
                runCatching {
                    resolver.delete(
                        collection,
                        "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
                        arrayOf(fileName, "$relPath/")
                    )
                }

                val cv = ContentValues().apply {
                    put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
                    put(MediaStore.MediaColumns.MIME_TYPE, "text/markdown")
                    put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
                }
                val uri = resolver.insert(collection, cv)
                if (uri != null) {
                    resolver.openOutputStream(uri)?.use { it.write(fullMarkdown.toByteArray(Charsets.UTF_8)) }
                    return@runCatching "Documents/QalamVault/$subFolder/$fileName"
                }
            }

            "QalamVault/$subFolder/$fileName"
        }
    }
}
