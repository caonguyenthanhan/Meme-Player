package com.example.memeplayer

import java.io.File
import kotlin.random.Random

object RandomVideoPicker {
    private val videoExtensions = setOf("mp4", "avi", "mkv", "mov", "wmv", "flv", "webm", "m4v", "3gp")

    fun isVideoFile(file: File): Boolean {
        return file.isFile && videoExtensions.contains(file.extension.lowercase())
    }

    fun pickRandomVideoFile(root: File, random: Random = Random.Default): File? {
        if (!root.exists() || !root.canRead()) return null

        var chosen: File? = null
        var seen = 0

        root.walkTopDown()
            .onFail { _, _ -> }
            .forEach { file ->
                if (!isVideoFile(file)) return@forEach
                seen += 1
                if (random.nextInt(seen) == 0) {
                    chosen = file
                }
            }

        return chosen
    }
}
