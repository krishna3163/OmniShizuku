package moe.shizuku.manager.module.update

import moe.shizuku.manager.utils.UpdateHelper
import org.junit.Assert.*
import org.junit.Test

/**
 * Unit tests for the rolling-release update logic: [SheveryUpdateChecker.isReleaseNewer] plus the
 * [UpdateHelper.Version] / [UpdateHelper.Release] helpers it is built on.
 *
 * No Android framework is touched here: `isReleaseNewer` lives in [SheveryUpdateChecker]'s
 * companion object, and `Version` / `Release` are plain nested classes of the `UpdateHelper`
 * object, so no `Context` and no application singleton is ever initialised.
 */
class UpdateRollingReleaseTest {

    // region fixtures

    /** 2023-11-14T22:13:20Z */
    private val installedAtMs = 1_700_000_000_000L
    private val installedIso = "2023-11-14T22:13:20Z"

    /** installedAt + 60_000 ms: exactly at the buffer boundary, must NOT count as newer. */
    private val atBufferIso = "2023-11-14T22:14:20Z"

    /** installedAt + 60_001 ms: one millisecond past the buffer, must count as newer. */
    private val pastBufferIso = "2023-11-14T22:14:20.001Z"

    /** installedAt + 1 h. */
    private val laterIso = "2023-11-14T23:13:20Z"

    /** installedAt - 1 h. */
    private val earlierIso = "2023-11-14T21:13:20Z"

    private fun isNewer(
        releaseTag: String,
        currentVersion: String,
        currentVersionCode: Int = 1,
        publishedAt: String? = null,
        installedAtMs: Long = 0L,
    ): Boolean = SheveryUpdateChecker.isReleaseNewer(
        releaseTag = releaseTag,
        currentVersion = currentVersion,
        currentVersionCode = currentVersionCode,
        publishedAt = publishedAt,
        installedAtMs = installedAtMs,
    )

    private fun versionedRelease(tag: String, publishedAt: Long = 0L): UpdateHelper.Release =
        UpdateHelper.Release(
            version = requireNotNull(UpdateHelper.Version.parse(tag)) { "unparseable tag: $tag" },
            filename = "OmniShizuku-$tag.apk",
            url = "https://example.test/OmniShizuku-$tag.apk",
            publishedAt = publishedAt,
            rolling = false,
        )

    private fun rollingRelease(publishedAt: Long): UpdateHelper.Release =
        UpdateHelper.Release(
            version = UpdateHelper.Version(0, 0, 0),
            filename = "OmniShizuku-latest.apk",
            url = "https://example.test/OmniShizuku-latest.apk",
            publishedAt = publishedAt,
            rolling = true,
        )

    // endregion

    // region fixture sanity

    @Test
    fun `fixture timestamps parse to the expected epoch millis`() {
        assertEquals(installedAtMs, SheveryUpdateChecker.parseIsoTimestamp(installedIso))
        assertEquals(installedAtMs + 60_000L, SheveryUpdateChecker.parseIsoTimestamp(atBufferIso))
        assertEquals(installedAtMs + 60_001L, SheveryUpdateChecker.parseIsoTimestamp(pastBufferIso))
        assertEquals(installedAtMs + 3_600_000L, SheveryUpdateChecker.parseIsoTimestamp(laterIso))
        assertEquals(installedAtMs - 3_600_000L, SheveryUpdateChecker.parseIsoTimestamp(earlierIso))
        assertNull(SheveryUpdateChecker.parseIsoTimestamp("not-a-timestamp"))
        assertNull(SheveryUpdateChecker.parseIsoTimestamp(null))
    }

    // endregion

    // region rolling tag "latest"

    @Test
    fun `rolling tag latest is newer when published after the install`() {
        assertTrue(isNewer("latest", "1.0.0", 1, laterIso, installedAtMs))
    }

    @Test
    fun `rolling tag latest is not newer when published before the install`() {
        assertFalse(isNewer("latest", "1.0.0", 1, earlierIso, installedAtMs))
    }

    @Test
    fun `rolling tag latest is not newer without a known install time`() {
        assertFalse(isNewer("latest", "1.0.0", 1, laterIso, 0L))
    }

    @Test
    fun `rolling tag latest is not newer without a publish timestamp`() {
        assertFalse(isNewer("latest", "1.0.0", 1, null, installedAtMs))
        assertFalse(isNewer("latest", "1.0.0", 1, "", installedAtMs))
    }

    @Test
    fun `rolling tag latest ignores the installed version entirely`() {
        // A placeholder tag carries no version information, so only publish time can decide.
        assertTrue(isNewer("latest", "99.99.99", 9_999, laterIso, installedAtMs))
        assertFalse(isNewer("latest", "0.0.1", 1, earlierIso, installedAtMs))
    }

    @Test
    fun `publish buffer requires strictly more than sixty seconds`() {
        assertFalse("exactly at the buffer must not count", isNewer("latest", "1.0.0", 1, atBufferIso, installedAtMs))
        assertTrue("one millisecond past the buffer must count", isNewer("latest", "1.0.0", 1, pastBufferIso, installedAtMs))
    }

