package com.tecymisut.lite.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.tecymisut.lite.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import okhttp3.CacheControl
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream

data class LiteUpdateInfo(
    val buildNumber: Int,
    val apkUrl: String,
    val sizeBytes: Long,
) {
    val versionName: String get() = LiteUpdater.versionNameForBuild(buildNumber)
}

data class LiteUpdateState(
    val currentVersion: String = BuildConfig.VERSION_NAME,
    val available: LiteUpdateInfo? = null,
    val checking: Boolean = false,
    val downloading: Boolean = false,
    val progress: Float = 0f,
    val message: String? = null,
)

class LiteUpdater(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow(LiteUpdateState())
    val state: StateFlow<LiteUpdateState> = _state.asStateFlow()

    init {
        checkForUpdate(manual = false)
    }

    fun checkForUpdate(manual: Boolean = true) {
        if (_state.value.checking || _state.value.downloading) return
        _state.update { it.copy(checking = true, message = if (manual) "Đang kiểm tra..." else null) }
        scope.launch {
            try {
                val req = Request.Builder()
                    .url(LATEST_API)
                    .cacheControl(CacheControl.FORCE_NETWORK)
                    .header("User-Agent", "Tecymisut-Lite/${BuildConfig.VERSION_NAME}")
                    .header("Accept", "application/vnd.github+json")
                    .build()
                LiteInnerTube.httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("HTTP ${resp.code}")
                    val info = parseLatestRelease(JSONObject(resp.body?.string().orEmpty()))
                    if (info != null && info.buildNumber > BuildConfig.VERSION_CODE) {
                        _state.update { it.copy(checking = false, available = info, message = "Có bản mới v${info.versionName}") }
                    } else {
                        _state.update { it.copy(checking = false, available = null, message = if (manual) "Đang dùng bản mới nhất (${BuildConfig.VERSION_NAME})" else null) }
                    }
                }
            } catch (e: Exception) {
                _state.update { it.copy(checking = false, message = if (manual) "Không kiểm tra được (${e.message})" else null) }
            }
        }
    }

    fun downloadAndInstall(activityContext: Context) {
        val info = _state.value.available ?: return
        if (_state.value.downloading) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            runCatching {
                val intent = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                activityContext.startActivity(intent)
            }
            _state.update { it.copy(message = "Hãy bật 'Cho phép cài đặt ứng dụng không xác định' rồi bấm lại") }
            return
        }
        _state.update { it.copy(downloading = true, progress = 0f, message = "Đang tải v${info.versionName}...") }
        scope.launch {
            try {
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val apk = File(dir, "Tecymisut-Lite.apk")
                val tmp = File(dir, "Tecymisut-Lite.apk.part")
                val req = Request.Builder().url(info.apkUrl).header("User-Agent", "Tecymisut-Lite/${BuildConfig.VERSION_NAME}").build()
                LiteInnerTube.httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) error("Tải lỗi (${resp.code})")
                    val body = resp.body ?: error("Rỗng")
                    val total = body.contentLength().takeIf { it > 0L } ?: info.sizeBytes
                    val buf = ByteArray(16 * 1024)
                    var read = 0L
                    body.byteStream().use { inp ->
                        FileOutputStream(tmp).use { out ->
                            while (true) {
                                val n = inp.read(buf)
                                if (n < 0) break
                                out.write(buf, 0, n)
                                read += n
                                if (total > 0L) {
                                    _state.update { it.copy(progress = (read.toFloat() / total.toFloat()).coerceIn(0f, 1f)) }
                                }
                            }
                        }
                    }
                }
                if (apk.exists()) apk.delete()
                tmp.renameTo(apk)
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
                val install = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                activityContext.startActivity(install)
                _state.update { it.copy(downloading = false, progress = 1f, message = "Đã mở trình cài đặt v${info.versionName}") }
            } catch (e: Exception) {
                _state.update { it.copy(downloading = false, message = "Lỗi cài đặt: ${e.message}") }
            }
        }
    }

    companion object {
        private const val LATEST_API = "https://api.github.com/repos/LilCal1609/Tecymisut-Lite/releases/latest"

        fun versionNameForBuild(buildNumber: Int): String {
            val n = buildNumber.coerceAtLeast(1)
            if (n <= 35) return "1.0.$n"
            val offset = n - 36
            return "1.${2 + offset / 36}.${offset % 36}"
        }

        fun parseLatestRelease(root: JSONObject): LiteUpdateInfo? {
            val tag = root.optString("tag_name")
            val build = Regex("(\\d+)$").find(tag.trim())?.groupValues?.get(1)?.toIntOrNull() ?: return null
            val assets = root.optJSONArray("assets") ?: return null
            for (i in 0 until assets.length()) {
                val a = assets.optJSONObject(i) ?: continue
                val name = a.optString("name")
                val url = a.optString("browser_download_url")
                if (name.endsWith(".apk", ignoreCase = true) && url.isNotBlank()) {
                    return LiteUpdateInfo(build, url, a.optLong("size", 0L))
                }
            }
            return null
        }
    }
}
