package com.tecymisut.lite.data

import android.content.Context
import com.tecymisut.lite.model.LiteLibrary
import com.tecymisut.lite.model.Track
import com.tecymisut.lite.model.TrackSource
import com.tecymisut.lite.model.UserPlaylist
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

class LiteStore(context: Context) {
    private val file = File(context.filesDir, "tecymisut_lite_v1.json")
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(load())
    val state: StateFlow<LiteLibrary> = _state.asStateFlow()

    private fun commit(next: LiteLibrary) {
        _state.value = next
        ioScope.launch { save(next) }
    }

    fun toggleLike(track: Track) {
        val cur = _state.value
        val nextLiked = if (cur.liked.any { it.id == track.id }) {
            cur.liked.filterNot { it.id == track.id }
        } else {
            listOf(track) + cur.liked
        }
        commit(cur.copy(liked = nextLiked.take(500)))
    }

    fun recordRecent(track: Track) {
        val cur = _state.value
        val next = listOf(track) + cur.recent.filterNot { it.id == track.id }
        commit(cur.copy(recent = next.take(40)))
    }

    fun addSearchHistory(query: String) {
        val clean = query.trim().take(60)
        if (clean.isEmpty()) return
        val cur = _state.value
        val next = listOf(clean) + cur.searchHistory.filterNot { it.equals(clean, true) }
        commit(cur.copy(searchHistory = next.take(15)))
    }

    fun createPlaylist(name: String, initialTrack: Track? = null): UserPlaylist? {
        val clean = name.trim().take(48)
        if (clean.isEmpty()) return null
        val cur = _state.value
        val pl = UserPlaylist(
            id = "pl_${System.currentTimeMillis()}",
            name = clean,
            tracks = listOfNotNull(initialTrack),
        )
        commit(cur.copy(playlists = listOf(pl) + cur.playlists))
        return pl
    }

    fun toggleTrackInPlaylist(playlistId: String, track: Track): Boolean {
        val cur = _state.value
        var added = false
        val next = cur.playlists.map { pl ->
            if (pl.id != playlistId) pl
            else if (pl.tracks.any { it.id == track.id }) {
                added = false
                pl.copy(tracks = pl.tracks.filterNot { it.id == track.id })
            } else {
                added = true
                pl.copy(tracks = pl.tracks + track)
            }
        }
        commit(cur.copy(playlists = next))
        return added
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        commit(removeTrackFromPlaylistState(_state.value, playlistId, trackId))
    }

    fun deletePlaylist(playlistId: String) {
        val cur = _state.value
        commit(cur.copy(playlists = cur.playlists.filterNot { it.id == playlistId }))
    }

    fun setSmoothEndFade(enabled: Boolean) {
        commit(_state.value.copy(smoothEndFade = enabled))
    }

    fun setLowDataMode(enabled: Boolean) {
        commit(_state.value.copy(lowDataMode = enabled))
    }

    private fun load(): LiteLibrary {
        if (!file.exists()) return LiteLibrary()
        return runCatching { decode(JSONObject(file.readText())) }.getOrDefault(LiteLibrary())
    }

    @Synchronized
    private fun save(lib: LiteLibrary) {
        runCatching {
            val tmp = File(file.parentFile, "${file.name}.tmp")
            tmp.writeText(encode(lib).toString())
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        }
    }

    companion object {
        internal fun removeTrackFromPlaylistState(lib: LiteLibrary, playlistId: String, trackId: String): LiteLibrary {
            val next = lib.playlists.map { pl ->
                if (pl.id == playlistId) pl.copy(tracks = pl.tracks.filterNot { it.id == trackId }) else pl
            }
            return lib.copy(playlists = next)
        }

        internal fun encode(lib: LiteLibrary): JSONObject {
            val plArr = JSONArray()
            lib.playlists.forEach { pl ->
                plArr.put(
                    JSONObject()
                        .put("id", pl.id)
                        .put("name", pl.name)
                        .put("tracks", encodeTracks(pl.tracks))
                )
            }
            return JSONObject()
                .put("liked", encodeTracks(lib.liked))
                .put("recent", encodeTracks(lib.recent))
                .put("playlists", plArr)
                .put("searchHistory", JSONArray(lib.searchHistory))
                .put("smoothEndFade", lib.smoothEndFade)
                .put("lowDataMode", lib.lowDataMode)
        }

        internal fun decode(root: JSONObject): LiteLibrary {
            val playlists = mutableListOf<UserPlaylist>()
            val plArr = root.optJSONArray("playlists")
            if (plArr != null) {
                for (i in 0 until plArr.length()) {
                    val o = plArr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val name = o.optString("name")
                    if (id.isNotBlank() && name.isNotBlank()) {
                        playlists.add(UserPlaylist(id, name, decodeTracks(o.optJSONArray("tracks"))))
                    }
                }
            }
            val hist = mutableListOf<String>()
            val hArr = root.optJSONArray("searchHistory")
            if (hArr != null) {
                for (i in 0 until hArr.length()) {
                    val s = hArr.optString(i)
                    if (s.isNotBlank()) hist.add(s)
                }
            }
            return LiteLibrary(
                liked = decodeTracks(root.optJSONArray("liked")),
                recent = decodeTracks(root.optJSONArray("recent")),
                playlists = playlists,
                searchHistory = hist,
                smoothEndFade = root.optBoolean("smoothEndFade", true),
                lowDataMode = root.optBoolean("lowDataMode", false),
            )
        }

        private fun encodeTracks(tracks: List<Track>): JSONArray {
            val arr = JSONArray()
            tracks.forEach { t ->
                arr.put(
                    JSONObject()
                        .put("id", t.id)
                        .put("title", t.title)
                        .put("artist", t.artist)
                        .put("durationSec", t.durationSec)
                        .put("thumbUrl", t.thumbUrl)
                        .put("source", t.source.name)
                        .put("localUri", t.localUri)
                )
            }
            return arr
        }

        private fun decodeTracks(arr: JSONArray?): List<Track> {
            if (arr == null) return emptyList()
            val out = mutableListOf<Track>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val id = o.optString("id")
                val title = o.optString("title")
                if (id.isBlank() || title.isBlank()) continue
                val src = runCatching { TrackSource.valueOf(o.optString("source")) }.getOrDefault(TrackSource.YOUTUBE)
                out.add(
                    Track(
                        id = id,
                        title = title,
                        artist = o.optString("artist").ifBlank { "Unknown" },
                        durationSec = o.optInt("durationSec", 0),
                        thumbUrl = o.optString("thumbUrl").takeIf { it.isNotBlank() && it != "null" },
                        source = src,
                        localUri = o.optString("localUri").takeIf { it.isNotBlank() && it != "null" },
                    )
                )
            }
            return out
        }
    }
}
