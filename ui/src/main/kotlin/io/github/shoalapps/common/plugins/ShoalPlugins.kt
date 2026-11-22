package io.github.shoalapps.common.plugins

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.ContentObserver
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Where an app's plugins come from. Shoal keeps the shared copy and hands it out through
 * [ShoalPluginsProvider] (only to apps signed with the same key); each app follows it live and
 * can change it too. Without Shoal, the app keeps its own copy, so plugins still work.
 */
object ShoalPlugins {
    private const val PREFS = "shoal_plugins"
    private const val KEY = "json"

    private val _state = MutableStateFlow(Plugins())
    val state: StateFlow<Plugins> = _state.asStateFlow()

    private val _fromShoal = MutableStateFlow(false)
    /** Whether these are Shoal's shared plugins (rather than this app's own copy). */
    val fromShoal: StateFlow<Boolean> = _fromShoal.asStateFlow()

    private var app: Context? = null
    private var watching = false

    /** Shoal's package, debug builds pairing with Shoal's debug build. */
    fun shoalPackage(context: Context) =
        "io.github.shoalapps.shoal" + if (context.packageName.endsWith(".debug")) ".debug" else ""

    fun uri(context: Context): Uri = Uri.parse("content://${shoalPackage(context)}.plugins/all")

    /** Shoal itself keeps the shared copy; every other app asks it. */
    private fun isShoal(context: Context) = context.packageName == shoalPackage(context)

    /** Call once from Application.onCreate. Cheap: one preference read, then one provider query. */
    fun init(context: Context) {
        val c = context.applicationContext
        app = c
        _state.value = Plugins.fromJson(c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null))
        refresh()
        if (!watching && !isShoal(c)) {
            watching = true
            runCatching {
                c.contentResolver.registerContentObserver(uri(c), false, object : ContentObserver(Handler(Looper.getMainLooper())) {
                    override fun onChange(selfChange: Boolean) = refresh()
                })
            }
        }
    }

    /** Picks up Shoal's copy, if Shoal is installed. Apps also call it when they come back to the front. */
    fun refresh() {
        val c = app ?: return
        if (isShoal(c)) return
        val shared = readShoal(c)
        _fromShoal.value = shared != null
        if (shared != null && shared != _state.value) {
            _state.value = shared
            saveLocal(c, shared)
        }
    }

    /** Changes the plugins: in Shoal (so every app follows) when it's installed, here otherwise. */
    fun update(change: (Plugins) -> Plugins) {
        val c = app ?: return
        val next = change(_state.value)
        _state.value = next
        saveLocal(c, next)
        if (isShoal(c)) {
            c.contentResolver.notifyChange(uri(c), null)
        } else if (_fromShoal.value) {
            val ok = runCatching {
                c.contentResolver.update(uri(c), ContentValues().apply { put(KEY, next.toJson()) }, null, null) > 0
            }.getOrDefault(false)
            if (!ok) _fromShoal.value = false
        }
    }

    /** Opens Shoal's plugins page, or returns false if Shoal isn't installed. */
    fun openInShoal(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_VIEW, Uri.parse("shoal://plugins")).setPackage(shoalPackage(context))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
        true
    }.getOrDefault(false)

    private fun readShoal(c: Context): Plugins? = runCatching {
        c.contentResolver.query(uri(c), null, null, null, null)?.use { cur ->
            if (cur.moveToFirst()) Plugins.fromJson(cur.getString(0)) else null
        }
    }.getOrNull()

    private fun saveLocal(c: Context, p: Plugins) {
        c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, p.toJson()).apply()
    }

    internal fun hostRead(c: Context): String {
        if (app == null) init(c)
        return _state.value.toJson()
    }

    internal fun hostWrite(c: Context, json: String) {
        if (app == null) init(c)
        update { Plugins.fromJson(json) }
    }
}

/**
 * Shoal's side: content://<shoal>.plugins/all is one row of JSON, and an update with a "json"
 * value replaces it. Declared only in Shoal's manifest, behind the same-key accounts permission.
 */
class ShoalPluginsProvider : ContentProvider() {
    override fun onCreate() = true

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, args: Array<out String>?, sort: String?): Cursor =
        MatrixCursor(arrayOf("json")).apply { addRow(arrayOf(ShoalPlugins.hostRead(context!!))) }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int {
        val json = values?.getAsString("json") ?: return 0
        ShoalPlugins.hostWrite(context!!, json)
        return 1
    }

    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, selection: String?, args: Array<out String>?) = 0
}
