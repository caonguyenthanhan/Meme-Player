package com.example.memeplayer.transcript

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TranscriptHelperTest {

    private val sampleCues = listOf(
        Triple(12000L, 15000L, "Hello there"),
        Triple(15000L, 18500L, "What are you doing?"),
        Triple(19000L, 22000L, "I don't know..."),
        Triple(23000L, 27000L, "This is hilarious!"),
        Triple(28000L, 31000L, "HELLO WORLD")
    )

    @Test
    fun filterCues_exactMatch_returnsMatchingCues() {
        val result = TranscriptHelper.filterCues(sampleCues, "hilarious")
        assertEquals(1, result.size)
        assertEquals("This is hilarious!", result[0].third)
        assertEquals(23000L, result[0].first)
    }

    @Test
    fun filterCues_caseInsensitive_matchesBothUpperAndLower() {
        val result = TranscriptHelper.filterCues(sampleCues, "hello")
        assertEquals(2, result.size)
        assertEquals("Hello there", result[0].third)
        assertEquals("HELLO WORLD", result[1].third)
    }

    @Test
    fun filterCues_emptyQuery_returnsAllCues() {
        val result = TranscriptHelper.filterCues(sampleCues, "   ")
        assertEquals(sampleCues.size, result.size)
    }

    @Test
    fun filterCues_noMatch_returnsEmptyList() {
        val result = TranscriptHelper.filterCues(sampleCues, "nonexistent dialogue")
        assertTrue(result.isEmpty())
    }

    @Test
    fun findActiveCueIndex_positionWithinCue_returnsCorrectIndex() {
        val index = TranscriptHelper.findActiveCueIndex(sampleCues, 16000L)
        assertEquals(1, index)
        assertEquals("What are you doing?", sampleCues[index].third)
        assertEquals(15000L, sampleCues[index].first)
    }

    @Test
    fun findActiveCueIndex_positionOutsideAnyCue_returnsMinusOne() {
        val index = TranscriptHelper.findActiveCueIndex(sampleCues, 18700L)
        assertEquals(-1, index)
    }

    @Test
    fun isValidLoopRange_validStartAndEnd_returnsTrue() {
        assertTrue(TranscriptHelper.isValidLoopRange(1000L, 5000L))
        assertTrue(TranscriptHelper.isValidLoopRange(0L, 100L))
    }

    @Test
    fun isValidLoopRange_invalidTiming_returnsFalse() {
        assertFalse(TranscriptHelper.isValidLoopRange(5000L, 1000L))
        assertFalse(TranscriptHelper.isValidLoopRange(5000L, 5000L))
        assertFalse(TranscriptHelper.isValidLoopRange(-100L, 1000L))
    }

    @Test
    fun filterCues_emptyDataset_returnsEmptyListSafely() {
        val emptyList = emptyList<Triple<Long, Long, String>>()
        val result = TranscriptHelper.filterCues(emptyList, "hello")
        assertTrue(result.isEmpty())
    }
}
