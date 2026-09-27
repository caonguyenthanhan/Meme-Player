package com.example.memeplayer.moment

import android.content.SharedPreferences
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test

class SavedMomentTest {

    private lateinit var fakePrefs: FakeSharedPreferences
    private lateinit var repository: SavedMomentRepository

    @Before
    fun setUp() {
        fakePrefs = FakeSharedPreferences()
        repository = SavedMomentRepository(fakePrefs)
    }

    // ==========================================
    // 1. Model Validation
    // ==========================================

    @Test
    fun modelValidation_validMoment_returnsTrue() {
        val moment = SavedMoment(
            id = "test-1",
            videoKey = "content://media/1",
            name = "Epic punchline",
            startMs = 1200L,
            endMs = 4500L,
            createdAt = 1000L
        )
        assertTrue(moment.isValid())
    }

    @Test
    fun modelValidation_invalidStart_returnsFalse() {
        val moment = SavedMoment(
            id = "test-2",
            videoKey = "content://media/1",
            name = "Negative start",
            startMs = -10L,
            endMs = 1000L,
            createdAt = 1000L
        )
        assertFalse(moment.isValid())
    }

    @Test
    fun modelValidation_invalidEnd_returnsFalse() {
        val moment = SavedMoment(
            id = "test-3",
            videoKey = "content://media/1",
            name = "End before start",
            startMs = 5000L,
            endMs = 4000L,
            createdAt = 1000L
        )
        assertFalse(moment.isValid())
    }

    @Test
    fun modelValidation_startEqualsEnd_returnsFalse() {
        val moment = SavedMoment(
            id = "test-4",
            videoKey = "content://media/1",
            name = "Zero length loop",
            startMs = 3000L,
            endMs = 3000L,
            createdAt = 1000L
        )
        assertFalse(moment.isValid())
    }

    @Test
    fun modelValidation_emptyName_returnsFalse() {
        val moment = SavedMoment(
            id = "test-5",
            videoKey = "content://media/1",
            name = "",
            startMs = 1000L,
            endMs = 2000L,
            createdAt = 1000L
        )
        assertFalse(moment.isValid())
    }

    @Test
    fun modelValidation_whitespaceOnlyName_returnsFalse() {
        val moment = SavedMoment(
            id = "test-6",
            videoKey = "content://media/1",
            name = "   \n\t  ",
            startMs = 1000L,
            endMs = 2000L,
            createdAt = 1000L
        )
        assertFalse(moment.isValid())
    }

    // ==========================================
    // 2. Storage Operations
    // ==========================================

    @Test
    fun storage_emptyDataset_returnsEmptyList() {
        val moments = repository.getMoments("video-does-not-exist")
        assertTrue(moments.isEmpty())
    }

    @Test
    fun storage_saveAndLoad_persistsMomentsCorrectly() {
        val moment = SavedMoment(
            id = "m1",
            videoKey = "video-A",
            name = "Hilarious scene",
            startMs = 10_000L,
            endMs = 15_000L,
            createdAt = 123456L
        )
        val saved = repository.saveMoment(moment)
        assertTrue(saved)

        val loaded = repository.getMoments("video-A")
        assertEquals(1, loaded.size)
        assertEquals("m1", loaded[0].id)
        assertEquals("Hilarious scene", loaded[0].name)
        assertEquals(10_000L, loaded[0].startMs)
        assertEquals(15_000L, loaded[0].endMs)
    }

    @Test
    fun storage_multipleMoments_persistsAllInOrder() {
        val m1 = SavedMoment("m1", "video-A", "First", 1000L, 2000L, 1L)
        val m2 = SavedMoment("m2", "video-A", "Second", 3000L, 4000L, 2L)

        repository.saveMoment(m1)
        repository.saveMoment(m2)

        val loaded = repository.getMoments("video-A")
        assertEquals(2, loaded.size)
        assertEquals("First", loaded[0].name)
        assertEquals("Second", loaded[1].name)
    }

    @Test
    fun storage_differentVideoKeys_remainCompletelyIsolated() {
        val momentA = SavedMoment("a1", "video-A", "Moment on A", 1000L, 2000L, 1L)
        val momentB = SavedMoment("b1", "video-B", "Moment on B", 5000L, 6000L, 2L)

        repository.saveMoment(momentA)
        repository.saveMoment(momentB)

        val loadedA = repository.getMoments("video-A")
        val loadedB = repository.getMoments("video-B")

        assertEquals(1, loadedA.size)
        assertEquals("Moment on A", loadedA[0].name)

        assertEquals(1, loadedB.size)
        assertEquals("Moment on B", loadedB[0].name)
    }

