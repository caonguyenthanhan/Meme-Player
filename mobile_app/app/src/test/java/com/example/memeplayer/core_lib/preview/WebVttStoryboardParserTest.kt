package com.example.memeplayer.core_lib.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class WebVttStoryboardParserTest {
    private val parser = WebVttStoryboardParser()

    @Test
    fun parse_reads_storyboard_cues_with_xywh_crop() {
        val contents = """
            WEBVTT

            00:00:00.000 --> 00:00:05.000
            thumbs.jpg#xywh=0,0,160,90

            00:00:05.000 --> 00:00:10.000
            thumbs.jpg#xywh=160,0,160,90
        """.trimIndent()

        val cues = parser.parse(contents)

        assertEquals(2, cues.size)
        assertEquals("thumbs.jpg", cues[0].imagePath)
        assertNotNull(cues[0].crop)
        assertEquals(160, cues[1].crop?.x)
    }

    @Test
    fun parse_supports_vtt_without_hours_component() {
        val contents = """
            WEBVTT

            00:00.000 --> 00:02.500
            frame-1.jpg
        """.trimIndent()

        val cues = parser.parse(contents)

        assertEquals(1, cues.size)
        assertEquals(0L, cues[0].startMs)
        assertEquals(2_500L, cues[0].endMs)
    }
}
