package com.example.memeplayer.core_lib.preview

class WebVttStoryboardParser {
    fun parse(contents: String): List<StoryboardCue> {
        val lines = contents
            .replace("\r\n", "\n")
            .replace('\r', '\n')
            .lines()

        val cues = mutableListOf<StoryboardCue>()
        var index = 0
        while (index < lines.size) {
            val line = lines[index].trim()
            if (line.isEmpty() || line == "WEBVTT" || line.startsWith("NOTE") || line.startsWith("STYLE") || line.startsWith("REGION")) {
                index++
                continue
            }

            val timeLine = if (line.contains("-->")) {
                line
            } else {
                index++
                if (index >= lines.size) break
                lines[index].trim()
            }

            if (!timeLine.contains("-->")) {
                index++
                continue
            }

            val timeParts = timeLine.split("-->")
            if (timeParts.size != 2) {
                index++
                continue
            }

            val startMs = parseTimestamp(timeParts[0].trim())
            val endText = timeParts[1].trim().substringBefore(' ')
            val endMs = parseTimestamp(endText)

            index++
            while (index < lines.size && lines[index].trim().isEmpty()) {
                index++
            }
            if (index >= lines.size) break

            val payload = lines[index].trim()
            if (payload.isNotEmpty()) {
                parseCuePayload(startMs, endMs, payload)?.let(cues::add)
            }
            index++
        }

        return cues.sortedBy { it.startMs }
    }

    private fun parseCuePayload(startMs: Long, endMs: Long, payload: String): StoryboardCue? {
        val xywhIndex = payload.indexOf("#xywh=", ignoreCase = true)
        val imagePath = if (xywhIndex >= 0) payload.substring(0, xywhIndex) else payload
        val crop = if (xywhIndex >= 0) {
            val values = payload.substring(xywhIndex + "#xywh=".length)
                .split(',')
                .mapNotNull { it.trim().toIntOrNull() }
            if (values.size == 4) {
                StoryboardCrop(
                    x = values[0],
                    y = values[1],
                    width = values[2],
                    height = values[3]
                )
            } else {
                null
            }
        } else {
            null
        }

        val normalizedPath = imagePath.trim()
        if (normalizedPath.isEmpty()) {
            return null
        }
        return StoryboardCue(
            startMs = startMs,
            endMs = endMs,
            imagePath = normalizedPath,
            crop = crop
        )
    }

    private fun parseTimestamp(value: String): Long {
        val normalized = value.trim()
        val parts = normalized.split(':')
        if (parts.size !in 2..3) return 0L

        val secondsPart = parts.last().split('.')
        if (secondsPart.size != 2) return 0L

        val hours = if (parts.size == 3) parts[0].toLongOrNull() ?: return 0L else 0L
        val minutes = parts[parts.size - 2].toLongOrNull() ?: return 0L
        val seconds = secondsPart[0].toLongOrNull() ?: return 0L
        val millisText = secondsPart[1].padEnd(3, '0').take(3)
        val millis = millisText.toLongOrNull() ?: return 0L

        return ((hours * 3600) + (minutes * 60) + seconds) * 1000 + millis
    }
}
