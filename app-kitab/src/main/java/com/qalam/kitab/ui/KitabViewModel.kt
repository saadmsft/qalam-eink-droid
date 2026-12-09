package com.qalam.kitab.ui

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.qalam.core.eink.hardware.HardwarePageAction
import com.qalam.core.eink.vault.MarkdownVault
import com.qalam.kitab.data.KitabDatabase
import com.qalam.kitab.data.LibraryBook
import com.qalam.kitab.parser.EbookParsers
import com.qalam.kitab.parser.ParsedBook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class KitabPaperMode(val label: String) {
    PAPER("PAPER"),
    WARM("WARM"),
    OBSIDIAN("DARK")
}

enum class KitabFont(val label: String) {
    SERIF("SERIF"),
    SANS("SANS"),
    MONO("MONO"),
    AMIRI("AMIRI")
}

data class KitabUiState(
    val books: List<LibraryBook> = emptyList(),
    val openedBook: LibraryBook? = null,
    val parsedBook: ParsedBook? = null,
    val isOpening: Boolean = false,
    val pdfPageCount: Int = 0,
    val pdfCurrentPage: Int = 0,
    val pdfCropPercent: Int = 0,
    val pdfBitmap: Bitmap? = null,
    val paperMode: KitabPaperMode = KitabPaperMode.WARM,
    val fontFamily: KitabFont = KitabFont.SERIF,
    val fontSizeSp: Int = 19,
    val cleanInkPhase: Int = 0,
    val banner: String = "",
    val isTextInputActive: Boolean = false
)

class KitabViewModel(application: Application) : AndroidViewModel(application) {

    private val db = KitabDatabase(application)
    private val prefs = application.getSharedPreferences("kitab_prefs", Context.MODE_PRIVATE)
    private val booksDir = File(application.filesDir, "kitab_books").apply { mkdirs() }

    private val _uiState = MutableStateFlow(
        KitabUiState(
            paperMode = runCatching { KitabPaperMode.valueOf(prefs.getString("paper_mode", "WARM") ?: "WARM") }
                .getOrDefault(KitabPaperMode.WARM),
            fontFamily = runCatching { KitabFont.valueOf(prefs.getString("font_family", "SERIF") ?: "SERIF") }
                .getOrDefault(KitabFont.SERIF),
            fontSizeSp = prefs.getInt("font_size_sp", 19)
        )
    )
    val uiState: StateFlow<KitabUiState> = _uiState.asStateFlow()

    private val _hardwareEvents = MutableSharedFlow<HardwarePageAction>(extraBufferCapacity = 4)
    val hardwareEvents: SharedFlow<HardwarePageAction> = _hardwareEvents.asSharedFlow()

    private var activePdfFd: ParcelFileDescriptor? = null
    private var activePdfRenderer: PdfRenderer? = null

    init {
        viewModelScope.launch(Dispatchers.IO) {
            seedWelcomeMonographIfEmpty()
            refreshShelf()
        }
    }

