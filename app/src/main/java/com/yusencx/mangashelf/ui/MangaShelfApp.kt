package com.yusencx.mangashelf.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yusencx.mangashelf.ui.theme.MangaShelfTheme

@Composable
fun MangaShelfApp(viewModel: MainViewModel = viewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var settingsOpen by remember { mutableStateOf(false) }

    MangaShelfTheme {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            val reader = state.reader
            if (reader != null) {
                val readerIndex = state.readerQueue.indexOfFirst {
                    it.folderUri == reader.summary.folderUri
                }
                val hasNext = readerIndex >= 0 &&
                    readerIndex < state.readerQueue.size - 1
                val hasPrevious = readerIndex > 0
                val nextComic = state.readerQueue.getOrNull(readerIndex + 1)
                val previousComic = state.readerQueue.getOrNull(readerIndex - 1)
                key(reader.summary.folderUri) {
                    ReaderScreen(
                        detail = reader,
                        settings = state.settings,
                        initialProgress = state.readerInitialProgress,
                        hasNext = hasNext,
                        hasPrevious = hasPrevious,
                        nextComicCoverUri = nextComic?.coverUri,
                        nextComicTitle = nextComic?.title,
                        previousComicLastPageUri = previousComic?.lastPageUri,
                        previousComicTitle = previousComic?.title,
                        nextLoading = state.readerSwitching,
                        onClose = { viewModel.closeReader(it) },
                        onProgress = { folderUri, progress ->
                            viewModel.saveProgress(folderUri, progress)
                        },
                        onZoomChange = { paged, scroll ->
                            viewModel.saveZoom(paged, scroll)
                        },
                        onSettingsChange = { next -> viewModel.updateSettings(next) },
                        onNext = { progress -> viewModel.openNextComic(progress) },
                        onPrevious = { progress -> viewModel.openPreviousComic(progress) },
                        onPreviousAtEnd = { progress ->
                            viewModel.openPreviousComic(progress, startAtLastPage = true)
                        }
                    )
                }
            } else {
                LibraryScreen(
                    state = state,
                    viewModel = viewModel,
                    onOpenSettings = { settingsOpen = true }
                )
            }

            if (settingsOpen) {
                SettingsDialog(
                    settings = state.settings,
                    onClose = { settingsOpen = false },
                    onApply = {
                        viewModel.updateSettings(it)
                        settingsOpen = false
                    },
                    onResetProgress = {
                        viewModel.resetProgress()
                    }
                )
            }
        }
    }
}
