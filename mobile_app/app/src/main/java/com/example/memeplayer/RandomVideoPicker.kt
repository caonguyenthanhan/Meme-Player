package com.example.memeplayer

import java.io.File

object RandomVideoPicker {
    private val videoExtensions = setOf("mp4", "avi", "mkv", "mov", "wmv", "flv", "webm", "m4v", "3gp")

    fun isVideoFile(file: File): Boolean {
        return file.isFile && videoExtensions.contains(file.extension.lowercase())
    }
}
