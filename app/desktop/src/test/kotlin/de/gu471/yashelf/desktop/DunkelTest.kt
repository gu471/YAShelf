package de.gu471.yashelf.desktop

import kotlin.test.*

class DunkelTest {
    @Test fun antwortenDesPortals() {
        assertEquals(true, dunkelAus("(<<uint32 1>>,)")); assertEquals(false, dunkelAus("(<<uint32 2>>,)")); assertNull(dunkelAus("(<<uint32 0>>,)")); assertNull(dunkelAus(""))
        assertEquals(true, dunkelAus("/org/freedesktop/portal/desktop: org.freedesktop.portal.Settings.SettingChanged ('org.freedesktop.appearance', 'color-scheme', <uint32 1>)"))
    }
}
