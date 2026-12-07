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
        private const val API_URL = "https://api.github.com/repos/paipiange/mobiledance/releases/latest"
        private const val TIMEOUT_MS = 15_000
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

    /** 请求取消当前下载：下载循环在下一个分块处停止并删除半截文件。 */
    fun cancelDownload() {
        downloadCancelled = true
    }

    fun isDownloadCancelled(): Boolean = downloadCancelled

    /** 下载 APK 到 cache/updates/；同 tag 且字节数一致时复用已有文件。进度回调在 IO 线程。 */
    suspend fun downloadApk(release: Release, onProgress: ((Long, Long) -> Unit)? = null): File? =
        withContext(Dispatchers.IO) {
            downloadCancelled = false
            runCatching {
                val dir = File(context.cacheDir, "updates").apply { mkdirs() }
                val out = File(dir, "update-${release.tag}.apk")
                if (out.exists() && out.length() == release.sizeBytes && release.sizeBytes > 0) {
                    return@withContext out
                }
                val conn = URL(release.assetUrl).openConnection() as HttpURLConnection
                conn.connectTimeout = TIMEOUT_MS
                conn.readTimeout = 120_000
                conn.setRequestProperty("User-Agent", "mobiledance-updater")
                conn.instanceFollowRedirects = true
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: release.sizeBytes
                conn.inputStream.use { input ->
                    FileOutputStream(out).use { output ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (!downloadCancelled) {
                            val n = input.read(buf)
                            if (n < 0) break
                            output.write(buf, 0, n)
                            done += n
                            onProgress?.invoke(done, total)
                        }
                    }
                }
                conn.disconnect()
                if (downloadCancelled) {
                    out.delete()
                    return@withContext null
                }
                out
            }.getOrNull()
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
