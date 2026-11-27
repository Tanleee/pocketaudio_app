package com.pocketaudio.app.util

import java.text.Normalizer

object FileNameSanitizer {

    private val SAFE_FIRMWARE_REGEX = Regex("^[A-Za-z0-9._-]+$")
    private val IPV4_REGEX = Regex(
        "^((25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)\\.){3}(25[0-5]|2[0-4]\\d|1\\d\\d|[1-9]?\\d)(:\\d{1,5})?$"
    )
    private val HOSTNAME_REGEX = Regex(
        "^(?![0-9.]+(?::\\d{1,5})?$)[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?(\\.[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*(:\\d{1,5})?$"
    )

    /**
     * Port of `Ce(e, t)` from `index.html`:
     * - Replaces đ/Đ with d/D
     * - NFD normalizes and strips combining diacritical marks [\u0300-\u036f]
     * - Replaces non-[A-Za-z0-9_-] with '_'
     * - Collapses multiple '_'
     * - Trims leading/trailing '_' or '-'
     * - Truncates stem to 24 chars and trims trailing '_' or '-' again
     * - Defaults empty stem to "file"
     * - Appends `.ext` if ext is non-empty, otherwise returns stem only
     */
    fun sanitizeName(rawName: String?, forcedExtension: String = ""): String {
        val raw = (rawName ?: "").trim()
        val extClean = forcedExtension.replace(Regex("[^A-Za-z0-9]"), "").lowercase()
        val dotIndex = raw.lastIndexOf('.')
        var stem = if (dotIndex > 0) raw.substring(0, dotIndex) else raw

        stem = stem
            .replace('đ', 'd')
            .replace('Đ', 'D')

        stem = Normalizer.normalize(stem, Normalizer.Form.NFD)
            .replace(Regex("[\\u0300-\\u036f]"), "")
            .replace(Regex("[^A-Za-z0-9_-]+"), "_")
            .replace(Regex("_+"), "_")
            .replace(Regex("^[_-]+|[_-]+$"), "")

        if (stem.isEmpty()) {
            stem = "file"
        }
        if (stem.length > 24) {
            stem = stem.substring(0, 24).replace(Regex("[_-]+$"), "")
        }
        if (stem.isEmpty()) {
            stem = "file"
        }

        return if (extClean.isNotEmpty()) "$stem.$extClean" else stem
    }

    fun sanitizeAudioFileName(rawName: String?): String = sanitizeName(rawName, "wav")

    fun sanitizeWallpaperName(rawName: String?): String = sanitizeName(rawName, "")

    /**
     * Exact port of `name_is_safe` in `web_server.c`:
     * - length in 1..40
     * - first character != '.'
     * - only `[A-Za-z0-9._-]`
     */
    fun isFirmwareSafeName(name: String?): Boolean {
        if (name.isNullOrEmpty()) return false
        if (name.length > 40) return false
        if (name[0] == '.') return false
        return SAFE_FIRMWARE_REGEX.matches(name)
    }

    /**
     * Validates an IPv4 address or local hostname (optionally with :port or http:// prefix).
     */
    fun normalizeAndValidateHost(input: String?): String? {
        if (input.isNullOrBlank()) return null
        val cleaned = input.trim()
            .removePrefix("http://")
            .removePrefix("https://")
            .trimEnd('/')
            .trim()
        if (cleaned.isEmpty() || cleaned.contains('/') || cleaned.contains(' ')) return null
        return if (IPV4_REGEX.matches(cleaned) || HOSTNAME_REGEX.matches(cleaned)) {
            cleaned
        } else {
            null
        }
    }
}
