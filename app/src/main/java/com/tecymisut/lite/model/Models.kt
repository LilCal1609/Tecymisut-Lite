package com.tecymisut.lite.model

import androidx.compose.runtime.Immutable

enum class TrackSource { YOUTUBE, LOCAL }

@Immutable
data class Track(
    val id: String,
    val title: String,
    val artist: String,
    val durationSec: Int = 0,
    val thumbUrl: String? = null,
    val source: TrackSource = TrackSource.YOUTUBE,
    val localUri: String? = null,
) {
    /** Ảnh nhỏ vừa đủ (160px cho danh sách, 320px cho trình phát) để tiết kiệm tối đa RAM trên máy yếu. */
    fun liteThumb(size: Int = 160): String? {
        val url = thumbUrl ?: return null
        if (source != TrackSource.YOUTUBE) return url
        return SIZE_REGEX.replace(url, "=w$size-h$size")
    }

    companion object {
        private val SIZE_REGEX = Regex("=(w\\d+-h\\d+|s\\d+)")
    }
}

@Immutable
data class HomeSection(
    val title: String,
    val tracks: List<Track>,
)

@Immutable
data class UserPlaylist(
    val id: String,
    val name: String,
    val tracks: List<Track> = emptyList(),
)

@Immutable
data class LyricLine(
    val timeMs: Long,
    val text: String,
)

@Immutable
data class LyricsData(
    val synced: Boolean,
    val lines: List<LyricLine>,
)

@Immutable
data class LiteLibrary(
    val liked: List<Track> = emptyList(),
    val recent: List<Track> = emptyList(),
    val playlists: List<UserPlaylist> = emptyList(),
    val searchHistory: List<String> = emptyList(),
    val smoothEndFade: Boolean = true,
    val lowDataMode: Boolean = false,
) {
    val likedIds: Set<String> get() = liked.mapTo(HashSet()) { it.id }
}

fun formatDuration(seconds: Int): String {
    val safe = seconds.coerceAtLeast(0)
    val h = safe / 3600
    val m = (safe % 3600) / 60
    val s = safe % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}
