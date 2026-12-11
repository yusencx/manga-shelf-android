package com.yusencx.mangashelf.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LibraryRepository(private val context: Context) {
    val store = SettingsStore(context)
    val scanner = DocumentScanner(context)
    val cacheStore = ScanCacheStore(context)

    fun takePersistablePermission(treeUri: Uri) {
        runCatching {
            context.contentResolver.takePersistableUriPermission(
                treeUri,
                Intent.FLAG_GRANT_READ_URI_PERMISSION
            )
        }
    }

    fun hasPersistedPermission(treeUri: Uri): Boolean {
        return runCatching {
            context.contentResolver.persistedUriPermissions.any {
                it.uri == treeUri && it.isReadPermission
            }
        }.getOrDefault(false)
    }

    fun shelfFromTreeUri(treeUri: Uri): LibraryShelf? {
        val rootUri = treeUri.toString()
        val folder = scanner.toDocumentUri(rootUri) ?: return null
        val name = scanner.folderName(folder)?.trim().orEmpty().ifBlank { "书架" }
        return LibraryShelf(id = rootUri, name = name, rootUri = rootUri)
    }

    suspend fun resolveFolderNode(treeUri: Uri): FolderNode? {
        val uri = scanner.toDocumentUri(treeUri.toString()) ?: return null
        return scanner.folderNode(uri)
    }

    suspend fun listSubfolders(documentUri: String): List<FolderNode> {
        val uri = scanner.toDocumentUri(documentUri) ?: return emptyList()
        return scanner.listSubfolders(uri)
    }

    suspend fun expandShelfRoots(treeUri: Uri): ExpandedShelfRoots {
        val documentUri = scanner.toDocumentUri(treeUri.toString())
            ?: return ExpandedShelfRoots(emptyList(), emptyList())
        return scanner.expandShelfRoots(documentUri)
    }

    fun comicFolderName(folderUri: String): String? {
        val uri = scanner.toDocumentUri(folderUri) ?: return null
        return scanner.folderName(uri)
    }

    suspend fun scan(settings: Settings, force: Boolean = false): ScanOutput {
        val key = cacheStore.libraryKey(settings)
        val cached = cacheStore.read(key)
        val output = scanner.scanLibrary(
            settings = settings,
            previous = cached?.comics ?: emptyMap(),
            force = force
        )
        cacheStore.write(
            ScanCache(
                libraryKey = key,
                scannedAt = output.result.scannedAt,
                scan = output.result,
                comics = output.comics
            )
        )
        return output
    }

    suspend fun loadCachedScan(settings: Settings): ScanResult? {
        val key = cacheStore.libraryKey(settings)
        val cached = cacheStore.read(key) ?: return null
        scanner.seedCache(cached.comics)
        return cached.scan
    }

    suspend fun inspectFolder(treeUri: Uri): List<ComicSummary> {
        val documentUri = scanner.toDocumentUri(treeUri.toString()) ?: return emptyList()
        return scanner.inspectRecursively(documentUri)
    }

    fun getComic(folderUri: String): ComicDetail? {
        val uri = scanner.toDocumentUri(folderUri) ?: return null
        return scanner.getComic(uri)
    }

    suspend fun getComicDetail(folderUri: String): ComicDetail? = withContext(Dispatchers.IO) {
        getComic(folderUri)
    }
}
