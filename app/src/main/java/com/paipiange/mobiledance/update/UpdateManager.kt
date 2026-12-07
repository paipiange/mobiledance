package com.paipiange.mobiledance.update

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.paipiange.mobiledance.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * 在线更新：查 GitHub Releases 最新版、下载 APK 到缓存、拉起系统安装器。
 * 版本比较按「主.次.修订」三段数字；release tag 以 v 开头。
 */
class UpdateManager(private val context: Context) {

    data class Release(
        val tag: String,
        val title: String,
        val notes: String,
        val assetName: String,
        val assetUrl: String,
        val sizeBytes: Long
    )

    companion object {
        const val REPO_URL = "https://github.com/paipiange/mobiledance"
        const val WEBSITE_URL = "https://paipiange.com/mobiledance/index.html"
        private const val API_URL = "https://api.github.com/repos/paipiange/mobiledance/releases/latest"
        private const val TIMEOUT_MS = 15_000
        private const val READ_TIMEOUT_MS = 30_000

        /** GitHub 下载镜像前缀：直连失败或滚动窗口速率过低时依次回退（前缀 + 原 URL）。 */
        val MIRROR_PREFIXES = listOf(
            "https://gh-proxy.com/",
            "https://ghproxy.net/",
            "https://ghfast.top/",
        )

        /** 慢源判定：滚动 4 秒窗口内平均速率低于 16KB/s 且文件 >2MB 即换下一个源。 */
        private const val SLOW_WINDOW_MS = 4_000L
        private const val SLOW_MIN_RATE_BPS = 16L * 1024
        private const val SLOW_MIN_TOTAL = 2L * 1024 * 1024
    }

    fun currentVersion(): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrDefault("0")

    fun parseVersion(v: String): IntArray {
        val nums = IntArray(3)
        v.trim().removePrefix("v").split(".").forEachIndexed { i, part ->
            if (i < 3) nums[i] = part.filter { it.isDigit() }.toIntOrNull() ?: 0
        }
        return nums
    }

    /** a 是否比 b 新（严格大于）。 */
    fun isNewer(a: String, b: String): Boolean {
        val x = parseVersion(a)
        val y = parseVersion(b)
        for (i in 0 until 3) {
            if (x[i] != y[i]) return x[i] > y[i]
        }
        return false
    }

    suspend fun fetchLatest(): Release? = withContext(Dispatchers.IO) {
        runCatching {
            val conn = URL(API_URL).openConnection() as HttpURLConnection
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = TIMEOUT_MS
            conn.setRequestProperty("Accept", "application/vnd.github+json")
            conn.setRequestProperty("User-Agent", "mobiledance-updater")
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            conn.disconnect()
            val json = JSONObject(body)
            val assets = json.getJSONArray("assets")
            if (assets.length() == 0) return@runCatching null
            val asset = assets.getJSONObject(0)
            Release(
                tag = json.getString("tag_name"),
                title = json.getString("name").ifBlank { json.getString("tag_name") },
                notes = json.optString("body").ifBlank { context.getString(R.string.update_no_notes) },
                assetName = asset.getString("name"),
                assetUrl = asset.getString("browser_download_url"),
                sizeBytes = asset.optLong("size")
            )
        }.getOrNull()
    }

    @Volatile
    private var downloadCancelled = false

    /** 当前下载是否经由镜像加速（直连失败/过慢后切换）。 */
    @Volatile
    var downloadUsingMirror = false
        private set

    /** 请求取消当前下载：下载循环在下一个分块处停止并删除半截文件。 */
    fun cancelDownload() {
        downloadCancelled = true
    }

    fun isDownloadCancelled(): Boolean = downloadCancelled

    /**
     * 下载 APK 到 cache/updates/；同 tag 且字节数一致时复用已有文件。
     * 直连源慢或失败时自动回退镜像前缀重试（半截文件删除后从头下载）。
     * 进度与镜像切换回调均在 IO 线程。
     */
    suspend fun downloadApk(
        release: Release,
        onProgress: ((Long, Long) -> Unit)? = null,
        onMirrorSwitched: ((Boolean) -> Unit)? = null
    ): File? = withContext(Dispatchers.IO) {
        downloadCancelled = false
        downloadUsingMirror = false
        runCatching {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            val out = File(dir, "update-${release.tag}.apk")
            if (out.exists() && out.length() == release.sizeBytes && release.sizeBytes > 0) {
                return@withContext out
            }
            val sources = listOf(release.assetUrl) + MIRROR_PREFIXES.map { it + release.assetUrl }
            var result: File? = null
            for ((i, url) in sources.withIndex()) {
                if (downloadCancelled) break
                val mirror = i > 0
                if (mirror != downloadUsingMirror) {
                    downloadUsingMirror = mirror
                    onMirrorSwitched?.invoke(mirror)
                }
                if (tryDownload(url, out, release.sizeBytes, onProgress)) {
                    result = if (downloadCancelled) null else out
                    break
                }
                out.delete()
            }
            result
        }.getOrNull()
    }

    /** 单源下载尝试：取消/失败/过慢返回 false（调用方删半截文件并换源）。 */
    private fun tryDownload(
        url: String,
        out: File,
        expectedSize: Long,
        onProgress: ((Long, Long) -> Unit)?
    ): Boolean {
        return try {
            val conn = URL(url).openConnection() as HttpURLConnection
            conn.connectTimeout = TIMEOUT_MS
            conn.readTimeout = READ_TIMEOUT_MS
            conn.setRequestProperty("User-Agent", "mobiledance-updater")
            conn.instanceFollowRedirects = true
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: expectedSize
            var tooSlow = false
            conn.inputStream.use { input ->
                FileOutputStream(out).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = 0L
                    var windowStart = System.currentTimeMillis()
                    var windowBytes = 0L
                    while (!downloadCancelled) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        windowBytes += n
                        val now = System.currentTimeMillis()
                        if (total >= SLOW_MIN_TOTAL && done < total &&
                            now - windowStart >= SLOW_WINDOW_MS
                        ) {
                            if (windowBytes * 1000.0 / (now - windowStart) < SLOW_MIN_RATE_BPS) {
                                tooSlow = true
                                break
                            }
                            windowStart = now
                            windowBytes = 0
                        }
                        onProgress?.invoke(done, total)
                    }
                }
            }
            conn.disconnect()
            if (downloadCancelled) {
                out.delete()
                return true
            }
            !tooSlow
        } catch (e: Exception) {
            false
        }
    }

    /** 拉起系统安装器（无「安装未知应用」授权时系统会引导用户开启）。 */
    fun install(apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }
}