    // endregion

    // region republished same version

    @Test
    fun `republished same version is newer only when published after the install`() {
        assertTrue(isNewer("v1.0.0", "v1.0.0", 100, laterIso, installedAtMs))
        assertFalse(isNewer("v1.0.0", "v1.0.0", 100, earlierIso, installedAtMs))
        assertFalse(isNewer("v1.0.0", "v1.0.0", 100, atBufferIso, installedAtMs))
        assertFalse(isNewer("v1.0.0", "v1.0.0", 100, laterIso, 0L))
    }

    @Test
    fun `republished same version respects the buffer boundary`() {
        assertFalse(isNewer("v1.0.0", "v1.0.0", 100, atBufferIso, installedAtMs))
        assertTrue(isNewer("v1.0.0", "v1.0.0", 100, pastBufferIso, installedAtMs))
    }

    @Test
    fun `republished same version is not newer without a publish timestamp`() {
        assertFalse(isNewer("v1.0.0", "v1.0.0", 100, null, installedAtMs))
    }

    // endregion

    // region semantic version comparison

    @Test
    fun `higher semantic version wins regardless of publish time`() {
        assertTrue(isNewer("v1.1.0", "v1.0.0", 100, earlierIso, installedAtMs))
        assertTrue(isNewer("v1.1.0", "v1.0.0", 100, null, 0L))
    }

    @Test
    fun `lower semantic version loses regardless of publish time`() {
        assertFalse(isNewer("v1.0.0", "v1.1.0", 100, laterIso, installedAtMs))
        assertFalse(isNewer("v0.9.0", "v1.0.0", 100, laterIso, installedAtMs))
    }

    @Test
    fun `version parts compare numerically not lexicographically`() {
        assertTrue(isNewer("v1.10.0", "v1.9.9", 1))
        assertFalse(isNewer("v1.9.9", "v1.10.0", 1))
        assertTrue(isNewer("v2.0.0", "v1.99.99", 1))
    }

    @Test
    fun `equal semantic versions fall back to publish time`() {
        assertTrue(isNewer("v1.2.3", "1.2.3", 100, laterIso, installedAtMs))
        assertFalse(isNewer("v1.2.3", "1.2.3", 100, earlierIso, installedAtMs))
    }

    // endregion

    // region revision numbers

    @Test
    fun `higher revision number is newer`() {
        assertTrue(isNewer("r32", "r31", 31))
        assertTrue(isNewer("r32", "r31", 31, earlierIso, installedAtMs))
    }

    @Test
    fun `lower revision number is not newer`() {
        assertFalse(isNewer("r31", "r32", 32, laterIso, installedAtMs))
    }

    @Test
    fun `equal revision numbers fall back to publish time`() {
        assertFalse(isNewer("r31", "r31", 31))
        assertTrue(isNewer("r31", "r31", 31, laterIso, installedAtMs))
        assertFalse(isNewer("r31", "r31", 31, earlierIso, installedAtMs))
    }

    @Test
    fun `revision number is compared against the version code when the installed version has none`() {
        assertTrue(isNewer("r32", "latest", 31))
        assertFalse(isNewer("r31", "latest", 32))
        assertTrue(isNewer("r32", "1.0.0", 31))
    }

    @Test
    fun `revision number wins over the semantic parts`() {
        assertTrue(isNewer("v1.0.0.r32", "v1.0.0.r31", 31))
        assertFalse(isNewer("v1.0.0.r31", "v1.0.0.r32", 32))
        // A lower revision loses even though its semantic parts are higher.
        assertFalse(isNewer("v1.0.0.r31", "v9.9.9.r32", 32, laterIso, installedAtMs))
    }

    // endregion

    // region UpdateHelper.Version.parse

    @Test
    fun `parse reads plain semantic tags`() {
        assertEquals(UpdateHelper.Version(1, 2, 3, 0), UpdateHelper.Version.parse("v1.2.3"))
        assertEquals(UpdateHelper.Version(1, 2, 3, 0), UpdateHelper.Version.parse("1.2.3"))
        assertEquals(UpdateHelper.Version(0, 0, 0, 0), UpdateHelper.Version.parse("v0.0.0"))
        assertEquals(UpdateHelper.Version(10, 20, 30, 0), UpdateHelper.Version.parse("v10.20.30"))
    }

    @Test
    fun `parse reads revision suffixes`() {
        assertEquals(UpdateHelper.Version(1, 2, 3, 7), UpdateHelper.Version.parse("v1.2.3.r7"))
        assertEquals(UpdateHelper.Version(1, 2, 3, 31), UpdateHelper.Version.parse("v1.2.3.r31"))
    }

    @Test
    fun `parse reads tags with prefixes and extra suffixes`() {
        assertEquals(UpdateHelper.Version(1, 2, 3, 0), UpdateHelper.Version.parse("Shevery-1.2.3"))
        assertEquals(UpdateHelper.Version(1, 2, 3, 4), UpdateHelper.Version.parse("release/v1.2.3.r4"))
    }

