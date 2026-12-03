package com.tecymisut.lite.data

import com.tecymisut.lite.model.LyricLine
import com.tecymisut.lite.model.LyricsData
import com.tecymisut.lite.model.Track
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap

object LiteLyrics {
    private val cache = ConcurrentHashMap<String, LyricsData>()
    private val LRC_TAG = Regex("\\[(\\d{1,2}):(\\d{2})(?:[.:](\\d{1,3}))?]")

    suspend fun fetchLyrics(track: Track): LyricsData? = withContext(Dispatchers.IO) {
        cache[track.id]?.let { return@withContext it }
        val cleanTitle = track.title.replace(Regex("\\s*[(\\[].*?[)\\]]"), "").trim().ifBlank { track.title }
        val cleanArtist = track.artist.split(",", "&", "feat.", "ft.", "·").firstOrNull()?.trim().orEmpty()
        val q = URLEncoder.encode("$cleanTitle $cleanArtist".trim(), "UTF-8")
        val req = Request.Builder()
            .url("https://lrclib.net/api/search?q=$q")
            .header("User-Agent", "TecymisutLite/1.0")
            .get()
            .build()
        val found = runCatching {
            LiteInnerTube.httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching null
                val arr = JSONArray(resp.body?.string().orEmpty())
                var bestSynced: LyricsData? = null
                var bestPlain: LyricsData? = null
                for (i in 0 until arr.length().coerceAtMost(8)) {
                    val o = arr.optJSONObject(i) ?: continue
                    val syncedStr = o.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
                    if (syncedStr != null) {
                        val lines = parseLrc(syncedStr)
                        if (lines.isNotEmpty()) {
                            bestSynced = LyricsData(synced = true, lines = lines)
                            break
                        }
                    }
                    if (bestPlain == null) {
                        val plainStr = o.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
                        if (plainStr != null) {
                            val lines = plainStr.lines().map { it.trim() }.filter { it.isNotEmpty() }
                                .map { LyricLine(-1L, it) }
                            if (lines.isNotEmpty()) bestPlain = LyricsData(synced = false, lines = lines)
                        }
                    }
                }
                bestSynced ?: bestPlain
            }
        }.getOrNull()
        if (found != null) {
            if (cache.size > 24) cache.clear()
            cache[track.id] = found
        }
        found
    }

    fun parseLrc(lrc: String): List<LyricLine> {
        val out = mutableListOf<LyricLine>()
        for (raw in lrc.lines()) {
            val matches = LRC_TAG.findAll(raw).toList()
            if (matches.isEmpty()) continue
            val text = LRC_TAG.replace(raw, "").trim()
            if (text.isEmpty()) continue
            for (m in matches) {
                val min = m.groupValues[1].toLongOrNull() ?: continue
                val sec = m.groupValues[2].toLongOrNull() ?: continue
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                out.add(LyricLine(min * 60_000L + sec * 1_000L + ms, text))
            }
        }
        return out.sortedBy { it.timeMs }
    }

    fun activeLineIndex(lines: List<LyricLine>, posMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= posMs) active = i else break
        }
        return active
    }
}
