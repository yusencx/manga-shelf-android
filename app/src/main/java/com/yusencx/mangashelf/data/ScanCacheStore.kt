package com.yusencx.mangashelf.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class ScanCache(
    val version: Int = 3,
    val libraryKey: String,
    val scannedAt: Long,
    val scan: ScanResult,
    val comics: Map<String, CachedComicDetail>
)

class ScanCacheStore(context: Context) {
    private val file = File(context.filesDir, "scan-cache.json")

    fun libraryKey(settings: Settings): String {
        val shelves = JSONArray()
        settings.shelves.forEach { shelves.put(it.rootUri) }
        val singles = JSONArray()
        settings.singleComics.forEach { singles.put(it) }
        return JSONObject()
            .put("shelves", shelves)
            .put("singles", singles)
            .toString()
    }

    suspend fun read(key: String): ScanCache? = withContext(Dispatchers.IO) {
        if (!file.exists()) return@withContext null
        runCatching {
            val json = JSONObject(file.readText())
            if (json.optInt("version", 0) != 3) return@runCatching null
            if (json.optString("libraryKey") != key) return@runCatching null
            val scanJson = json.optJSONObject("scan") ?: return@runCatching null
            val comicsJson = json.optJSONObject("comics") ?: return@runCatching null

            val comics = buildMap {
                val keys = comicsJson.keys()
                while (keys.hasNext()) {
                    val folderUri = keys.next()
                    val item = comicsJson.optJSONObject(folderUri) ?: continue
                    val detailJson = item.optJSONObject("detail") ?: continue
                    val detail = parseDetail(detailJson) ?: continue
                    put(
                        folderUri,
                        CachedComicDetail(
                            dirModified = item.optLong("dirModified", 0L),
                            detail = detail
                        )
                    )
                }
            }

            ScanCache(
                version = 3,
                libraryKey = key,
                scannedAt = json.optLong("scannedAt", 0L),
                scan = parseScan(scanJson),
                comics = comics
            )
        }.getOrNull()
    }

    suspend fun write(cache: ScanCache) = withContext(Dispatchers.IO) {
        runCatching {
            file.parentFile?.mkdirs()
            val json = JSONObject()
                .put("version", 3)
                .put("libraryKey", cache.libraryKey)
                .put("scannedAt", cache.scannedAt)
                .put("scan", scanToJson(cache.scan))
                .put("comics", comicsToJson(cache.comics))
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(json.toString())
            if (!tmp.renameTo(file)) {
                file.delete()
                tmp.renameTo(file)
            }
        }.onFailure {
            android.util.Log.w("MangaShelf", "写入扫描缓存失败", it)
        }
    }

    private fun parseScan(json: JSONObject): ScanResult {
        val shelves = mutableListOf<ShelfScan>()
        val shelfArray = json.optJSONArray("shelves") ?: JSONArray()
        for (index in 0 until shelfArray.length()) {
            val item = shelfArray.optJSONObject(index) ?: continue
            val shelfJson = item.optJSONObject("shelf") ?: continue
            val shelf = LibraryShelf(
                id = shelfJson.optString("id"),
                name = shelfJson.optString("name"),
                rootUri = shelfJson.optString("rootUri")
            )
            if (shelf.rootUri.isBlank()) continue
            shelves += ShelfScan(
                shelf = shelf,
                comics = parseComicArray(item.optJSONArray("comics")),
                unavailable = item.optBoolean("unavailable", false)
            )
        }

        val unavailable = mutableListOf<String>()
        val unavailableArray = json.optJSONArray("unavailableSingles") ?: JSONArray()
        for (index in 0 until unavailableArray.length()) {
            unavailable += unavailableArray.optString(index)
        }

        return ScanResult(
            shelves = shelves,
            singles = parseComicArray(json.optJSONArray("singles")),
            unavailableSingles = unavailable,
            scannedAt = json.optLong("scannedAt", 0L),
            skippedFolders = json.optInt("skippedFolders", 0),
            failedFolders = json.optInt("failedFolders", 0)
        )
    }

