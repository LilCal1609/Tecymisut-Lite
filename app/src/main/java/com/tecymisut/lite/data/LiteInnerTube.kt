package com.tecymisut.lite.data

import com.tecymisut.lite.model.HomeSection
import com.tecymisut.lite.model.Track
import com.tecymisut.lite.model.TrackSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedStream(
    val url: String,
    val userAgent: String,
)

/**
 * Trình gọi YouTube Music siêu nhẹ dùng thuần OkHttp (KHÔNG NewPipe / KHÔNG Rhino JS):
 * - Tìm kiếm qua WEB_REMIX (~200ms)
 * - Giải mã luồng phát trực tiếp qua InnerTube ANDROID itag 18 (~200ms, HTTP 200, AAC 44.1kHz stereo)
 * - Tiết kiệm ~30MB RAM & khởi chạy tức thì trên máy 1GB–2GB RAM.
 */
object LiteInnerTube {
    const val ANDROID_UA = "com.google.android.youtube/20.10.38 (Linux; U; Android 14) gzip"
    private const val WEB_UA = "Mozilla/5.0 (Linux; Android 10; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36"
    private val JSON_MEDIA = "application/json; charset=utf-8".toMediaType()
    private const val STREAM_TTL_MS = 20 * 60_000L

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    private data class CachedStream(val stream: ResolvedStream, val atMs: Long)
    private val streamCache = ConcurrentHashMap<String, CachedStream>()

    val DEFAULT_FEED_QUERIES: List<Pair<String, String>> = listOf(
        "Thịnh hành giới trẻ Việt" to "MCK B Ray Obito Wxrdie tlinh HIEUTHUHAI",
        "Underground & New Wave" to "Lil Liem Kiddi Dangrangto Low G Wren Evans",
        "Chill & Ballad Việt" to "Sơn Tùng SOOBIN Vũ Chillies VSTRA Grey D",
    )

    suspend fun fetchHomeSections(): List<HomeSection> = withContext(Dispatchers.IO) {
        DEFAULT_FEED_QUERIES.mapNotNull { (title, query) ->
            val tracks = runCatching { searchSongs(query, limit = 14) }.getOrDefault(emptyList())
            if (tracks.isEmpty()) null else HomeSection(title, tracks)
        }
    }

