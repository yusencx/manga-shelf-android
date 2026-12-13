package com.yusencx.mangashelf.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.yusencx.mangashelf.data.ComicDetail
import com.yusencx.mangashelf.data.ComicSummary
import com.yusencx.mangashelf.data.FolderNode
import com.yusencx.mangashelf.data.LibraryRepository
import com.yusencx.mangashelf.data.LibrarySelection
import com.yusencx.mangashelf.data.LibraryShelf
import com.yusencx.mangashelf.data.ReadingProgress
import com.yusencx.mangashelf.data.ScanResult
import com.yusencx.mangashelf.data.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class UiState(
    val ready: Boolean = false,
    val settings: Settings = Settings(),
    val progress: Map<String, ReadingProgress> = emptyMap(),
    val scan: ScanResult? = null,
    val scanning: Boolean = false,
    val importing: Boolean = false,
    val selection: LibrarySelection = LibrarySelection.All,
    val notice: String? = null,
    val openingUri: String? = null,
    val reader: ComicDetail? = null,
    val readerInitialProgress: ReadingProgress? = null,
    val readerQueue: List<ComicSummary> = emptyList(),
    val readerSwitching: Boolean = false,
    val libraryPage: Int = 1
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = LibraryRepository(application)
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    // 书架列表的滚动位置：进入阅读器再返回时恢复，不放进 UiState 以免滚动时触发重组
    var libraryScrollIndex: Int = 0
        private set
    var libraryScrollOffset: Int = 0
        private set

    fun setLibraryPage(page: Int) {
        val next = page.coerceAtLeast(1)
        if (_state.value.libraryPage == next) return
        _state.update { it.copy(libraryPage = next) }
    }

    fun setLibraryScroll(index: Int, offset: Int) {
        libraryScrollIndex = index
        libraryScrollOffset = offset
    }

    init {
        viewModelScope.launch {
            val settings = repository.store.loadSettings()
            val progress = repository.store.loadProgress()
            val hasLibrary = settings.shelves.isNotEmpty() || settings.singleComics.isNotEmpty()
            val cached = if (hasLibrary) {
                runCatching { repository.loadCachedScan(settings) }.getOrNull()
            } else {
                null
            }
            _state.update {
                it.copy(
                    ready = true,
                    settings = settings,
                    progress = progress,
                    scan = cached
                )
            }
            if (hasLibrary) {
                rescan()
            }
        }
    }

    fun rescan(force: Boolean = false) {
        val settings = _state.value.settings
        if (settings.shelves.isEmpty() && settings.singleComics.isEmpty()) return
        if (_state.value.scanning) return
        viewModelScope.launch {
            _state.update { it.copy(scanning = true) }
            val result = runCatching { repository.scan(settings, force) }
            _state.update {
                it.copy(
                    scanning = false,
                    scan = result.getOrNull()?.result ?: it.scan,
                    notice = if (result.isFailure) "读取漫画库失败，请检查文件夹权限" else it.notice
                )
            }
        }
    }

    suspend fun resolveShelfRoot(treeUri: Uri): FolderNode? {
        repository.takePersistablePermission(treeUri)
        val node = repository.resolveFolderNode(treeUri)
        if (node == null) notify("无法读取这个文件夹")
        return node
    }

    suspend fun listSubfolders(documentUri: String): List<FolderNode> {
        return repository.listSubfolders(documentUri)
    }

    fun addShelves(treeUri: Uri, nodes: List<FolderNode>) {
        repository.takePersistablePermission(treeUri)
        if (nodes.isEmpty()) return

        val current = _state.value.settings
        val existing = current.shelves.map { it.rootUri }.toSet()
        val seen = mutableSetOf<String>()
        val fresh = nodes.filter { node ->
            seen.add(node.uri) && node.uri !in existing
        }
        if (fresh.isEmpty()) {
            notify("这些书架已经添加")
            return
        }

        val merged = current.shelves + fresh.map { node ->
            LibraryShelf(id = node.uri, name = node.name, rootUri = node.uri)
        }
        val next = current.copy(shelves = merged.take(500))
        val addedCount = next.shelves.size - current.shelves.size
        if (addedCount <= 0) {
            notify("书架数量已达上限")
            return
        }

        persistSettings(next)
        _state.update {
            it.copy(
                settings = next,
                scan = null,
                selection = LibrarySelection.All
            )
        }
        rescan()

        val skipped = nodes.size - addedCount
        notify(
            if (skipped > 0) {
                "已添加 $addedCount 个书架，跳过 $skipped 个重复或超限的"
            } else {
                "已添加 $addedCount 个书架"
            }
        )
    }

    fun addShelfTree(treeUri: Uri) {
        repository.takePersistablePermission(treeUri)
        if (_state.value.importing) return
        viewModelScope.launch {
            _state.update { it.copy(importing = true) }
            val result = runCatching { repository.expandShelfRoots(treeUri) }
            val expanded = result.getOrNull()
            if (expanded == null) {
                _state.update { it.copy(importing = false) }
                notify("读取文件夹失败，请重新选择")
                return@launch
            }

            val current = _state.value.settings
            val existingShelfUris = current.shelves.map { it.rootUri }.toSet()
            val existingSingles = current.singleComics.toSet()
            val freshShelves = expanded.shelves
                .filter { it.uri !in existingShelfUris }
                .distinctBy { it.uri }
            val freshSingles = expanded.singles
                .filter { it !in existingSingles }
                .distinct()

            if (freshShelves.isEmpty() && freshSingles.isEmpty()) {
                _state.update { it.copy(importing = false) }
                notify("没有新的书架或单本漫画可添加")
                return@launch
            }

            val next = current.copy(
                shelves = (
                    current.shelves +
                        freshShelves.map { node ->
                            LibraryShelf(id = node.uri, name = node.name, rootUri = node.uri)
                        }
                    ).take(500),
                singleComics = (current.singleComics + freshSingles).take(5000)
            )
            persistSettings(next)
            _state.update {
                it.copy(
                    settings = next,
                    scan = null,
                    selection = LibrarySelection.All,
                    importing = false
                )
            }
            rescan()
            notify(
                "已添加 ${freshShelves.size} 个书架、${freshSingles.size} 本单本漫画"
            )
        }
    }

    fun importSingleComics(treeUri: Uri) {
        repository.takePersistablePermission(treeUri)
        if (_state.value.importing) return
        viewModelScope.launch {
            _state.update { it.copy(importing = true) }
            val result = runCatching { repository.inspectFolder(treeUri) }
            val found = result.getOrDefault(emptyList())
            val current = _state.value.settings
            val existing = current.singleComics.toSet()
            val fresh = found.filter { it.folderUri !in existing }

            if (result.isFailure) {
                _state.update { it.copy(importing = false) }
                notify("读取文件夹失败，请重新选择")
                return@launch
            }

            if (fresh.isEmpty()) {
                _state.update { it.copy(importing = false) }
                notify(
                    if (found.isEmpty()) "这个文件夹里没有支持的图片"
                    else "这些文件夹里的漫画都已经在单本漫画中"
                )
                return@launch
            }

            val next = current.copy(
                singleComics = (current.singleComics + fresh.map { it.folderUri }).take(5000)
            )
            persistSettings(next)

            val scan = _state.value.scan
            val updatedScan = if (scan == null) {
                null
            } else {
                val merged = (scan.singles + fresh).distinctBy { it.folderUri }
                scan.copy(
                    singles = merged.sortedWith { a, b ->
                        com.yusencx.mangashelf.data.naturalCompare(a.title, b.title)
                    },
                    unavailableSingles = scan.unavailableSingles.filter { uri ->
                        fresh.none { it.folderUri == uri }
                    }
                )
            }

            _state.update {
                it.copy(
                    importing = false,
                    settings = next,
                    scan = updatedScan,
                    selection = LibrarySelection.Singles
                )
            }
            notify("已添加 ${fresh.size} 本漫画")
            if (updatedScan == null) rescan()
        }
    }

    fun removeSingleComic(comic: ComicSummary) {
        val current = _state.value.settings
        val next = current.copy(
            singleComics = current.singleComics.filter { it != comic.folderUri }
        )
        persistSettings(next)
        _state.update { state ->
            state.copy(
                settings = next,
                scan = state.scan?.let { scan ->
                    scan.copy(
                        singles = scan.singles.filter { it.folderUri != comic.folderUri },
                        unavailableSingles = scan.unavailableSingles.filter {
                            it != comic.folderUri
                        }
                    )
                }
            )
        }
    }

    fun renameShelf(shelf: LibraryShelf, name: String) {
        val trimmed = name.trim().take(80)
        if (trimmed.isEmpty()) return
        val current = _state.value.settings
        val next = current.copy(
            shelves = current.shelves.map {
                if (it.id == shelf.id) it.copy(name = trimmed) else it
            }
        )
        persistSettings(next)
        _state.update { state ->
            state.copy(
                settings = next,
                scan = state.scan?.copy(
                    shelves = state.scan.shelves.map {
                        if (it.shelf.id == shelf.id) it.copy(shelf = it.shelf.copy(name = trimmed))
                        else it
                    }
                )
            )
        }
    }

    fun removeShelf(shelf: LibraryShelf) {
        val current = _state.value.settings
        val next = current.copy(shelves = current.shelves.filter { it.id != shelf.id })
        persistSettings(next)
        val selection = _state.value.selection
        _state.update { state ->
            state.copy(
                settings = next,
                selection = if (selection is LibrarySelection.Shelf &&
                    selection.id == shelf.id
                ) LibrarySelection.All else selection,
                scan = state.scan?.let { scan ->
                    val shelves = scan.shelves.filter { it.shelf.id != shelf.id }
                    if (shelves.isEmpty() && next.singleComics.isEmpty()) null
                    else scan.copy(shelves = shelves)
                }
            )
        }
    }

    fun openComic(comic: ComicSummary, queue: List<ComicSummary> = listOf(comic)) {
        if (_state.value.openingUri != null) return
        viewModelScope.launch {
            _state.update { it.copy(openingUri = comic.folderUri) }
            val detail = runCatching { repository.getComicDetail(comic.folderUri) }.getOrNull()
            if (detail == null) {
                _state.update { it.copy(openingUri = null) }
                notify("无法打开这本漫画")
                return@launch
            }
            val safeQueue = if (queue.any { it.folderUri == comic.folderUri }) {
                queue
            } else {
                listOf(comic)
            }
            _state.update {
                it.copy(
                    openingUri = null,
                    reader = detail,
                    readerInitialProgress = it.progress[comic.folderUri],
                    readerQueue = safeQueue
                )
            }
        }
    }

    fun closeReader(finalProgress: ReadingProgress) {
        val reader = _state.value.reader ?: return
        saveProgress(reader.summary.folderUri, finalProgress)
        _state.update {
            it.copy(
                reader = null,
                readerInitialProgress = null,
                readerQueue = emptyList(),
                readerSwitching = false
            )
        }
    }

    fun openNextComic(finalProgress: ReadingProgress) {
        if (_state.value.readerSwitching) return
        val reader = _state.value.reader ?: return
        val currentUri = reader.summary.folderUri
        saveProgress(currentUri, finalProgress)

        val queue = _state.value.readerQueue
        val index = queue.indexOfFirst { it.folderUri == currentUri }
        val next = queue.getOrNull(index + 1) ?: return

        viewModelScope.launch {
            _state.update { it.copy(readerSwitching = true) }
            val detail = runCatching { repository.getComicDetail(next.folderUri) }.getOrNull()
            if (detail == null) {
                _state.update { it.copy(readerSwitching = false) }
                notify("无法打开下一本漫画")
                return@launch
            }
            _state.update { state ->
                if (state.reader?.summary?.folderUri != currentUri) {
                    state.copy(readerSwitching = false)
                } else {
                    state.copy(
                        reader = detail,
                        readerInitialProgress = null,
                        readerSwitching = false
                    )
                }
            }
        }
    }

    fun openPreviousComic(finalProgress: ReadingProgress, startAtLastPage: Boolean = false) {
        if (_state.value.readerSwitching) return
        val reader = _state.value.reader ?: return
        val currentUri = reader.summary.folderUri
        saveProgress(currentUri, finalProgress)

        val queue = _state.value.readerQueue
        val index = queue.indexOfFirst { it.folderUri == currentUri }
        val previous = queue.getOrNull(index - 1) ?: return

        viewModelScope.launch {
            _state.update { it.copy(readerSwitching = true) }
            val detail = runCatching { repository.getComicDetail(previous.folderUri) }.getOrNull()
            if (detail == null) {
                _state.update { it.copy(readerSwitching = false) }
                notify("无法打开上一本漫画")
                return@launch
            }
            val lastPageProgress = if (startAtLastPage && detail.pages.isNotEmpty()) {
                ReadingProgress(
                    page = detail.pages.size - 1,
                    total = detail.pages.size,
                    ratio = 1f,
                    updatedAt = System.currentTimeMillis()
                )
            } else {
                null
            }
            _state.update { state ->
                if (state.reader?.summary?.folderUri != currentUri) {
                    state.copy(readerSwitching = false)
                } else {
                    state.copy(
                        reader = detail,
                        readerInitialProgress = lastPageProgress,
                        readerSwitching = false
                    )
                }
            }
        }
    }

    fun saveProgress(folderUri: String, progress: ReadingProgress) {
        val sanitized = progress.copy(
            page = progress.page.coerceIn(0, (progress.total - 1).coerceAtLeast(0)),
            total = progress.total.coerceAtLeast(1),
            ratio = progress.ratio.coerceIn(0f, 1f),
            updatedAt = System.currentTimeMillis()
        )
        repository.store.saveProgress(folderUri, sanitized)
        _state.update { it.copy(progress = it.progress + (folderUri to sanitized)) }
    }

    fun saveZoom(paged: Float, scroll: Float) {
        val current = _state.value.settings
        val next = current.copy(
            pagedZoom = paged.coerceIn(0.25f, 2f),
            scrollZoom = scroll.coerceIn(0.25f, 2f)
        )
        if (next.pagedZoom == current.pagedZoom && next.scrollZoom == current.scrollZoom) return
        persistSettings(next)
        _state.update { it.copy(settings = next) }
    }

    fun resetProgress() {
        repository.store.clearProgress()
        _state.update { it.copy(progress = emptyMap()) }
        notify("已重置所有漫画的阅读进度")
    }

    fun updateSettings(next: Settings) {
        val sanitized = next.copy(
            shelves = next.shelves
                .distinctBy { it.rootUri }
                .map { it.copy(name = it.name.trim().ifBlank { "书架" }.take(80)) }
                .take(500),
            singleComics = next.singleComics.distinct().take(5000),
            preloadCount = next.preloadCount.coerceIn(1, 200),
            memoryBudgetMB = next.memoryBudgetMB.coerceIn(256, 8192),
            chromeGradientOpacity = next.chromeGradientOpacity.coerceIn(0f, 1f),
            pagedZoom = next.pagedZoom.coerceIn(0.25f, 2f),
            scrollZoom = next.scrollZoom.coerceIn(0.25f, 2f),
            comicsPerPage = next.comicsPerPage.coerceIn(6, 120)
        )
        val previous = _state.value.settings
        persistSettings(sanitized)
        _state.update { it.copy(settings = sanitized) }

        val libraryChanged = previous.shelves.map { it.rootUri } != sanitized.shelves.map { it.rootUri } ||
            previous.singleComics != sanitized.singleComics
        if (libraryChanged) {
            repository.scanner.clearCache()
            if (sanitized.shelves.isEmpty() && sanitized.singleComics.isEmpty()) {
                _state.update { it.copy(scan = null) }
            } else {
                _state.update { it.copy(scan = null) }
                rescan()
            }
        }
    }

    fun select(selection: LibrarySelection) {
        _state.update { it.copy(selection = selection) }
    }

    fun clearNotice() {
        _state.update { it.copy(notice = null) }
    }

    private fun persistSettings(settings: Settings) {
        repository.store.saveSettings(settings)
    }

    private fun notify(message: String) {
        _state.update { it.copy(notice = message) }
    }
}
