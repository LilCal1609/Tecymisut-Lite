package com.tecymisut.lite.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.List
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.tecymisut.lite.data.LiteInnerTube
import com.tecymisut.lite.data.LiteLyrics
import com.tecymisut.lite.data.LiteStore
import com.tecymisut.lite.data.LiteUpdater
import com.tecymisut.lite.model.HomeSection
import com.tecymisut.lite.model.Track
import com.tecymisut.lite.model.TrackSource
import com.tecymisut.lite.model.UserPlaylist
import com.tecymisut.lite.model.formatDuration
import com.tecymisut.lite.player.LitePlayerController
import com.tecymisut.lite.player.LiteQueueOrigin
import com.tecymisut.lite.player.LiteRepeatMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private object LiteColors {
    val Bg = Color(0xFF090B0E)
    val Card = Color(0xFF13171D)
    val Elevated = Color(0xFF1A2029)
    val Border = Color(0xFF232B36)
    val Accent = Color(0xFF2EE6A6)
    val Danger = Color(0xFFFF7A7A)
    val Text = Color(0xFFF2F5F8)
    val Sub = Color(0xFF8C97A8)
}

private enum class LiteTab(val label: String) { HOME("Trang chủ"), SEARCH("Tìm kiếm"), LIBRARY("Thư viện") }
private enum class LibFilter(val label: String) { LIKED("Yêu thích"), PLAYLISTS("Playlist"), LOCAL("Trên máy") }
private enum class PlayerPane { COVER, LYRICS, QUEUE }

