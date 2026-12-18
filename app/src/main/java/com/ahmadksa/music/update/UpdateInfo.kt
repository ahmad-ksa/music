package com.ahmadksa.music.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The update.json file published next to the APK. */
@Serializable
data class UpdateInfo(
    val versionCode: Long,
    val versionName: String,
    val url: String,
    val sizeBytes: Long,
    val sha256: String,
    /** What is new, by language code. */
    val notes: Map<String, List<String>> = emptyMap(),
) {
    fun notesFor(language: String): List<String> = notes[language] ?: notes["en"].orEmpty()

    companion object {
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): UpdateInfo = json.decodeFromString(text)
    }
}
