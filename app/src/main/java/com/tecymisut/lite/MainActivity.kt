package com.tecymisut.lite

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import coil.Coil
import coil.ImageLoader
import coil.disk.DiskCache
import coil.memory.MemoryCache
import com.tecymisut.lite.data.LiteLocalScanner
import com.tecymisut.lite.data.LiteStore
import com.tecymisut.lite.data.LiteUpdater
import com.tecymisut.lite.model.Track
import com.tecymisut.lite.player.LitePlayerController
import com.tecymisut.lite.ui.LiteAppRoot
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    private lateinit var store: LiteStore
    private lateinit var updater: LiteUpdater
    private lateinit var player: LitePlayerController

    private var localTracks by mutableStateOf<List<Track>>(emptyList())
    private var hasAudioPerm by mutableStateOf(false)

    private val audioPerm: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_AUDIO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private val permLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        hasAudioPerm = ok
        if (ok) scanLocal()
    }

    private val notifLauncher = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )

        // Cấu hình Coil siêu tiết kiệm RAM cho máy 1GB–2GB: dùng RGB_565 (giảm 50% RAM ảnh) + giới hạn 8MB RAM / 16MB đĩa
        val liteImageLoader = ImageLoader.Builder(applicationContext)
            .bitmapConfig(Bitmap.Config.RGB_565)
            .allowHardware(Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            .crossfade(false)
            .memoryCache {
                MemoryCache.Builder(applicationContext)
                    .maxSizePercent(0.08)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(File(cacheDir, "lite_img"))
                    .maxSizeBytes(16L * 1024L * 1024L)
                    .build()
            }
            .build()
        Coil.setImageLoader(liteImageLoader)

        store = LiteStore(applicationContext)
        updater = LiteUpdater(applicationContext)
        player = LitePlayerController(applicationContext, store)

        hasAudioPerm = ContextCompat.checkSelfPermission(this, audioPerm) == PackageManager.PERMISSION_GRANTED
        if (hasAudioPerm) scanLocal()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        setContent {
            LiteAppRoot(
                store = store,
                updater = updater,
                player = player,
                localTracks = localTracks,
                hasAudioPerm = hasAudioPerm,
                onRequestAudioPerm = { permLauncher.launch(audioPerm) },
                onRefreshLocal = { if (hasAudioPerm) scanLocal() else permLauncher.launch(audioPerm) },
                onInstallUpdate = { updater.downloadAndInstall(this@MainActivity) },
            )
        }
    }

    private fun scanLocal() {
        lifecycleScope.launch {
            localTracks = LiteLocalScanner.scanAudio(applicationContext)
        }
    }

    override fun onDestroy() {
        player.release()
        super.onDestroy()
    }
}
