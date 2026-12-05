package com.example.memeplayer.core_lib.subtitle

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.Reader

object SubtitleFileLoader {

    suspend fun loadFromUri(context: Context, uri: Uri): List<Triple<Long, Long, String>> =
        withContext(Dispatchers.IO) {
            val input = context.contentResolver.openInputStream(uri)
                ?: throw IllegalStateException("Cannot open subtitle stream")
            input.use { stream ->
                BufferedReader(InputStreamReader(stream, Charsets.UTF_8)).use { reader ->
                    parseSrt(reader)
                }
            }
        }

    fun parseSrt(reader: Reader): List<Triple<Long, Long, String>> {
        val buffered = if (reader is BufferedReader) reader else BufferedReader(reader)
        val list = mutableListOf<Triple<Long, Long, String>>()
        var start = -1L
        var end = -1L
        val textBuilder = StringBuilder()

        fun flush() {
            if (start >= 0L && end >= 0L && textBuilder.isNotEmpty()) {
                list.add(Triple(start, end, textBuilder.toString().trim()))
            }
            start = -1L
            end = -1L
            textBuilder.setLength(0)
        }

        var lineIndex = 0
        buffered.forEachLine { rawLine ->
            val cleaned = if (lineIndex == 0) rawLine.removePrefix("\uFEFF") else rawLine
            lineIndex++
            val l = cleaned.trim()
            when {
                l.matches(Regex("^\\d+$")) && start < 0L -> Unit
                l.contains("-->") -> {
                    val parts = l.split("-->")
                    if (parts.size == 2) {
                        start = parseSrtTime(parts[0].trim())
                        end = parseSrtTime(parts[1].trim().substringBefore(' '))
                    }
                }
                l.isEmpty() -> flush()
                else -> {
                    if (textBuilder.isNotEmpty()) textBuilder.append('\n')
                    textBuilder.append(l)
                }
            }
        }
        flush()
        return list
    }

    fun parseSrtTime(raw: String): Long {
        val normalized = raw.trim().replace('.', ',')
        val parts = normalized.split(":", ",")
        if (parts.size != 4) return 0L
        return runCatching {
            val h = parts[0].toLong()
            val m = parts[1].toLong()
            val sec = parts[2].toLong()
            val ms = parts[3].take(3).padEnd(3, '0').toLong()
            (h * 3600L + m * 60L + sec) * 1000L + ms
        }.getOrDefault(0L)
    }
}
