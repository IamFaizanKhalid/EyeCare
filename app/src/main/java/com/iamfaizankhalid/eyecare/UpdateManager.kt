package com.iamfaizankhalid.eyecare

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.util.Xml
import org.json.JSONArray
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLDecoder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.max

/**
 * Checks the public GitHub releases feed for a newer EyeCare APK, downloads it in the background
 * when automatic updates are enabled, and keeps the downloaded file until it is installed,
 * skipped, or replaced by a newer release.
 */
object UpdateManager {
    private const val TAG = "EyeCareUpdate"
    private const val PREFS = "eyecare_updates"
    private const val OWNER = "IamFaizanKhalid"
    private const val REPO = "EyeCare"
    private const val API_URL = "https://api.github.com/repos/$OWNER/$REPO/releases?per_page=10"
    private const val ATOM_URL = "https://github.com/$OWNER/$REPO/releases.atom"
    private const val RELEASES_URL = "https://github.com/$OWNER/$REPO/releases"
    private const val DOWNLOAD_BASE = "https://github.com/$OWNER/$REPO/releases/download"
    private const val USER_AGENT = "EyeCare-Android"
    private const val AUTO_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L

    private const val KEY_AUTO = "auto_updates"
    private const val KEY_SKIPPED = "skipped_version"
    private const val KEY_POSTPONED = "postponed_version"
    private const val KEY_DOWNLOADED = "downloaded_version"
    private const val KEY_NOTIFIED = "notified_version"
    private const val KEY_LAST_AUTO_CHECK = "last_auto_check_ms"

    const val EXTRA_VERSION = "com.iamfaizankhalid.eyecare.extra.UPDATE_VERSION"
    const val ACTION_INSTALL_UPDATE = "com.iamfaizankhalid.eyecare.action.INSTALL_UPDATE"
    const val ACTION_UPDATE_LATER = "com.iamfaizankhalid.eyecare.action.UPDATE_LATER"
    const val ACTION_UPDATE_SKIP = "com.iamfaizankhalid.eyecare.action.UPDATE_SKIP"
    const val NOTIFICATION_ID = 2
    private const val CHANNEL_ID = "updates"

    data class Release(
        val versionName: String,
        val tag: String,
        val assetName: String,
        val downloadUrl: String,
        val pageUrl: String,
    )

    sealed class CheckResult {
        data class Available(val release: Release) : CheckResult()
        data class Ready(val release: Release) : CheckResult()
        data class UpToDate(val version: String) : CheckResult()
        data class Error(val message: String) : CheckResult()
        object Busy : CheckResult()
    }

    enum class Phase { IDLE, CHECKING, AVAILABLE, DOWNLOADING, READY, UP_TO_DATE, ERROR }

    @Volatile
    var phase: Phase = Phase.IDLE
        private set

    @Volatile
    var phaseVersion: String? = null
        private set

    @Volatile
    var phaseMessage: String? = null
        private set

