package com.pocketaudio.app.util

import com.pocketaudio.app.model.ApiCommandResponse
import com.pocketaudio.app.model.BtStatus
import com.pocketaudio.app.model.DeviceStatus
import com.pocketaudio.app.model.DisplayStatus
import com.pocketaudio.app.model.PlaybackState
import com.pocketaudio.app.model.PlayerStatus
import com.pocketaudio.app.model.SdStatus
import com.pocketaudio.app.model.TrackItem
import com.pocketaudio.app.model.TransferStatus
import com.pocketaudio.app.model.WifiStatus

/**
 * Pure Kotlin JSON parser and serializer for PocketAudio's ESP32 API payloads.
 * Works identically on Android runtime and local JVM unit tests without relying on
 * Android's stubbed `org.json.JSONObject` in `android.jar`.
 */
object JsonParsers {

    fun parseDeviceStatus(jsonString: String): DeviceStatus {
        val root = SimpleJsonReader.parseObject(jsonString)

        val playerObj = root["player"] as? Map<*, *>
        val player = if (playerObj != null) {
            PlayerStatus(
                state = PlaybackState.fromRaw(playerObj["state"]?.toString()),
                track = playerObj["track"]?.toString() ?: "",
                positionS = toInt(playerObj["position_s"], 0).coerceAtLeast(0),
                durationS = toInt(playerObj["duration_s"], 0).coerceAtLeast(0),
                volume = toInt(playerObj["volume"], 70).coerceIn(0, 100)
            )
        } else {
            PlayerStatus()
        }

        val displayObj = root["display"] as? Map<*, *>
        val display = if (displayObj != null) {
            DisplayStatus(
                brightness = toInt(displayObj["brightness"], 80).coerceIn(10, 100)
            )
        } else {
            DisplayStatus()
        }

        val sdObj = root["sd"] as? Map<*, *>
        val sd = if (sdObj != null) {
            SdStatus(
                ok = toBoolean(sdObj["ok"], false),
                freeMb = toInt(sdObj["free_mb"], 0).coerceAtLeast(0),
                totalMb = toInt(sdObj["total_mb"], 0).coerceAtLeast(0)
            )
        } else {
            SdStatus()
        }

        val wifiObj = root["wifi"] as? Map<*, *>
        val wifi = if (wifiObj != null) {
            WifiStatus(
                rssi = toInt(wifiObj["rssi"], 0),
                ip = wifiObj["ip"]?.toString() ?: ""
            )
        } else {
            WifiStatus()
        }

        val btObj = root["bt"] as? Map<*, *>
        val bt = if (btObj != null) {
            BtStatus(
                connected = toBoolean(btObj["connected"], false),
                device = btObj["device"]?.toString() ?: ""
            )
        } else {
            BtStatus()
        }

        val transferObj = root["transfer"] as? Map<*, *>
        val transfer = if (transferObj != null) {
            TransferStatus(
                active = toBoolean(transferObj["active"], false),
                type = transferObj["type"]?.toString() ?: "",
                name = transferObj["name"]?.toString() ?: "",
                percent = toInt(transferObj["percent"], 0).coerceIn(0, 100)
            )
        } else {
            TransferStatus()
        }

        return DeviceStatus(
            player = player,
            display = display,
            sd = sd,
            wifi = wifi,
            bt = bt,
            transfer = transfer
        )
    }

    fun parseTracks(jsonString: String): List<TrackItem> {
        val root = SimpleJsonReader.parseObject(jsonString)
        val arr = root["tracks"] as? List<*> ?: return emptyList()
        val result = ArrayList<TrackItem>(arr.size)
        for (elem in arr) {
            val item = elem as? Map<*, *> ?: continue
            val name = item["name"]?.toString()?.trim() ?: ""
            if (name.isEmpty()) continue
            val size = toLong(item["size"], 0L).coerceAtLeast(0L)
            result.add(TrackItem(name = name, sizeBytes = size))
        }
        return result
    }

    fun parseCommandOrErrorResponse(jsonString: String?): ApiCommandResponse {
        if (jsonString.isNullOrBlank()) {
            return ApiCommandResponse(ok = false, error = "Empty response from player")
        }
        return try {
            val root = SimpleJsonReader.parseObject(jsonString)
            val ok = toBoolean(root["ok"], true)
            val err = root["error"]?.toString()?.takeIf { it.isNotBlank() }
            ApiCommandResponse(ok = ok && err == null, error = err)
        } catch (_: Exception) {
            ApiCommandResponse(ok = false, error = jsonString.trim().take(120))
        }
    }

    fun buildCommandJson(cmd: String, value: Int? = null, name: String? = null): String {
        val sb = StringBuilder("{")
        sb.append("\"cmd\":").append(escapeJsonString(cmd))
        if (value != null) {
            sb.append(",\"value\":").append(value)
        }
        if (name != null) {
            sb.append(",\"name\":").append(escapeJsonString(name))
        }
        sb.append("}")
        return sb.toString()
    }

