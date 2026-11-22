@file:OptIn(ExperimentalMaterial3ExpressiveApi::class)

package io.github.shoalapps.common.expressive

import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import io.github.shoalapps.common.plugins.Extra
import io.github.shoalapps.common.plugins.LoaderStyle
import io.github.shoalapps.common.plugins.LocalPlugins
import io.github.shoalapps.common.plugins.Look
import io.github.shoalapps.common.plugins.Plugins
import io.github.shoalapps.common.plugins.SeekBarStyle
import io.github.shoalapps.common.plugins.ThemePack
import io.github.shoalapps.common.ui.LocalisedText as Text

/**
 * The plugins page's groups, the same in Shoal and in every app. Each choice shows itself:
 * a live seek bar, a spinning loader, the theme's colours. [official] names what the Official
 * look looks like in this app ("Like YouTube's own app"); null hides the choice. [onOpenShoal]
 * is shown when the plugins are Shoal's shared ones, to change them there for every app.
 */
fun LazyListScope.pluginSettings(
    plugins: Plugins,
    fromShoal: Boolean,
    onChange: ((Plugins) -> Plugins) -> Unit,
    official: String? = null,
    onOpenShoal: (() -> Unit)? = null,
) {
    settingsGroup("Plugins", showTitle = false) {
        row { shapes ->
            SettingsTile(shapes) {
                Text("Extras nobody needs", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (fromShoal) "Shared by every Shoal app: change them here or in Shoal and they change everywhere."
                    else "Install Shoal to share these with every Shoal app. Until then they're just for this one.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (fromShoal && onOpenShoal != null) row { shapes -> SettingsLink("Open in Shoal", null, shapes, onClick = onOpenShoal) }
    }

    settingsGroup("Seek bar") {
        SeekBarStyle.entries.forEach { style ->
            row { shapes ->
                Choice(style.title, style.body, plugins.seekBar == style, shapes, onSelect = { onChange { it.copy(seekBar = style) } }) {
                    SeekTrack(
                        progress = { 0.6f },
                        buffered = { 0.8f },
                        style = style,
                        modifier = Modifier.fillMaxWidth().height(36.dp).padding(top = 8.dp),
                    )
                }
            }
        }
    }

    settingsGroup("Loading") {
        LoaderStyle.entries.forEach { style ->
            row { shapes ->
                Choice(style.title, style.body, plugins.loader == style, shapes, onSelect = { onChange { it.copy(loader = style) } }, trailing = {
                    if (style == LoaderStyle.FISH) FishLoadingIndicator(Modifier.size(40.dp)) else LoadingIndicator(Modifier.size(40.dp))
                })
            }
        }
        row { shapes ->
            SettingsTile(shapes) {
                Text("Loading bars", style = MaterialTheme.typography.bodyLarge)
                CompositionLocalProvider(LocalPlugins provides plugins) {
                    ShoalLinearProgress(Modifier.fillMaxWidth().padding(top = 12.dp))
                }
            }
        }
    }

    if (official != null) settingsGroup("Look") {
        Look.entries.forEach { look ->
            row { shapes ->
                Choice(look.title, if (look == Look.OFFICIAL) official else look.body, plugins.look == look, shapes, onSelect = { onChange { it.copy(look = look) } })
            }
        }
    }

    settingsGroup("Colours") {
        ThemePack.entries.forEach { pack ->
            row { shapes ->
                Choice(pack.title, pack.body, plugins.theme == pack, shapes, onSelect = { onChange { it.copy(theme = pack) } }, trailing = { Swatch(pack) })
            }
        }
    }

    settingsGroup("Just for fun") {
        Extra.entries.forEach { extra ->
            row { shapes ->
                SettingsToggle(extra.title, extra.body, plugins.has(extra), shapes) { on -> onChange { it.with(extra, on) } }
            }
        }
    }
}

@Composable
private fun Choice(
    title: String,
    body: String,
    selected: Boolean,
    shapes: androidx.compose.material3.ListItemShapes,
    onSelect: () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    preview: (@Composable () -> Unit)? = null,
) {
    SegmentedListItem(
        checked = selected,
        onCheckedChange = { onSelect() },
        shapes = shapes,
        leadingContent = { RadioButton(selected = selected, onClick = null) },
        supportingContent = {
            Column {
                Text(body)
                preview?.invoke()
            }
        },
        trailingContent = trailing,
        colors = settingsTileColors(),
    ) { Text(title) }
}

/** The pack's primary, secondary and tertiary, overlapping. */
@Composable
private fun Swatch(pack: ThemePack) {
    val dark = isSystemInDarkTheme()
    val scheme = remember(pack, dark) { pack.colorScheme(dark) }
    if (scheme == null) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
        return
    }
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
        listOf(scheme.primary, scheme.secondaryContainer, scheme.tertiary).forEach {
            Box(Modifier.size(24.dp).clip(CircleShape).background(it))
        }
    }
}
