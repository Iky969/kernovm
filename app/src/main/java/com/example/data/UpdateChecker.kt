package com.example.data

import com.example.runCatchingSafe

import com.example.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.ResponseBody
import okio.Buffer
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Information about a software update available from GitHub Releases.
 */
data class AppUpdateInfo(
    val latestVersion: String,
    val releaseNotes: String,
    val downloadUrl: String,
    val htmlUrl: String,
    val isNewer: Boolean
)

/**
 * Network client for checking GitHub Releases API for KernoVM app updates.
 */
class UpdateChecker(
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val currentVersion: String = CURRENT_VERSION_NAME,
    private val currentBuild: Int = CURRENT_BUILD_NUMBER,
    private val releasesApiUrl: String = DEFAULT_RELEASES_URL
) {
    /**
     * Queries the GitHub Releases API for the latest release.
     * Returns [AppUpdateInfo] if a release was found, or null on error / empty releases.
     */
    suspend fun checkForUpdate(): AppUpdateInfo? = withContext(Dispatchers.IO) {
        runCatchingSafe {
            val request = Request.Builder()
                .url(releasesApiUrl)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "KernoVM/$currentVersion")
                .get()
                .build()

            httpClient.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@use null
                // K-10: read a bounded number of bytes; ignore oversized bodies.
                val bodyStr = readBoundedString(response.body, MAX_RELEASES_BYTES) ?: return@use null
                if (bodyStr.isBlank()) return@use null
                parseReleasesJson(bodyStr, currentVersion, currentBuild)
            }
        }.getOrNull()
    }

    companion object {
        const val DEFAULT_RELEASES_URL = "https://api.github.com/repos/Iky969/kernovm/releases"
        const val CURRENT_VERSION_NAME = "0.1.0"

        /** K-10: maximum number of bytes read from a releases response body. */
        const val MAX_RELEASES_BYTES: Long = 1_000_000L

        /** Fallback https page when a release `html_url` is missing or not https. */
        const val DEFAULT_RELEASES_HTML_URL = "https://github.com/Iky969/kernovm/releases"

        val CURRENT_BUILD_NUMBER: Int = runCatchingSafe { BuildConfig.VERSION_CODE }.getOrDefault(1)

        /**
         * K-10: Reads at most [maxBytes] bytes from [body] as a UTF-8 string.
         * Returns null when [body] is null, cannot be read, or is larger than [maxBytes]
         * (gracefully ignoring oversized bodies). Replaces unbounded `ResponseBody.string()`.
         */
        fun readBoundedString(body: ResponseBody?, maxBytes: Long = MAX_RELEASES_BYTES): String? {
            if (body == null || maxBytes < 0) return null
            return try {
                // Fast reject when Content-Length is known and too large.
                if (body.contentLength() > maxBytes) return null

                val source = body.source()
                val buffer = Buffer()
                var totalRead = 0L
                // Read at most maxBytes + 1 bytes total to detect an oversized body.
                while (totalRead <= maxBytes) {
                    val read = source.read(buffer, maxBytes + 1 - totalRead)
                    if (read == -1L) break
                    totalRead += read
                }
                if (totalRead > maxBytes) return null
                buffer.readUtf8()
            } catch (e: Exception) {
                // K-8: catch Exception, not Throwable. Fail gracefully.
                null
            }
        }

        /**
         * K-3: Returns [url] trimmed if it is a valid `https://` URL, otherwise [default].
         * Drops `file:`, `content:`, `intent:`, `http`, and other non-https schemes.
         */
        fun sanitizeHttpsUrl(url: String?, default: String = ""): String {
            val candidate = url?.trim().orEmpty()
            return if (isHttpsUrl(candidate)) candidate else default
        }

        /** K-3: true only for valid `https://` URLs with a non-blank host. */
        fun isHttpsUrl(url: String?): Boolean {
            if (url.isNullOrBlank()) return false
            return try {
                val uri = java.net.URI(url.trim())
                "https".equals(uri.scheme, ignoreCase = true) && !uri.host.isNullOrBlank()
            } catch (e: Exception) {
                false
            }
        }

        /**
         * Parses a GitHub Releases API JSON array string into [AppUpdateInfo].
         */
        fun parseReleasesJson(
            jsonString: String,
            currentVersion: String = CURRENT_VERSION_NAME,
            currentBuild: Int = CURRENT_BUILD_NUMBER
        ): AppUpdateInfo? {
            return runCatchingSafe {
                val releases = JSONArray(jsonString)
                if (releases.length() == 0) return null

                // Look for the newest non-draft release
                var latestObj: JSONObject? = null
                for (i in 0 until releases.length()) {
                    val obj = releases.getJSONObject(i)
                    if (!obj.optBoolean("draft", false)) {
                        latestObj = obj
                        break
                    }
                }
                val release = latestObj ?: return null

                val tagName = release.getString("tag_name").trim()
                val releaseName = release.optString("name", tagName).trim()
                val body = release.optString("body", "").trim()
                // K-3: only accept https:// scheme for html_url; drop file:/content:/intent:/http.
                val htmlUrl = sanitizeHttpsUrl(
                    release.optString("html_url", ""),
                    DEFAULT_RELEASES_HTML_URL
                )

                // Extract APK download URL from assets
                var apkDownloadUrl = ""
                val assets = release.optJSONArray("assets")
                if (assets != null) {
                    var releaseApkUrl = ""
                    var debugApkUrl = ""
                    var anyApkUrl = ""

                    for (i in 0 until assets.length()) {
                        val asset = assets.getJSONObject(i)
                        val name = asset.optString("name", "").lowercase()
                        // K-3: only accept https:// download URLs; drop file:/content:/intent:/http.
                        val downloadUrl = sanitizeHttpsUrl(asset.optString("browser_download_url", ""))
                        if (name.endsWith(".apk") && downloadUrl.isNotEmpty()) {
                            if (name.contains("release")) {
                                releaseApkUrl = downloadUrl
                            } else if (name.contains("debug")) {
                                debugApkUrl = downloadUrl
                            }
                            if (anyApkUrl.isEmpty()) {
                                anyApkUrl = downloadUrl
                            }
                        }
                    }
                    apkDownloadUrl = when {
                        releaseApkUrl.isNotEmpty() -> releaseApkUrl
                        anyApkUrl.isNotEmpty() -> anyApkUrl
                        debugApkUrl.isNotEmpty() -> debugApkUrl
                        else -> htmlUrl
                    }
                }
                if (apkDownloadUrl.isEmpty()) {
                    apkDownloadUrl = htmlUrl
                }
                // K-3: guarantee downloadUrl is https:// (.apk or fallback page); drop other schemes.
                apkDownloadUrl = sanitizeHttpsUrl(apkDownloadUrl, htmlUrl)

                val versionDisplay = if (releaseName.isNotBlank() && releaseName != tagName) {
                    releaseName
                } else {
                    tagName
                }

                val isNewer = isVersionNewer(tagName, currentVersion, currentBuild)

                AppUpdateInfo(
                    latestVersion = versionDisplay,
                    releaseNotes = body,
                    downloadUrl = apkDownloadUrl,
                    htmlUrl = htmlUrl,
                    isNewer = isNewer
                )
            }.getOrNull()
        }

        /**
         * Compares release tag with currently running version/build.
         */
        fun isVersionNewer(
            latestTag: String,
            currentVersion: String = CURRENT_VERSION_NAME,
            currentBuild: Int = CURRENT_BUILD_NUMBER
        ): Boolean {
            // Check for build<N> pattern (e.g. test-v1.0-build6)
            val buildRegex = Regex("""build(\d+)""", RegexOption.IGNORE_CASE)
            val latestBuildMatch = buildRegex.find(latestTag)?.groupValues?.get(1)?.toIntOrNull()
            if (latestBuildMatch != null && currentBuild > 0) {
                return latestBuildMatch > currentBuild
            }

            // Compare semantic version (e.g. v1.1 vs 1.0)
            val cleanLatest = latestTag.trimStart('v', 'V')
                .replace(Regex("""^test-v?""", RegexOption.IGNORE_CASE), "")
                .split("-")[0]
            val cleanCurrent = currentVersion.trimStart('v', 'V').split("-")[0]

            val latestParts = cleanLatest.split(".").mapNotNull { it.toIntOrNull() }
            val currentParts = cleanCurrent.split(".").mapNotNull { it.toIntOrNull() }

            val maxLen = maxOf(latestParts.size, currentParts.size)
            for (i in 0 until maxLen) {
                val l = latestParts.getOrElse(i) { 0 }
                val c = currentParts.getOrElse(i) { 0 }
                if (l > c) return true
                if (l < c) return false
            }

            return false
        }

        private fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }
}