    private fun escapeJsonString(s: String): String {
        val sb = StringBuilder("\"")
        for (ch in s) {
            when (ch) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> sb.append(ch)
            }
        }
        sb.append("\"")
        return sb.toString()
    }

    private fun toInt(v: Any?, default: Int): Int {
        return when (v) {
            is Number -> v.toInt()
            is String -> v.toDoubleOrNull()?.toInt() ?: default
            else -> default
        }
    }

    private fun toLong(v: Any?, default: Long): Long {
        return when (v) {
            is Number -> v.toLong()
            is String -> v.toDoubleOrNull()?.toLong() ?: default
            else -> default
        }
    }

    private fun toBoolean(v: Any?, default: Boolean): Boolean {
        return when (v) {
            is Boolean -> v
            is String -> v.equals("true", ignoreCase = true)
            is Number -> v.toInt() != 0
            else -> default
        }
    }

    /**
     * Minimal recursive-descent JSON reader supporting objects, arrays, strings, numbers, booleans, and null.
     */
    private class SimpleJsonReader(private val src: String) {
        private var pos = 0
        private val len = src.length

        companion object {
            fun parseObject(json: String): Map<String, Any?> {
                val reader = SimpleJsonReader(json)
                reader.skipWhitespace()
                return reader.readObject()
            }
        }

        fun skipWhitespace() {
            while (pos < len && src[pos].isWhitespace()) {
                pos++
            }
        }

        fun readValue(): Any? {
            skipWhitespace()
            if (pos >= len) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val c = src[pos]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't', 'f' -> readBoolean()
                'n' -> readNull()
                else -> if (c == '-' || c.isDigit()) readNumber() else throw IllegalArgumentException("Unexpected char '$c' at $pos")
            }
        }

        fun readObject(): Map<String, Any?> {
            expectChar('{')
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (pos < len && src[pos] == '}') {
                pos++
                return map
            }
            while (pos < len) {
                skipWhitespace()
                val key = readString()
                skipWhitespace()
                expectChar(':')
                val value = readValue()
                map[key] = value
                skipWhitespace()
                if (pos < len && src[pos] == ',') {
                    pos++
                } else if (pos < len && src[pos] == '}') {
                    pos++
                    return map
                } else {
                    throw IllegalArgumentException("Expected ',' or '}' in object at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated JSON object")
        }

        private fun readArray(): List<Any?> {
            expectChar('[')
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (pos < len && src[pos] == ']') {
                pos++
                return list
            }
            while (pos < len) {
                list.add(readValue())
                skipWhitespace()
                if (pos < len && src[pos] == ',') {
                    pos++
                } else if (pos < len && src[pos] == ']') {
                    pos++
                    return list
                } else {
                    throw IllegalArgumentException("Expected ',' or ']' in array at $pos")
                }
            }
            throw IllegalArgumentException("Unterminated JSON array")
        }

        private fun readString(): String {
            expectChar('"')
            val sb = StringBuilder()
            while (pos < len) {
                val c = src[pos++]
                if (c == '"') return sb.toString()
                if (c == '\\') {
                    if (pos >= len) break
                    when (val esc = src[pos++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> {
                            if (pos + 4 <= len) {
                                val hex = src.substring(pos, pos + 4)
                                sb.append(hex.toInt(16).toChar())
                                pos += 4
                            }
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            throw IllegalArgumentException("Unterminated JSON string")
        }

        private fun readNumber(): Number {
            val start = pos
            if (pos < len && src[pos] == '-') pos++
            var isFloat = false
            while (pos < len) {
                val c = src[pos]
                if (c.isDigit()) {
                    pos++
                } else if (c == '.' || c == 'e' || c == 'E' || c == '+') {
                    isFloat = true
                    pos++
                } else {
                    break
                }
            }
            val token = src.substring(start, pos)
            return if (isFloat) {
                token.toDouble()
            } else {
                token.toLongOrNull() ?: token.toDouble()
            }
        }

        private fun readBoolean(): Boolean {
            return if (src.startsWith("true", pos)) {
                pos += 4
                true
            } else if (src.startsWith("false", pos)) {
                pos += 5
                false
            } else {
                throw IllegalArgumentException("Invalid boolean at $pos")
            }
        }

        private fun readNull(): Any? {
            if (src.startsWith("null", pos)) {
                pos += 4
                return null
            }
            throw IllegalArgumentException("Invalid null token at $pos")
        }

        private fun expectChar(expected: Char) {
            skipWhitespace()
            if (pos >= len || src[pos] != expected) {
                throw IllegalArgumentException("Expected '$expected' at $pos")
            }
            pos++
        }
    }
}
