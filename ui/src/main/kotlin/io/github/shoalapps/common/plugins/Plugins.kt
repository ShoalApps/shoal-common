package io.github.shoalapps.common.plugins

import androidx.compose.runtime.staticCompositionLocalOf
import org.json.JSONArray
import org.json.JSONObject

/*
 * Plugins: things no Shoal app needs, chosen once in Shoal and shared by every app. Looks for the
 * seek bar and loaders, colour themes, a look that matches the official apps, and a few silly
 * extras. Each app reads them through [ShoalPlugins]; without Shoal installed, an app keeps its
 * own copy and shows the same settings itself.
 */

/** How a seek bar's track is drawn. Every style keeps the same thumb, touch target and gestures. */
enum class SeekBarStyle(val title: String, val body: String) {
    WAVY("Wavy", "Material 3 Expressive's wave, rippling while it plays"),
    FISH("Fishbar", "Little fish leap out of the water you've played"),
    CLASSIC("Classic", "A thin flat bar with a round thumb, like the official apps"),
    BUBBLES("Bubbles", "Bubbles rise out of what you've played"),
    RAINBOW("Rainbow", "A shimmering rainbow trail. No reason."),
}

/** What spins while something loads. */
enum class LoaderStyle(val title: String, val body: String) {
    FISH("Fish", "A fish chasing its bubbles round and round"),
    EXPRESSIVE("Shapes", "Material 3 Expressive's morphing shapes"),
}

/**
 * The overall look. [OFFICIAL] makes an app look like the service's own app (Angelfish like
 * YouTube's, Butterflyfish like Bluesky's): its colours, flat controls and layout. Apps without
 * an official counterpart ignore it.
 */
enum class Look(val title: String, val body: String) {
    SHOAL("Shoal", "Material 3 Expressive, in the app's own colours"),
    OFFICIAL("Official", "Looks like the service's own app"),
}

/** Colour themes. [APP] keeps each app's own colour choice (wallpaper colours or its own palette). */
enum class ThemePack(val title: String, val body: String, val seed: Long) {
    APP("App's own", "Each app's colour setting", 0),
    OCEAN("Ocean", "Deep blues and sea-glass greens", 0xFF1F6FB2),
    CORAL("Coral", "Warm pinks and oranges", 0xFFE5645A),
    KELP("Kelp", "Mossy greens", 0xFF4C7A34),
    LAGOON("Lagoon", "Bright turquoise", 0xFF00A3A3),
    SUNSET("Sunset", "Gold fading to purple", 0xFFE08A1E),
    ABYSS("Abyss", "Pure black with glowing blue, kind to OLED screens", 0xFF3D7BFF),
}

/** Extras that are entirely unnecessary. */
enum class Extra(val title: String, val body: String) {
    BUBBLE_TAPS("Bubbly taps", "Every tap lets a small bubble rise"),
    PUFFER_LIKES("Puffer likes", "Like something and its button puffs up like a pufferfish"),
    AQUARIUM("Aquarium", "Fish swim through empty pages"),
}

data class Plugins(
    val seekBar: SeekBarStyle = SeekBarStyle.WAVY,
    val loader: LoaderStyle = LoaderStyle.FISH,
    val look: Look = Look.SHOAL,
    val theme: ThemePack = ThemePack.APP,
    val extras: Set<Extra> = emptySet(),
) {
    fun has(extra: Extra) = extra in extras
    fun with(extra: Extra, on: Boolean) = copy(extras = if (on) extras + extra else extras - extra)

    fun toJson(): String = JSONObject()
        .put("seekBar", seekBar.name)
        .put("loader", loader.name)
        .put("look", look.name)
        .put("theme", theme.name)
        .put("extras", JSONArray(extras.map { it.name }))
        .toString()

    companion object {
        /** Unknown names (from a newer or older Shoal) fall back to the defaults, never fail. */
        fun fromJson(json: String?): Plugins {
            if (json.isNullOrBlank()) return Plugins()
            return runCatching {
                val o = JSONObject(json)
                val extras = o.optJSONArray("extras")
                Plugins(
                    seekBar = enumOr(o.optString("seekBar"), SeekBarStyle.WAVY),
                    loader = enumOr(o.optString("loader"), LoaderStyle.FISH),
                    look = enumOr(o.optString("look"), Look.SHOAL),
                    theme = enumOr(o.optString("theme"), ThemePack.APP),
                    extras = if (extras == null) emptySet() else (0 until extras.length())
                        .mapNotNull { i -> Extra.entries.firstOrNull { it.name == extras.optString(i) } }.toSet(),
                )
            }.getOrDefault(Plugins())
        }

        private inline fun <reified E : Enum<E>> enumOr(name: String?, fallback: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: fallback
    }
}

/** The plugins in effect, for drawing. Apps provide it at their root from [ShoalPlugins.state]. */
val LocalPlugins = staticCompositionLocalOf { Plugins() }