    private fun parseComicArray(array: JSONArray?): List<ComicSummary> {
        if (array == null) return emptyList()
        val comics = mutableListOf<ComicSummary>()
        for (index in 0 until array.length()) {
            val item = array.optJSONObject(index) ?: continue
            val summary = parseSummary(item) ?: continue
            comics += summary
        }
        return comics
    }

    private fun parseSummary(json: JSONObject): ComicSummary? {
        val folderUri = json.optString("folderUri")
        if (folderUri.isBlank()) return null
        return ComicSummary(
            folderUri = folderUri,
            title = json.optString("title"),
            coverUri = json.optString("coverUri"),
            lastPageUri = json.optString("lastPageUri").ifBlank {
                json.optString("coverUri")
            },
            pageCount = json.optInt("pageCount", 0),
            updatedAt = json.optLong("updatedAt", 0L),
            totalBytes = json.optLong("totalBytes", 0L)
        )
    }

    private fun parseDetail(json: JSONObject): ComicDetail? {
        val summary = parseSummary(json.optJSONObject("summary") ?: return null) ?: return null
        val pages = mutableListOf<ComicPage>()
        val pageArray = json.optJSONArray("pages") ?: JSONArray()
        for (index in 0 until pageArray.length()) {
            val page = pageArray.optJSONObject(index) ?: continue
            val uri = page.optString("uri")
            if (uri.isBlank()) continue
            pages += ComicPage(
                uri = uri,
                name = page.optString("name"),
                size = page.optLong("size", 0L),
                modifiedAt = page.optLong("modifiedAt", 0L)
            )
        }
        return ComicDetail(summary, pages)
    }

    private fun scanToJson(scan: ScanResult): JSONObject {
        val shelves = JSONArray()
        scan.shelves.forEach { entry ->
            shelves.put(
                JSONObject()
                    .put(
                        "shelf",
                        JSONObject()
                            .put("id", entry.shelf.id)
                            .put("name", entry.shelf.name)
                            .put("rootUri", entry.shelf.rootUri)
                    )
                    .put("comics", comicsToJsonArray(entry.comics))
                    .put("unavailable", entry.unavailable)
            )
        }

        val unavailable = JSONArray()
        scan.unavailableSingles.forEach { unavailable.put(it) }

        return JSONObject()
            .put("shelves", shelves)
            .put("singles", comicsToJsonArray(scan.singles))
            .put("unavailableSingles", unavailable)
            .put("scannedAt", scan.scannedAt)
            .put("skippedFolders", scan.skippedFolders)
            .put("failedFolders", scan.failedFolders)
    }

    private fun comicsToJsonArray(comics: List<ComicSummary>): JSONArray {
        val array = JSONArray()
        comics.forEach { array.put(summaryToJson(it)) }
        return array
    }

    private fun summaryToJson(summary: ComicSummary): JSONObject {
        return JSONObject()
            .put("folderUri", summary.folderUri)
            .put("title", summary.title)
            .put("coverUri", summary.coverUri)
            .put("lastPageUri", summary.lastPageUri)
            .put("pageCount", summary.pageCount)
            .put("updatedAt", summary.updatedAt)
            .put("totalBytes", summary.totalBytes)
    }

    private fun comicsToJson(comics: Map<String, CachedComicDetail>): JSONObject {
        val json = JSONObject()
        comics.forEach { (key, cached) ->
            val pages = JSONArray()
            cached.detail.pages.forEach { page ->
                pages.put(
                    JSONObject()
                        .put("uri", page.uri)
                        .put("name", page.name)
                        .put("size", page.size)
                        .put("modifiedAt", page.modifiedAt)
                )
            }
            json.put(
                key,
                JSONObject()
                    .put("dirModified", cached.dirModified)
                    .put(
                        "detail",
                        JSONObject()
                            .put("summary", summaryToJson(cached.detail.summary))
                            .put("pages", pages)
                    )
            )
        }
        return json
    }
}
