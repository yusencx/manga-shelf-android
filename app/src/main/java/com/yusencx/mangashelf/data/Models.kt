package com.yusencx.mangashelf.data

enum class ReadingMode { PAGED, SCROLL }

enum class ReadingDirection { LTR, RTL }

enum class FitMode { CONTAIN, WIDTH, HEIGHT }

enum class PagedLayout { MATTE, ADJACENT }

enum class PreloadMode { AUTO, COUNT, ALL }

data class LibraryShelf(
    val id: String,
    val name: String,
    val rootUri: String
)

data class ComicPage(
    val uri: String,
    val name: String,
    val size: Long,
    val modifiedAt: Long
)

data class ComicSummary(
    val folderUri: String,
    val title: String,
    val coverUri: String,
    val lastPageUri: String = coverUri,
    val pageCount: Int,
    val updatedAt: Long,
    val totalBytes: Long
) {
    val id: String get() = folderUri
}

data class ComicDetail(
    val summary: ComicSummary,
    val pages: List<ComicPage>
)

data class FolderNode(
    val uri: String,
    val name: String
)

data class ExpandedShelfRoots(
    val shelves: List<FolderNode>,
    val singles: List<String>
)

data class CachedComicDetail(
    val dirModified: Long,
    val detail: ComicDetail
)

data class ScanOutput(
    val result: ScanResult,
    val comics: Map<String, CachedComicDetail>
)

data class ReadingProgress(
    val page: Int,
    val total: Int,
    val ratio: Float,
    val updatedAt: Long
)

data class Settings(
    val shelves: List<LibraryShelf> = emptyList(),
    val singleComics: List<String> = emptyList(),
    val defaultMode: ReadingMode = ReadingMode.PAGED,
    val direction: ReadingDirection = ReadingDirection.LTR,
    val fitMode: FitMode = FitMode.CONTAIN,
    val pagedLayout: PagedLayout = PagedLayout.MATTE,
    val preloadMode: PreloadMode = PreloadMode.AUTO,
    val preloadCount: Int = 12,
    val memoryBudgetMB: Int = 1024,
    val chromeGradientOpacity: Float = 1f,
    val pagedZoom: Float = 1f,
    val scrollZoom: Float = 1f,
    val scrollFlingSpeed: Float = 1.5f,
    val comicsPerPage: Int = 24
)

data class ShelfScan(
    val shelf: LibraryShelf,
    val comics: List<ComicSummary>,
    val unavailable: Boolean
)

data class ScanResult(
    val shelves: List<ShelfScan> = emptyList(),
    val singles: List<ComicSummary> = emptyList(),
    val unavailableSingles: List<String> = emptyList(),
    val scannedAt: Long = 0L,
    val skippedFolders: Int = 0,
    val failedFolders: Int = 0
)

sealed interface LibrarySelection {
    data object All : LibrarySelection
    data object Singles : LibrarySelection
    data class Shelf(val id: String) : LibrarySelection
}
