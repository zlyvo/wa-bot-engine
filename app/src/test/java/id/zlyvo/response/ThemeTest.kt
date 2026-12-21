package id.zlyvo.response

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ThemeTest {
    @Test fun resolvesAllSixThemesAndLegacyGlass() {
        assertEquals(ResolvedTheme("system", dark = false, blur = false), resolveTheme("system", systemDark = false))
        assertEquals(ResolvedTheme("system", dark = true, blur = false), resolveTheme("system", systemDark = true))
        assertEquals(ResolvedTheme("light", dark = false, blur = false), resolveTheme("light", systemDark = true))
        assertEquals(ResolvedTheme("dark", dark = true, blur = false), resolveTheme("dark", systemDark = false))
        assertEquals(ResolvedTheme("amoled", dark = true, blur = false), resolveTheme("amoled", systemDark = false))
        assertEquals(ResolvedTheme("dark_blur", dark = true, blur = true), resolveTheme("dark_blur", systemDark = false))
        assertEquals(ResolvedTheme("light_blur", dark = false, blur = true), resolveTheme("light_blur", systemDark = true))
        assertEquals(ResolvedTheme("dark_blur", dark = true, blur = true), resolveTheme("glass", systemDark = true))
        assertEquals(ResolvedTheme("light_blur", dark = false, blur = true), resolveTheme("glass", systemDark = false))
        assertEquals(ResolvedTheme("system", dark = true, blur = false), resolveTheme("unknown", systemDark = true))
    }

    @Test fun legacyThemeCodeRoundTrips() {
        assertEquals("system", legacyThemeMode(0))
        assertEquals("light", legacyThemeMode(1))
        assertEquals("dark", legacyThemeMode(2))
        assertEquals(0, legacyThemeCode("system"))
        assertEquals(1, legacyThemeCode("light"))
        assertEquals(1, legacyThemeCode("light_blur"))
        assertEquals(2, legacyThemeCode("dark"))
        assertEquals(2, legacyThemeCode("dark_blur"))
        assertEquals(2, legacyThemeCode("amoled"))
    }

    @Test fun accentForegroundContrastMatchesLuminance() {
        assertEquals(Color.Black, resolveAccent("LIME").foreground())
        assertEquals(Color.White, resolveAccent("#123456").foreground())
        assertEquals(resolveAccent("LIME"), resolveAccent("invalid"))
        assertTrue(resolveAccent("#FFFFFF").foreground() == Color.Black)
        assertFalse(resolveAccent("#000000").foreground() == Color.Black)
    }

    @Test fun compactCountFormatsLargeValues() {
        assertEquals("0", compactCount(0))
        assertEquals("999", compactCount(999))
        assertEquals("1K", compactCount(1000))
        assertEquals("1.5K", compactCount(1500))
        assertEquals("12.3K", compactCount(12340))
    }
}