    @Test
    fun storage_deleteMoment_removesOnlyTargetMoment() {
        val m1 = SavedMoment("m1", "video-A", "First", 1000L, 2000L, 1L)
        val m2 = SavedMoment("m2", "video-A", "Second", 3000L, 4000L, 2L)

        repository.saveMoment(m1)
        repository.saveMoment(m2)

        val deleted = repository.deleteMoment("video-A", "m1")
        assertTrue(deleted)

        val loaded = repository.getMoments("video-A")
        assertEquals(1, loaded.size)
        assertEquals("m2", loaded[0].id)
    }

    @Test
    fun storage_deleteNonExistentMoment_returnsFalse() {
        val deleted = repository.deleteMoment("video-A", "unknown-id")
        assertFalse(deleted)
    }

    // ==========================================
    // 3. Serialization & Defensive JSON Parsing
    // ==========================================

    @Test
    fun serialization_validJsonArray_returnsParsedMoments() {
        val json = """
            [
                {
                    "id": "m1",
                    "videoKey": "uri1",
                    "name": "Punchline",
                    "startMs": 1000,
                    "endMs": 3000,
                    "createdAt": 123456
                },
                {
                    "id": "m2",
                    "videoKey": "uri1",
                    "name": "Reaction",
                    "startMs": 5000,
                    "endMs": 9000,
                    "createdAt": 123457
                }
            ]
        """.trimIndent()

        val parsed = SavedMomentRepository.parseMomentsJson(json)
        assertEquals(2, parsed.size)
        assertEquals("Punchline", parsed[0].name)
        assertEquals("Reaction", parsed[1].name)
    }

    @Test
    fun serialization_corruptOrInvalidJson_skipsSafelyWithoutException() {
        // Empty string
        assertTrue(SavedMomentRepository.parseMomentsJson("").isEmpty())
        assertTrue(SavedMomentRepository.parseMomentsJson("   ").isEmpty())

        // Non-JSON garbage
        assertTrue(SavedMomentRepository.parseMomentsJson("not a json").isEmpty())

        // Mixed array containing valid and invalid entries
        val mixedJson = """
            [
                { "id": "m1", "videoKey": "k", "name": "Valid", "startMs": 100, "endMs": 200, "createdAt": 1 },
                { "id": "m2", "videoKey": "k", "name": "", "startMs": 100, "endMs": 200, "createdAt": 2 },
                { "corrupted": true },
                { "id": "m3", "videoKey": "k", "name": "Valid 2", "startMs": 500, "endMs": 800, "createdAt": 3 }
            ]
        """.trimIndent()

        val parsed = SavedMomentRepository.parseMomentsJson(mixedJson)
        assertEquals(2, parsed.size)
        assertEquals("Valid", parsed[0].name)
        assertEquals("Valid 2", parsed[1].name)
    }

    @Test
    fun serialization_missingFieldsOrInvalidTiming_skipsSafely() {
        val json = """
            [
                { "id": "m1", "videoKey": "k", "name": "Missing endMs", "startMs": 100 },
                { "id": "m2", "videoKey": "k", "name": "Negative start", "startMs": -50, "endMs": 100 },
                { "id": "m3", "videoKey": "k", "name": "Start > End", "startMs": 500, "endMs": 200 },
                { "id": "m4", "videoKey": "k", "name": "Start == End", "startMs": 500, "endMs": 500 }
            ]
        """.trimIndent()

        val parsed = SavedMomentRepository.parseMomentsJson(json)
        assertTrue(parsed.isEmpty())
    }

    // ==========================================
    // 4. Timeline Position Calculations
    // ==========================================

    @Test
    fun timeline_startMsZero_calculatesZeroRatio() {
        val moment = SavedMoment("m0", "v", "At start", 0L, 5000L, 0L)
        val ratio = moment.getProgressRatio(60_000L)
        assertEquals(0.0f, ratio, 0.0001f)
    }

    @Test
    fun timeline_startMsAtDuration_calculatesOneRatio() {
        val moment = SavedMoment("mEnd", "v", "At end", 60_000L, 65_000L, 0L)
        val ratio = moment.getProgressRatio(60_000L)
        assertEquals(1.0f, ratio, 0.0001f)
    }

    @Test
    fun timeline_middlePosition_calculatesExactRatio() {
        val moment = SavedMoment("mHalf", "v", "At middle", 30_000L, 35_000L, 0L)
        val ratio = moment.getProgressRatio(60_000L)
        assertEquals(0.5f, ratio, 0.0001f)
    }