    private fun seedWelcomeMonographIfEmpty() {
        if (prefs.getBoolean("welcome_seeded", false) || db.getAllBooks().isNotEmpty()) return
        prefs.edit().putBoolean("welcome_seeded", true).apply()
        val guideFile = File(booksDir, "QALAM_KITAB_Guide.md")
        guideFile.writeText(
            """
# KITAB — Multi-Format E-Ink Reader Guide

## 1. Supported Formats
KITAB reads **EPUB, PDF, MOBI / PRC / AZW (DRM-free), FB2, HTML, Markdown, and Plain Text** offline with zero animations.

Tap **[+ IMPORT BOOK]** on the shelf to load any book from your Boox Go 7 storage, `Downloads/QalamBooks/`, or `Downloads/QalamPapers/`.

## 2. Boox Go 7 Ergonomics
• Physical side buttons flip pages cleanly in both text books and PDFs.
• Tap Left 30% = Previous Page · Center = Toggle HUD · Right 30% = Next Page.
• Switch between **PAPER** (pure Carta white), **WARM** (amber yellowish E-Ink tint for OLED/LCD), and **DARK** (Obsidian night mode).
• For dense academic PDFs, tap **CROP** to trim wide white margins on your 7-inch display.

## 3. Unified QalamVault Notes
Tap **[✎]** in any book to save a reflection — it automatically exports as Markdown to `Documents/QalamVault/books/`.
            """.trimIndent(),
            Charsets.UTF_8
        )
        val parsed = EbookParsers.parseFile(guideFile, "QALAM_KITAB_Guide.md")
        db.upsertBook(
            LibraryBook(
                id = "kitab_welcome_guide",
                title = parsed.title,
                author = "QALAM E-Ink Suite",
                format = parsed.format,
                localPath = guideFile.absolutePath,
                totalChapters = parsed.chapters.size,
                lastOpenedAt = System.currentTimeMillis()
            )
        )
    }

    fun refreshShelf() {
        viewModelScope.launch(Dispatchers.IO) {
            val all = db.getAllBooks().filter { File(it.localPath).exists() }
            _uiState.update { it.copy(books = all) }
        }
    }

