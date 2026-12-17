import io.github.domenicogaudioso.mychat.update.AppUpdater
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdaterTest {
    @Test
    fun comparesVersionsNumerically() {
        assertTrue(AppUpdater.isNewer("0.4.1", "0.4.0"))
        assertTrue(AppUpdater.isNewer("v0.10.0", "0.9.9"))
        assertTrue(AppUpdater.isNewer("1.0", "0.9.12"))
        assertFalse(AppUpdater.isNewer("0.4.0", "0.4.0"))
        assertFalse(AppUpdater.isNewer("0.3.9", "0.4.0"))
        assertFalse(AppUpdater.isNewer("0.4", "0.4.0"))
    }

    @Test
    fun readsApkFromLatestRelease() {
        val json = """
            {"tag_name":"v0.4.1","html_url":"https://github.com/x/y/releases/tag/v0.4.1","body":"novità",
             "draft":false,"prerelease":false,
             "assets":[{"name":"chatbox_1.0.0_amd64.deb","browser_download_url":"https://e/deb","size":1},
                       {"name":"Scrivimi.apk","browser_download_url":"https://e/apk","size":123}]}
        """.trimIndent()
        val release = AppUpdater.parseRelease(json)!!
        assertEquals("0.4.1", release.version)
        assertEquals("https://e/apk", release.apkUrl)
        assertEquals(123L, release.apkSize)
    }

    @Test
    fun ignoresReleasesWithoutApkOrPrerelease() {
        assertNull(AppUpdater.parseRelease("""{"tag_name":"v0.5.0","assets":[{"name":"a.dmg","browser_download_url":"u"}]}"""))
        assertNull(AppUpdater.parseRelease("""{"tag_name":"v0.5.0","prerelease":true,"assets":[{"name":"Scrivimi.apk","browser_download_url":"u"}]}"""))
    }
}
