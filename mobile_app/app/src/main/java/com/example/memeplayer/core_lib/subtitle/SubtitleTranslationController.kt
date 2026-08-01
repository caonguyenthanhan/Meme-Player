package com.example.memeplayer.core_lib.subtitle

import android.content.Context
import com.google.mlkit.common.model.DownloadConditions
import com.google.mlkit.nl.languageid.LanguageIdentification
import com.google.mlkit.nl.languageid.LanguageIdentificationOptions
import com.google.mlkit.nl.translate.TranslateLanguage
import com.google.mlkit.nl.translate.Translation
import com.google.mlkit.nl.translate.Translator
import com.google.mlkit.nl.translate.TranslatorOptions

class SubtitleTranslationController(
    context: Context,
    private val onStatusChanged: (String) -> Unit = {}
) {

    data class TranslationLanguageOption(
        val languageTag: String,
        val label: String
    )

    companion object {
        val SUPPORTED_LANGUAGES = listOf(
            TranslationLanguageOption("en", "English"),
            TranslationLanguageOption("vi", "Vietnamese"),
            TranslationLanguageOption("es", "Spanish"),
            TranslationLanguageOption("fr", "French"),
            TranslationLanguageOption("de", "German"),
            TranslationLanguageOption("pt", "Portuguese"),
            TranslationLanguageOption("ru", "Russian"),
            TranslationLanguageOption("ja", "Japanese"),
            TranslationLanguageOption("ko", "Korean"),
            TranslationLanguageOption("zh", "Chinese")
        )

        const val DEFAULT_TARGET_LANGUAGE = "en"
    }

    private val appContext = context.applicationContext
    private val languageIdentifier = LanguageIdentification.getClient(
        LanguageIdentificationOptions.Builder()
            .setConfidenceThreshold(0.4f)
            .build()
    )
    private val translators = mutableMapOf<String, Translator>()
    private val readyPairs = mutableSetOf<String>()
    private val preparingPairs = mutableSetOf<String>()
    private val sessionCache = object : LinkedHashMap<String, String>(128, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, String>?): Boolean {
            return size > 256
        }
    }
    private val pendingCallbacks = mutableMapOf<String, MutableList<(String) -> Unit>>()

    fun getCachedTranslation(targetLanguageTag: String, text: String): String? {
        return sessionCache[buildCacheKey(targetLanguageTag, text)]
    }

    fun requestTranslation(
        text: String,
        targetLanguageTag: String,
        onTranslated: (String) -> Unit
    ) {
        if (text.isBlank()) {
            onTranslated("")
            return
        }

        val cacheKey = buildCacheKey(targetLanguageTag, text)
        sessionCache[cacheKey]?.let {
            onTranslated(it)
            return
        }

        val callbacks = pendingCallbacks.getOrPut(cacheKey) { mutableListOf() }
        callbacks += onTranslated
        if (callbacks.size > 1) {
            return
        }

        identifyLanguage(text) { sourceLanguageTag ->
            val sourceLanguage = sourceLanguageTag?.let(TranslateLanguage::fromLanguageTag)
            val targetLanguage = TranslateLanguage.fromLanguageTag(targetLanguageTag)

            when {
                sourceLanguage == null || targetLanguage == null -> {
                    onStatusChanged("Translation unavailable for this subtitle")
                    deliver(cacheKey, text)
                }
                sourceLanguage == targetLanguage -> {
                    deliver(cacheKey, text)
                }
                else -> {
                    translateWithPair(
                        cacheKey = cacheKey,
                        text = text,
                        sourceLanguage = sourceLanguage,
                        targetLanguage = targetLanguage
                    )
                }
            }
        }
    }

    fun prefetch(texts: List<String>, targetLanguageTag: String) {
        texts.asSequence()
            .filter { it.isNotBlank() }
            .distinct()
            .take(2)
            .forEach { text ->
                requestTranslation(text, targetLanguageTag) { }
            }
    }

    fun clearSessionCache() {
        sessionCache.clear()
        pendingCallbacks.clear()
    }

    fun close() {
        translators.values.forEach { it.close() }
        translators.clear()
        readyPairs.clear()
        preparingPairs.clear()
        pendingCallbacks.clear()
        sessionCache.clear()
        languageIdentifier.close()
    }

    private fun identifyLanguage(text: String, onResult: (String?) -> Unit) {
        languageIdentifier.identifyLanguage(text)
            .addOnSuccessListener { languageTag ->
                onResult(languageTag.takeUnless { it == "und" })
            }
            .addOnFailureListener {
                onResult(null)
            }
    }

    private fun translateWithPair(
        cacheKey: String,
        text: String,
        sourceLanguage: String,
        targetLanguage: String
    ) {
        val pairKey = "$sourceLanguage->$targetLanguage"
        val translator = translators.getOrPut(pairKey) {
            val options = TranslatorOptions.Builder()
                .setSourceLanguage(sourceLanguage)
                .setTargetLanguage(targetLanguage)
                .build()
            Translation.getClient(options)
        }

        val translateNow = {
            translator.translate(text)
                .addOnSuccessListener { translatedText ->
                    deliver(cacheKey, translatedText)
                }
                .addOnFailureListener {
                    onStatusChanged("Showing original subtitle while translation is unavailable")
                    deliver(cacheKey, text)
                }
        }

        when {
            readyPairs.contains(pairKey) -> translateNow()
            preparingPairs.contains(pairKey) -> {
                onStatusChanged("Downloading translation model…")
                emitWithoutCaching(cacheKey, text)
            }
            else -> {
                preparingPairs += pairKey
                onStatusChanged("Downloading translation model…")
                translator.downloadModelIfNeeded(DownloadConditions.Builder().build())
                    .addOnSuccessListener {
                        preparingPairs.remove(pairKey)
                        readyPairs += pairKey
                        onStatusChanged("Translation ready")
                        translateNow()
                    }
                    .addOnFailureListener {
                        preparingPairs.remove(pairKey)
                        onStatusChanged("Model download failed, showing original subtitle")
                        emitWithoutCaching(cacheKey, text)
                    }
            }
        }
    }

    private fun deliver(cacheKey: String, text: String) {
        sessionCache[cacheKey] = text
        val callbacks = pendingCallbacks.remove(cacheKey).orEmpty()
        callbacks.forEach { it(text) }
    }

    private fun emitWithoutCaching(cacheKey: String, text: String) {
        val callbacks = pendingCallbacks.remove(cacheKey).orEmpty()
        callbacks.forEach { it(text) }
    }

    private fun buildCacheKey(targetLanguageTag: String, text: String): String {
        return "${appContext.packageName}|$targetLanguageTag|$text"
    }
}
