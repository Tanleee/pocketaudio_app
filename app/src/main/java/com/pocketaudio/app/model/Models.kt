package com.pocketaudio.app.model

enum class PlaybackState(val raw: String) {
    PLAYING("playing"),
    PAUSED("paused"),
    STOPPED("stopped");

    companion object {
        fun fromRaw(raw: String?): PlaybackState {
            return when (raw?.lowercase()) {
                "playing" -> PLAYING
                "paused" -> PAUSED
                else -> STOPPED
            }
        }
    }
}

data class PlayerStatus(
    val state: PlaybackState = PlaybackState.STOPPED,
    val track: String = "",
    val positionS: Int = 0,
    val durationS: Int = 0,
    val volume: Int = 70
)

data class DisplayStatus(
    val brightness: Int = 80
)

data class SdStatus(
    val ok: Boolean = false,
    val freeMb: Int = 0,
    val totalMb: Int = 0
)

data class WifiStatus(
    val rssi: Int = 0,
    val ip: String = ""
)

data class BtStatus(
    val connected: Boolean = false,
    val device: String = ""
)

data class TransferStatus(
    val active: Boolean = false,
    val type: String = "",
    val name: String = "",
    val percent: Int = 0
)

data class DeviceStatus(
    val player: PlayerStatus = PlayerStatus(),
    val display: DisplayStatus = DisplayStatus(),
    val sd: SdStatus = SdStatus(),
    val wifi: WifiStatus = WifiStatus(),
    val bt: BtStatus = BtStatus(),
    val transfer: TransferStatus = TransferStatus()
)

data class TrackItem(
    val name: String,
    val sizeBytes: Long
) {
    val formattedSizeMb: String
        get() = String.format(java.util.Locale.US, "%.1f MB", sizeBytes.toDouble() / (1024.0 * 1024.0))
}

data class ApiCommandResponse(
    val ok: Boolean,
    val error: String? = null
)

sealed class ApiResult<out T> {
    data class Success<T>(val data: T) : ApiResult<T>()
    data class C3Offline(val message: String = "Player is not responding (ESP32-C3 offline)") : ApiResult<Nothing>()
    data class ApiError(val message: String, val httpCode: Int = 400) : ApiResult<Nothing>()
    data class NetworkError(val message: String, val cause: Throwable? = null) : ApiResult<Nothing>()
}

enum class AudioUploadStage {
    QUEUED,
    CONVERTING,
    UPLOADING,
    DONE,
    FAILED,
    CANCELLED
}

data class AudioQueueItem(
    val id: String,
    val uriString: String,
    val originalName: String,
    val sanitizedName: String,
    val stage: AudioUploadStage = AudioUploadStage.QUEUED,
    val progressPercent: Int = 0,
    val speedKbps: Double = 0.0,
    val wavSizeBytes: Long = 0L,
    val errorMessage: String? = null
)
