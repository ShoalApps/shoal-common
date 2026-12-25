package io.github.shoalapps.common.reports

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.view.ViewGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ComposeView
import androidx.core.view.WindowCompat
import io.sentry.Sentry
import io.sentry.android.core.SentryAndroid

/**
 * Error reports, only with your agreement. Crashes and errors go to Cuttle Apps' Sentry project so bugs
 * can be fixed: the error, the app and Android version and the phone model. No account details,
 * no names, no history, no screenshots, no IP address kept. Off unless you say yes.
 * See https://shoalapps.github.io/privacy.html
 *
 * The app supplies Sentry (io.sentry:sentry-android); this library only builds against it, so apps
 * without error reports don't carry it.
 */
class ErrorReports(private val config: Config) {
    /**
     * [tag] names the app in reports ("shoal", "swordfish"…). [translate] localises the consent
     * dialog's text, which the app passes in English so its catalogue extractor finds it.
     */
    class Config(
        val dsn: String,
        val tag: String,
        val versionName: String,
        val debug: Boolean,
        val translate: (String) -> String,
        val askTitle: String,
        val askMessage: String,
        val sendLabel: String,
        val declineLabel: String,
        val privacyLabel: String,
        val privacyUrl: String = PRIVACY_URL,
    )

    /** Whether reports are on (for the Settings switch). */
    var enabled by mutableStateOf(false)
        private set

    /** Reporting is only possible in builds made with Cuttle Apps' Sentry address. */
    val available get() = config.dsn.isNotBlank()

    private fun prefs(c: Context) = c.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun init(app: Application) {
        enabled = available && prefs(app).getBoolean("consent", false)
        if (enabled) start(app)
    }

    private fun start(app: Context) {
        SentryAndroid.init(app) { o ->
            o.dsn = config.dsn
            o.isSendDefaultPii = false
            o.isAttachScreenshot = false
            o.isAttachViewHierarchy = false
            o.isEnableUserInteractionBreadcrumbs = false
            o.isEnableUserInteractionTracing = false
            o.maxBreadcrumbs = 30
            o.release = config.tag + "@" + config.versionName
            o.environment = if (config.debug) "debug" else "release"
            o.setTag("app", config.tag)
            // Strip anything that could identify the person, and give a blank address so Sentry
            // can't guess a location from the connection.
            o.setBeforeSend { event, _ ->
                event.user = io.sentry.protocol.User().apply { ipAddress = "0.0.0.0" }
                event.serverName = null
                event
            }
        }
    }

    fun setEnabled(context: Context, on: Boolean) {
        prefs(context).edit().putBoolean("consent", on).putBoolean("asked", true).apply()
        enabled = on && available
        if (enabled) start(context.applicationContext) else Sentry.close()
    }

    /** A handled error worth knowing about (does nothing unless reports are on). */
    fun report(e: Throwable) { if (enabled) Sentry.captureException(e) }

    /** Asks once, on first launch: send error reports? */
    fun askOnce(activity: Activity) {
        if (!available || prefs(activity).getBoolean("asked", false)) return
        // Waits until the app's own screen is up: setContent would otherwise take over this view.
        activity.window.decorView.post {
            if (activity.isFinishing || activity.isDestroyed) return@post
            val view = ComposeView(activity)
            view.setContent {
                var open by remember { mutableStateOf(true) }
                if (open) Question(
                    activity,
                    onAnswer = { send -> open = false; setEnabled(activity, send) },
                )
            }
            activity.addContentView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
    }

    @Composable
    private fun Question(activity: Activity, onAnswer: (Boolean) -> Unit) {
        val t = config.translate
        // The apps set their status bar icons from their own theme, so this follows a light or dark
        // choice made in the app's settings as well as the phone's.
        val dark = remember { !WindowCompat.getInsetsController(activity.window, activity.window.decorView).isAppearanceLightStatusBars }
        val colours = when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> if (dark) dynamicDarkColorScheme(activity) else dynamicLightColorScheme(activity)
            dark -> darkColorScheme()
            else -> lightColorScheme()
        }
        MaterialTheme(colorScheme = colours) {
            AlertDialog(
                onDismissRequest = {}, // Needs an answer.
                title = { Text(t(config.askTitle)) },
                text = { Text(t(config.askMessage), Modifier.verticalScroll(rememberScrollState())) },
                confirmButton = { TextButton(onClick = { onAnswer(true) }) { Text(t(config.sendLabel)) } },
                dismissButton = {
                    TextButton(onClick = {
                        runCatching { activity.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(config.privacyUrl))) }
                    }) { Text(t(config.privacyLabel)) }
                    TextButton(onClick = { onAnswer(false) }) { Text(t(config.declineLabel)) }
                },
            )
        }
    }

    companion object {
        /** Kept from the apps' own copies, so consent already given carries over. */
        const val PREFS = "telemetry"
        const val PRIVACY_URL = "https://shoalapps.github.io/privacy.html"
    }
}