    suspend fun searchSongs(query: String, limit: Int = 24): List<Track> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val body = JSONObject()
            .put("query", clean)
            .put("params", "EgWKAQIIAWoMEAMQBBAJEAoQBRAV")
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "WEB_REMIX")
                        .put("clientVersion", "1.20250310.01.00")
                        .put("hl", "vi")
                        .put("gl", "VN")
                )
            )
        val root = postJson(
            url = "https://music.youtube.com/youtubei/v1/search?prettyPrint=false",
            body = body,
            headers = mapOf(
                "User-Agent" to WEB_UA,
                "Origin" to "https://music.youtube.com",
                "Referer" to "https://music.youtube.com/",
            ),
        )
        parseTracksFromNode(root).take(limit)
    }

    suspend fun fetchSuggestions(query: String): List<String> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext emptyList()
        runCatching {
            val enc = URLEncoder.encode(clean, "UTF-8")
            val req = Request.Builder()
                .url("https://suggestqueries-clients6.youtube.com/complete/search?client=youtube&ds=yt&hl=vi&q=$enc")
                .header("User-Agent", WEB_UA)
                .get()
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@runCatching emptyList()
                parseSuggestResponse(resp.body?.string().orEmpty())
            }
        }.getOrDefault(emptyList())
    }

    suspend fun resolveStream(videoId: String): ResolvedStream = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        streamCache[videoId]?.let { cached ->
            if (now - cached.atMs < STREAM_TTL_MS) return@withContext cached.stream
        }

        val androidBody = JSONObject()
            .put("videoId", videoId)
            .put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject()
                        .put("clientName", "ANDROID")
                        .put("clientVersion", "20.10.38")
                        .put("androidSdkVersion", 34)
                        .put("hl", "vi")
                        .put("gl", "VN")
                )
            )
            .put("contentCheckOk", true)
            .put("racyCheckOk", true)

        val root = postJson(
            url = "https://www.youtube.com/youtubei/v1/player?prettyPrint=false",
            body = androidBody,
            headers = mapOf(
                "User-Agent" to ANDROID_UA,
                "X-YouTube-Client-Name" to "3",
                "X-YouTube-Client-Version" to "20.10.38",
            ),
        )
        val url = parseProgressiveMp4Url(root)
            ?: throw IOException("Không tìm thấy luồng phát cho bài này")

        val resolved = ResolvedStream(url = url, userAgent = ANDROID_UA)
        if (streamCache.size > 48) streamCache.clear()
        streamCache[videoId] = CachedStream(resolved, now)
        resolved
    }

    fun invalidateStream(videoId: String) {
        streamCache.remove(videoId)
    }

    suspend fun findAutoplayNext(current: Track, recentIds: Set<String>): List<Track> = withContext(Dispatchers.IO) {
        val primaryArtist = current.artist.split(",", "&", "feat.", "ft.", "·", "x")
            .firstOrNull()?.trim().orEmpty()
        val query = if (primaryArtist.isNotBlank()) "$primaryArtist nhạc" else current.title
        runCatching { searchSongs(query, limit = 12) }
            .getOrDefault(emptyList())
            .filter { it.id != current.id && it.id !in recentIds }
            .distinctBy { it.id }
            .take(8)
    }

    private fun postJson(url: String, body: JSONObject, headers: Map<String, String>): JSONObject {
        val rb = Request.Builder().url(url).post(body.toString().toRequestBody(JSON_MEDIA))
        headers.forEach { (k, v) -> rb.header(k, v) }
        httpClient.newCall(rb.build()).execute().use { resp ->
            if (!resp.isSuccessful) throw IOException("HTTP ${resp.code}")
            return JSONObject(resp.body?.string().orEmpty())
        }
    }

    // ---------- Pure parsers (được test trực tiếp ở LiteCoreTest) ----------

    internal fun parseProgressiveMp4Url(root: JSONObject): String? {
        val fmts = root.optJSONObject("streamingData")?.optJSONArray("formats") ?: return null
        var bestUrl: String? = null
        var bestScore = Int.MAX_VALUE
        for (i in 0 until fmts.length()) {
            val f = fmts.optJSONObject(i) ?: continue
            val u = f.optString("url")
            val mime = f.optString("mimeType")
            if (u.isBlank() || !mime.contains("mp4", true)) continue
            val itag = f.optInt("itag", 0)
            val height = f.optInt("height", 720).takeIf { it > 0 } ?: 720
            val score = if (itag == 18) 0 else height
            if (score < bestScore) {
                bestScore = score
                bestUrl = u
            }
        }
        return bestUrl
    }

    internal fun parseSuggestResponse(raw: String): List<String> {
        val start = raw.indexOf('[')
        val end = raw.lastIndexOf(']')
        if (start < 0 || end <= start) return emptyList()
        return runCatching {
            val arr = JSONArray(raw.substring(start, end + 1))
            val items = arr.optJSONArray(1) ?: return@runCatching emptyList()
            buildList {
                for (i in 0 until items.length()) {
                    val inner = items.optJSONArray(i)
                    val s = inner?.optString(0)?.trim().orEmpty()
                    if (s.isNotEmpty()) add(s)
                    if (size >= 7) break
                }
            }
        }.getOrDefault(emptyList())
    }

    internal fun parseTracksFromNode(node: Any?): List<Track> {
        val out = LinkedHashMap<String, Track>()
        collectMusicItems(node, out)
        return out.values.toList()
    }

    private fun collectMusicItems(node: Any?, out: LinkedHashMap<String, Track>) {
        when (node) {
            is JSONObject -> {
                val renderer = node.optJSONObject("musicResponsiveListItemRenderer")
                if (renderer != null) {
                    parseTrackRenderer(renderer)?.let { t -> out.putIfAbsent(t.id, t) }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) {
                    collectMusicItems(node.opt(keys.next()), out)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    collectMusicItems(node.opt(i), out)
                }
            }
        }
    }

    private fun parseTrackRenderer(r: JSONObject): Track? {
        val vid = r.optJSONObject("playlistItemData")?.optString("videoId")?.takeIf { it.length == 11 }
            ?: r.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
                ?.takeIf { it.length == 11 }
            ?: return null

        val cols = r.optJSONArray("flexColumns") ?: return null
        val title = extractRuns(cols.optJSONObject(0)).trim()
        if (title.isEmpty()) return null
        val subText = extractRuns(cols.optJSONObject(1))
        val parts = subText.split("•").map { it.trim() }.filter { it.isNotEmpty() }
        var durationSec = 0
        val artistParts = mutableListOf<String>()
        for (p in parts) {
            val dur = parseClockSeconds(p)
            if (dur > 0) {
                durationSec = dur
            } else if (!p.equals("Bài hát", true) && !p.equals("Song", true) && !p.equals("Video", true) && !p.contains("lượt xem", true) && !p.contains("views", true)) {
                artistParts.add(p)
            }
        }
        val artist = artistParts.firstOrNull()?.take(60) ?: "Unknown"
        val thumbs = r.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val thumb = thumbs?.optJSONObject(thumbs.length() - 1)?.optString("url")?.takeIf { it.startsWith("http") }
        return Track(
            id = vid,
            title = title,
            artist = artist,
            durationSec = durationSec,
            thumbUrl = thumb,
            source = TrackSource.YOUTUBE,
        )
    }

    private fun extractRuns(col: JSONObject?): String {
        val runs = col?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs") ?: return ""
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString()
    }

    internal fun parseClockSeconds(text: String): Int {
        val m = Regex("^(\\d{1,2}):(\\d{2})(?::(\\d{2}))?$").matchEntire(text.trim()) ?: return 0
        val a = m.groupValues[1].toIntOrNull() ?: return 0
        val b = m.groupValues[2].toIntOrNull() ?: return 0
        val c = m.groupValues[3].toIntOrNull()
        return if (c != null) a * 3600 + b * 60 + c else a * 60 + b
    }
}
