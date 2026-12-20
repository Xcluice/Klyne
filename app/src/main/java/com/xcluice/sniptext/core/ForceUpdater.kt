package com.xcluice.sniptext.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import com.xcluice.sniptext.BuildConfig
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class ReleaseInfo(
    val versionName: String,
    val releaseTitle: String,
    val whatsNew: List<String>,
    val apkUrl: String,
    val releasePageUrl: String
)

object ForceUpdater {
    private const val LATEST_API = "https://api.github.com/repos/Xcluice/Klyne/releases/latest"
    const val RELEASES_PAGE = "https://github.com/Xcluice/Klyne/releases/latest"
    private val mainHandler = Handler(Looper.getMainLooper())

    fun checkForUpdate(onResult: (ReleaseInfo?) -> Unit) {
        Thread {
            val info = fetchLatestSync()
            mainHandler.post { onResult(info) }
        }.start()
    }

    private fun fetchLatestSync(): ReleaseInfo? {
        return try {
            val conn = (URL(LATEST_API).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 8000
                readTimeout = 8000
                setRequestProperty("Accept", "application/vnd.github+json")
                setRequestProperty("User-Agent", "SnipText-Android")
            }
            if (conn.responseCode != 200) return null
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(body)

            val tag = json.optString("tag_name", "").removePrefix("v").trim()
            if (tag.isEmpty() || !isNewerVersion(tag, BuildConfig.VERSION_NAME)) {
                return null
            }

            val assets = json.optJSONArray("assets")
            var apkUrl = ""
            if (assets != null) {
                for (i in 0 until assets.length()) {
                    val asset = assets.getJSONObject(i)
                    val name = asset.optString("name", "")
                    if (name.endsWith(".apk", ignoreCase = true)) {
                        apkUrl = asset.optString("browser_download_url", "")
                        break
                    }
                }
            }
            if (apkUrl.isEmpty()) return null

            val rawNotes = json.optString("body", "")
            val parsedNotes = rawNotes
                .lines()
                .map { it.trim().removePrefix("-").removePrefix("*").trim() }
                .filter { it.isNotEmpty() }
                .ifEmpty { listOf("Performance improvements and bug fixes.") }

            ReleaseInfo(
                versionName = tag,
                releaseTitle = json.optString("name", "SnipText v$tag"),
                whatsNew = parsedNotes,
                apkUrl = apkUrl,
                releasePageUrl = json.optString("html_url", RELEASES_PAGE)
            )
        } catch (_: Exception) {
            null
        }
    }

    fun downloadAndInstall(
        context: Context,
        apkUrl: String,
        onProgress: (Int) -> Unit,
        onDone: (String?) -> Unit
    ) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            val permIntent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(permIntent)
            onDone("Allow \"Install unknown apps\" for SnipText, then tap Download again.")
            return
        }

        Thread {
            try {
                val updatesDir = File(context.cacheDir, "updates").apply { mkdirs() }
                val outFile = File(updatesDir, ApkFileProvider.APK_NAME)
                if (outFile.exists()) outFile.delete()

                val conn = (URL(apkUrl).openConnection() as HttpURLConnection).apply {
                    instanceFollowRedirects = true
                    connectTimeout = 15000
                    readTimeout = 30000
                    setRequestProperty("User-Agent", "SnipText-Android")
                }
                val total = conn.contentLengthLong
                if (total <= 0L) {
                    mainHandler.post { onProgress(-1) }
                }

                var downloaded = 0L
                var lastPct = -1
                conn.inputStream.use { input ->
                    FileOutputStream(outFile).use { output ->
                        val buffer = ByteArray(8192)
                        while (true) {
                            val read = input.read(buffer)
                            if (read <= 0) break
                            output.write(buffer, 0, read)
                            downloaded += read
                            if (total > 0L) {
                                val pct = ((downloaded * 100L) / total).toInt().coerceIn(0, 100)
                                if (pct != lastPct) {
                                    lastPct = pct
                                    mainHandler.post { onProgress(pct) }
                                }
                            }
                        }
                    }
                }

                mainHandler.post {
                    val uri = ApkFileProvider.uriFor(context.packageName)
                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(installIntent)
                    onDone(null)
                }
            } catch (e: Exception) {
                mainHandler.post { onDone("Download failed: ${e.message}") }
            }
        }.start()
    }

    private fun isNewerVersion(remote: String, local: String): Boolean {
        val rParts = remote.split(".").map { it.toIntOrNull() ?: 0 }
        val lParts = local.split(".").map { it.toIntOrNull() ?: 0 }
        val max = maxOf(rParts.size, lParts.size)
        for (i in 0 until max) {
            val r = rParts.getOrElse(i) { 0 }
            val l = lParts.getOrElse(i) { 0 }
            if (r > l) return true
            if (r < l) return false
        }
        return false
    }
}