@Composable
fun LiteAppRoot(
    store: LiteStore,
    updater: LiteUpdater,
    player: LitePlayerController,
    localTracks: List<Track>,
    hasAudioPerm: Boolean,
    onRequestAudioPerm: () -> Unit,
    onRefreshLocal: () -> Unit,
    onInstallUpdate: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val lib by store.state.collectAsStateWithLifecycle()
    val playback by player.state.collectAsStateWithLifecycle()
    val progress by player.progress.collectAsStateWithLifecycle()
    val lyricsState by player.lyrics.collectAsStateWithLifecycle()
    val updateState by updater.state.collectAsStateWithLifecycle()

    var tab by rememberSaveable { mutableStateOf(LiteTab.HOME) }
    var libFilter by rememberSaveable { mutableStateOf(LibFilter.LIKED) }
    var openPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var playerOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpen by rememberSaveable { mutableStateOf(false) }

    // Chế độ Thêm playlist nhanh 1 chạm
    var quickPlaylistId by rememberSaveable { mutableStateOf<String?>(null) }
    var showQuickPicker by remember { mutableStateOf(false) }
    var quickPendingTrack by remember { mutableStateOf<Track?>(null) }
    val quickTarget = remember(lib.playlists, quickPlaylistId) { lib.playlists.firstOrNull { it.id == quickPlaylistId } }
    val quickTargetIds = remember(quickTarget) { quickTarget?.tracks?.mapTo(HashSet()) { it.id }.orEmpty() }

    // Dữ liệu Trang chủ & Tìm kiếm
    var homeSections by remember { mutableStateOf<List<HomeSection>>(emptyList()) }
    var homeLoading by remember { mutableStateOf(true) }
    var homeError by remember { mutableStateOf<String?>(null) }

    var searchQuery by rememberSaveable { mutableStateOf("") }
    var suggestions by remember { mutableStateOf<List<String>>(emptyList()) }
    var searchResults by remember { mutableStateOf<List<Track>>(emptyList()) }
    var searchLoading by remember { mutableStateOf(false) }

    fun loadHome() {
        scope.launch {
            homeLoading = true
            homeError = null
            val res = runCatching { LiteInnerTube.fetchHomeSections() }
            homeSections = res.getOrDefault(emptyList())
            if (homeSections.isEmpty()) homeError = "Không tải được nhạc — kiểm tra mạng rồi thử lại"
            homeLoading = false
        }
    }

    fun runSearch(q: String) {
        val clean = q.trim()
        if (clean.isEmpty()) return
        searchQuery = clean
        suggestions = emptyList()
        store.addSearchHistory(clean)
        scope.launch {
            searchLoading = true
            searchResults = runCatching { LiteInnerTube.searchSongs(clean) }.getOrDefault(emptyList())
            searchLoading = false
        }
    }

    LaunchedEffect(Unit) { loadHome() }
    LaunchedEffect(searchQuery) {
        if (searchQuery.trim().length < 2) {
            suggestions = emptyList()
            return@LaunchedEffect
        }
        delay(280L)
        suggestions = LiteInnerTube.fetchSuggestions(searchQuery)
    }

    fun handleTrackTap(track: Track, list: List<Track>, origin: LiteQueueOrigin) {
        if (quickTarget != null) {
            val added = store.toggleTrackInPlaylist(quickTarget.id, track)
            val msg = if (added) "Đã thêm \"${track.title}\" vào ${quickTarget.name}" else "Đã bỏ khỏi ${quickTarget.name}"
            Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show()
        } else {
            player.playTrack(track, list, origin)
        }
    }

    BackHandler(enabled = playerOpen || settingsOpen || openPlaylistId != null) {
        when {
            playerOpen -> playerOpen = false
            settingsOpen -> settingsOpen = false
            openPlaylistId != null -> openPlaylistId = null
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = LiteColors.Accent,
            background = LiteColors.Bg,
            surface = LiteColors.Card,
            onPrimary = Color.Black,
            onBackground = LiteColors.Text,
            onSurface = LiteColors.Text,
        )
    ) {
        if (showQuickPicker) {
            QuickPlaylistDialog(
                playlists = lib.playlists,
                activeId = quickTarget?.id,
                pendingTrack = quickPendingTrack,
                onSelect = { pl ->
                    quickPlaylistId = pl.id
                    quickPendingTrack?.let { tr ->
                        store.toggleTrackInPlaylist(pl.id, tr)
                        Toast.makeText(ctx, "Đã thêm \"${tr.title}\" vào ${pl.name}", Toast.LENGTH_SHORT).show()
                    }
                    quickPendingTrack = null
                },
                onCreate = { name ->
                    val created = store.createPlaylist(name, quickPendingTrack)
                    if (created != null) {
                        quickPlaylistId = created.id
                        Toast.makeText(ctx, "Đã tạo \"${created.name}\" — chạm bài để thêm nhanh!", Toast.LENGTH_SHORT).show()
                    }
                    quickPendingTrack = null
                },
                onDismiss = {
                    quickPendingTrack = null
                    showQuickPicker = false
                },
            )
        }

        val bottomPad = (if (playback.currentTrack != null) 128.dp else 68.dp) + (if (quickTarget != null) 48.dp else 0.dp)

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(LiteColors.Bg)
                .statusBarsPadding()
                .navigationBarsPadding(),
        ) {
            // Nội dung 3 tab chính (phẳng, KHÔNG Blur, KHÔNG Animation nặng)
            when (tab) {
                LiteTab.HOME -> HomeLiteScreen(
                    sections = homeSections,
                    recent = lib.recent,
                    loading = homeLoading,
                    error = homeError,
                    activeId = playback.currentTrack?.id,
                    likedIds = lib.likedIds,
                    quickIds = quickTargetIds,
                    quickActive = quickTarget != null,
                    lowData = lib.lowDataMode,
                    bottomPad = bottomPad,
                    onRefresh = ::loadHome,
                    onOpenSettings = { settingsOpen = true },
                    onOpenQuickPicker = { quickPendingTrack = it; showQuickPicker = true },
                    onTapTrack = ::handleTrackTap,
                    onToggleLike = { store.toggleLike(it) },
                )

                LiteTab.SEARCH -> SearchLiteScreen(
                    query = searchQuery,
                    suggestions = suggestions,
                    history = lib.searchHistory,
                    results = searchResults,
                    localTracks = localTracks,
                    loading = searchLoading,
                    activeId = playback.currentTrack?.id,
                    likedIds = lib.likedIds,
                    quickIds = quickTargetIds,
                    quickActive = quickTarget != null,
                    lowData = lib.lowDataMode,
                    bottomPad = bottomPad,
                    onQueryChange = { searchQuery = it },
                    onSubmit = { runSearch(searchQuery) },
                    onPickSuggestion = { runSearch(it) },
                    onOpenQuickPicker = { quickPendingTrack = it; showQuickPicker = true },
                    onTapTrack = ::handleTrackTap,
                    onToggleLike = { store.toggleLike(it) },
                )

                LiteTab.LIBRARY -> LibraryLiteScreen(
                    lib = lib,
                    localTracks = localTracks,
                    hasAudioPerm = hasAudioPerm,
                    filter = libFilter,
                    openPlaylistId = openPlaylistId,
                    activeId = playback.currentTrack?.id,
                    quickIds = quickTargetIds,
                    quickActive = quickTarget != null,
                    bottomPad = bottomPad,
                    onSelectFilter = { libFilter = it; openPlaylistId = null },
                    onOpenPlaylist = { openPlaylistId = it },
                    onCreatePlaylist = { store.createPlaylist(it) },
                    onDeletePlaylist = {
                        if (openPlaylistId == it) openPlaylistId = null
                        if (quickPlaylistId == it) quickPlaylistId = null
                        store.deletePlaylist(it)
                    },
                    onRemoveFromPlaylist = { plId, tr ->
                        store.removeTrackFromPlaylist(plId, tr.id)
                        Toast.makeText(ctx, "Đã bỏ \"${tr.title}\" khỏi playlist", Toast.LENGTH_SHORT).show()
                    },
                    onOpenQuickPicker = { quickPendingTrack = it; showQuickPicker = true },
                    onRequestAudioPerm = onRequestAudioPerm,
                    onRefreshLocal = onRefreshLocal,
                    onTapTrack = ::handleTrackTap,
                    onPlayListDirect = { tr, list, origin -> player.playTrack(tr, list, origin) },
                    onToggleLike = { store.toggleLike(it) },
                )
            }

            // Thanh dính đáy: Banner Thêm nhanh + Mini Player + 3 Tab dưới cùng
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(LiteColors.Bg),
            ) {
                if (quickTarget != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(LiteColors.Elevated)
                            .border(1.dp, LiteColors.Accent, RoundedCornerShape(10.dp))
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Thêm nhanh → ${quickTarget.name} (${quickTarget.tracks.size})",
                            color = LiteColors.Text,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = "Đổi",
                            color = LiteColors.Accent,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .clickable { quickPendingTrack = null; showQuickPicker = true }
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                        Text(
                            text = "Xong",
                            color = Color.Black,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(LiteColors.Accent)
                                .clickable { quickPlaylistId = null }
                                .padding(horizontal = 10.dp, vertical = 2.dp),
                        )
                    }
                }

                playback.currentTrack?.let { cur ->
                    val frac = if (progress.durationMs > 0L) (progress.positionMs.toFloat() / progress.durationMs.toFloat()).coerceIn(0f, 1f) else 0f
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(LiteColors.Card)
                            .clickable { playerOpen = true },
                    ) {
                        LinearProgressIndicator(
                            progress = { frac },
                            modifier = Modifier.fillMaxWidth().height(2.dp),
                            color = LiteColors.Accent,
                            trackColor = LiteColors.Border,
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            LiteCover(cur.liteThumb(128), size = 40.dp, hide = lib.lowDataMode)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cur.title, color = LiteColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(cur.artist, color = LiteColors.Sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            IconButton(onClick = { player.togglePlayPause() }, modifier = Modifier.size(38.dp)) {
                                if (playback.isBuffering) {
                                    CircularProgressIndicator(color = LiteColors.Accent, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                } else if (playback.isPlaying) {
                                    PauseGlyph(Color.White, 18.dp)
                                } else {
                                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Phát", tint = Color.White)
                                }
                            }
                            IconButton(onClick = { player.next() }, modifier = Modifier.size(36.dp)) {
                                SkipGlyph(forward = true, tint = LiteColors.Sub, size = 18.dp)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(LiteColors.Card)
                        .border(0.5.dp, LiteColors.Border)
                        .padding(vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    LiteTab.entries.forEach { t ->
                        val active = tab == t
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clickable { tab = t }
                                .padding(vertical = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Icon(
                                imageVector = when (t) {
                                    LiteTab.HOME -> Icons.Rounded.Home
                                    LiteTab.SEARCH -> Icons.Rounded.Search
                                    LiteTab.LIBRARY -> Icons.Rounded.List
                                },
                                contentDescription = t.label,
                                tint = if (active) LiteColors.Accent else LiteColors.Sub,
                                modifier = Modifier.size(21.dp),
                            )
                            Text(t.label, color = if (active) LiteColors.Accent else LiteColors.Sub, fontSize = 10.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }

            // Màn Cài đặt gọn nhẹ
            if (settingsOpen) {
                LiteSettingsOverlay(
                    smoothEndFade = lib.smoothEndFade,
                    lowDataMode = lib.lowDataMode,
                    updateState = updateState,
                    onToggleSmoothFade = { store.setSmoothEndFade(it) },
                    onToggleLowData = { store.setLowDataMode(it) },
                    onCheckUpdate = { updater.checkForUpdate(manual = true) },
                    onInstallUpdate = onInstallUpdate,
                    onClose = { settingsOpen = false },
                )
            }

            // Trình phát toàn màn hình phẳng (0 Blur, 0 Canvas xoay 60fps)
            if (playerOpen && playback.currentTrack != null) {
                LitePlayerOverlay(
                    playback = playback,
                    progress = progress,
                    lyrics = lyricsState,
                    isLiked = playback.currentTrack!!.id in lib.likedIds,
                    lowData = lib.lowDataMode,
                    onTogglePlay = { player.togglePlayPause() },
                    onPrev = { player.previous() },
                    onNext = { player.next() },
                    onSeek = { player.seekTo(it) },
                    onToggleLike = { store.toggleLike(playback.currentTrack!!) },
                    onToggleShuffle = { player.toggleShuffle() },
                    onCycleRepeat = { player.cycleRepeat() },
                    onSelectQueue = { player.playAtIndex(it) },
                    onSetSleep = { player.setSleepTimer(it) },
                    onAddToPlaylist = {
                        quickPendingTrack = playback.currentTrack
                        showQuickPicker = true
                    },
                    onClose = { playerOpen = false },
                )
            }
        }
    }
}

@Composable
private fun HomeLiteScreen(
    sections: List<HomeSection>,
    recent: List<Track>,
    loading: Boolean,
    error: String?,
    activeId: String?,
    likedIds: Set<String>,
    quickIds: Set<String>,
    quickActive: Boolean,
    lowData: Boolean,
    bottomPad: Dp,
    onRefresh: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenQuickPicker: (Track?) -> Unit,
    onTapTrack: (Track, List<Track>, LiteQueueOrigin) -> Unit,
    onToggleLike: (Track) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = bottomPad),
    ) {
        item(key = "hdr") {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text("Tecymisut Lite", color = LiteColors.Text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
                    Text("Siêu nhẹ · Tiết kiệm RAM & Pin", color = LiteColors.Accent, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                }
                IconButton(onClick = { onOpenQuickPicker(null) }) {
                    Icon(Icons.Rounded.Add, contentDescription = "Thêm nhanh playlist", tint = if (quickActive) LiteColors.Accent else LiteColors.Text)
                }
                IconButton(onClick = onRefresh) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Làm mới", tint = LiteColors.Text)
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.Settings, contentDescription = "Cài đặt", tint = LiteColors.Text)
                }
            }
        }

        if (recent.isNotEmpty()) {
            item(key = "rec_h") {
                Text("Nghe gần đây", color = LiteColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
            }
            items(recent.take(6), key = { "rec:${it.id}" }) { tr ->
                LiteTrackRow(
                    track = tr,
                    isActive = tr.id == activeId,
                    isLiked = tr.id in likedIds,
                    inQuick = tr.id in quickIds,
                    quickActive = quickActive,
                    lowData = lowData,
                    onClick = { onTapTrack(tr, recent, LiteQueueOrigin.AUTO_RADIO) },
                    onToggleLike = { onToggleLike(tr) },
                    onQuickBtn = { if (quickActive) onTapTrack(tr, recent, LiteQueueOrigin.AUTO_RADIO) else onOpenQuickPicker(tr) },
                )
            }
        }

        if (loading && sections.isEmpty()) {
            item(key = "load") {
                Box(Modifier.fillMaxWidth().padding(40.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = LiteColors.Accent, strokeWidth = 2.dp)
                }
            }
        } else if (error != null && sections.isEmpty()) {
            item(key = "err") {
                Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(error, color = LiteColors.Sub, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(10.dp))
                    Button(onClick = onRefresh, colors = ButtonDefaults.buttonColors(containerColor = LiteColors.Accent, contentColor = Color.Black)) {
                        Text("Thử lại", fontWeight = FontWeight.Bold)
                    }
                }
            }
        } else {
            sections.forEachIndexed { idx, sec ->
                item(key = "sh_$idx") {
                    Text(sec.title, color = LiteColors.Text, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp))
                }
                items(sec.tracks, key = { "s${idx}_${it.id}" }) { tr ->
                    LiteTrackRow(
                        track = tr,
                        isActive = tr.id == activeId,
                        isLiked = tr.id in likedIds,
                        inQuick = tr.id in quickIds,
                        quickActive = quickActive,
                        lowData = lowData,
                        onClick = { onTapTrack(tr, sec.tracks, LiteQueueOrigin.AUTO_RADIO) },
                        onToggleLike = { onToggleLike(tr) },
                        onQuickBtn = { if (quickActive) onTapTrack(tr, sec.tracks, LiteQueueOrigin.AUTO_RADIO) else onOpenQuickPicker(tr) },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchLiteScreen(
    query: String,
    suggestions: List<String>,
    history: List<String>,
    results: List<Track>,
    localTracks: List<Track>,
    loading: Boolean,
    activeId: String?,
    likedIds: Set<String>,
    quickIds: Set<String>,
    quickActive: Boolean,
    lowData: Boolean,
    bottomPad: Dp,
    onQueryChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onPickSuggestion: (String) -> Unit,
    onOpenQuickPicker: (Track?) -> Unit,
    onTapTrack: (Track, List<Track>, LiteQueueOrigin) -> Unit,
    onToggleLike: (Track) -> Unit,
) {
    val kb = LocalSoftwareKeyboardController.current
    val localMatches = remember(query, localTracks) {
        val q = query.trim()
        if (q.isEmpty()) emptyList()
        else localTracks.filter { it.title.contains(q, true) || it.artist.contains(q, true) }.take(8)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                singleLine = true,
                placeholder = { Text("Tìm bài hát, nghệ sĩ...", fontSize = 13.sp, color = LiteColors.Sub) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                keyboardActions = KeyboardActions(onSearch = { kb?.hide(); onSubmit() }),
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = { onQueryChange("") }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Xoá", tint = LiteColors.Sub, modifier = Modifier.size(18.dp))
                        }
                    }
                },
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = LiteColors.Accent,
                    unfocusedBorderColor = LiteColors.Border,
                    focusedTextColor = LiteColors.Text,
                    unfocusedTextColor = LiteColors.Text,
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f),
            )
            IconButton(
                onClick = { kb?.hide(); onSubmit() },
                modifier = Modifier.size(48.dp).clip(RoundedCornerShape(12.dp)).background(LiteColors.Accent),
            ) {
                Icon(Icons.Rounded.Search, contentDescription = "Tìm", tint = Color.Black)
            }
        }

        LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomPad)) {
            if (suggestions.isNotEmpty() && results.isEmpty()) {
                items(suggestions, key = { "sg:$it" }) { sug ->
                    Row(
                        modifier = Modifier.fillMaxWidth().clickable { kb?.hide(); onPickSuggestion(sug) }.padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = null, tint = LiteColors.Sub, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(sug, color = LiteColors.Text, fontSize = 14.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            if (query.isBlank() && history.isNotEmpty()) {
                item(key = "hist_h") {
                    Text("Tìm gần đây", color = LiteColors.Sub, fontSize = 12.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
                items(history, key = { "hs:$it" }) { h ->
                    Text(
                        text = h,
                        color = LiteColors.Text,
                        fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth().clickable { onPickSuggestion(h) }.padding(horizontal = 16.dp, vertical = 9.dp),
                    )
                }
            }
            if (loading) {
                item(key = "sload") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = LiteColors.Accent, strokeWidth = 2.dp)
                    }
                }
            }
            if (localMatches.isNotEmpty()) {
                item(key = "lm_h") {
                    Text("Trên máy", color = LiteColors.Accent, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
                }
                items(localMatches, key = { "lm:${it.id}" }) { tr ->
                    LiteTrackRow(tr, tr.id == activeId, tr.id in likedIds, tr.id in quickIds, quickActive, lowData, { onTapTrack(tr, localMatches, LiteQueueOrigin.PLAYLIST) }, { onToggleLike(tr) }, { if (quickActive) onTapTrack(tr, localMatches, LiteQueueOrigin.PLAYLIST) else onOpenQuickPicker(tr) })
                }
            }
            items(results, key = { "sr:${it.id}" }) { tr ->
                LiteTrackRow(tr, tr.id == activeId, tr.id in likedIds, tr.id in quickIds, quickActive, lowData, { onTapTrack(tr, results, LiteQueueOrigin.AUTO_RADIO) }, { onToggleLike(tr) }, { if (quickActive) onTapTrack(tr, results, LiteQueueOrigin.AUTO_RADIO) else onOpenQuickPicker(tr) })
            }
        }
    }
}

@Composable
private fun LibraryLiteScreen(
    lib: com.tecymisut.lite.model.LiteLibrary,
    localTracks: List<Track>,
    hasAudioPerm: Boolean,
    filter: LibFilter,
    openPlaylistId: String?,
    activeId: String?,
    quickIds: Set<String>,
    quickActive: Boolean,
    bottomPad: Dp,
    onSelectFilter: (LibFilter) -> Unit,
    onOpenPlaylist: (String?) -> Unit,
    onCreatePlaylist: (String) -> Unit,
    onDeletePlaylist: (String) -> Unit,
    onRemoveFromPlaylist: (String, Track) -> Unit,
    onOpenQuickPicker: (Track?) -> Unit,
    onRequestAudioPerm: () -> Unit,
    onRefreshLocal: () -> Unit,
    onTapTrack: (Track, List<Track>, LiteQueueOrigin) -> Unit,
    onPlayListDirect: (Track, List<Track>, LiteQueueOrigin) -> Unit,
    onToggleLike: (Track) -> Unit,
) {
    var showCreate by remember { mutableStateOf(false) }
    var draftName by remember { mutableStateOf("") }

    if (showCreate) {
        AlertDialog(
            onDismissRequest = { showCreate = false },
            containerColor = LiteColors.Elevated,
            title = { Text("Tạo playlist mới", color = LiteColors.Text, fontWeight = FontWeight.Bold) },
            text = {
                OutlinedTextField(
                    value = draftName,
                    onValueChange = { draftName = it },
                    singleLine = true,
                    placeholder = { Text("Tên danh sách phát...") },
                )
            },
            confirmButton = {
                TextButton(enabled = draftName.isNotBlank(), onClick = { onCreatePlaylist(draftName); draftName = ""; showCreate = false }) {
                    Text("Tạo", color = LiteColors.Accent, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCreate = false }) { Text("Huỷ", color = LiteColors.Sub) }
            },
        )
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text("Thư viện", color = LiteColors.Text, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)
            IconButton(onClick = { onOpenQuickPicker(null) }) {
                Icon(Icons.Rounded.Add, contentDescription = "Thêm nhanh playlist", tint = if (quickActive) LiteColors.Accent else LiteColors.Text)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LibFilter.entries.forEach { f ->
                val sel = f == filter
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (sel) LiteColors.Accent else LiteColors.Card)
                        .clickable { onSelectFilter(f) }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(f.label, color = if (sel) Color.Black else LiteColors.Text, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        when (filter) {
            LibFilter.LIKED -> {
                if (lib.liked.isEmpty()) {
                    Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Chưa có bài yêu thích nào", color = LiteColors.Sub, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomPad)) {
                        items(lib.liked, key = { "lk:${it.id}" }) { tr ->
                            LiteTrackRow(tr, tr.id == activeId, true, tr.id in quickIds, quickActive, lib.lowDataMode, { onTapTrack(tr, lib.liked, LiteQueueOrigin.LIKED) }, { onToggleLike(tr) }, { if (quickActive) onTapTrack(tr, lib.liked, LiteQueueOrigin.LIKED) else onOpenQuickPicker(tr) })
                        }
                    }
                }
            }

            LibFilter.PLAYLISTS -> {
                val openPl = openPlaylistId?.let { id -> lib.playlists.firstOrNull { it.id == id } }
                if (openPl != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(openPl.name, color = LiteColors.Accent, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${openPl.tracks.size} bài · bấm ✕ để bỏ khỏi playlist", color = LiteColors.Sub, fontSize = 11.sp)
                        }
                        if (openPl.tracks.isNotEmpty()) {
                            IconButton(onClick = { onPlayListDirect(openPl.tracks.first(), openPl.tracks, LiteQueueOrigin.PLAYLIST) }) {
                                Icon(Icons.Rounded.PlayArrow, contentDescription = "Phát", tint = LiteColors.Accent)
                            }
                        }
                        TextButton(onClick = { onOpenPlaylist(null) }) {
                            Text("Danh sách", color = LiteColors.Sub, fontSize = 12.sp)
                        }
                    }
                    if (openPl.tracks.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Playlist trống — bấm nút + ở góc trên để thêm nhanh!", color = LiteColors.Sub, fontSize = 13.sp)
                        }
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomPad)) {
                            items(openPl.tracks, key = { "pl_${openPl.id}_${it.id}" }) { tr ->
                                LiteTrackRow(
                                    track = tr,
                                    isActive = tr.id == activeId,
                                    isLiked = tr.id in lib.likedIds,
                                    inQuick = tr.id in quickIds,
                                    quickActive = quickActive,
                                    lowData = lib.lowDataMode,
                                    onClick = { onTapTrack(tr, openPl.tracks, LiteQueueOrigin.PLAYLIST) },
                                    onToggleLike = { onToggleLike(tr) },
                                    onQuickBtn = null,
                                    onRemove = { onRemoveFromPlaylist(openPl.id, tr) },
                                )
                            }
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Playlist (${lib.playlists.size})", color = LiteColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        TextButton(onClick = { showCreate = true }) {
                            Icon(Icons.Rounded.Add, contentDescription = null, tint = LiteColors.Accent, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Tạo mới", color = LiteColors.Accent, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (lib.playlists.isEmpty()) {
                        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                            Text("Bấm 'Tạo mới' để lập danh sách phát đầu tiên!", color = LiteColors.Sub, fontSize = 13.sp)
                        }
                    } else {
                        LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = bottomPad), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(lib.playlists, key = { "pls:${it.id}" }) { pl ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .background(LiteColors.Card)
                                        .clickable { onOpenPlaylist(pl.id) }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pl.name, color = LiteColors.Text, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text("${pl.tracks.size} bài · chạm để xem & bỏ chọn", color = LiteColors.Sub, fontSize = 11.sp)
                                    }
                                    if (pl.tracks.isNotEmpty()) {
                                        IconButton(onClick = { onPlayListDirect(pl.tracks.first(), pl.tracks, LiteQueueOrigin.PLAYLIST) }) {
                                            Icon(Icons.Rounded.PlayArrow, contentDescription = "Phát", tint = LiteColors.Accent)
                                        }
                                    }
                                    IconButton(onClick = { onDeletePlaylist(pl.id) }) {
                                        Icon(Icons.Rounded.Delete, contentDescription = "Xoá", tint = LiteColors.Sub, modifier = Modifier.size(18.dp))
                                    }
                                }
                            }
                        }
                    }
                }
            }

            LibFilter.LOCAL -> {
                if (!hasAudioPerm) {
                    Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Cấp quyền đọc tệp âm thanh để phát MP3/FLAC ngoại tuyến", color = LiteColors.Sub, fontSize = 13.sp, textAlign = TextAlign.Center)
                            Spacer(Modifier.height(10.dp))
                            Button(onClick = onRequestAudioPerm, colors = ButtonDefaults.buttonColors(containerColor = LiteColors.Accent, contentColor = Color.Black)) {
                                Text("Cho phép", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                } else {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), horizontalArrangement = Arrangement.End) {
                        TextButton(onClick = onRefreshLocal) { Text("Quét lại (${localTracks.size})", color = LiteColors.Accent, fontSize = 12.sp) }
                    }
                    LazyColumn(modifier = Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomPad)) {
                        items(localTracks, key = { "loc:${it.id}" }) { tr ->
                            LiteTrackRow(tr, tr.id == activeId, tr.id in lib.likedIds, tr.id in quickIds, quickActive, lib.lowDataMode, { onTapTrack(tr, localTracks, LiteQueueOrigin.PLAYLIST) }, { onToggleLike(tr) }, { if (quickActive) onTapTrack(tr, localTracks, LiteQueueOrigin.PLAYLIST) else onOpenQuickPicker(tr) })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LiteTrackRow(
    track: Track,
    isActive: Boolean,
    isLiked: Boolean,
    inQuick: Boolean,
    quickActive: Boolean,
    lowData: Boolean,
    onClick: () -> Unit,
    onToggleLike: () -> Unit,
    onQuickBtn: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        LiteCover(track.liteThumb(128), size = 44.dp, hide = lowData)
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                color = if (isActive) LiteColors.Accent else LiteColors.Text,
                fontSize = 14.sp,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val dur = if (track.durationSec > 0) " · ${formatDuration(track.durationSec)}" else ""
            val tag = if (track.source == TrackSource.LOCAL) "[MÁY] " else ""
            Text("$tag${track.artist}$dur", color = LiteColors.Sub, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onRemove != null) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(Color(0x28FF6B6B))
                    .clickable(onClick = onRemove),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Rounded.Close, contentDescription = "Bỏ khỏi playlist", tint = LiteColors.Danger, modifier = Modifier.size(16.dp))
            }
            Spacer(Modifier.width(4.dp))
        } else if (onQuickBtn != null) {
            IconButton(onClick = onQuickBtn, modifier = Modifier.size(34.dp)) {
                Icon(
                    imageVector = if (inQuick) Icons.Rounded.Check else Icons.Rounded.Add,
                    contentDescription = "Thêm playlist",
                    tint = if (inQuick) LiteColors.Accent else if (quickActive) LiteColors.Text else LiteColors.Sub,
                    modifier = Modifier.size(19.dp),
                )
            }
        }
        IconButton(onClick = onToggleLike, modifier = Modifier.size(34.dp)) {
            Icon(
                imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = "Thích",
                tint = if (isLiked) LiteColors.Accent else LiteColors.Sub,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun LiteCover(url: String?, size: Dp, hide: Boolean) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(8.dp))
            .background(LiteColors.Elevated),
        contentAlignment = Alignment.Center,
    ) {
        if (!hide && !url.isNullOrBlank()) {
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current).data(url).crossfade(false).build(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        } else {
            Text("♪", color = LiteColors.Accent, fontSize = (size.value * 0.42f).sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun LitePlayerOverlay(
    playback: com.tecymisut.lite.player.LitePlaybackState,
    progress: com.tecymisut.lite.player.LiteProgress,
    lyrics: com.tecymisut.lite.player.LiteLyricsState,
    isLiked: Boolean,
    lowData: Boolean,
    onTogglePlay: () -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onToggleLike: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onSelectQueue: (Int) -> Unit,
    onSetSleep: (Int?) -> Unit,
    onAddToPlaylist: () -> Unit,
    onClose: () -> Unit,
) {
    val track = playback.currentTrack ?: return
    var pane by remember { mutableStateOf(PlayerPane.COVER) }
    var showSleep by remember { mutableStateOf(false) }
    var scrubbing by remember { mutableStateOf(false) }
    var scrubMs by remember { mutableFloatStateOf(0f) }

    val durMs = progress.durationMs.coerceAtLeast(1L)
    val displayPos = if (scrubbing) scrubMs.toLong() else progress.positionMs

    if (showSleep) {
        AlertDialog(
            onDismissRequest = { showSleep = false },
            containerColor = LiteColors.Elevated,
            title = { Text("Hẹn giờ tắt nhạc", color = LiteColors.Text, fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    listOf(15, 30, 45, 60).forEach { m ->
                        TextButton(onClick = { onSetSleep(m); showSleep = false }, modifier = Modifier.fillMaxWidth()) {
                            Text("Tắt sau $m phút", color = LiteColors.Text, modifier = Modifier.fillMaxWidth())
                        }
                    }
                    if (playback.sleepTimerEndMs != null) {
                        TextButton(onClick = { onSetSleep(null); showSleep = false }, modifier = Modifier.fillMaxWidth()) {
                            Text("Huỷ hẹn giờ", color = LiteColors.Danger, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSleep = false }) { Text("Đóng", color = LiteColors.Sub) } },
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LiteColors.Bg)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose) {
                Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = "Thu nhỏ", tint = LiteColors.Text)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PlayerPane.entries.forEach { p ->
                    val label = when (p) {
                        PlayerPane.COVER -> "Đĩa"
                        PlayerPane.LYRICS -> "Lời"
                        PlayerPane.QUEUE -> "Hàng đợi"
                    }
                    val sel = pane == p
                    Text(
                        text = label,
                        color = if (sel) Color.Black else LiteColors.Text,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) LiteColors.Accent else LiteColors.Card)
                            .clickable { pane = p }
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
            TextButton(onClick = { showSleep = true }) {
                Text(if (playback.sleepTimerEndMs != null) "Hẹn giờ ●" else "Hẹn giờ", color = if (playback.sleepTimerEndMs != null) LiteColors.Accent else LiteColors.Sub, fontSize = 12.sp)
            }
        }

        Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
            when (pane) {
                PlayerPane.COVER -> {
                    LiteCover(track.liteThumb(320), size = 240.dp, hide = lowData)
                }
                PlayerPane.LYRICS -> {
                    val data = lyrics.data
                    if (lyrics.loading) {
                        CircularProgressIndicator(color = LiteColors.Accent, strokeWidth = 2.dp)
                    } else if (data == null || data.lines.isEmpty()) {
                        Text("Chưa có lời cho bài này", color = LiteColors.Sub, fontSize = 14.sp)
                    } else {
                        val activeIdx = remember(data, progress.positionMs) {
                            if (data.synced) LiteLyrics.activeLineIndex(data.lines, progress.positionMs) else -1
                        }
                        val listState = rememberLazyListState()
                        LaunchedEffect(activeIdx) {
                            if (activeIdx >= 0) listState.scrollToItem((activeIdx - 2).coerceAtLeast(0))
                        }
                        LazyColumn(
                            state = listState,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = 24.dp, horizontal = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            itemsIndexed(data.lines, key = { i, l -> "${l.timeMs}:$i" }) { i, line ->
                                val isAct = !data.synced || i == activeIdx
                                Text(
                                    text = line.text,
                                    color = if (isAct) Color.White else LiteColors.Sub,
                                    fontSize = if (isAct) 20.sp else 16.sp,
                                    fontWeight = if (isAct) FontWeight.ExtraBold else FontWeight.Medium,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable(enabled = data.synced && line.timeMs >= 0L) { onSeek(line.timeMs) },
                                )
                            }
                        }
                    }
                }
                PlayerPane.QUEUE -> {
                    LazyColumn(modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(vertical = 8.dp)) {
                        itemsIndexed(playback.queue, key = { i, t -> "${t.id}:$i" }) { idx, tr ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onSelectQueue(idx); pane = PlayerPane.COVER }
                                    .padding(vertical = 9.dp, horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("${idx + 1}", color = if (idx == playback.currentIndex) LiteColors.Accent else LiteColors.Sub, fontSize = 12.sp, modifier = Modifier.width(26.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(tr.title, color = if (idx == playback.currentIndex) LiteColors.Accent else LiteColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(tr.artist, color = LiteColors.Sub, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        }

        // Tên bài + nút Thêm playlist + Tim
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(modifier = Modifier.weight(1f)) {
                Text(track.title, color = LiteColors.Text, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(track.artist, color = LiteColors.Sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onAddToPlaylist) {
                Icon(Icons.Rounded.Add, contentDescription = "Thêm playlist", tint = LiteColors.Text)
            }
            IconButton(onClick = onToggleLike) {
                Icon(if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, contentDescription = "Thích", tint = if (isLiked) LiteColors.Accent else LiteColors.Text)
            }
        }

        if (!playback.error.isNullOrBlank()) {
            Text(playback.error, color = LiteColors.Danger, fontSize = 12.sp, modifier = Modifier.fillMaxWidth())
        }

        Slider(
            value = displayPos.toFloat().coerceIn(0f, durMs.toFloat()),
            onValueChange = { scrubbing = true; scrubMs = it },
            onValueChangeFinished = { onSeek(scrubMs.toLong()); scrubbing = false },
            valueRange = 0f..durMs.toFloat(),
            colors = SliderDefaults.colors(thumbColor = LiteColors.Accent, activeTrackColor = LiteColors.Accent, inactiveTrackColor = LiteColors.Border),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(formatDuration((displayPos / 1000L).toInt()), color = LiteColors.Sub, fontSize = 11.sp)
            Text(formatDuration((durMs / 1000L).toInt()), color = LiteColors.Sub, fontSize = 11.sp)
        }

        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Trộn",
                color = if (playback.shuffle) LiteColors.Accent else LiteColors.Sub,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(onClick = onToggleShuffle).padding(8.dp),
            )
            IconButton(onClick = onPrev, modifier = Modifier.size(48.dp)) {
                SkipGlyph(forward = false, tint = LiteColors.Text, size = 26.dp)
            }
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(CircleShape)
                    .background(LiteColors.Accent)
                    .clickable(onClick = onTogglePlay),
                contentAlignment = Alignment.Center,
            ) {
                if (playback.isBuffering) {
                    CircularProgressIndicator(color = Color.Black, strokeWidth = 2.4.dp, modifier = Modifier.size(24.dp))
                } else if (playback.isPlaying) {
                    PauseGlyph(Color.Black, 24.dp)
                } else {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Phát", tint = Color.Black, modifier = Modifier.size(32.dp))
                }
            }
            IconButton(onClick = onNext, modifier = Modifier.size(48.dp)) {
                SkipGlyph(forward = true, tint = LiteColors.Text, size = 26.dp)
            }
            val repLabel = when (playback.repeatMode) {
                LiteRepeatMode.OFF -> "Lặp"
                LiteRepeatMode.ALL -> "Lặp ∞"
                LiteRepeatMode.ONE -> "Lặp 1"
            }
            Text(
                text = repLabel,
                color = if (playback.repeatMode != LiteRepeatMode.OFF) LiteColors.Accent else LiteColors.Sub,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable(onClick = onCycleRepeat).padding(8.dp),
            )
        }
    }
}

@Composable
private fun LiteSettingsOverlay(
    smoothEndFade: Boolean,
    lowDataMode: Boolean,
    updateState: com.tecymisut.lite.data.LiteUpdateState,
    onToggleSmoothFade: (Boolean) -> Unit,
    onToggleLowData: (Boolean) -> Unit,
    onCheckUpdate: () -> Unit,
    onInstallUpdate: () -> Unit,
    onClose: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(LiteColors.Bg)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Cài đặt Lite", color = LiteColors.Text, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Đóng", tint = LiteColors.Text) }
        }

        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LiteColors.Card).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Chuyển bài mượt (mờ dần cuối bài)", color = LiteColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Nhỏ dần 5 giây cuối rồi chuyển êm sang bài kế tiếp", color = LiteColors.Sub, fontSize = 11.sp)
            }
            Switch(checked = smoothEndFade, onCheckedChange = onToggleSmoothFade, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = LiteColors.Accent))
        }

        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LiteColors.Card).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Siêu tiết kiệm RAM & 3G/4G", color = LiteColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Ẩn ảnh bìa để giảm tối đa bộ nhớ trên máy 1GB RAM", color = LiteColors.Sub, fontSize = 11.sp)
            }
            Switch(checked = lowDataMode, onCheckedChange = onToggleLowData, colors = SwitchDefaults.colors(checkedThumbColor = Color.Black, checkedTrackColor = LiteColors.Accent))
        }

        Column(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(LiteColors.Card).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text("Phiên bản hiện tại: v${updateState.currentVersion}", color = LiteColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text("Tối ưu cho máy siêu yếu · Android 6.0+ (32-bit & 64-bit) · Bộ đệm 4MB RAM · 0 Rhino JS · 0 Blur GPU.", color = LiteColors.Sub, fontSize = 11.sp)
            if (updateState.downloading) {
                LinearProgressIndicator(progress = { updateState.progress }, modifier = Modifier.fillMaxWidth(), color = LiteColors.Accent, trackColor = LiteColors.Border)
            }
            if (!updateState.message.isNullOrBlank()) {
                Text(updateState.message, color = LiteColors.Accent, fontSize = 12.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = if (updateState.available != null) onInstallUpdate else onCheckUpdate,
                    enabled = !updateState.checking && !updateState.downloading,
                    colors = ButtonDefaults.buttonColors(containerColor = LiteColors.Accent, contentColor = Color.Black),
                ) {
                    Text(
                        text = if (updateState.available != null) "Cập nhật v${updateState.available.versionName}" else "Kiểm tra cập nhật",
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickPlaylistDialog(
    playlists: List<UserPlaylist>,
    activeId: String?,
    pendingTrack: Track?,
    onSelect: (UserPlaylist) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = LiteColors.Elevated,
        title = { Text("Thêm playlist nhanh", color = LiteColors.Text, fontWeight = FontWeight.ExtraBold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = if (pendingTrack != null) "Chọn hoặc đặt tên tạo mới để thêm \"${pendingTrack.title}\":" else "Chọn playlist muốn thêm (chạm bài hát là tự thêm luôn):",
                    color = LiteColors.Sub,
                    fontSize = 12.sp,
                )
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        singleLine = true,
                        placeholder = { Text("Đặt tên playlist mới...", fontSize = 12.sp) },
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        enabled = name.isNotBlank(),
                        onClick = { onCreate(name); onDismiss() },
                        modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).background(if (name.isNotBlank()) LiteColors.Accent else LiteColors.Border),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Tạo", tint = Color.Black)
                    }
                }
                Column(modifier = Modifier.fillMaxWidth().heightIn(max = 220.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    playlists.forEach { pl ->
                        val sel = pl.id == activeId
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (sel) LiteColors.Accent.copy(alpha = 0.18f) else LiteColors.Card)
                                .clickable { onSelect(pl); onDismiss() }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(pl.name, color = LiteColors.Text, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text("${pl.tracks.size} bài", color = if (sel) LiteColors.Accent else LiteColors.Sub, fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Đóng", color = LiteColors.Sub) } },
    )
}

/** 2 biểu tượng vẽ tay cực nhẹ thay cho gói material-icons-extended (~1MB) */
@Composable
private fun PauseGlyph(tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val barW = this.size.width * 0.24f
        val barH = this.size.height * 0.72f
        val top = (this.size.height - barH) / 2f
        drawRoundRect(tint, Offset(this.size.width * 0.20f, top), Size(barW, barH), CornerRadius(barW / 2f))
        drawRoundRect(tint, Offset(this.size.width * 0.56f, top), Size(barW, barH), CornerRadius(barW / 2f))
    }
}

@Composable
private fun SkipGlyph(forward: Boolean, tint: Color, size: Dp) {
    Canvas(modifier = Modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path()
        if (forward) {
            path.moveTo(w * 0.18f, h * 0.18f)
            path.lineTo(w * 0.68f, h * 0.50f)
            path.lineTo(w * 0.18f, h * 0.82f)
            path.close()
            drawPath(path, tint)
            drawLine(tint, Offset(w * 0.78f, h * 0.20f), Offset(w * 0.78f, h * 0.80f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
        } else {
            path.moveTo(w * 0.82f, h * 0.18f)
            path.lineTo(w * 0.32f, h * 0.50f)
            path.lineTo(w * 0.82f, h * 0.82f)
            path.close()
            drawPath(path, tint)
            drawLine(tint, Offset(w * 0.22f, h * 0.20f), Offset(w * 0.22f, h * 0.80f), strokeWidth = w * 0.12f, cap = StrokeCap.Round)
        }
    }
}
