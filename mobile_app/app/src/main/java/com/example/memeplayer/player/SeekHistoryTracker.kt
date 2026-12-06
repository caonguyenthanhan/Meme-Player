package com.example.memeplayer.player

import kotlin.math.abs

/**
 * Bounded LIFO stack of pre-seek timestamps powering one-tap Seek Undo and Seek History.
 */
class SeekHistoryTracker(
    private val maxEntries: Int = 20,
    private val minJumpDeltaMs: Long = 1_500L
) {
    private val stack = ArrayDeque<Long>()

    fun recordSeek(fromPositionMs: Long, toPositionMs: Long) {
        if (fromPositionMs < 0L) return
        if (abs(toPositionMs - fromPositionMs) < minJumpDeltaMs) return
        if (stack.lastOrNull()?.let { abs(it - fromPositionMs) < 500L } == true) return
        stack.addLast(fromPositionMs)
        while (stack.size > maxEntries) {
            stack.removeFirst()
        }
    }

    fun popUndoPosition(): Long? {
        return if (stack.isEmpty()) null else stack.removeLast()
    }

    fun canUndo(): Boolean = stack.isNotEmpty()

    fun size(): Int = stack.size

    fun clear() {
        stack.clear()
    }
}
