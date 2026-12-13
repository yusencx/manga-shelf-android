package com.yusencx.mangashelf.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Menu
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material.icons.outlined.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.material3.DrawerValue
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import com.yusencx.mangashelf.data.ComicSummary
import com.yusencx.mangashelf.data.FolderNode
import com.yusencx.mangashelf.data.LibrarySelection
import com.yusencx.mangashelf.data.LibraryShelf
import com.yusencx.mangashelf.data.ScanResult
import com.yusencx.mangashelf.data.ShelfScan
import com.yusencx.mangashelf.data.formatBytes
import com.yusencx.mangashelf.data.formatCount
import com.yusencx.mangashelf.data.formatDate
import com.yusencx.mangashelf.data.naturalCompare
import com.yusencx.mangashelf.ui.components.AddComicCard
import com.yusencx.mangashelf.ui.components.ComicCard
import com.yusencx.mangashelf.ui.components.ContinueRow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect

private enum class SortMode { TITLE, UPDATED, PROGRESS }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    state: UiState,
    viewModel: MainViewModel,
    onOpenSettings: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val snackbarHostState = remember { SnackbarHostState() }

    var query by remember { mutableStateOf("") }
    var sort by remember { mutableStateOf(SortMode.TITLE) }
    var searchOpen by remember { mutableStateOf(false) }
    var addMenuOpen by remember { mutableStateOf(false) }
    var sortMenuOpen by remember { mutableStateOf(false) }
    val gridState = rememberLazyGridState(
        initialFirstVisibleItemIndex = viewModel.libraryScrollIndex,
        initialFirstVisibleItemScrollOffset = viewModel.libraryScrollOffset
    )
    var renameTarget by remember { mutableStateOf<LibraryShelf?>(null) }
    var propertiesTarget by remember { mutableStateOf<LibraryShelf?>(null) }
    var removeTarget by remember { mutableStateOf<LibraryShelf?>(null) }

    val shelfPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            viewModel.addShelfTree(uri)
        }
    }
    val singlePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) viewModel.importSingleComics(uri)
    }

    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(notice)
        viewModel.clearNotice()
    }

    val shelves = state.settings.shelves
    val singles = state.settings.singleComics
    val hasLibrary = shelves.isNotEmpty() || singles.isNotEmpty()

    val shelfScans = remember(state.scan) {
        state.scan?.shelves?.associateBy { it.shelf.id } ?: emptyMap()
    }

    val allComics = remember(state.scan) {
        val unique = LinkedHashMap<String, ComicSummary>()
        state.scan?.shelves?.forEach { shelf ->
            shelf.comics.forEach { unique[it.folderUri] = it }
        }
        state.scan?.singles?.forEach { unique[it.folderUri] = it }
        unique.values.toList()
    }

    val selectedShelfScan = (state.selection as? LibrarySelection.Shelf)?.let {
        shelfScans[it.id]
    }

    val currentComics = when (val selection = state.selection) {
        LibrarySelection.All -> allComics
        LibrarySelection.Singles -> state.scan?.singles ?: emptyList()
        is LibrarySelection.Shelf -> shelfScans[selection.id]?.comics ?: emptyList()
    }

    val sectionTitle = when (val selection = state.selection) {
        LibrarySelection.All -> "全部漫画"
        LibrarySelection.Singles -> "单本漫画"
        is LibrarySelection.Shelf -> shelves.firstOrNull { it.id == selection.id }?.name ?: "书架"
    }

    val filteredComics = remember(currentComics, query, sort, state.progress) {
        val needle = query.trim()
        val list = if (needle.isEmpty()) currentComics else currentComics.filter {
            it.title.contains(needle, ignoreCase = true) ||
                it.folderUri.contains(needle, ignoreCase = true)
        }
        when (sort) {
            SortMode.UPDATED -> list.sortedByDescending { it.updatedAt }
            SortMode.PROGRESS -> list.sortedWith { a, b ->
                val aTime = state.progress[a.folderUri]?.updatedAt ?: 0L
                val bTime = state.progress[b.folderUri]?.updatedAt ?: 0L
                if (aTime != bTime) bTime.compareTo(aTime)
                else naturalCompare(a.title, b.title)
            }
            SortMode.TITLE -> list.sortedWith { a, b -> naturalCompare(a.title, b.title) }
        }
    }

    val continueItem = remember(currentComics, state.progress) {
        var best: Pair<ComicSummary, com.yusencx.mangashelf.data.ReadingProgress>? = null
        for (comic in currentComics) {
            val progress = state.progress[comic.folderUri] ?: continue
            if (best == null || progress.updatedAt > best.second.updatedAt) {
                best = comic to progress
            }
        }
        best
    }

    val pageSize = state.settings.comicsPerPage.coerceAtLeast(1)
    val listPageCount = maxOf(
        1,
        (filteredComics.size + pageSize - 1) / pageSize
    )
    val currentPage = state.libraryPage.coerceIn(1, listPageCount)
    val pagedComics = remember(filteredComics, currentPage, pageSize) {
        filteredComics
            .drop((currentPage - 1) * pageSize)
            .take(pageSize)
    }

    // 只预载视口附近的封面：整页一起排队会占满解码队列，反而让屏幕上的封面先黑着
    val coverContext = LocalContext.current
    LaunchedEffect(pagedComics, gridState) {
        val loader = SingletonImageLoader.get(coverContext)
        val requested = mutableSetOf<String>()
        snapshotFlow {
            gridState.layoutInfo.visibleItemsInfo.mapNotNull { it.key as? String }
        }.collect { visibleKeys ->
            if (pagedComics.isEmpty() || visibleKeys.isEmpty()) return@collect
            val indices = visibleKeys
                .mapNotNull { key -> pagedComics.indexOfFirst { it.folderUri == key } }
                .filter { it >= 0 }
            if (indices.isEmpty()) return@collect
            val from = (indices.min() - 2).coerceAtLeast(0)
            val to = (indices.max() + 6).coerceAtMost(pagedComics.lastIndex)
            for (index in from..to) {
                val comic = pagedComics[index]
                if (comic.coverUri.isBlank() || !requested.add(comic.coverUri)) continue
                loader.enqueue(
                    ImageRequest.Builder(coverContext)
                        .data(comic.coverUri)
                        .size(480, 640)
                        .build()
                )
            }
        }
    }

    // 切换标签、搜索、排序或每页本数时才回到第 1 页；从阅读器返回时不重置
    var selectionKey by remember { mutableStateOf<List<Any?>?>(null) }
    LaunchedEffect(state.selection, query, sort, pageSize) {
        val key = listOf(state.selection, query, sort, pageSize)
        if (selectionKey != null && selectionKey != key) {
            viewModel.setLibraryPage(1)
        }
        selectionKey = key
    }
    // 页码或每页本数变化时回到顶部；从阅读器返回时沿用之前的滚动位置
    var scrollResetKey by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    LaunchedEffect(currentPage, pageSize) {
        val key = currentPage to pageSize
        if (scrollResetKey != null && scrollResetKey != key) {
            gridState.scrollToItem(0)
            viewModel.setLibraryScroll(0, 0)
        }
        scrollResetKey = key
    }
    LaunchedEffect(gridState) {
        snapshotFlow {
            gridState.firstVisibleItemIndex to gridState.firstVisibleItemScrollOffset
        }.collect { (index, offset) ->
            viewModel.setLibraryScroll(index, offset)
        }
    }

    fun select(selection: LibrarySelection) {
        viewModel.select(selection)
        query = ""
        searchOpen = false
        scope.launch { drawerState.close() }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            LibraryDrawer(
                shelves = shelves,
                singlesCount = state.scan?.singles?.size,
                allCount = if (state.scan != null) allComics.size else null,
                shelfScans = shelfScans,
                selection = state.selection,
                onSelect = ::select,
                onAddShelf = { shelfPicker.launch(null) },
                onAddSingle = { singlePicker.launch(null) },
                onRename = { renameTarget = it },
                onProperties = { propertiesTarget = it },
                onRemove = { removeTarget = it },
                onOpenSettings = {
                    scope.launch { drawerState.close() }
                    onOpenSettings()
                }
            )
        }
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background
                    ),
                    navigationIcon = {
                        IconButton(onClick = { scope.launch { drawerState.open() } }) {
                            Icon(Icons.Outlined.Menu, contentDescription = "打开书架列表")
                        }
                    },
                    title = {
                        if (searchOpen) {
                            SearchField(
                                query = query,
                                onQueryChange = { query = it },
                                onClose = {
                                    searchOpen = false
                                    query = ""
                                }
                            )
                        } else {
                            Column {
                                Text(
                                    text = sectionTitle,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = buildString {
                                        if (state.scan != null) {
                                            append("${formatCount(currentComics.size)} 本 · ")
                                            append(
                                                formatCount(currentComics.sumOf { it.pageCount })
                                            )
                                            append(" 页")
                                        } else {
                                            append("正在读取漫画库")
                                        }
                                        if (state.scanning && state.scan != null) append(" · 扫描中")
                                    },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    },
                    actions = {
                        IconButton(onClick = { searchOpen = !searchOpen }) {
                            Icon(Icons.Outlined.Search, contentDescription = "搜索")
                        }
                        Box {
                            IconButton(onClick = { sortMenuOpen = true }) {
                                Icon(Icons.Outlined.Sort, contentDescription = "排序")
                            }
                            DropdownMenu(
                                expanded = sortMenuOpen,
                                onDismissRequest = { sortMenuOpen = false }
                            ) {
                                SortItem("按名称", sort == SortMode.TITLE) {
                                    sort = SortMode.TITLE
                                    sortMenuOpen = false
                                }
                                SortItem("按更新时间", sort == SortMode.UPDATED) {
                                    sort = SortMode.UPDATED
                                    sortMenuOpen = false
                                }
                                SortItem("按最近阅读", sort == SortMode.PROGRESS) {
                                    sort = SortMode.PROGRESS
                                    sortMenuOpen = false
                                }
                            }
                        }
                        IconButton(
                            onClick = { viewModel.rescan(force = true) },
                            enabled = hasLibrary && !state.scanning
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "重新扫描")
                        }
                    }
                )
            },
            floatingActionButton = {
                Box {
                    FloatingActionButton(onClick = { addMenuOpen = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = "添加")
                    }
                    DropdownMenu(
                        expanded = addMenuOpen,
                        onDismissRequest = { addMenuOpen = false }
                    ) {
                        DropdownMenuItem(
                            text = { Text("添加书架") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Folder, contentDescription = null)
                            },
                            onClick = {
                                addMenuOpen = false
                                shelfPicker.launch(null)
                            }
                        )
                        DropdownMenuItem(
                            text = { Text("添加单本漫画") },
                            leadingIcon = {
                                Icon(Icons.Outlined.Image, contentDescription = null)
                            },
                            onClick = {
                                addMenuOpen = false
                                singlePicker.launch(null)
                            }
                        )
                    }
                }
            }
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
            ) {
                when {
                    !state.ready -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            strokeWidth = 2.dp
                        )
                    }

                    !hasLibrary -> {
                        WelcomePanel(
                            onAddShelf = { shelfPicker.launch(null) },
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    selectedShelfScan?.unavailable == true -> {
                        EmptyState(
                            icon = Icons.Outlined.Warning,
                            title = "书架不可用",
                            description = "根文件夹不存在或访问权限已失效，请重新选择文件夹。",
                            primary = "重新扫描" to { viewModel.rescan(force = true) },
                            modifier = Modifier.align(Alignment.Center)
                        )
                    }

                    state.scan == null && state.scanning -> {
                        CircularProgressIndicator(
                            modifier = Modifier.align(Alignment.Center),
                            strokeWidth = 2.dp
                        )
                    }

                    else -> {
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(112.dp),
                            state = gridState,
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 8.dp,
                                bottom = 96.dp
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            if (continueItem != null) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    ContinueRow(
                                        comic = continueItem.first,
                                        progress = continueItem.second,
                                        onClick = {
                                            val queue = if (
                                                filteredComics.any {
                                                    it.folderUri == continueItem.first.folderUri
                                                }
                                            ) {
                                                filteredComics
                                            } else {
                                                currentComics
                                            }
                                            viewModel.openComic(continueItem.first, queue)
                                        }
                                    )
                                }
                            }

                            item(span = { GridItemSpan(maxLineSpan) }) {
                                Column(modifier = Modifier.padding(top = 4.dp)) {
                                    Text(
                                        text = sectionTitle,
                                        fontSize = 18.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = buildString {
                                            append("${formatCount(currentComics.size)} 本 · ")
                                            append(
                                                formatCount(currentComics.sumOf { it.pageCount })
                                            )
                                            append(" 页")
                                            if (state.scanning) append(" · 扫描中")
                                            if (state.scan?.unavailableSingles?.isNotEmpty() == true &&
                                                state.selection == LibrarySelection.Singles
                                            ) {
                                                append(
                                                    " · ${state.scan?.unavailableSingles?.size ?: 0} 个路径不可用"
                                                )
                                            }
                                        },
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (listPageCount > 1) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    PaginationBar(
                                        page = currentPage,
                                        totalPages = listPageCount,
                                        onChange = { next ->
                                            viewModel.setLibraryPage(
                                                next.coerceIn(1, listPageCount)
                                            )
                                        }
                                    )
                                }
                            }

                            if (state.selection == LibrarySelection.Singles && currentPage == 1) {
                                item {
                                    AddComicCard(
                                        busy = state.importing,
                                        onClick = { singlePicker.launch(null) }
                                    )
                                }
                            }

                            items(pagedComics, key = { it.folderUri }) { comic ->
                                ComicCard(
                                    comic = comic,
                                    progress = state.progress[comic.folderUri],
                                    opening = state.openingUri == comic.folderUri,
                                    showRemove = state.selection == LibrarySelection.Singles,
                                    onClick = { viewModel.openComic(comic, filteredComics) },
                                    onRemove = {
                                        viewModel.removeSingleComic(comic)
                                    }
                                )
                            }

                            if (listPageCount > 1) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    PaginationBar(
                                        page = currentPage,
                                        totalPages = listPageCount,
                                        onChange = { next ->
                                            viewModel.setLibraryPage(
                                                next.coerceIn(1, listPageCount)
                                            )
                                        }
                                    )
                                }
                            }

                            if (filteredComics.isEmpty()) {
                                item(span = { GridItemSpan(maxLineSpan) }) {
                                    if (query.isNotBlank()) {
                                        EmptyState(
                                            icon = Icons.Outlined.Search,
                                            title = "没有匹配结果",
                                            description = "没有找到包含“$query”的漫画。",
                                            primary = "清除搜索" to {
                                                query = ""
                                                searchOpen = false
                                            }
                                        )
                                    } else {
                                        EmptyState(
                                            icon = Icons.Outlined.Folder,
                                            title = "没有找到漫画",
                                            description = "书架根目录下需要有包含图片的文件夹，支持多层嵌套。",
                                            primary = "重新扫描" to { viewModel.rescan() }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    renameTarget?.let { shelf ->
        RenameShelfDialog(
            shelf = shelf,
            onClose = { renameTarget = null },
            onSave = {
                viewModel.renameShelf(shelf, it)
                renameTarget = null
            }
        )
    }

    propertiesTarget?.let { shelf ->
        ShelfPropertiesDialog(
            shelf = shelf,
            entry = shelfScans[shelf.id],
            onClose = { propertiesTarget = null }
        )
    }

    removeTarget?.let { shelf ->
        AlertDialog(
            onDismissRequest = { removeTarget = null },
            title = { Text("移除书架") },
            text = { Text("从应用中移除“${shelf.name}”？不会删除源文件夹中的任何文件。") },
            confirmButton = {
                Button(onClick = {
                    viewModel.removeShelf(shelf)
                    removeTarget = null
                }) {
                    Text("移除")
                }
            },
            dismissButton = {
                TextButton(onClick = { removeTarget = null }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun PaginationBar(
    page: Int,
    totalPages: Int,
    onChange: (Int) -> Unit
) {
    var showJump by remember { mutableStateOf(false) }
    // 当前页之前固定 2 个，之后固定 5 个；靠近首尾时把空位让给另一侧
    val beforeCount = 2
    val afterCount = 5
    val windowSize = beforeCount + afterCount + 1
    val start = when {
        page <= beforeCount + 1 -> 1
        page >= totalPages - afterCount -> maxOf(1, totalPages - windowSize + 1)
        else -> page - beforeCount
    }
    val end = minOf(totalPages, start + windowSize - 1)
    val pageButtons = (start..end).toList()
    val showFirst = start > 1
    val showLast = end < totalPages

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(bottom = 2.dp)
        ) {
            if (showFirst) {
                PageNumberButton(1, false, onChange)
            }
            if (start > 2) {
                Text(
                    text = "…",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            pageButtons.forEach { value ->
                PageNumberButton(value, value == page, onChange)
            }
            if (end < totalPages - 1) {
                Text(
                    text = "…",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (showLast) {
                PageNumberButton(totalPages, false, onChange)
            }
        }

        Row(
            verticalAlignment = Alignment.CenterVertically
        ) {
            TextButton(
                onClick = { onChange(page - 1) },
                enabled = page > 1
            ) {
                Text("上一页")
            }
            Text(
                text = "第 $page / $totalPages 页",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .clickable { showJump = true }
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            )
            TextButton(
                onClick = { onChange(page + 1) },
                enabled = page < totalPages
            ) {
                Text("下一页")
            }
        }
    }

    if (showJump) {
        var draft by remember(page, showJump) { mutableStateOf(page.toString()) }
        AlertDialog(
            onDismissRequest = { showJump = false },
            title = { Text("跳转到页码") },
            text = {
                OutlinedTextField(
                    value = draft,
                    onValueChange = { value ->
                        draft = value.filter { it.isDigit() }.take(5)
                    },
                    singleLine = true,
                    label = { Text("页码（1–$totalPages）") },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val target = draft.toIntOrNull()
                    if (target != null) {
                        onChange(target.coerceIn(1, totalPages))
                    }
                    showJump = false
                }) {
                    Text("跳转")
                }
            },
            dismissButton = {
                TextButton(onClick = { showJump = false }) { Text("取消") }
            }
        )
    }
}

@Composable
private fun PageNumberButton(page: Int, active: Boolean, onChange: (Int) -> Unit) {
    val background = if (active) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val foreground = if (active) {
        MaterialTheme.colorScheme.onPrimary
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(background)
            .clickable { onChange(page) },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "$page",
            fontSize = 11.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
            color = foreground
        )
    }
}

@Composable
private fun LibraryDrawer(
    shelves: List<LibraryShelf>,
    singlesCount: Int?,
    allCount: Int?,
    shelfScans: Map<String, ShelfScan>,
    selection: LibrarySelection,
    onSelect: (LibrarySelection) -> Unit,
    onAddShelf: () -> Unit,
    onAddSingle: () -> Unit,
    onRename: (LibraryShelf) -> Unit,
    onProperties: (LibraryShelf) -> Unit,
    onRemove: (LibraryShelf) -> Unit,
    onOpenSettings: () -> Unit
) {
    ModalDrawerSheet(
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        modifier = Modifier.width(300.dp)
    ) {
        Column(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Outlined.MenuBook,
                    contentDescription = null,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text("漫画书架", fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            }

            DrawerItem(
                icon = Icons.Outlined.GridView,
                label = "全部",
                count = allCount,
                selected = selection == LibrarySelection.All,
                onClick = { onSelect(LibrarySelection.All) }
            )

            DrawerSection(title = "书架", onAdd = onAddShelf)
            for (shelf in shelves) {
                val entry = shelfScans[shelf.id]
                var menuOpen by remember(shelf.id) { mutableStateOf(false) }
                Box {
                    DrawerItem(
                        icon = Icons.Outlined.MenuBook,
                        label = shelf.name,
                        count = entry?.comics?.size,
                        selected = selection is LibrarySelection.Shelf &&
                            selection.id == shelf.id,
                        unavailable = entry?.unavailable == true,
                        onClick = { onSelect(LibrarySelection.Shelf(shelf.id)) },
                        trailing = {
                            IconButton(
                                onClick = { menuOpen = true },
                                modifier = Modifier.size(28.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.MoreVert,
                                    contentDescription = "书架菜单",
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = menuOpen,
                                onDismissRequest = { menuOpen = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("重命名") },
                                    onClick = {
                                        menuOpen = false
                                        onRename(shelf)
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("属性") },
                                    onClick = {
                                        menuOpen = false
                                        onProperties(shelf)
                                    }
                                )
                                HorizontalDivider()
                                DropdownMenuItem(
                                    text = { Text("移除书架", color = MaterialTheme.colorScheme.error) },
                                    onClick = {
                                        menuOpen = false
                                        onRemove(shelf)
                                    }
                                )
                            }
                        }
                    )
                }
            }
            if (shelves.isEmpty()) {
                Text(
                    text = "未添加书架",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                )
            }

            DrawerSection(title = "单独添加", onAdd = onAddSingle)
            DrawerItem(
                icon = Icons.Outlined.Image,
                label = "单本漫画",
                count = singlesCount,
                selected = selection == LibrarySelection.Singles,
                onClick = { onSelect(LibrarySelection.Singles) }
            )

            Spacer(Modifier.weight(1f))
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.4f))
            Spacer(Modifier.height(8.dp))
            DrawerItem(
                icon = Icons.Outlined.Settings,
                label = "设置",
                count = null,
                selected = false,
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun DrawerSection(title: String, onAdd: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 4.dp, top = 14.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        IconButton(onClick = onAdd, modifier = Modifier.size(26.dp)) {
            Icon(
                Icons.Outlined.Add,
                contentDescription = "添加$title",
                modifier = Modifier.size(15.dp)
            )
        }
    }
}

@Composable
private fun DrawerItem(
    icon: ImageVector,
    label: String,
    count: Int?,
    selected: Boolean,
    onClick: () -> Unit,
    unavailable: Boolean = false,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .background(
                if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                RoundedCornerShape(8.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = if (selected) MaterialTheme.colorScheme.onBackground
            else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = label,
            fontSize = 14.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (unavailable) {
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .background(MaterialTheme.colorScheme.error, RoundedCornerShape(3.dp))
            )
            Spacer(Modifier.width(6.dp))
        }
        if (count != null) {
            Text(
                text = if (count < 0) "—" else formatCount(count),
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(4.dp))
            trailing()
        }
    }
}

@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit
) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = RoundedCornerShape(8.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(40.dp)
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                Icons.Outlined.Search,
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.width(8.dp))
            BasicTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 14.sp
                ),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = onClose, modifier = Modifier.size(26.dp)) {
                Icon(
                    Icons.Outlined.Close,
                    contentDescription = "关闭搜索",
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun SortItem(label: String, active: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Text(
                text = label,
                color = if (active) MaterialTheme.colorScheme.onBackground
                else MaterialTheme.colorScheme.onSurfaceVariant
            )
        },
        onClick = onClick
    )
}

@Composable
private fun WelcomePanel(onAddShelf: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Outlined.Folder,
            contentDescription = null,
            modifier = Modifier.size(40.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        Text("未添加书架", fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(8.dp))
        Text(
            text = "添加一个书架文件夹，应用会递归扫描其中的子文件夹作为漫画。",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(18.dp))
        Button(onClick = onAddShelf) {
            Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text("添加书架")
        }
    }
}

@Composable
private fun EmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    primary: Pair<String, () -> Unit>? = null,
    secondary: Pair<String, () -> Unit>? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(32.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Text(title, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            text = description,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(14.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            primary?.let {
                Button(onClick = it.second) { Text(it.first) }
            }
            secondary?.let {
                TextButton(onClick = it.second) { Text(it.first) }
            }
        }
    }
}

@Composable
private fun RenameShelfDialog(
    shelf: LibraryShelf,
    onClose: () -> Unit,
    onSave: (String) -> Unit
) {
    var name by remember(shelf.id) { mutableStateOf(shelf.name) }

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("重命名书架") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("书架名称") }
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "只修改显示名称，不会改变源文件夹。",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name) },
                enabled = name.isNotBlank()
            ) { Text("保存") }
        },
        dismissButton = {
            TextButton(onClick = onClose) { Text("取消") }
        }
    )
}

@Composable
private fun ShelfPropertiesDialog(
    shelf: LibraryShelf,
    entry: ShelfScan?,
    onClose: () -> Unit
) {
    val comics = entry?.comics ?: emptyList()
    val available = entry != null && !entry.unavailable
    val status = when {
        entry == null -> "未扫描"
        entry.unavailable -> "源文件夹不可用"
        else -> "正常"
    }
    val pageCount = comics.sumOf { it.pageCount }
    val totalBytes = comics.sumOf { it.totalBytes }
    val lastUpdated = comics.maxOfOrNull { it.updatedAt } ?: 0L

    val rows = listOf(
        "书架名称" to shelf.name,
        "源文件夹" to shelf.rootUri,
        "状态" to status,
        "漫画数量" to if (available) "${formatCount(comics.size)} 本" else "—",
        "图片文件" to if (available) "${formatCount(pageCount)} 个" else "—",
        "总大小" to if (available) formatBytes(totalBytes) else "—",
        "最近更新" to if (available) formatDate(lastUpdated) else "—"
    )

    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("书架属性") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((label, value) in rows) {
                    Column {
                        Text(
                            text = label,
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(text = value, fontSize = 13.sp)
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onClose) { Text("关闭") }
        }
    )
}

