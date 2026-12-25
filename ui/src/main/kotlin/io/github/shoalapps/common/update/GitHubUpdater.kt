package io.github.shoalapps.common.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File

/** A published build: its number (also the version code), the APK and its release page. */
data class AppRelease(val build: Int, val apkUrl: String, val pageUrl: String)

/** The build number in a release tag like "build-23", or null for anything else. */
fun buildOf(tagOrUrl: String): Int? = Regex("""build-(\d+)""").find(tagOrUrl)?.groupValues?.get(1)?.toIntOrNull()

/**
 * Follows [url] to the release it leads to; [next] gives the address a page redirects to, or null.
 * A renamed organisation or repository answers with its new address first and the release only
 * after that, so the download comes from wherever the release really is. Only GitHub is followed.
 */
internal fun releaseAt(url: String, asset: String, next: (String) -> String?): AppRelease? {
    var page = url
    repeat(MAX_REDIRECTS) {
        page = next(page) ?: return null
        if (!page.startsWith("https://github.com/")) return null
        val (repo, tag) = page.split("/releases/tag/", limit = 2).takeIf { it.size == 2 } ?: return@repeat
        val build = buildOf(tag) ?: return null
        return AppRelease(build, "$repo/releases/download/$tag/$asset", page)
    }
    return null
}

/** Where a release keeps its smaller APK for one processor type: ".../App.apk" is ".../App-arm64-v8a.apk". */
internal fun apkFor(abi: String, apkUrl: String): String = apkUrl.removeSuffix(".apk") + "-$abi.apk"

/** Enough for a couple of renames, then the release itself. */
private const val MAX_REDIRECTS = 5

/**
 * Keeps an app up to date from its GitHub Releases. Every push to main publishes a build tagged
 * `build-<number>`, whose number is also the app's version code, so comparing them is enough.
 * [repo] is the repository's address and [asset] the APK's file name on each release.
 *
 * The app supplies OkHttp; this library only builds against it.
 */
open class GitHubUpdater(private val repo: String, private val asset: String) {
    fun buildOf(tagOrUrl: String): Int? = io.github.shoalapps.common.update.buildOf(tagOrUrl)

    fun currentBuild(context: Context): Int = runCatching {
        PackageInfoCompat.getLongVersionCode(context.packageManager.getPackageInfo(context.packageName, 0)).toInt()
    }.getOrDefault(0)

    /** Development builds have their own package and are never offered release updates. */
    fun canUpdate(context: Context) = !context.packageName.endsWith(".debug")

    /**
     * Finds the latest release from the redirect github.com/…/releases/latest sends,
     * which isn't subject to the API's rate limits.
     */
    suspend fun latest(http: OkHttpClient): AppRelease? = withContext(Dispatchers.IO) {
        val client = http.newBuilder().followRedirects(false).followSslRedirects(false).build()
        releaseAt("$repo/releases/latest", asset) { url ->
            client.newCall(Request.Builder().url(url).head().build()).execute().use { it.header("Location") }
        }
    }

    /**
     * Downloads the APK into the cache, reporting progress from 0 to 1. A release may hold smaller
     * APKs for each processor type beside the one for every phone (see [apkFor]); this phone's is
     * used when it's there.
     */
    suspend fun download(http: OkHttpClient, release: AppRelease, dir: File, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val out = File(dir, "update-${release.build}.apk")
            // Only a whole download gets the real name; earlier updates aren't needed any more.
            dir.listFiles { f -> f.name.matches(OLD_DOWNLOAD) }?.forEach { it.delete() }
            val partial = File(dir, "${out.name}.part")
            fun ask(url: String) = http.newCall(Request.Builder().url(url).build()).execute()
            val own = Build.SUPPORTED_ABIS.firstOrNull()?.let { ask(apkFor(it, release.apkUrl)) }
            val answer = if (own?.isSuccessful == true) own else {
                own?.close()
                ask(release.apkUrl)
            }
            answer.use { resp ->
                check(resp.isSuccessful) { "Download failed (${resp.code})" }
                val body = resp.body ?: error("Empty download")
                val total = body.contentLength().takeIf { it > 0 }
                partial.outputStream().use { sink ->
                    body.byteStream().use { src ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            ensureActive()
                            val n = src.read(buf)
                            if (n < 0) break
                            sink.write(buf, 0, n)
                            done += n
                            if (total != null) onProgress(done.toFloat() / total)
                        }
                        check(total == null || done == total) { "The download was cut short" }
                    }
                }
            }
            check(partial.renameTo(out)) { "Couldn't save the download" }
            out
        }

    /**
     * Hands the APK to Android's installer. Android asks the user to confirm, and only accepts it
     * if it is signed with the same key as the installed app.
     */
    fun install(context: Context, apk: File) {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { sink ->
                    apk.inputStream().use { it.copyTo(sink) }
                    session.fsync(sink)
                }
                val callback = PendingIntent.getBroadcast(
                    context,
                    id,
                    Intent(context, InstallResultReceiver::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(callback.intentSender)
            }
        } catch (e: Exception) {
            // Android keeps unfinished sessions, and their copy of the APK, until they're abandoned.
            runCatching { installer.abandonSession(id) }
            throw e
        }
    }

    private companion object {
        val OLD_DOWNLOAD = Regex("""update-\d+\.apk(\.part)?""")
    }
}

/** Shows Android's install confirmation when the installer asks for it. Declared in this library's manifest. */
class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE) == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT) ?: return
            context.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