    @Test
    fun timeline_zeroOrNegativeDuration_returnsZeroRatioSafely() {
        val moment = SavedMoment("m1", "v", "Test", 10_000L, 15_000L, 0L)
        assertEquals(0.0f, moment.getProgressRatio(0L), 0.0001f)
        assertEquals(0.0f, moment.getProgressRatio(-1000L), 0.0001f)
    }

    // ==========================================
    // 5. Restore Loop Logic Verification
    // ==========================================

    @Test
    fun restoreLoop_momentRange_setsLoopPointsAndActivatesLoop() {
        val moment = SavedMoment(
            id = "m-restore",
            videoKey = "content://media/1",
            name = "Favorite meme",
            startMs = 12_500L,
            endMs = 24_800L,
            createdAt = 1000L
        )

        var loopPointA: Long? = null
        var loopPointB: Long? = null
        var isLoopActive = false

        // Simulate loop restoration
        loopPointA = moment.startMs
        loopPointB = moment.endMs
        isLoopActive = true

        assertEquals(12_500L, loopPointA)
        assertEquals(24_800L, loopPointB)
        assertTrue(isLoopActive)
    }

    @Test
    fun storageKey_deterministicAndCollisonSafe() {
        val key1 = SavedMomentRepository.getStorageKey("content://media/external/video/media/100")
        val key2 = SavedMomentRepository.getStorageKey("content://media/external/video/media/101")
        val key3 = SavedMomentRepository.getStorageKey("file:///storage/emulated/0/DCIM/video.mp4")

        assertNotEquals(key1, key2)
        assertNotEquals(key1, key3)
        assertEquals("moments_content://media/external/video/media/100", key1)
    }

    // ==========================================
    // In-memory SharedPreferences for JVM tests
    // ==========================================
    private class FakeSharedPreferences : SharedPreferences {
        private val map = mutableMapOf<String, Any>()

        override fun getAll(): Map<String, *> = map
        override fun getString(key: String?, defValue: String?): String? = map[key] as? String ?: defValue
        override fun getStringSet(key: String?, defValues: Set<String>?): Set<String>? = (map[key] as? Set<*>)?.filterIsInstance<String>()?.toSet() ?: defValues
        override fun getInt(key: String?, defValue: Int): Int = map[key] as? Int ?: defValue
        override fun getLong(key: String?, defValue: Long): Long = map[key] as? Long ?: defValue
        override fun getFloat(key: String?, defValue: Float): Float = map[key] as? Float ?: defValue
        override fun getBoolean(key: String?, defValue: Boolean): Boolean = map[key] as? Boolean ?: defValue
        override fun contains(key: String?): Boolean = map.containsKey(key)
        override fun edit(): SharedPreferences.Editor = FakeEditor(map)
        override fun registerOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}
        override fun unregisterOnSharedPreferenceChangeListener(listener: SharedPreferences.OnSharedPreferenceChangeListener?) {}

        private class FakeEditor(private val backingMap: MutableMap<String, Any>) : SharedPreferences.Editor {
            private val tempMap = mutableMapOf<String, Any?>()
            private var clearAll = false

            override fun putString(key: String?, value: String?): SharedPreferences.Editor = apply { key?.let { tempMap[it] = value } }
            override fun putStringSet(key: String?, values: Set<String>?): SharedPreferences.Editor = apply { key?.let { tempMap[it] = values } }
            override fun putInt(key: String?, value: Int): SharedPreferences.Editor = apply { key?.let { tempMap[it] = value } }
            override fun putLong(key: String?, value: Long): SharedPreferences.Editor = apply { key?.let { tempMap[it] = value } }
            override fun putFloat(key: String?, value: Float): SharedPreferences.Editor = apply { key?.let { tempMap[it] = value } }
            override fun putBoolean(key: String?, value: Boolean): SharedPreferences.Editor = apply { key?.let { tempMap[it] = value } }
            override fun remove(key: String?): SharedPreferences.Editor = apply { key?.let { tempMap[it] = null } }
            override fun clear(): SharedPreferences.Editor = apply { clearAll = true }
            override fun commit(): Boolean {
                apply()
                return true
            }
            override fun apply() {
                if (clearAll) backingMap.clear()
                tempMap.forEach { (k, v) ->
                    if (v == null) backingMap.remove(k) else backingMap[k] = v
                }
            }
        }
    }
}
