package com.example.memeplayer.core_lib.preview

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PreviewFrameCacheTest {
    @Test
    fun put_evicts_least_recently_used_entry_when_limit_exceeded() {
        val cache = PreviewFrameCache<String, String>(2)

        cache.put("a", "A")
        cache.put("b", "B")
        cache.get("a")
        cache.put("c", "C")

        assertEquals("A", cache.get("a"))
        assertNull(cache.get("b"))
        assertEquals("C", cache.get("c"))
    }
}