    private val busy = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())

    fun isBusy(): Boolean = busy.get()

    // ---------------------------------------------------------------------------------------------
    // Preferences
    // ---------------------------------------------------------------------------------------------

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isAutoUpdateEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_AUTO, true)

    fun setAutoUpdateEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_AUTO, enabled).commit()
    }

    fun skippedVersion(context: Context): String? =
        prefs(context).getString(KEY_SKIPPED, null)

    fun postponedVersion(context: Context): String? =
        prefs(context).getString(KEY_POSTPONED, null)

    fun currentVersion(context: Context): String = runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName
    }.getOrNull().orEmpty().ifBlank { "0" }

    fun updateFile(context: Context): File =
        File(File(context.applicationContext.filesDir, "updates"), "update.apk")

    private fun partFile(context: Context): File =
        File(File(context.applicationContext.filesDir, "updates"), "update.apk.part")

    // ---------------------------------------------------------------------------------------------
    // Public state helpers
    // ---------------------------------------------------------------------------------------------

    fun cleanupAfterInstall(context: Context) {
        val app = context.applicationContext
        val p = prefs(app)
        val current = currentVersion(app)
        val downloaded = p.getString(KEY_DOWNLOADED, null)
        if (downloaded != null && compareVersions(current, downloaded) >= 0) {
            updateFile(app).delete()
            partFile(app).delete()
            val editor = p.edit()
                .remove(KEY_DOWNLOADED)
                .remove(KEY_NOTIFIED)
                .remove(KEY_POSTPONED)
            val skipped = p.getString(KEY_SKIPPED, null)
            if (skipped != null && compareVersions(current, skipped) >= 0) {
                editor.remove(KEY_SKIPPED)
            }
            editor.commit()
            if (phase == Phase.READY && phaseVersion == downloaded) {
                phase = Phase.IDLE
                phaseVersion = null
                phaseMessage = null
            }
        } else if (downloaded != null && !updateFile(app).exists()) {
            p.edit().remove(KEY_DOWNLOADED).remove(KEY_NOTIFIED).commit()
            if (phase == Phase.READY && phaseVersion == downloaded) {
                phase = Phase.IDLE
                phaseVersion = null
            }
        }
    }

    /** Restores a previously downloaded APK into the in-memory UI state. */
    fun loadReadyIfNeeded(context: Context) {
        if (busy.get()) return
        val app = context.applicationContext
        cleanupAfterInstall(app)
        val downloaded = prefs(app).getString(KEY_DOWNLOADED, null)
        if (downloaded != null && updateFile(app).exists()) {
            if (phase != Phase.READY || phaseVersion != downloaded) {
                phase = Phase.READY
                phaseVersion = downloaded
                phaseMessage = null
            }
        } else if (phase == Phase.READY) {
            phase = Phase.IDLE
            phaseVersion = null
        }
    }

    fun readyRelease(context: Context): Release? {
        val app = context.applicationContext
        val version = prefs(app).getString(KEY_DOWNLOADED, null) ?: return null
        if (!updateFile(app).exists()) return null
        return Release(
            versionName = version,
            tag = "v$version",
            assetName = "update.apk",
            downloadUrl = "",
            pageUrl = RELEASES_URL,
        )
    }

    fun maybeAutoCheck(context: Context, force: Boolean = false) {
        val app = context.applicationContext
        if (!isAutoUpdateEnabled(app)) return
        if (busy.get()) return
        val now = System.currentTimeMillis()
        val last = prefs(app).getLong(KEY_LAST_AUTO_CHECK, 0L)
        if (!force && now >= last && now - last < AUTO_CHECK_INTERVAL_MS) return
        prefs(app).edit().putLong(KEY_LAST_AUTO_CHECK, now).commit()
        checkForUpdates(app, callback = null)
    }

    // ---------------------------------------------------------------------------------------------
    // Check and download
    // ---------------------------------------------------------------------------------------------

    fun checkForUpdates(context: Context, callback: ((CheckResult) -> Unit)?) {
        val app = context.applicationContext
        if (!busy.compareAndSet(false, true)) {
            callback?.let { cb -> mainHandler.post { cb(CheckResult.Busy) } }
            return
        }
        phase = Phase.CHECKING
        phaseVersion = null
        phaseMessage = null

        Thread {
            var result: CheckResult
            try {
                result = doCheck(
                    app,
                    notifyOnReady = callback == null,
                    respectSkipped = callback == null,
                )
            } catch (t: Throwable) {
                Log.w(TAG, "Update check failed", t)
                val message = friendlyError(t)
                phase = Phase.ERROR
                phaseMessage = message
                result = CheckResult.Error(message)
            } finally {
                busy.set(false)
            }
            callback?.let { cb -> mainHandler.post { cb(result) } }
        }.start()
    }

    fun downloadRelease(
        context: Context,
        release: Release,
        callback: ((CheckResult) -> Unit)?,
    ) {
        val app = context.applicationContext
        if (!busy.compareAndSet(false, true)) {
            callback?.let { cb -> mainHandler.post { cb(CheckResult.Busy) } }
            return
        }
        phase = Phase.DOWNLOADING
        phaseVersion = release.versionName
        phaseMessage = null

        Thread {
            var result: CheckResult
            try {
                result = downloadInternal(app, release, notifyOnReady = callback == null)
            } catch (t: Throwable) {
                Log.w(TAG, "Update download failed", t)
                val message = friendlyError(t)
                partFile(app).delete()
                updateFile(app).delete()
                prefs(app).edit().remove(KEY_DOWNLOADED).remove(KEY_NOTIFIED).commit()
                phase = Phase.ERROR
                phaseMessage = message
                result = CheckResult.Error(message)
            } finally {
                busy.set(false)
            }
            callback?.let { cb -> mainHandler.post { cb(result) } }
        }.start()
    }

    private fun doCheck(
        app: Context,
        notifyOnReady: Boolean,
        respectSkipped: Boolean,
    ): CheckResult {
        cleanupAfterInstall(app)
        val current = currentVersion(app)
        val latest = fetchLatestRelease(current)
        if (latest == null || compareVersions(latest.versionName, current) <= 0) {
            val existing = readyRelease(app)
            if (existing != null && compareVersions(existing.versionName, current) > 0) {
                phase = Phase.READY
                phaseVersion = existing.versionName
                phaseMessage = null
                return CheckResult.Ready(existing)
            }
            phase = Phase.UP_TO_DATE
            phaseVersion = current
            phaseMessage = null
            return CheckResult.UpToDate(current)
        }

        val skipped = skippedVersion(app)
        if (respectSkipped && skipped != null && compareVersions(latest.versionName, skipped) == 0) {
            discardDownloaded(app)
            phase = Phase.UP_TO_DATE
            phaseVersion = current
            phaseMessage = null
            return CheckResult.UpToDate(current)
        }

        val existing = readyRelease(app)
        if (existing != null && compareVersions(existing.versionName, latest.versionName) == 0) {
            phase = Phase.READY
            phaseVersion = latest.versionName
            phaseMessage = null
            val notified = prefs(app).getString(KEY_NOTIFIED, null)
            val postponed = postponedVersion(app)
            if (notifyOnReady && notified != latest.versionName && postponed != latest.versionName) {
                notifyReady(app, latest)
            }
            return CheckResult.Ready(latest)
        }

        if (!isAutoUpdateEnabled(app)) {
            phase = Phase.AVAILABLE
            phaseVersion = latest.versionName
            phaseMessage = null
            return CheckResult.Available(latest)
        }

        phase = Phase.DOWNLOADING
        phaseVersion = latest.versionName
        phaseMessage = null
        return try {
            downloadInternal(app, latest, notifyOnReady)
        } catch (t: Throwable) {
            Log.w(TAG, "Update download failed", t)
            val message = friendlyError(t)
            partFile(app).delete()
            updateFile(app).delete()
            prefs(app).edit().remove(KEY_DOWNLOADED).remove(KEY_NOTIFIED).commit()
            phase = Phase.ERROR
            phaseMessage = message
            CheckResult.Error(message)
        }
    }

    private fun downloadInternal(app: Context, release: Release, notifyOnReady: Boolean): CheckResult {
        val file = updateFile(app)
        val part = partFile(app)
        file.parentFile?.mkdirs()
        part.delete()
        file.delete()
        prefs(app).edit().remove(KEY_DOWNLOADED).remove(KEY_NOTIFIED).commit()

        try {
            downloadTo(release.downloadUrl, part)
            if (part.length() <= 0L) throw IOException("Downloaded file is empty")
            if (file.exists()) file.delete()
            if (!part.renameTo(file)) {
                part.inputStream().use { input ->
                    FileOutputStream(file).use { output -> input.copyTo(output) }
                }
                part.delete()
            }
            if (file.length() <= 0L) throw IOException("Downloaded file is empty")
        } catch (t: Throwable) {
            part.delete()
            file.delete()
            throw t
        }

        val editor = prefs(app).edit()
            .putString(KEY_DOWNLOADED, release.versionName)
            .remove(KEY_POSTPONED)
            .remove(KEY_NOTIFIED)
        val skipped = prefs(app).getString(KEY_SKIPPED, null)
        if (skipped != null && compareVersions(release.versionName, skipped) > 0) {
            editor.remove(KEY_SKIPPED)
        }
        editor.commit()

        phase = Phase.READY
        phaseVersion = release.versionName
        phaseMessage = null
        if (notifyOnReady) notifyReady(app, release)
        return CheckResult.Ready(release)
    }

    // ---------------------------------------------------------------------------------------------
    // GitHub release lookup
    // ---------------------------------------------------------------------------------------------

    private fun fetchLatestRelease(current: String): Release? {
        return try {
            fetchViaApi(current)
        } catch (t: Throwable) {
            Log.w(TAG, "GitHub API check failed, using releases feed: ${t.message}")
            fetchViaAtom(current)
        }
    }

    private fun fetchViaApi(current: String): Release? {
        val conn = openConnection(API_URL)
        conn.setRequestProperty("Accept", "application/vnd.github+json")
        conn.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        try {
            val code = conn.responseCode
            if (code != HttpURLConnection.HTTP_OK) {
                throw IOException("GitHub API HTTP $code")
            }
            val body = conn.inputStream.bufferedReader().use { it.readText() }
            val releases = JSONArray(body)
            var best: Release? = null
            for (i in 0 until releases.length()) {
                val obj = releases.optJSONObject(i) ?: continue
                if (obj.optBoolean("draft", false) || obj.optBoolean("prerelease", false)) continue
                val tag = obj.optString("tag_name").trim()
                if (tag.isEmpty()) continue
                val version = normalizeVersion(tag)
                if (compareVersions(version, current) <= 0) continue
                val assets = obj.optJSONArray("assets") ?: continue
                var releaseUrl: String? = null
                var debugUrl: String? = null
                for (j in 0 until assets.length()) {
                    val asset = assets.optJSONObject(j) ?: continue
                    val name = asset.optString("name")
                    val url = asset.optString("browser_download_url")
                    if (name == "app-release.apk" && url.isNotBlank()) releaseUrl = url
                    if (name == "app-debug.apk" && url.isNotBlank()) debugUrl = url
                }
                val assetName: String
                val downloadUrl: String
                if (!releaseUrl.isNullOrBlank()) {
                    assetName = "app-release.apk"
                    downloadUrl = releaseUrl
                } else if (!debugUrl.isNullOrBlank()) {
                    assetName = "app-debug.apk"
                    downloadUrl = debugUrl
                } else {
                    continue
                }
                val candidate = Release(
                    versionName = version,
                    tag = tag,
                    assetName = assetName,
                    downloadUrl = downloadUrl,
                    pageUrl = obj.optString("html_url", "$RELEASES_URL/tag/$tag"),
                )
                if (best == null || compareVersions(candidate.versionName, best.versionName) > 0) {
                    best = candidate
                }
            }
            return best
        } finally {
            conn.disconnect()
        }
    }

    private fun fetchViaAtom(current: String): Release? {
        val candidates = mutableListOf<Pair<String, String>>()
        val conn = openConnection(ATOM_URL)
        conn.setRequestProperty("Accept", "application/atom+xml, application/xml, text/xml")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("GitHub releases feed HTTP $code")
            val parser = Xml.newPullParser()
            parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            parser.setInput(conn.inputStream, null)
            var event = parser.eventType
            var inEntry = false
            var title = ""
            var link = ""
            while (event != XmlPullParser.END_DOCUMENT) {
                when (event) {
                    XmlPullParser.START_TAG -> when (parser.name) {
                        "entry" -> {
                            inEntry = true
                            title = ""
                            link = ""
                        }

                        "title" -> if (inEntry) title = parser.nextText().trim()
                        "link" -> if (inEntry) {
                            val rel = parser.getAttributeValue(null, "rel")
                            val href = parser.getAttributeValue(null, "href")
                            if (!href.isNullOrBlank() && (rel == "alternate" || href.contains("/releases/tag/"))) {
                                link = href
                            }
                        }
                    }

                    XmlPullParser.END_TAG -> if (parser.name == "entry") {
                        inEntry = false
                        val tag = tagFromEntry(title, link)
                        if (tag != null) {
                            val version = normalizeVersion(tag)
                            if (compareVersions(version, current) > 0) {
                                candidates.add(version to tag)
                            }
                        }
                    }
                }
                event = parser.next()
            }
        } finally {
            conn.disconnect()
        }

        val sorted = candidates
            .distinctBy { it.first }
            .sortedWith { a, b -> compareVersions(b.first, a.first) }
        for ((version, tag) in sorted) {
            val pageUrl = "$RELEASES_URL/tag/$tag"
            val releaseUrl = "$DOWNLOAD_BASE/$tag/app-release.apk"
            if (assetExists(releaseUrl)) {
                return Release(version, tag, "app-release.apk", releaseUrl, pageUrl)
            }
            val debugUrl = "$DOWNLOAD_BASE/$tag/app-debug.apk"
            if (assetExists(debugUrl)) {
                return Release(version, tag, "app-debug.apk", debugUrl, pageUrl)
            }
        }
        return null
    }

    private fun tagFromEntry(title: String, link: String): String? {
        val fromLink = link.substringAfter("/releases/tag/", "").trim()
        if (fromLink.isNotEmpty()) {
            return runCatching { URLDecoder.decode(fromLink, "UTF-8") }.getOrDefault(fromLink)
        }
        if (title.isNotEmpty()) return title
        return null
    }

    private fun assetExists(url: String): Boolean {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = "HEAD"
        conn.instanceFollowRedirects = false
        conn.connectTimeout = 15_000
        conn.readTimeout = 15_000
        conn.setRequestProperty("User-Agent", USER_AGENT)
        return try {
            conn.responseCode in 200..399
        } catch (_: Throwable) {
            false
        } finally {
            conn.disconnect()
        }
    }

    private fun normalizeVersion(tag: String): String =
        tag.trim().removePrefix("v").removePrefix("V")

    fun compareVersions(a: String, b: String): Int {
        val left = versionParts(a)
        val right = versionParts(b)
        val count = max(left.size, right.size)
        for (i in 0 until count) {
            val x = left.getOrElse(i) { 0 }
            val y = right.getOrElse(i) { 0 }
            if (x != y) return x.compareTo(y)
        }
        return 0
    }

    private fun versionParts(version: String): List<Int> {
        val core = version.trim()
            .removePrefix("v")
            .removePrefix("V")
            .substringBefore("-")
            .substringBefore("+")
        return core.split(".").map { it.toIntOrNull() ?: 0 }
    }

    // ---------------------------------------------------------------------------------------------
    // Network helpers
    // ---------------------------------------------------------------------------------------------

    private fun openConnection(url: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = true
            connectTimeout = 20_000
            readTimeout = 30_000
            setRequestProperty("User-Agent", USER_AGENT)
        }

    private fun downloadTo(url: String, destination: File) {
        val conn = openConnection(url)
        conn.requestMethod = "GET"
        conn.readTimeout = 60_000
        conn.setRequestProperty("Accept", "application/octet-stream")
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IOException("Download failed (HTTP $code)")
            val expected = conn.contentLengthLong
            var total = 0L
            conn.inputStream.use { input ->
                FileOutputStream(destination).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        total += read
                    }
                    output.flush()
                }
            }
            if (expected > 0L && total != expected) {
                throw IOException("Incomplete download")
            }
        } finally {
            conn.disconnect()
        }
    }

    private fun friendlyError(t: Throwable): String {
        val raw = t.message?.trim().orEmpty()
        return when {
            raw.contains("HTTP 403", ignoreCase = true) ||
                raw.contains("rate limit", ignoreCase = true) ->
                "GitHub is busy right now. Try again later."
            raw.contains("UnknownHost", ignoreCase = true) ||
                raw.contains("Unable to resolve host", ignoreCase = true) ||
                raw.contains("Failed to connect", ignoreCase = true) ||
                raw.contains("timed out", ignoreCase = true) ||
                raw.contains("timeout", ignoreCase = true) ->
                "Check your internet connection and try again."
            raw.contains("Incomplete download", ignoreCase = true) ||
                raw.contains("empty", ignoreCase = true) ->
                "The download didn't finish. Try again."
            else -> "Something went wrong. Try again."
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Notifications and downloaded-update lifecycle
    // ---------------------------------------------------------------------------------------------

    fun postponeUpdate(context: Context, version: String) {
        val app = context.applicationContext
        prefs(app).edit().putString(KEY_POSTPONED, version).commit()
        cancelNotification(app)
    }

    fun skipVersion(context: Context, version: String) {
        val app = context.applicationContext
        discardDownloaded(app)
        prefs(app).edit()
            .putString(KEY_SKIPPED, version)
            .remove(KEY_POSTPONED)
            .commit()
        cancelNotification(app)
        phase = Phase.IDLE
        phaseVersion = null
        phaseMessage = null
    }

    private fun discardDownloaded(context: Context) {
        val app = context.applicationContext
        updateFile(app).delete()
        partFile(app).delete()
        prefs(app).edit()
            .remove(KEY_DOWNLOADED)
            .remove(KEY_NOTIFIED)
            .commit()
    }

    fun installIntent(context: Context): Intent {
        val app = context.applicationContext
        val uri = Uri.parse("content://${app.packageName}.updates/update.apk")
        return Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    fun cancelNotification(context: Context) {
        runCatching {
            context.applicationContext.getSystemService(NotificationManager::class.java)
                ?.cancel(NOTIFICATION_ID)
        }
    }

    fun notifyReady(context: Context, release: Release) {
        val app = context.applicationContext
        val manager = app.getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "App updates",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Tells you when an EyeCare update has been downloaded."
        }
        manager.createNotificationChannel(channel)

        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val openIntent = Intent(app, MainActivity::class.java).apply {
            action = "com.iamfaizankhalid.eyecare.action.OPEN_UPDATE"
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_VERSION, release.versionName)
        }
        val openPending = PendingIntent.getActivity(app, 100, openIntent, flags)

        val installIntent = Intent(app, MainActivity::class.java).apply {
            action = ACTION_INSTALL_UPDATE
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(EXTRA_VERSION, release.versionName)
        }
        val installPending = PendingIntent.getActivity(app, 101, installIntent, flags)

        val laterIntent = Intent(app, UpdateActionReceiver::class.java).apply {
            action = ACTION_UPDATE_LATER
            putExtra(EXTRA_VERSION, release.versionName)
        }
        val laterPending = PendingIntent.getBroadcast(app, 102, laterIntent, flags)

        val skipIntent = Intent(app, UpdateActionReceiver::class.java).apply {
            action = ACTION_UPDATE_SKIP
            putExtra(EXTRA_VERSION, release.versionName)
        }
        val skipPending = PendingIntent.getBroadcast(app, 103, skipIntent, flags)

        val text = "EyeCare v${release.versionName} is ready to install."
        val notification = Notification.Builder(app, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_eye)
            .setContentTitle("EyeCare update ready")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openPending)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(app, R.drawable.ic_stat_eye),
                    "Install",
                    installPending,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(app, R.drawable.ic_stat_eye),
                    "Later",
                    laterPending,
                ).build(),
            )
            .addAction(
                Notification.Action.Builder(
                    Icon.createWithResource(app, R.drawable.ic_stat_eye),
                    "Skip this version",
                    skipPending,
                ).build(),
            )
            .build()
        runCatching { manager.notify(NOTIFICATION_ID, notification) }
        prefs(app).edit().putString(KEY_NOTIFIED, release.versionName).commit()
    }
}
