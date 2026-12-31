package com.example.gymtrack.feature.updates

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import com.example.gymtrack.BuildConfig
import java.io.File
import java.net.URL
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONArray

internal data class TesterUpdate(val code: Int, val url: String, val size: Long, val sha: String) {
    val label: String get() {
        val tag = url.substringBeforeLast('/').substringAfterLast('/')
        return Regex("tester-([1-9][0-9]{0,5})").matchEntire(tag)
            ?.let { "Test " + it.groupValues[1] } ?: "Tester update"
    }
}

internal object TesterUpdates {
    private const val REPO = "Znypr/GymTrack"
    private const val FEED = "https://api.github.com/repos/$REPO/releases?per_page=30"
    private val filename = Regex("""ZnyprFit-releaseCheck-([0-9]+)\.apk""")
    private val digest = Regex("sha256:[0-9a-f]{64}")
    private val hosts = setOf("api.github.com", "github.com", "release-assets.githubusercontent.com", "objects.githubusercontent.com")

    fun candidate(name: String, url: String, size: Long, hash: String, installed: Int): TesterUpdate? {
        val code = filename.matchEntire(name)?.groupValues?.get(1)?.toIntOrNull() ?: return null
        if (code <= installed || size !in 1L..150_000_000L || !digest.matches(hash)) return null
        val prefix = "https://github.com/$REPO/releases/download/"
        if (!url.startsWith(prefix) || !url.endsWith("/$name")) return null
        val tag = url.removePrefix(prefix).removeSuffix("/$name")
        if (!tag.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9._-]*"))) return null
        return TesterUpdate(code, url, size, hash.removePrefix("sha256:"))
    }

    private fun <T> fetch(address: String, read: (java.io.InputStream) -> T): T {
        var url = URL(address)
        repeat(5) {
            require(url.protocol == "https" && url.host in hosts && url.userInfo == null && url.port in listOf(-1, 443))
            val connection = url.openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 12_000
                connection.readTimeout = 30_000
                connection.setRequestProperty("User-Agent", "ZnyprFit-tester")
                when (connection.responseCode) {
                    200 -> return connection.inputStream.use(read)
                    301, 302, 303, 307, 308 -> url = URL(url, connection.getHeaderField("Location") ?: error("No redirect"))
                    else -> error("Update service unavailable")
                }
            } finally { connection.disconnect() }
        }
        error("Too many redirects")
    }

    fun latest(json: String, installed: Int): TesterUpdate? {
        val releases = JSONArray(json)
        var best: TesterUpdate? = null
        for (i in 0 until releases.length()) {
            val release = releases.getJSONObject(i)
            if (release.optBoolean("draft")) continue
            val files = release.optJSONArray("assets") ?: continue
            for (j in 0 until files.length()) {
                val item = files.getJSONObject(j)
                val update = candidate(item.optString("name"), item.optString("browser_download_url"),
                    item.optLong("size"), item.optString("digest"), installed) ?: continue
                if (update.code > (best?.code ?: installed)) best = update
            }
        }
        return best
    }

    suspend fun check() = withContext(Dispatchers.IO) {
        fetch(FEED) { input ->
            val bytes = java.io.ByteArrayOutputStream()
            val block = ByteArray(8192)
            while (true) {
                val n = input.read(block)
                if (n < 0) break
                require(bytes.size() + n <= 4_000_000)
                bytes.write(block, 0, n)
            }
            latest(bytes.toString("UTF-8"), BuildConfig.VERSION_CODE)
        }
    }

    @Suppress("DEPRECATION")
    suspend fun installer(context: Context, update: TesterUpdate, progress: (Int) -> Unit): Intent = withContext(Dispatchers.IO) {
        require(BuildConfig.BUILD_TYPE == "releaseCheck")
        val dir = File(context.cacheDir, "updates").apply { mkdirs() }
        val tmp = File.createTempFile("candidate", ".part", context.cacheDir)
        try {
            val sha = MessageDigest.getInstance("SHA-256")
            var total = 0L
            fetch(update.url) { source ->
                tmp.outputStream().use { output ->
                    val buffer = ByteArray(65536)
                    while (true) {
                        ensureActive()
                        val n = source.read(buffer)
                        if (n < 0) break
                        total += n
                        require(total <= update.size)
                        sha.update(buffer, 0, n)
                        output.write(buffer, 0, n)
                        progress((100 * total / update.size).toInt())
                    }
                }
            }
            require(total == update.size && sha.digest().joinToString("") { "%02x".format(it) } == update.sha)
            val apk = File(dir, "update.apk")
            require(tmp.renameTo(apk))
            val pm = context.packageManager
            val offered = pm.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNATURES) ?: error("Missing package")
            val installed = pm.getPackageInfo(context.packageName, PackageManager.GET_SIGNATURES)
            fun android.content.pm.PackageInfo.code() = if (Build.VERSION.SDK_INT >= 28) longVersionCode else versionCode.toLong()
            require(offered.packageName == installed.packageName && offered.code() == update.code.toLong() && offered.code() > installed.code())
            val signatures = installed.signatures
            require(!signatures.isNullOrEmpty() && signatures.toSet() == offered.signatures?.toSet())
            val uri = FileProvider.getUriForFile(context, context.packageName + ".updates", apk)
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } finally { tmp.delete() }
    }
}
