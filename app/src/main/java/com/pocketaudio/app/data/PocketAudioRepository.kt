package com.pocketaudio.app.data

import com.pocketaudio.app.model.ApiResult
import com.pocketaudio.app.model.BtStatus
import com.pocketaudio.app.model.DeviceStatus
import com.pocketaudio.app.model.DisplayStatus
import com.pocketaudio.app.model.PlaybackState
import com.pocketaudio.app.model.PlayerStatus
import com.pocketaudio.app.model.SdStatus
import com.pocketaudio.app.model.TrackItem
import com.pocketaudio.app.model.TransferStatus
import com.pocketaudio.app.model.WifiStatus
import com.pocketaudio.app.util.JsonParsers
import com.pocketaudio.app.util.WallpaperConverter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okio.BufferedSink
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

class PocketAudioRepository(
    wifiNetworkBinder: WifiNetworkBinder
) {
    companion object {
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()
        private val OCTET_STREAM_MEDIA_TYPE = "application/octet-stream".toMediaType()
        const val DEMO_HOST = "192.168.1.88 (Demo)"
    }

    // Standard client for /api/status, /api/tracks, /api/cmd (timeout 3000 ms)
    private val apiClient: OkHttpClient = OkHttpClient.Builder()
        .socketFactory(wifiNetworkBinder.wifiSocketFactory)
        .connectTimeout(3000, TimeUnit.MILLISECONDS)
        .readTimeout(3000, TimeUnit.MILLISECONDS)
        .writeTimeout(3000, TimeUnit.MILLISECONDS)
        .callTimeout(3500, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    // Streaming upload client (connect timeout 5000 ms, read/write timeout 0 = infinite)
    private val uploadClient: OkHttpClient = OkHttpClient.Builder()
        .socketFactory(wifiNetworkBinder.wifiSocketFactory)
        .connectTimeout(5000, TimeUnit.MILLISECONDS)
        .readTimeout(0, TimeUnit.MILLISECONDS)
        .writeTimeout(0, TimeUnit.MILLISECONDS)
        .callTimeout(0, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build()

    private val activeUploadCall = AtomicReference<Call?>(null)

    // --- Virtual Demo Device State (for Emulator / Hardware-less Testing) ---
    private val demoMutex = Mutex()
    private var demoTracks = mutableListOf(
        TrackItem("lofi_midnight_study.wav", 18_450_000L),
        TrackItem("synthwave_horizon.wav", 24_120_000L),
        TrackItem("acoustic_morning.wav", 14_800_000L),
        TrackItem("chiptune_esp32_jam.wav", 9_640_000L)
    )
    private var demoState = PlaybackState.PLAYING
    private var demoTrackIndex = 0
    private var demoPositionS = 42
    private var demoDurationS = 195
    private var demoVolume = 72
    private var demoBrightness = 85
    private var demoLastTickMs = System.currentTimeMillis()
    private var demoTransfer = TransferStatus()

    private fun buildBaseUrl(host: String): String {
        val clean = host.trim().removePrefix("http://").removePrefix("https://").trimEnd('/')
        return "http://$clean"
    }

    suspend fun probeDeviceStatus(host: String, isDemo: Boolean = false): ApiResult<DeviceStatus> {
        if (isDemo || host == DEMO_HOST) {
            return ApiResult.Success(getDemoStatus())
        }
        return fetchStatus(host, isDemo = false)
    }

    suspend fun fetchStatus(host: String, isDemo: Boolean): ApiResult<DeviceStatus> =
        withContext(Dispatchers.IO) {
            if (isDemo || host == DEMO_HOST) {
                return@withContext ApiResult.Success(getDemoStatus())
            }

            val url = "${buildBaseUrl(host)}/api/status"
            val request = Request.Builder()
                .url(url)
                .header("Cache-Control", "no-store, no-cache")
                .header("Pragma", "no-cache")
                .get()
                .build()

            try {
                apiClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string() ?: ""
                    if (response.code == 503) {
                        return@withContext ApiResult.C3Offline()
                    }
                    if (!response.isSuccessful) {
                        val parsedErr = JsonParsers.parseCommandOrErrorResponse(bodyStr)
                        return@withContext ApiResult.ApiError(
                            message = parsedErr.error ?: "HTTP ${response.code}",
                            httpCode = response.code
                        )
                    }
                    val status = JsonParsers.parseDeviceStatus(bodyStr)
                    ApiResult.Success(status)
                }
            } catch (e: Exception) {
                ApiResult.NetworkError(e.message ?: "Connection failed", e)
            }
        }

    suspend fun fetchTracks(host: String, isDemo: Boolean): ApiResult<List<TrackItem>> =
        withContext(Dispatchers.IO) {
            if (isDemo || host == DEMO_HOST) {
                return@withContext demoMutex.withLock {
                    ApiResult.Success(demoTracks.toList())
                }
            }

            val url = "${buildBaseUrl(host)}/api/tracks"
            val request = Request.Builder()
                .url(url)
                .header("Cache-Control", "no-store, no-cache")
                .get()
                .build()

            try {
                apiClient.newCall(request).execute().use { response ->
                    val bodyStr = response.body?.string() ?: ""
                    if (response.code == 503) {
                        return@withContext ApiResult.C3Offline()
                    }
                    if (!response.isSuccessful) {
                        val parsedErr = JsonParsers.parseCommandOrErrorResponse(bodyStr)
                        return@withContext ApiResult.ApiError(
                            message = parsedErr.error ?: "HTTP ${response.code}",
                            httpCode = response.code
                        )
                    }
                    // Check if firmware returned {"ok":false,"error":"..."} with 200
                    if (bodyStr.contains("\"ok\":false")) {
                        val parsedErr = JsonParsers.parseCommandOrErrorResponse(bodyStr)
                        if (!parsedErr.ok && parsedErr.error != null) {
                            return@withContext ApiResult.ApiError(parsedErr.error, response.code)
                        }
                    }
                    val tracks = JsonParsers.parseTracks(bodyStr)
                    ApiResult.Success(tracks)
                }
            } catch (e: Exception) {
                ApiResult.NetworkError(e.message ?: "Unable to fetch tracks", e)
            }
        }

    suspend fun sendCommand(
        host: String,
        isDemo: Boolean,
        cmd: String,
        value: Int? = null,
        name: String? = null
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        if (isDemo || host == DEMO_HOST) {
            return@withContext handleDemoCommand(cmd, value, name)
        }

        val url = "${buildBaseUrl(host)}/api/cmd"
        val payload = JsonParsers.buildCommandJson(cmd = cmd, value = value, name = name)
        val request = Request.Builder()
            .url(url)
            .post(payload.toRequestBody(JSON_MEDIA_TYPE))
            .build()

        try {
            apiClient.newCall(request).execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (response.code == 503) {
                    return@withContext ApiResult.C3Offline()
                }
                val parsed = JsonParsers.parseCommandOrErrorResponse(bodyStr)
                if (!response.isSuccessful || !parsed.ok) {
                    return@withContext ApiResult.ApiError(
                        message = parsed.error ?: "Command '$cmd' failed (HTTP ${response.code})",
                        httpCode = response.code
                    )
                }
                ApiResult.Success(Unit)
            }
        } catch (e: Exception) {
            ApiResult.NetworkError(e.message ?: "Failed to send command", e)
        }
    }

    /**
     * Streams a converted WAV file from disk to `POST /api/upload/audio?name=<sanitized>.wav`
     * with fixed `Content-Length` and `application/octet-stream` body.
     */
    suspend fun uploadAudioFile(
        host: String,
        isDemo: Boolean,
        sanitizedFileName: String,
        wavFile: File,
        isCancelled: () -> Boolean,
        onProgress: (percent: Int, speedKbps: Double) -> Unit
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        val totalBytes = wavFile.length()
        if (totalBytes < 64L) {
            return@withContext ApiResult.ApiError("Converted WAV file is too small")
        }

        if (isDemo || host == DEMO_HOST) {
            return@withContext simulateDemoUpload(
                type = "audio",
                name = sanitizedFileName,
                totalBytes = totalBytes,
                isCancelled = isCancelled,
                onProgress = onProgress,
                onComplete = {
                    demoMutex.withLock {
                        demoTracks.removeAll { it.name.equals(sanitizedFileName, ignoreCase = true) }
                        demoTracks.add(0, TrackItem(sanitizedFileName, totalBytes))
                    }
                }
            )
        }

        val encodedName = URLEncoder.encode(sanitizedFileName, "UTF-8")
        val url = "${buildBaseUrl(host)}/api/upload/audio?name=$encodedName"

        val requestBody = object : RequestBody() {
            override fun contentType() = OCTET_STREAM_MEDIA_TYPE
            override fun contentLength(): Long = totalBytes

            override fun writeTo(sink: BufferedSink) {
                val buffer = ByteArray(16 * 1024)
                var uploaded = 0L
                val startTimeNs = System.nanoTime()
                var lastReportMs = 0L

                FileInputStream(wavFile).use { fis ->
                    var read: Int
                    while (fis.read(buffer).also { read = it } != -1) {
                        if (isCancelled()) {
                            throw IOException("Upload cancelled")
                        }
                        sink.write(buffer, 0, read)
                        uploaded += read

                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastReportMs >= 80L || uploaded == totalBytes) {
                            lastReportMs = nowMs
                            val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0)
                                .coerceAtLeast(0.05)
                            val kbps = (uploaded / 1024.0) / elapsedSec
                            val pct = ((uploaded * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            onProgress(pct, kbps)
                        }
                    }
                    sink.flush()
                }
            }
        }

        val request = Request.Builder()
            .url(url)
            .header("Content-Type", "application/octet-stream")
            .post(requestBody)
            .build()

        val call = uploadClient.newCall(request)
        activeUploadCall.set(call)
        try {
            call.execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (response.code == 503) {
                    return@withContext ApiResult.C3Offline()
                }
                val parsed = JsonParsers.parseCommandOrErrorResponse(bodyStr)
                if (!response.isSuccessful || !parsed.ok) {
                    return@withContext ApiResult.ApiError(
                        message = parsed.error ?: "Audio upload failed (HTTP ${response.code})",
                        httpCode = response.code
                    )
                }
                onProgress(100, 0.0)
                ApiResult.Success(Unit)
            }
        } catch (e: Exception) {
            ApiResult.NetworkError(e.message ?: "Upload interrupted", e)
        } finally {
            activeUploadCall.compareAndSet(call, null)
        }
    }

    /**
     * Streams a 153,600-byte RGB565 little-endian buffer to `POST /api/upload/wallpaper?name=<name>`
     * with fixed `Content-Length: 153600` and `application/octet-stream`.
     */
    suspend fun uploadWallpaperBytes(
        host: String,
        isDemo: Boolean,
        sanitizedName: String,
        rgb565Bytes: ByteArray,
        isCancelled: () -> Boolean,
        onProgress: (percent: Int, speedKbps: Double) -> Unit
    ): ApiResult<Unit> = withContext(Dispatchers.IO) {
        if (rgb565Bytes.size != WallpaperConverter.EXPECTED_RGB565_BYTES) {
            return@withContext ApiResult.ApiError(
                "Wallpaper must be exactly ${WallpaperConverter.EXPECTED_RGB565_BYTES} bytes (240x320 RGB565)"
            )
        }

        if (isDemo || host == DEMO_HOST) {
            return@withContext simulateDemoUpload(
                type = "wallpaper",
                name = sanitizedName,
                totalBytes = rgb565Bytes.size.toLong(),
                isCancelled = isCancelled,
                onProgress = onProgress,
                onComplete = {}
            )
        }

        val encodedName = URLEncoder.encode(sanitizedName, "UTF-8")
        val url = "${buildBaseUrl(host)}/api/upload/wallpaper?name=$encodedName"
        val totalBytes = rgb565Bytes.size.toLong()

        val requestBody = object : RequestBody() {
            override fun contentType() = OCTET_STREAM_MEDIA_TYPE
            override fun contentLength(): Long = totalBytes

            override fun writeTo(sink: BufferedSink) {
                val chunkSize = 8 * 1024
                var offset = 0
                val startTimeNs = System.nanoTime()
                while (offset < rgb565Bytes.size) {
                    if (isCancelled()) {
                        throw IOException("Wallpaper upload cancelled")
                    }
                    val count = minOf(chunkSize, rgb565Bytes.size - offset)
                    sink.write(rgb565Bytes, offset, count)
                    sink.flush()
                    offset += count
                    val elapsedSec = ((System.nanoTime() - startTimeNs) / 1_000_000_000.0)
                        .coerceAtLeast(0.02)
                    val kbps = (offset / 1024.0) / elapsedSec
                    val pct = ((offset * 100) / rgb565Bytes.size).coerceIn(0, 100)
                    onProgress(pct, kbps)
                }
            }
        }

        val request = Request.Builder()
            .url(url)
            .header("Content-Type", "application/octet-stream")
            .post(requestBody)
            .build()

        val call = uploadClient.newCall(request)
        activeUploadCall.set(call)
        try {
            call.execute().use { response ->
                val bodyStr = response.body?.string() ?: ""
                if (response.code == 503) {
                    return@withContext ApiResult.C3Offline()
                }
                val parsed = JsonParsers.parseCommandOrErrorResponse(bodyStr)
                if (!response.isSuccessful || !parsed.ok) {
                    return@withContext ApiResult.ApiError(
                        message = parsed.error ?: "Wallpaper upload failed (HTTP ${response.code})",
                        httpCode = response.code
                    )
                }
                onProgress(100, 0.0)
                ApiResult.Success(Unit)
            }
        } catch (e: Exception) {
            ApiResult.NetworkError(e.message ?: "Wallpaper upload interrupted", e)
        } finally {
            activeUploadCall.compareAndSet(call, null)
        }
    }

    fun cancelActiveUpload() {
        activeUploadCall.getAndSet(null)?.cancel()
    }

    // --- Demo Mode Implementation ---
    private suspend fun getDemoStatus(): DeviceStatus = demoMutex.withLock {
        val now = System.currentTimeMillis()
        val elapsedSec = ((now - demoLastTickMs) / 1000L).toInt()
        if (elapsedSec > 0) {
            demoLastTickMs = now
            if (demoState == PlaybackState.PLAYING && demoTracks.isNotEmpty()) {
                demoPositionS += elapsedSec
                if (demoPositionS >= demoDurationS) {
                    demoPositionS = 0
                    demoTrackIndex = (demoTrackIndex + 1) % demoTracks.size
                }
            }
        }

        val activeTrackName = if (demoTracks.isNotEmpty()) {
            demoTracks[demoTrackIndex.coerceIn(0, demoTracks.lastIndex)].name
        } else {
            ""
        }

        val usedBytes = demoTracks.sumOf { it.sizeBytes }
        val totalMb = 16384
        val freeMb = (totalMb - (usedBytes / (1024 * 1024)).toInt()).coerceAtLeast(100)

        DeviceStatus(
            player = PlayerStatus(
                state = if (demoTracks.isEmpty()) PlaybackState.STOPPED else demoState,
                track = activeTrackName,
                positionS = if (demoState == PlaybackState.STOPPED) 0 else demoPositionS,
                durationS = if (demoTracks.isEmpty()) 0 else demoDurationS,
                volume = demoVolume
            ),
            display = DisplayStatus(brightness = demoBrightness),
            sd = SdStatus(ok = true, freeMb = freeMb, totalMb = totalMb),
            wifi = WifiStatus(rssi = -54, ip = "192.168.1.88"),
            bt = BtStatus(connected = true, device = "JBL Flip 6 (Demo)"),
            transfer = demoTransfer
        )
    }

    private suspend fun handleDemoCommand(
        cmd: String,
        value: Int?,
        name: String?
    ): ApiResult<Unit> = demoMutex.withLock {
        demoLastTickMs = System.currentTimeMillis()
        when (cmd) {
            "play" -> {
                if (demoTracks.isEmpty()) {
                    return@withLock ApiResult.ApiError("No tracks on SD card")
                }
                demoState = PlaybackState.PLAYING
            }
            "pause" -> {
                demoState = if (demoState == PlaybackState.PLAYING) {
                    PlaybackState.PAUSED
                } else {
                    PlaybackState.PLAYING
                }
            }
            "stop" -> {
                demoState = PlaybackState.STOPPED
                demoPositionS = 0
            }
            "next" -> {
                if (demoTracks.isNotEmpty()) {
                    demoTrackIndex = (demoTrackIndex + 1) % demoTracks.size
                    demoPositionS = 0
                    demoState = PlaybackState.PLAYING
                }
            }
            "prev" -> {
                if (demoTracks.isNotEmpty()) {
                    demoTrackIndex = if (demoTrackIndex - 1 < 0) demoTracks.lastIndex else demoTrackIndex - 1
                    demoPositionS = 0
                    demoState = PlaybackState.PLAYING
                }
            }
            "volume" -> {
                demoVolume = (value ?: demoVolume).coerceIn(0, 100)
            }
            "brightness" -> {
                demoBrightness = (value ?: demoBrightness).coerceIn(10, 100)
            }
            "play_track" -> {
                val idx = demoTracks.indexOfFirst { it.name == name }
                if (idx < 0) {
                    return@withLock ApiResult.ApiError("Track not found: ${name ?: ""}")
                }
                demoTrackIndex = idx
                demoPositionS = 0
                demoDurationS = 180 + (idx * 27) % 90
                demoState = PlaybackState.PLAYING
            }
            "delete_track" -> {
                val idx = demoTracks.indexOfFirst { it.name == name }
                if (idx < 0) {
                    return@withLock ApiResult.ApiError("Track not found: ${name ?: ""}")
                }
                demoTracks.removeAt(idx)
                if (demoTracks.isEmpty()) {
                    demoTrackIndex = 0
                    demoState = PlaybackState.STOPPED
                    demoPositionS = 0
                } else if (demoTrackIndex >= demoTracks.size) {
                    demoTrackIndex = 0
                }
            }
            else -> return@withLock ApiResult.ApiError("Unknown command")
        }
        ApiResult.Success(Unit)
    }

    private suspend fun simulateDemoUpload(
        type: String,
        name: String,
        totalBytes: Long,
        isCancelled: () -> Boolean,
        onProgress: (percent: Int, speedKbps: Double) -> Unit,
        onComplete: suspend () -> Unit
    ): ApiResult<Unit> {
        val steps = 20
        val simulatedSpeedKbps = 215.0
        try {
            for (step in 1..steps) {
                if (isCancelled()) {
                    return ApiResult.NetworkError("Upload cancelled")
                }
                val pct = (step * 100) / steps
                demoMutex.withLock {
                    demoTransfer = TransferStatus(
                        active = true,
                        type = type,
                        name = name,
                        percent = pct
                    )
                }
                onProgress(pct, simulatedSpeedKbps)
                delay(65L)
            }
            onComplete()
            return ApiResult.Success(Unit)
        } finally {
            demoMutex.withLock {
                demoTransfer = TransferStatus(active = false)
            }
        }
    }
}
