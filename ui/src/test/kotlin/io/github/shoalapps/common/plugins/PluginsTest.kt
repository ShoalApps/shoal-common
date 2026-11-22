package io.github.shoalapps.common.plugins

import org.junit.Assert.assertEquals
import org.junit.Test

class PluginsTest {
    @Test fun roundTrips() {
        val p = Plugins(SeekBarStyle.FISH, LoaderStyle.EXPRESSIVE, Look.OFFICIAL, ThemePack.ABYSS, setOf(Extra.AQUARIUM, Extra.BUBBLE_TAPS))
        assertEquals(p, Plugins.fromJson(p.toJson()))
    }

    @Test fun defaultsAreFishLoadersAndTheWave() {
        val p = Plugins()
        assertEquals(LoaderStyle.FISH, p.loader)
        assertEquals(SeekBarStyle.WAVY, p.seekBar)
        assertEquals(emptySet<Extra>(), p.extras)
    }

    @Test fun unknownNamesFallBackInsteadOfFailing() {
        val p = Plugins.fromJson("""{"seekBar":"LASER","loader":"FISH","look":"??","theme":"OCEAN","extras":["AQUARIUM","DISCO"]}""")
        assertEquals(Plugins(SeekBarStyle.WAVY, LoaderStyle.FISH, Look.SHOAL, ThemePack.OCEAN, setOf(Extra.AQUARIUM)), p)
    }

    @Test fun garbageGivesDefaults() {
        assertEquals(Plugins(), Plugins.fromJson("not json"))
        assertEquals(Plugins(), Plugins.fromJson(null))
    }

    @Test fun togglingExtras() {
        val p = Plugins().with(Extra.PUFFER_LIKES, true)
        assertEquals(true, p.has(Extra.PUFFER_LIKES))
        assertEquals(false, p.with(Extra.PUFFER_LIKES, false).has(Extra.PUFFER_LIKES))
    }
}
