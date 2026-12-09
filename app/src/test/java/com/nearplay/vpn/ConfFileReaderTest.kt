package com.nearplay.vpn

import com.nearplay.vpn.ui.ConfFileReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ConfFileReaderTest {
    @Test fun guessesCountryFromFileName() {
        assertEquals("PL", ConfFileReader.guessCountry("wg-PL-FREE-3.conf", "[Interface]")?.code)
        assertEquals("NL", ConfFileReader.guessCountry("NL-FREE#12.conf", "[Interface]")?.code)
    }

    @Test fun fallsBackToCommentLine() {
        assertEquals("JP", ConfFileReader.guessCountry("config.conf", "# Key for JP-FREE-1\n[Interface]")?.code)
    }

    @Test fun unknownCountryReturnsNull() {
        assertNull(ConfFileReader.guessCountry("myserver.conf", "[Interface]"))
    }
}
