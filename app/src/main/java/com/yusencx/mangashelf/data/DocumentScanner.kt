package com.yusencx.mangashelf.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

/**
 * 通过 SAF（Storage Access Framework）读取漫画目录。
 * 所有路径都以 DocumentsContract 的文档 URI 表示，tree URI 会先规范化为文档 URI。
 */
class DocumentScanner(private val context: Context) {
    private val resolver = context.contentResolver
    private val detailCache = ConcurrentHashMap<String, ComicDetail>()
    private val scanSemaphore = Semaphore(6)

    private val projection = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID,
        DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE,
        DocumentsContract.Document.COLUMN_SIZE,
        DocumentsContract.Document.COLUMN_LAST_MODIFIED
    )

    private data class Entry(
        val docId: String,
        val name: String,
        val isDirectory: Boolean,
        val size: Long,
        val modifiedAt: Long,
        val uri: Uri
    )

    private data class DirTask(
        val uri: Uri,
        val title: String,
        val depth: Int,
        val modifiedAt: Long = 0L
    )

    private data class FolderResult(
        val comics: List<ComicDetail> = emptyList(),
        val directories: List<DirTask> = emptyList(),
        val collected: List<CachedComicDetail> = emptyList()
    )

    private class Counters {
        val skipped = AtomicInteger(0)
        val failed = AtomicInteger(0)
    }

    fun clearCache() {
        detailCache.clear()
    }

    /** 把 SAF 返回的 tree URI 转成指向根文件夹本身的文档 URI。 */
    fun toDocumentUri(raw: String): Uri? = runCatching {
        val uri = Uri.parse(raw)
        val segments = uri.pathSegments
        val hasDocumentSegment = segments.contains("document")
        if (DocumentsContract.isTreeUri(uri) && !hasDocumentSegment) {
            DocumentsContract.buildDocumentUriUsingTree(
                uri,
                DocumentsContract.getTreeDocumentId(uri)
            )
        } else {
            uri
        }
    }.getOrNull()

    fun readComic(documentUri: Uri): ComicDetail? {
        val entries = listChildren(documentUri) ?: return null
        val title = queryDisplayName(documentUri) ?: "漫画"
        return buildDetail(documentUri, title, entries)
    }

    fun folderName(documentUri: Uri): String? = queryDisplayName(documentUri)

    suspend fun folderNode(documentUri: Uri): FolderNode? = withContext(Dispatchers.IO) {
        queryDisplayName(documentUri)?.let { FolderNode(documentUri.toString(), it) }
    }

    suspend fun listSubfolders(documentUri: Uri): List<FolderNode> = withContext(Dispatchers.IO) {
        val entries = listChildren(documentUri) ?: return@withContext emptyList()
        entries
            .filter {
                it.isDirectory &&
                    isVisibleFolder(it.name) &&
                    !IGNORED_FOLDERS.contains(it.name)
            }
            .sortedWith { a, b -> naturalCompare(a.name, b.name) }
            .map { FolderNode(it.uri.toString(), it.name) }
    }

    /**
     * 自动展开一个选中的根目录：沿单目录链继续向下，2+ 子目录的分支作为书架，
     * 链上的图片目录作为单本漫画。根目录本身不作为书架。
     */
    suspend fun expandShelfRoots(root: Uri): ExpandedShelfRoots = withContext(Dispatchers.IO) {
        val shelves = LinkedHashMap<String, FolderNode>()
        val singles = LinkedHashSet<String>()

        suspend fun visit(uri: Uri, name: String, depth: Int) {
            if (depth > MAX_SCAN_DEPTH) return
            val entries = listChildren(uri) ?: return
            val subdirs = entries.filter {
                it.isDirectory &&
                    isVisibleFolder(it.name) &&
                    !IGNORED_FOLDERS.contains(it.name)
            }
            val images = entries.filter {
                !it.isDirectory && !it.name.startsWith(".") && isImageFile(it.name)
            }

            if (subdirs.size >= 2) {
                val key = uri.toString()
                if (!shelves.containsKey(key)) shelves[key] = FolderNode(key, name)
                return
            }
            if (images.isNotEmpty()) singles += uri.toString()
            if (subdirs.size == 1) {
                visit(subdirs[0].uri, subdirs[0].name, depth + 1)
            }
        }

        val rootEntries = listChildren(root) ?: return@withContext ExpandedShelfRoots(
            shelves = emptyList(),
            singles = emptyList()
        )
        for (entry in rootEntries) {
            if (!entry.isDirectory) continue
            if (!isVisibleFolder(entry.name) || IGNORED_FOLDERS.contains(entry.name)) continue
            visit(entry.uri, entry.name, 1)
        }

        ExpandedShelfRoots(shelves.values.toList(), singles.toList())
    }

    fun getComic(documentUri: Uri): ComicDetail? {
        val key = documentUri.toString()
        detailCache[key]?.let { return it }
        return readComic(documentUri)
    }

    fun seedCache(comics: Map<String, CachedComicDetail>) {
        for (cached in comics.values) {
            detailCache[cached.detail.summary.folderUri] = cached.detail
        }
    }

    private fun readComicCached(
        documentUri: Uri,
        previous: CachedComicDetail?,
        force: Boolean
    ): CachedComicDetail? {
        val info = queryFolderInfo(documentUri) ?: return null
        if (
            !force &&
            previous != null &&
            previous.dirModified > 0 &&
            previous.dirModified == info.modified
        ) {
            detailCache[previous.detail.summary.folderUri] = previous.detail
            return previous
        }

        val entries = listChildren(documentUri) ?: return null
        val detail = buildDetail(documentUri, info.name ?: "漫画", entries) ?: return null
        return CachedComicDetail(info.modified, detail)
    }

    suspend fun scanLibrary(
        settings: Settings,
        previous: Map<String, CachedComicDetail> = emptyMap(),
        force: Boolean = false
    ): ScanOutput = withContext(Dispatchers.IO) {
        detailCache.clear()
        val counters = Counters()
        val collected = ConcurrentHashMap<String, CachedComicDetail>()

        val shelves = settings.shelves.map { shelf ->
            async { scanShelf(shelf, counters, previous, force, collected) }
        }.awaitAll()

        val singles = settings.singleComics.map { raw ->
            async {
                val uri = toDocumentUri(raw) ?: return@async null
                val cached = readComicCached(uri, previous[uri.toString()], force)
                if (cached != null) {
                    collected[uri.toString()] = cached
                }
                cached?.detail
            }
        }.awaitAll()

        val unavailableSingles = mutableListOf<String>()
        val singleSummaries = mutableListOf<ComicSummary>()
        settings.singleComics.forEachIndexed { index, raw ->
            val detail = singles[index]
            if (detail == null) unavailableSingles += raw else singleSummaries += detail.summary
        }

        ScanOutput(
            result = ScanResult(
                shelves = shelves,
                singles = singleSummaries.sortedWith { a, b -> naturalCompare(a.title, b.title) },
                unavailableSingles = unavailableSingles,
                scannedAt = System.currentTimeMillis(),
                skippedFolders = counters.skipped.get(),
                failedFolders = counters.failed.get()
            ),
            comics = collected
        )
    }

    /**
     * 单本漫画导入：从选中的父文件夹开始递归，所有直接包含图片的文件夹都算一本。
     * 与桌面版一致，即使某个文件夹已经是漫画，也继续检查它的子文件夹。
     */
    suspend fun inspectRecursively(root: Uri): List<ComicSummary> = withContext(Dispatchers.IO) {
        val counters = Counters()
        val found = LinkedHashMap<String, ComicSummary>()
        var frontier = listOf(DirTask(root, queryDisplayName(root) ?: "漫画", 0))

        while (frontier.isNotEmpty() && found.size < MAX_COMICS) {
            val batch = frontier
            frontier = emptyList()
            val results = coroutineScope {
                batch.map { task ->
                    async {
                        scanSemaphore.withPermit {
                            collectFolder(task, counters, keepNested = true)
                        }
                    }
                }.awaitAll()
            }
            val next = mutableListOf<DirTask>()
            for (result in results) {
                for (comic in result.comics) {
                    if (found.size < MAX_COMICS) found[comic.summary.folderUri] = comic.summary
                }
                next += result.directories
            }
            frontier = next
        }
        found.values.sortedWith { a, b -> naturalCompare(a.title, b.title) }
    }

    private suspend fun scanShelf(
        shelf: LibraryShelf,
        counters: Counters,
        previous: Map<String, CachedComicDetail>,
        force: Boolean,
        collected: MutableMap<String, CachedComicDetail>
    ): ShelfScan {
        val root = toDocumentUri(shelf.rootUri)
            ?: return ShelfScan(shelf, emptyList(), unavailable = true)
        val rootEntries = listChildren(root)
            ?: return ShelfScan(shelf, emptyList(), unavailable = true)

        val comics = LinkedHashMap<String, ComicSummary>()
        var frontier = rootEntries
            .filter { it.isDirectory && isVisibleFolder(it.name) }
            .map { DirTask(it.uri, it.name, 1, it.modifiedAt) }

        while (frontier.isNotEmpty()) {
            val batch = frontier
            frontier = emptyList()
            val results = coroutineScope {
                batch.map { task ->
                    async {
                        scanSemaphore.withPermit {
                            collectFolder(
                                task = task,
                                counters = counters,
                                keepNested = false,
                                previous = previous,
                                force = force,
                                collected = collected
                            )
                        }
                    }
                }.awaitAll()
            }
            val next = mutableListOf<DirTask>()
            for (result in results) {
                for (comic in result.comics) {
                    comics[comic.summary.folderUri] = comic.summary
                }
                next += result.directories
            }
            frontier = next
        }

        return ShelfScan(
            shelf = shelf,
            comics = comics.values.sortedWith { a, b -> naturalCompare(a.title, b.title) },
            unavailable = false
        )
    }

    private fun collectFolder(
        task: DirTask,
        counters: Counters,
        keepNested: Boolean,
        previous: Map<String, CachedComicDetail> = emptyMap(),
        force: Boolean = true,
        collected: MutableMap<String, CachedComicDetail>? = null
    ): FolderResult {
        if (!keepNested && !force) {
            val cached = previous[task.uri.toString()]
            if (
                cached != null &&
                cached.dirModified > 0 &&
                cached.dirModified == task.modifiedAt
            ) {
                detailCache[cached.detail.summary.folderUri] = cached.detail
                collected?.put(cached.detail.summary.folderUri, cached)
                return FolderResult(
                    comics = listOf(cached.detail),
                    collected = listOf(cached)
                )
            }
        }

        val entries = listChildren(task.uri)
        if (entries == null) {
            counters.failed.incrementAndGet()
            return FolderResult()
        }

        val images = entries.filter { !it.isDirectory && isImageFile(it.name) }
        val subdirectories = entries.filter {
            it.isDirectory && isVisibleFolder(it.name) && !IGNORED_FOLDERS.contains(it.name)
        }

        var cachedDetail: CachedComicDetail? = null
        val detail = if (images.isNotEmpty()) {
            buildDetail(task.uri, task.title, entries).also { built ->
                if (built == null) {
                    counters.skipped.incrementAndGet()
                } else {
                    val entry = CachedComicDetail(task.modifiedAt, built)
                    cachedDetail = entry
                    if (!keepNested) {
                        collected?.put(built.summary.folderUri, entry)
                    }
                }
            }
        } else {
            null
        }

        val collectedEntries =
            if (!keepNested) listOfNotNull(cachedDetail) else emptyList()

        if (subdirectories.isEmpty()) {
            if (detail == null) counters.skipped.incrementAndGet()
            return FolderResult(
                comics = listOfNotNull(detail),
                collected = collectedEntries
            )
        }

        if (task.depth >= MAX_SCAN_DEPTH) {
            counters.skipped.incrementAndGet()
            return FolderResult(
                comics = listOfNotNull(detail),
                collected = collectedEntries
            )
        }

        return FolderResult(
            comics = listOfNotNull(detail),
            directories = subdirectories.map {
                DirTask(it.uri, it.name, task.depth + 1, it.modifiedAt)
            },
            collected = collectedEntries
        )
    }

    private fun buildDetail(
        documentUri: Uri,
        title: String,
        entries: List<Entry>
    ): ComicDetail? {
        val images = entries
            .filter { !it.isDirectory && isImageFile(it.name) }
            .sortedWith { a, b -> naturalCompare(a.name, b.name) }
        if (images.isEmpty()) return null

        val metadataEntry = entries.firstOrNull {
            !it.isDirectory && it.name.equals(METADATA_FILE_NAME, ignoreCase = true)
        }
        val metadataTitle = metadataEntry?.let { readMetadataTitle(it.uri) }
        val displayTitle = metadataTitle ?: title

        val pages = images.map {
            ComicPage(
                uri = it.uri.toString(),
                name = it.name,
                size = it.size,
                modifiedAt = it.modifiedAt
            )
        }
        val summary = ComicSummary(
            folderUri = documentUri.toString(),
            title = displayTitle,
            coverUri = pages.first().uri,
            lastPageUri = pages.last().uri,
            pageCount = pages.size,
            updatedAt = pages.maxOf { it.modifiedAt },
            totalBytes = pages.sumOf { it.size }
        )
        val detail = ComicDetail(summary, pages)
        detailCache[summary.folderUri] = detail
        return detail
    }

    private fun readMetadataTitle(uri: Uri): String? = runCatching {
        resolver.openInputStream(uri)?.use { input ->
            val text = input.bufferedReader(Charsets.UTF_8).readText()
                .removePrefix("\uFEFF")
            JSONObject(text).optString("漫画名").trim().ifBlank { null }
        }
    }.getOrNull()

    private fun listChildren(documentUri: Uri): List<Entry>? {
        return runCatching {
            val documentId = DocumentsContract.getDocumentId(documentUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(
                documentUri,
                documentId
            )
            val entries = mutableListOf<Entry>()
            resolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIndex = cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID
                )
                val nameIndex = cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME
                )
                val mimeIndex = cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_MIME_TYPE
                )
                val sizeIndex = cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_SIZE
                )
                val modifiedIndex = cursor.getColumnIndexOrThrow(
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
                )

                while (cursor.moveToNext()) {
                    val docId = cursor.getString(idIndex) ?: continue
                    val name = cursor.getString(nameIndex) ?: continue
                    val mime = cursor.getString(mimeIndex) ?: ""
                    val size = if (cursor.isNull(sizeIndex)) 0L else cursor.getLong(sizeIndex)
                    val modified = if (cursor.isNull(modifiedIndex)) 0L else cursor.getLong(modifiedIndex)
                    val childUri = DocumentsContract.buildDocumentUriUsingTree(documentUri, docId)
                    entries += Entry(
                        docId = docId,
                        name = name,
                        isDirectory = mime == DocumentsContract.Document.MIME_TYPE_DIR,
                        size = size,
                        modifiedAt = modified,
                        uri = childUri
                    )
                }
            }
            entries
        }.getOrNull()
    }

    private data class FolderInfo(val name: String?, val modified: Long)

    private fun queryFolderInfo(documentUri: Uri): FolderInfo? = runCatching {
        resolver.query(
            documentUri,
            arrayOf(
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_LAST_MODIFIED
            ),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                FolderInfo(
                    name = cursor.getString(0),
                    modified = if (cursor.isNull(1)) 0L else cursor.getLong(1)
                )
            } else {
                null
            }
        }
    }.getOrNull()

    private fun queryDisplayName(documentUri: Uri): String? = queryFolderInfo(documentUri)?.name

    private fun isImageFile(name: String): Boolean {
        val dot = name.lastIndexOf('.')
        if (dot < 0) return false
        return IMAGE_EXTENSIONS.contains(name.substring(dot + 1).lowercase())
    }

    private fun isVisibleFolder(name: String): Boolean = !name.startsWith(".")

    private companion object {
        const val MAX_SCAN_DEPTH = 64
        const val MAX_COMICS = 500
        const val METADATA_FILE_NAME = "metadata.json"

        val IMAGE_EXTENSIONS = setOf(
            "jpg", "jpeg", "jfif", "png", "webp", "gif", "avif", "bmp"
        )

        val IGNORED_FOLDERS = setOf(
            "@eaDir",
            "#recycle",
            "\$RECYCLE.BIN",
            "System Volume Information"
        )
    }
}
