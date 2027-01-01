package de.gu471.yashelf.desktop

import kotlin.test.*

class DarkModeTest {
    @Test fun portalReplies() {
        assertEquals(true, darkFrom("(<<uint32 1>>,)")); assertEquals(false, darkFrom("(<<uint32 2>>,)")); assertNull(darkFrom("(<<uint32 0>>,)")); assertNull(darkFrom(""))
        assertEquals(true, darkFrom("/org/freedesktop/portal/desktop: org.freedesktop.portal.Settings.SettingChanged ('org.freedesktop.appearance', 'color-scheme', <uint32 1>)"))
    }
}
