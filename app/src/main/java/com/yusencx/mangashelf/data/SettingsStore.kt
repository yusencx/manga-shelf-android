package com.yusencx.mangashelf.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * 设置和阅读进度以 JSON 字符串存放于 SharedPreferences。
 * 与桌面版 settings.json / progress.json 的字段语义保持一致。
 */
class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val lock = Any()

    fun loadSettings(): Settings {
        synchronized(lock) {
            val raw = prefs.getString(KEY_SETTINGS, null) ?: return Settings()
            return runCatching { parseSettings(JSONObject(raw)) }.getOrDefault(Settings())
        }
    }

    fun saveSettings(settings: Settings) {
        synchronized(lock) {
            prefs.edit().putString(KEY_SETTINGS, toJson(settings).toString()).apply()
        }
    }

    fun loadProgress(): Map<String, ReadingProgress> {
        synchronized(lock) {
            val raw = prefs.getString(KEY_PROGRESS, null) ?: return emptyMap()
            return runCatching {
                val json = JSONObject(raw)
                buildMap {
                    for (key in json.keys()) {
                        val item = json.optJSONObject(key) ?: continue
                        put(
                            key,
                            ReadingProgress(
                                page = item.optInt("page", 0),
                                total = item.optInt("total", 0),
                                ratio = item.optDouble("ratio", 0.0).toFloat(),
                                updatedAt = item.optLong("updatedAt", 0L)
                            )
                        )
                    }
                }
            }.getOrDefault(emptyMap())
        }
    }

    fun saveProgress(folderUri: String, progress: ReadingProgress) {
        synchronized(lock) {
            val current = runCatching {
                JSONObject(prefs.getString(KEY_PROGRESS, null) ?: "{}")
            }.getOrDefault(JSONObject())
            current.put(
                folderUri,
                JSONObject()
                    .put("page", progress.page)
                    .put("total", progress.total)
                    .put("ratio", progress.ratio.toDouble())
                    .put("updatedAt", progress.updatedAt)
            )
            prefs.edit().putString(KEY_PROGRESS, current.toString()).apply()
        }
    }

    fun clearProgress() {
        synchronized(lock) {
            prefs.edit().remove(KEY_PROGRESS).apply()
        }
    }

    private fun parseSettings(json: JSONObject): Settings {
        val shelves = mutableListOf<LibraryShelf>()
        val shelfArray = json.optJSONArray("shelves") ?: JSONArray()
        for (index in 0 until shelfArray.length()) {
            val item = shelfArray.optJSONObject(index) ?: continue
            val rootUri = item.optString("rootUri").ifBlank { continue }
            val name = item.optString("name").ifBlank { "书架" }
            shelves += LibraryShelf(id = rootUri, name = name, rootUri = rootUri)
        }

        val singles = mutableListOf<String>()
        val singleArray = json.optJSONArray("singleComics") ?: JSONArray()
        for (index in 0 until singleArray.length()) {
            val uri = singleArray.optString(index).ifBlank { continue }
            if (!singles.contains(uri)) singles += uri
        }

        return Settings(
            shelves = shelves,
            singleComics = singles,
            defaultMode = enumOrDefault(json.optString("defaultMode"), ReadingMode.PAGED),
            direction = enumOrDefault(json.optString("direction"), ReadingDirection.LTR),
            fitMode = enumOrDefault(json.optString("fitMode"), FitMode.CONTAIN),
            pagedLayout = enumOrDefault(json.optString("pagedLayout"), PagedLayout.MATTE),
            preloadMode = enumOrDefault(json.optString("preloadMode"), PreloadMode.AUTO),
            preloadCount = json.optInt("preloadCount", 12).coerceIn(1, 200),
            memoryBudgetMB = json.optInt("memoryBudgetMB", 1024).coerceIn(256, 8192),
            chromeGradientOpacity = json.optDouble("chromeGradientOpacity", 1.0)
                .toFloat().coerceIn(0f, 1f),
            pagedZoom = json.optDouble("pagedZoom", 1.0).toFloat().coerceIn(0.25f, 2f),
            scrollZoom = json.optDouble("scrollZoom", 1.0).toFloat().coerceIn(0.25f, 2f),
            scrollFlingSpeed = json.optDouble("scrollFlingSpeed", 1.5)
                .toFloat().coerceIn(0.5f, 3f),
            comicsPerPage = json.optInt("comicsPerPage", 24).coerceIn(6, 120)
        )
    }

    private fun toJson(settings: Settings): JSONObject {
        val shelves = JSONArray()
        for (shelf in settings.shelves) {
            shelves.put(
                JSONObject()
                    .put("id", shelf.id)
                    .put("name", shelf.name)
                    .put("rootUri", shelf.rootUri)
            )
        }
        val singles = JSONArray()
        for (uri in settings.singleComics) singles.put(uri)

        return JSONObject()
            .put("shelves", shelves)
            .put("singleComics", singles)
            .put("defaultMode", settings.defaultMode.name)
            .put("direction", settings.direction.name)
            .put("fitMode", settings.fitMode.name)
            .put("pagedLayout", settings.pagedLayout.name)
            .put("preloadMode", settings.preloadMode.name)
            .put("preloadCount", settings.preloadCount)
            .put("memoryBudgetMB", settings.memoryBudgetMB)
            .put("chromeGradientOpacity", settings.chromeGradientOpacity.toDouble())
            .put("pagedZoom", settings.pagedZoom.toDouble())
            .put("scrollZoom", settings.scrollZoom.toDouble())
            .put("scrollFlingSpeed", settings.scrollFlingSpeed.toDouble())
            .put("comicsPerPage", settings.comicsPerPage)
    }

    private inline fun <reified T : Enum<T>> enumOrDefault(value: String, fallback: T): T {
        if (value.isBlank()) return fallback
        return runCatching { enumValueOf<T>(value) }.getOrDefault(fallback)
    }

    private companion object {
        const val PREFS_NAME = "manga_shelf"
        const val KEY_SETTINGS = "settings"
        const val KEY_PROGRESS = "progress"
    }
}
