package com.tecymisut.lite.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.tecymisut.lite.data.LiteInnerTube
import com.tecymisut.lite.data.LiteLyrics
import com.tecymisut.lite.data.LiteStore
import com.tecymisut.lite.model.LyricsData
import com.tecymisut.lite.model.Track
import com.tecymisut.lite.model.TrackSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.sqrt
import kotlin.random.Random

enum class LiteRepeatMode { OFF, ALL, ONE }
enum class LiteQueueOrigin { AUTO_RADIO, PLAYLIST, LIKED }

data class LitePlaybackState(
    val currentTrack: Track? = null,
    val queue: List<Track> = emptyList(),
    val currentIndex: Int = -1,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val shuffle: Boolean = false,
    val repeatMode: LiteRepeatMode = LiteRepeatMode.OFF,
    val sleepTimerEndMs: Long? = null,
    val error: String? = null,
)

data class LiteProgress(
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
)

data class LiteLyricsState(
    val loading: Boolean = false,
    val data: LyricsData? = null,
)

class LitePlayerController(
    private val context: Context,
    private val store: LiteStore,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val _state = MutableStateFlow(LitePlaybackState())
    val state: StateFlow<LitePlaybackState> = _state.asStateFlow()

    private val _progress = MutableStateFlow(LiteProgress())
    val progress: StateFlow<LiteProgress> = _progress.asStateFlow()

    private val _lyrics = MutableStateFlow(LiteLyricsState())
    val lyrics: StateFlow<LiteLyricsState> = _lyrics.asStateFlow()

    private var controller: MediaController? = null
    private var loadJob: Job? = null
    private var lyricsJob: Job? = null
    private var prefetchJob: Job? = null
    private var progressJob: Job? = null
    private var sleepJob: Job? = null
    private var autoplayJob: Job? = null
    private var fadeInJob: Job? = null
    private var queueOrigin: LiteQueueOrigin = LiteQueueOrigin.AUTO_RADIO
    private var endFadeTriggered = false
    private var pendingFadeIn = false

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            if (isPlaying) startProgressLoop() else stopProgressLoop()
            _state.update { it.copy(isPlaying = isPlaying) }
        }

        override fun onPlaybackStateChanged(state: Int) {
            when (state) {
                Player.STATE_BUFFERING -> _state.update { it.copy(isBuffering = true) }
                Player.STATE_READY -> {
                    _state.update { it.copy(isBuffering = false, error = null) }
                    if (pendingFadeIn) {
                        pendingFadeIn = false
                        startGentleFadeIn()
                    } else {
                        controller?.volume = 1f
                    }
                    syncProgressOnce()
                    prefetchNext()
                }
                Player.STATE_ENDED -> {
                    _state.update { it.copy(isBuffering = false) }
                    handleTrackEnded()
                }
                Player.STATE_IDLE -> _state.update { it.copy(isBuffering = false) }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            _state.value.currentTrack?.let { if (it.source == TrackSource.YOUTUBE) LiteInnerTube.invalidateStream(it.id) }
            _state.update { it.copy(isBuffering = false, isPlaying = false, error = "Không phát được (${error.errorCodeName})") }
        }
    }

    init {
        scope.launch { ensureController() }
        LitePlayerBridge.onNext = { scope.launch { next() } }
        LitePlayerBridge.onPrev = { scope.launch { previous() } }
    }

    private suspend fun ensureController(): MediaController? {
        controller?.let { return it }
        return try {
            val token = SessionToken(context, ComponentName(context, LitePlaybackService::class.java))
            val c = MediaController.Builder(context, token).buildAsync().await()
            c.addListener(listener)
            controller = c
            c
        } catch (_: Exception) {
            null
        }
    }

    fun playTrack(track: Track, list: List<Track> = listOf(track), origin: LiteQueueOrigin = LiteQueueOrigin.AUTO_RADIO) {
        queueOrigin = origin
        val queue = if (list.any { it.id == track.id }) list else listOf(track) + list
        val idx = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        activateTrack(track, queue, idx)
    }

    fun playAtIndex(index: Int) {
        val q = _state.value.queue
        if (index !in q.indices) return
        activateTrack(q[index], q, index)
    }

    private fun activateTrack(track: Track, queue: List<Track>, index: Int) {
        autoplayJob?.cancel()
        autoplayJob = null
        endFadeTriggered = false
        fadeInJob?.cancel()
        if (!pendingFadeIn) controller?.volume = 1f

        _state.update {
            it.copy(
                currentTrack = track,
                queue = queue,
                currentIndex = index,
                isBuffering = true,
                error = null,
            )
        }
        _progress.value = LiteProgress(0L, track.durationSec * 1000L)
        store.recordRecent(track)
        loadLyrics(track)
        startLoading(track)
    }

    fun togglePlayPause() {
        val c = controller
        val cur = _state.value.currentTrack ?: return
        if (c == null || c.mediaItemCount == 0 || _state.value.error != null) {
            _state.update { it.copy(isBuffering = true, error = null) }
            startLoading(cur)
            return
        }
        if (c.isPlaying) c.pause() else c.play()
    }

    fun seekTo(ms: Long) {
        val c = controller ?: return
        val clamped = ms.coerceAtLeast(0L)
        endFadeTriggered = false
        c.volume = 1f
        c.seekTo(clamped)
        _progress.update { it.copy(positionMs = clamped) }
    }

    fun next() {
        val st = _state.value
        if (st.queue.isEmpty()) return
        val nextIdx = pickNextIndex(st.currentIndex, st.queue.size, st.shuffle) ?: return
        playAtIndex(nextIdx)
    }

    fun previous() {
        val c = controller
        if (c != null && c.currentPosition > 3_500L) {
            c.seekTo(0L)
            syncProgressOnce()
            return
        }
        val st = _state.value
        if (st.queue.isEmpty()) return
        val prevIdx = if (st.currentIndex > 0) st.currentIndex - 1 else st.queue.lastIndex
        playAtIndex(prevIdx)
    }

    fun toggleShuffle() {
        _state.update { it.copy(shuffle = !it.shuffle) }
    }

    fun cycleRepeat() {
        _state.update { st ->
            val next = when (st.repeatMode) {
                LiteRepeatMode.OFF -> LiteRepeatMode.ALL
                LiteRepeatMode.ALL -> LiteRepeatMode.ONE
                LiteRepeatMode.ONE -> LiteRepeatMode.OFF
            }
            st.copy(repeatMode = next)
        }
    }

    fun setSleepTimer(minutes: Int?) {
        sleepJob?.cancel()
        sleepJob = null
        if (minutes == null || minutes <= 0) {
            _state.update { it.copy(sleepTimerEndMs = null) }
            return
        }
        val dur = minutes * 60_000L
        _state.update { it.copy(sleepTimerEndMs = System.currentTimeMillis() + dur) }
        sleepJob = scope.launch {
            delay(dur)
            controller?.pause()
            _state.update { it.copy(sleepTimerEndMs = null) }
        }
    }

    private fun handleTrackEnded() {
        val st = _state.value
        val cur = st.currentTrack ?: return
        when (st.repeatMode) {
            LiteRepeatMode.ONE -> {
                controller?.seekTo(0L)
                controller?.play()
            }
            LiteRepeatMode.ALL -> next()
            LiteRepeatMode.OFF -> {
                // Khi phát Playlist hoặc Yêu thích: LUÔN ở trong danh sách, không bao giờ nhảy bài ngoài!
                if (queueOrigin != LiteQueueOrigin.AUTO_RADIO) {
                    val locked = pickNextIndex(st.currentIndex, st.queue.size, st.shuffle)
                    if (locked != null) playAtIndex(locked)
                    return
                }
                if (st.currentIndex + 1 < st.queue.size) {
                    playAtIndex(st.currentIndex + 1)
                } else {
                    autoplayJob?.cancel()
                    autoplayJob = scope.launch {
                        val recentIds = store.state.value.recent.take(12).mapTo(HashSet()) { it.id }
                        val more = LiteInnerTube.findAutoplayNext(cur, recentIds)
                        if (more.isNotEmpty()) {
                            val merged = (st.queue + more).distinctBy { it.id }
                            val firstNew = more.first()
                            val idx = merged.indexOfFirst { it.id == firstNew.id }.coerceAtLeast(0)
                            activateTrack(firstNew, merged, idx)
                        }
                    }
                }
            }
        }
    }

    private fun startLoading(track: Track) {
        loadJob?.cancel()
        loadJob = scope.launch {
            val c = ensureController() ?: run {
                _state.update { it.copy(isBuffering = false, error = "Không kết nối được trình phát nền") }
                return@launch
            }
            try {
                val uri = when (track.source) {
                    TrackSource.LOCAL -> Uri.parse(track.localUri ?: error("Thiếu tệp nhạc"))
                    TrackSource.YOUTUBE -> Uri.parse(LiteInnerTube.resolveStream(track.id).url)
                }
                val meta = MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle("Tecymisut Lite")
                    .apply { track.liteThumb(240)?.let { setArtworkUri(Uri.parse(it)) } }
                    .build()
                c.setMediaItem(MediaItem.Builder().setMediaId(track.id).setUri(uri).setMediaMetadata(meta).build())
                c.volume = if (pendingFadeIn) 0.12f else 1f
                c.prepare()
                c.play()
            } catch (e: Exception) {
                if (track.source == TrackSource.YOUTUBE) LiteInnerTube.invalidateStream(track.id)
                _state.update { it.copy(isBuffering = false, isPlaying = false, error = e.message ?: "Lỗi tải bài") }
            }
        }
    }

    private fun loadLyrics(track: Track) {
        lyricsJob?.cancel()
        _lyrics.value = LiteLyricsState(loading = true, data = null)
        lyricsJob = scope.launch {
            val data = LiteLyrics.fetchLyrics(track)
            if (_state.value.currentTrack?.id == track.id) {
                _lyrics.value = LiteLyricsState(loading = false, data = data)
            }
        }
    }

    private fun prefetchNext() {
        val st = _state.value
        val nextTrack = st.queue.getOrNull(st.currentIndex + 1) ?: return
        if (nextTrack.source != TrackSource.YOUTUBE) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            runCatching { LiteInnerTube.resolveStream(nextTrack.id) }
        }
    }

    private fun startGentleFadeIn() {
        fadeInJob?.cancel()
        fadeInJob = scope.launch {
            for (i in 1..8) {
                controller?.volume = (0.12f + 0.88f * (i / 8f)).coerceIn(0.12f, 1f)
                delay(65L)
            }
            controller?.volume = 1f
        }
    }

    private fun startProgressLoop() {
        if (progressJob?.isActive == true) return
        progressJob = scope.launch {
            while (isActive) {
                syncProgressOnce()
                val c = controller
                val prog = _progress.value
                val fadeOn = store.state.value.smoothEndFade
                val rem = if (prog.durationMs > 0L) prog.durationMs - prog.positionMs else Long.MAX_VALUE
                if (c != null && fadeOn && _state.value.repeatMode != LiteRepeatMode.ONE &&
                    prog.durationMs >= 20_000L && prog.positionMs > 5_000L && rem in 1L..5_000L
                ) {
                    c.volume = computeEndFadeVolume(rem)
                    if (rem <= 550L && !endFadeTriggered) {
                        endFadeTriggered = true
                        pendingFadeIn = true
                        handleTrackEnded()
                    }
                    delay(200L)
                } else {
                    if (c != null && fadeInJob?.isActive != true && c.volume < 0.99f) c.volume = 1f
                    // Nhịp 750ms siêu tiết kiệm CPU & pin cho máy yếu
                    delay(if (rem in 1L..8_000L) 250L else 750L)
                }
            }
        }
    }

    private fun stopProgressLoop() {
        progressJob?.cancel()
        progressJob = null
        syncProgressOnce()
    }

    private fun syncProgressOnce() {
        val c = controller ?: return
        val pos = c.currentPosition.coerceAtLeast(0L)
        val dur = c.duration.takeIf { it > 0L } ?: ((_state.value.currentTrack?.durationSec ?: 0) * 1000L)
        _progress.value = LiteProgress(pos, dur)
    }

    fun release() {
        progressJob?.cancel()
        fadeInJob?.cancel()
        sleepJob?.cancel()
        autoplayJob?.cancel()
        loadJob?.cancel()
        lyricsJob?.cancel()
        prefetchJob?.cancel()
        LitePlayerBridge.onNext = null
        LitePlayerBridge.onPrev = null
        controller?.removeListener(listener)
        controller?.release()
        controller = null
        scope.cancel()
    }

    companion object {
        internal fun pickNextIndex(currentIndex: Int, size: Int, shuffle: Boolean): Int? {
            if (size <= 0) return null
            if (size == 1) return 0
            if (shuffle) {
                val others = (0 until size).filter { it != currentIndex }
                return others[Random.nextInt(others.size)]
            }
            return if (currentIndex + 1 < size) currentIndex + 1 else 0
        }

        internal fun computeEndFadeVolume(remainingMs: Long, windowMs: Long = 5_000L): Float {
            if (remainingMs >= windowMs) return 1f
            if (remainingMs <= 450L) return 0.04f
            val t = ((remainingMs - 450L).toFloat() / (windowMs - 450L).toFloat()).coerceIn(0f, 1f)
            return (0.04f + 0.96f * t * sqrt(t)).coerceIn(0.04f, 1f)
        }
    }
}
