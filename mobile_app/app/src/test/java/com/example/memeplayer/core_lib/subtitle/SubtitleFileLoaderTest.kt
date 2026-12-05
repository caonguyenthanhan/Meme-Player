package com.example.memeplayer.core_lib.subtitle

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.StringReader

class SubtitleFileLoaderTest {

    @Test
    fun parseSrt_handlesBomDotMillisecondsAndMultilineCues() {
        val srt = "\uFEFF1\n00:00:01.250 --> 00:00:03,500\nFirst line\nSecond line\n\n2\n00:01:02,000 --> 00:01:05,100\nNext cue\n"
        val cues = SubtitleFileLoader.parseSrt(StringReader(srt))

        assertEquals(2, cues.size)
        assertEquals(1250L, cues[0].first)
        assertEquals(3500L, cues[0].second)
        assertEquals("First line\nSecond line", cues[0].third)
        assertEquals(62000L, cues[1].first)
        assertEquals(65100L, cues[1].second)
        assertEquals("Next cue", cues[1].third)
    }
}