    @Test
    fun `parse rejects rolling and malformed tags`() {
        assertNull(UpdateHelper.Version.parse("latest"))
        assertNull(UpdateHelper.Version.parse("r32"))
        assertNull(UpdateHelper.Version.parse("v1.2"))
        assertNull(UpdateHelper.Version.parse(""))
    }

    @Test
    fun `toString round trips through parse`() {
        assertEquals("1.2.3", UpdateHelper.Version(1, 2, 3).toString())
        assertEquals("1.2.3.r7", UpdateHelper.Version(1, 2, 3, 7).toString())

        for (tag in listOf("1.2.3", "1.2.3.r7")) {
            val parsed = requireNotNull(UpdateHelper.Version.parse(tag))
            assertEquals(parsed, UpdateHelper.Version.parse(parsed.toString()))
        }
    }

    // endregion

    // region UpdateHelper.Version comparison

    @Test
    fun `version comparison follows major minor patch commit order`() {
        val base = UpdateHelper.Version(1, 2, 3)

        assertTrue(base > UpdateHelper.Version(0, 99, 99))
        assertTrue(base > UpdateHelper.Version(1, 1, 99))
        assertTrue(base > UpdateHelper.Version(1, 2, 2))
        assertTrue(base < UpdateHelper.Version(1, 2, 3, 1))

        assertEquals(0, base.compareTo(UpdateHelper.Version(1, 2, 3)))
        assertTrue(base.compareTo(UpdateHelper.Version(2, 0, 0)) < 0)
        assertTrue(base.compareTo(UpdateHelper.Version(1, 1, 0)) > 0)
    }

    @Test
    fun `revision commits compare numerically`() {
        assertTrue(UpdateHelper.Version(1, 2, 3, 31) < UpdateHelper.Version(1, 2, 3, 32))
        assertTrue(UpdateHelper.Version(1, 2, 3, 9) < UpdateHelper.Version(1, 2, 3, 10))
        assertEquals(0, UpdateHelper.Version(1, 2, 3, 32).compareTo(UpdateHelper.Version(1, 2, 3, 32)))
    }

    @Test
    fun `versions sort ascending by natural order`() {
        val sorted = listOf(
            UpdateHelper.Version(1, 2, 3, 2),
            UpdateHelper.Version(1, 1, 0),
            UpdateHelper.Version(1, 2, 3),
            UpdateHelper.Version(1, 0, 0),
            UpdateHelper.Version(2, 0, 0),
        ).sorted()

        assertEquals(
            listOf(
                UpdateHelper.Version(1, 0, 0),
                UpdateHelper.Version(1, 1, 0),
                UpdateHelper.Version(1, 2, 3),
                UpdateHelper.Version(1, 2, 3, 2),
                UpdateHelper.Version(2, 0, 0),
            ),
            sorted,
        )
    }

    // endregion

    // region UpdateHelper.Release.promptKey

    @Test
    fun `versioned release prompt key is its version`() {
        assertEquals("1.2.3", versionedRelease("v1.2.3").promptKey)
        assertEquals("1.2.3.r7", versionedRelease("v1.2.3.r7").promptKey)
        assertEquals("0.0.0", versionedRelease("v0.0.0").promptKey)
    }

    @Test
    fun `rolling release prompt key is its publish timestamp`() {
        assertEquals("rolling:1700000000000", rollingRelease(1_700_000_000_000L).promptKey)
        assertEquals("rolling:0", rollingRelease(0L).promptKey)
    }

    @Test
    fun `rolling prompt key ignores the version field`() {
        val release = rollingRelease(1_700_000_000_000L)
        assertEquals("rolling:1700000000000", release.copy(version = UpdateHelper.Version(9, 9, 9, 9)).promptKey)
    }

    @Test
    fun `versioned prompt key ignores the publish timestamp`() {
        assertEquals("1.2.3", versionedRelease("v1.2.3", publishedAt = 0L).promptKey)
        assertEquals("1.2.3", versionedRelease("v1.2.3", publishedAt = 1_700_000_000_000L).promptKey)
    }

    @Test
    fun `rolling releases with different publish times have distinct prompt keys`() {
        val first = rollingRelease(1_700_000_000_000L).promptKey
        val republished = rollingRelease(1_700_000_060_000L).promptKey

        assertNotEquals(first, republished)
        assertEquals(first, rollingRelease(1_700_000_000_000L).promptKey)
    }

    @Test
    fun `rolling and versioned prompt keys never collide`() {
        val rolling = rollingRelease(1_700_000_000_000L).promptKey
        val versioned = versionedRelease("v1.2.3", publishedAt = 1_700_000_000_000L).promptKey

        assertNotEquals(rolling, versioned)
        assertTrue(rolling.startsWith("rolling:"))
        assertFalse(versioned.startsWith("rolling:"))
    }

    // endregion
}