    fun importFromUri(uri: Uri) {
        viewModelScope.launch {
            _uiState.update { it.copy(isOpening = true) }
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val fileName = resolveDisplayName(uri)
                    val safeName = fileName.replace(Regex("[^A-Za-z0-9\\u0600-\\u06FF._ -]"), "_")
                    val destFile = File(booksDir, "${System.currentTimeMillis()}_$safeName")
                    getApplication<Application>().contentResolver.openInputStream(uri)?.use { input ->
                        destFile.outputStream().use { output -> input.copyTo(output) }
                    } ?: error("Unable to read selected file")

                    val parsed = EbookParsers.parseFile(destFile, fileName)
                    val book = LibraryBook(
                        id = "book_${destFile.name.hashCode()}",
                        title = parsed.title,
                        author = parsed.author,
                        format = parsed.format,
                        localPath = destFile.absolutePath,
                        totalChapters = parsed.chapters.size.coerceAtLeast(1),
                        lastOpenedAt = System.currentTimeMillis()
                    )
                    db.upsertBook(book)
                    book to parsed
                }
            }
            if (result.isSuccess) {
                val (book, parsed) = result.getOrThrow()
                refreshShelf()
                openParsedBook(book, parsed)
                showBanner("IMPORTED: ${book.title.uppercase()} (${book.format})")
            } else {
                _uiState.update { it.copy(isOpening = false) }
                showBanner("IMPORT ERROR: ${result.exceptionOrNull()?.message}")
            }
        }
    }

    fun openBook(book: LibraryBook) {
        viewModelScope.launch {
            _uiState.update { it.copy(isOpening = true) }
            val res = withContext(Dispatchers.IO) {
                runCatching { EbookParsers.parseFile(File(book.localPath), "${book.title}.${book.format.lowercase()}") }
            }
            if (res.isSuccess) {
                openParsedBook(book, res.getOrThrow())
            } else {
                _uiState.update { it.copy(isOpening = false) }
                showBanner("OPEN ERROR: ${res.exceptionOrNull()?.message}")
            }
        }
    }

    private fun openParsedBook(book: LibraryBook, parsed: ParsedBook) {
        closePdfHandles()
        if (parsed.isPdf) {
            viewModelScope.launch(Dispatchers.IO) {
                runCatching {
                    val fd = ParcelFileDescriptor.open(File(book.localPath), ParcelFileDescriptor.MODE_READ_ONLY)
                    val renderer = PdfRenderer(fd)
                    activePdfFd = fd
                    activePdfRenderer = renderer
                    val pageIdx = book.pageIdx.coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                    val bmp = renderPdfPageInternal(renderer, pageIdx, _uiState.value.pdfCropPercent, _uiState.value.paperMode)
                    _uiState.update {
                        it.copy(
                            openedBook = book,
                            parsedBook = parsed,
                            isOpening = false,
                            pdfPageCount = renderer.pageCount,
                            pdfCurrentPage = pageIdx,
                            pdfBitmap = bmp
                        )
                    }
                }.onFailure { err ->
                    _uiState.update { it.copy(isOpening = false) }
                    showBanner("PDF RENDER ERROR: ${err.message}")
                }
            }
        } else {
            _uiState.update {
                it.copy(
                    openedBook = book,
                    parsedBook = parsed,
                    isOpening = false,
                    pdfPageCount = 0,
                    pdfBitmap = null
                )
            }
        }
    }

    fun turnPdfPage(delta: Int) {
        val renderer = activePdfRenderer ?: return
        val book = _uiState.value.openedBook ?: return
        val target = (_uiState.value.pdfCurrentPage + delta).coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
        if (target == _uiState.value.pdfCurrentPage) return
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = renderPdfPageInternal(renderer, target, _uiState.value.pdfCropPercent, _uiState.value.paperMode)
            val frac = if (renderer.pageCount <= 1) 1f else (target + 1f) / renderer.pageCount.toFloat()
            db.updateProgress(book.id, 0, target, frac)
            _uiState.update { it.copy(pdfCurrentPage = target, pdfBitmap = bmp) }
        }
    }

    fun cyclePdfCrop() {
        val next = when (_uiState.value.pdfCropPercent) {
            0 -> 10
            10 -> 18
            else -> 0
        }
        _uiState.update { it.copy(pdfCropPercent = next) }
        rerenderCurrentPdf()
    }

    private fun rerenderCurrentPdf() {
        val renderer = activePdfRenderer ?: return
        val idx = _uiState.value.pdfCurrentPage
        viewModelScope.launch(Dispatchers.IO) {
            val bmp = renderPdfPageInternal(renderer, idx, _uiState.value.pdfCropPercent, _uiState.value.paperMode)
            _uiState.update { it.copy(pdfBitmap = bmp) }
        }
    }

    private fun renderPdfPageInternal(
        renderer: PdfRenderer,
        pageIndex: Int,
        cropPct: Int,
        paperMode: KitabPaperMode
    ): Bitmap {
        renderer.openPage(pageIndex).use { page ->
            val targetWidth = 1320
            val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
            val targetHeight = (page.height * scale).toInt().coerceIn(400, 2400)
            val raw = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
            raw.eraseColor(Color.WHITE)
            page.render(raw, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

            // Optional margin trim for dense 2-column academic papers on 7" screens
            val cropped = if (cropPct > 0) {
                val dx = (raw.width * cropPct / 100f).toInt()
                val dy = (raw.height * cropPct / 100f).toInt()
                val cw = (raw.width - dx * 2).coerceAtLeast(100)
                val ch = (raw.height - dy * 2).coerceAtLeast(100)
                Bitmap.createBitmap(raw, dx, dy, cw, ch).also { if (it !== raw) raw.recycle() }
            } else raw

            if (paperMode == KitabPaperMode.PAPER) return cropped

            // Apply Warm Yellowish Amber or Obsidian Night color filter cleanly
            val tinted = Bitmap.createBitmap(cropped.width, cropped.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(tinted)
            val paint = Paint()
            val cm = if (paperMode == KitabPaperMode.WARM) {
                ColorMatrix(
                    floatArrayOf(
                        0.96f, 0f, 0f, 0f, 0f,
                        0f, 0.92f, 0f, 0f, 0f,
                        0f, 0f, 0.80f, 0f, 0f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            } else {
                ColorMatrix(
                    floatArrayOf(
                        -0.92f, 0f, 0f, 0f, 240f,
                        0f, -0.89f, 0f, 0f, 232f,
                        0f, 0f, -0.82f, 0f, 212f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            }
            paint.colorFilter = ColorMatrixColorFilter(cm)
            canvas.drawBitmap(cropped, Rect(0, 0, cropped.width, cropped.height), Rect(0, 0, tinted.width, tinted.height), paint)
            cropped.recycle()
            return tinted
        }
    }

    fun closeBook() {
        closePdfHandles()
        _uiState.update { it.copy(openedBook = null, parsedBook = null, pdfBitmap = null) }
        refreshShelf()
    }

    fun saveTextProgress(chapterIdx: Int, pageIdx: Int, progress: Float) {
        val book = _uiState.value.openedBook ?: return
        viewModelScope.launch(Dispatchers.IO) {
            db.updateProgress(book.id, chapterIdx, pageIdx, progress)
        }
    }

    fun saveBookNote(note: String) {
        val book = _uiState.value.openedBook ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { db.saveNote(book.id, note) }
            _uiState.update { it.copy(openedBook = book.copy(marginNote = note)) }
            if (note.isNotBlank()) {
                val res = MarkdownVault.saveMarkdownNote(
                    context = getApplication(),
                    subFolder = "books",
                    slug = book.title,
                    title = "Book Note: ${book.title}",
                    tags = listOf("kitab", book.format.lowercase()),
                    bodyMarkdown = "> **Author:** ${book.author} (${book.format})\n\n## Reading Reflection\n${note.trim()}"
                )
                showBanner(if (res.isSuccess) "NOTE SAVED TO ${res.getOrThrow()}" else "NOTE SAVED LOCALLY")
            }
        }
    }

    fun deleteBook(book: LibraryBook) {
        viewModelScope.launch(Dispatchers.IO) {
            db.deleteBook(book.id)
            runCatching { File(book.localPath).delete() }
            refreshShelf()
        }
    }

    fun cyclePaperMode() {
        val all = KitabPaperMode.entries
        val next = all[(all.indexOf(_uiState.value.paperMode) + 1) % all.size]
        prefs.edit().putString("paper_mode", next.name).apply()
        _uiState.update { it.copy(paperMode = next) }
        rerenderCurrentPdf()
    }

    fun cycleFont() {
        val all = KitabFont.entries
        val next = all[(all.indexOf(_uiState.value.fontFamily) + 1) % all.size]
        prefs.edit().putString("font_family", next.name).apply()
        _uiState.update { it.copy(fontFamily = next) }
    }

    fun adjustFontSize(delta: Int) {
        val next = (_uiState.value.fontSizeSp + delta).coerceIn(14, 28)
        prefs.edit().putInt("font_size_sp", next).apply()
        _uiState.update { it.copy(fontSizeSp = next) }
    }

    fun setTextInputActive(active: Boolean) = _uiState.update { it.copy(isTextInputActive = active) }
    fun emitHardwarePage(action: HardwarePageAction) { _hardwareEvents.tryEmit(action) }

    fun triggerCleanInkFlash() {
        viewModelScope.launch {
            _uiState.update { it.copy(cleanInkPhase = 1) }
            delay(130)
            _uiState.update { it.copy(cleanInkPhase = 2) }
            delay(80)
            _uiState.update { it.copy(cleanInkPhase = 0) }
        }
    }

    fun showBanner(msg: String) {
        _uiState.update { it.copy(banner = msg) }
        viewModelScope.launch {
            delay(4200)
            _uiState.update { if (it.banner == msg) it.copy(banner = "") else it }
        }
    }

    private fun closePdfHandles() {
        runCatching { activePdfRenderer?.close() }
        runCatching { activePdfFd?.close() }
        activePdfRenderer = null
        activePdfFd = null
    }

    override fun onCleared() {
        closePdfHandles()
        super.onCleared()
    }

    private fun resolveDisplayName(uri: Uri): String {
        runCatching {
            getApplication<Application>().contentResolver.query(uri, null, null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) return c.getString(idx)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Imported_Book.epub"
    }
}
