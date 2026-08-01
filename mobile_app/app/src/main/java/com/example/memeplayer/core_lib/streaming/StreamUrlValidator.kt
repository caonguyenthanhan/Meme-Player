package com.example.memeplayer.core_lib.streaming

import android.net.Uri
import java.util.Locale

data class StreamUrlValidationResult(
    val isValid: Boolean,
    val normalizedUrl: String? = null,
    val fileKind: String? = null,
    val errorMessage: String? = null
)

object StreamUrlValidator {
    private val supportedExtensions = listOf(".m3u8", ".mp4", ".webm", ".avi")
    private val blockedSchemes = setOf("javascript", "data", "file", "content", "ftp", "intent")

    fun validate(input: String): StreamUrlValidationResult {
        val normalized = input.trim()
        if (normalized.isBlank()) {
            return StreamUrlValidationResult(
                isValid = false,
                errorMessage = "Enter a video URL first."
            )
        }

        val uri = runCatching { Uri.parse(normalized) }.getOrNull()
            ?: return StreamUrlValidationResult(
                isValid = false,
                errorMessage = "This URL is not valid."
            )

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme.isNullOrBlank()) {
            return StreamUrlValidationResult(
                isValid = false,
                errorMessage = "Missing URL scheme. Use https://"
            )
        }

        if (scheme in blockedSchemes) {
            return StreamUrlValidationResult(
                isValid = false,
                errorMessage = "This URL scheme is not allowed."
            )
        }

        if (scheme != "http" && scheme != "https") {
            return StreamUrlValidationResult(
                isValid = false,
                errorMessage = "Only http and https streams are supported."
            )
        }

        if (uri.host.isNullOrBlank()) {
            return StreamUrlValidationResult(
                isValid = false,
                errorMessage = "Missing host in stream URL."
            )
        }

        val lowered = normalized.lowercase(Locale.ROOT)
        val matchedExtension = supportedExtensions.firstOrNull { lowered.contains(it) }
            ?: return StreamUrlValidationResult(
                isValid = false,
                errorMessage = "Supported stream formats: .m3u8, .mp4, .webm, .avi"
            )

        return StreamUrlValidationResult(
            isValid = true,
            normalizedUrl = normalized,
            fileKind = matchedExtension.removePrefix(".")
        )
    }

    fun isNetworkUri(uri: Uri?): Boolean {
        val scheme = uri?.scheme?.lowercase(Locale.ROOT)
        return scheme == "http" || scheme == "https"
    }
}
