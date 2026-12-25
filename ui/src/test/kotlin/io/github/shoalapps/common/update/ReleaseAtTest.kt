package io.github.shoalapps.common.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReleaseAtTest {
    private val old = "https://github.com/ShoalApps/angelfish"
    private val new = "https://github.com/NewName/angelfish"

    private fun follow(vararg redirects: Pair<String, String>) =
        releaseAt("$old/releases/latest", "Angelfish.apk", mapOf(*redirects)::get)

    @Test fun theLatestPageLeadsToTheRelease() {
        assertEquals(
            AppRelease(104, "$old/releases/download/build-104/Angelfish.apk", "$old/releases/tag/build-104"),
            follow("$old/releases/latest" to "$old/releases/tag/build-104"),
        )
    }

    @Test fun aRenamedOrganisationIsFollowedToItsNewAddress() {
        assertEquals(
            AppRelease(105, "$new/releases/download/build-105/Angelfish.apk", "$new/releases/tag/build-105"),
            follow("$old/releases/latest" to "$new/releases/latest", "$new/releases/latest" to "$new/releases/tag/build-105"),
        )
    }

    @Test fun anythingElseIsNoRelease() {
        assertNull(follow())
        // A repository without releases, a tag that isn't a build, another site, and a loop.
        assertNull(follow("$old/releases/latest" to "$old/releases"))
        assertNull(follow("$old/releases/latest" to "$old/releases/tag/v1.0"))
        assertNull(follow("$old/releases/latest" to "https://github.com.evil.example/a/releases/tag/build-9"))
        assertNull(follow("$old/releases/latest" to "$old/releases/latest"))
    }

    @Test fun aProcessorTypesApkSitsBesideTheOneForEveryPhone() {
        assertEquals(
            "$old/releases/download/build-104/Angelfish-arm64-v8a.apk",
            apkFor("arm64-v8a", "$old/releases/download/build-104/Angelfish.apk"),
        )
    }
}
