package com.pocketaudio.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.pocketaudio.app.data.DiscoveredEndpoint
import com.pocketaudio.app.data.NsdDiscoveryManager
import com.pocketaudio.app.data.PocketAudioRepository
import com.pocketaudio.app.data.SettingsDataStore
import com.pocketaudio.app.data.WifiNetworkBinder
import com.pocketaudio.app.model.ApiResult
import com.pocketaudio.app.model.AudioQueueItem
import com.pocketaudio.app.model.AudioUploadStage
import com.pocketaudio.app.model.DeviceStatus
import com.pocketaudio.app.model.PlaybackState
import com.pocketaudio.app.model.TrackItem
import com.pocketaudio.app.service.UploadForegroundService
import com.pocketaudio.app.util.FileNameSanitizer
import com.pocketaudio.app.util.WallpaperConverter
import com.pocketaudio.app.util.WavTranscoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import java.util.concurrent.atomic.AtomicBoolean

enum class MainTab {
    PLAYER,
    LIBRARY,
    UPLOAD
}

enum class UploadSubTab {
    MUSIC,
    WALLPAPER
}

enum class ConnectionPhase {
    SEARCHING,
    NOT_FOUND,
    CONNECTED
}

data class PocketAudioUiState(
    val connectionPhase: ConnectionPhase = ConnectionPhase.SEARCHING,
    val connectedHost: String = "",
    val connectedDeviceName: String = "PocketAudio ESP32",
    val isLiveConnected: Boolean = false,
    val isRetryingConnection: Boolean = false,
    val isC3Offline: Boolean = false,
    val isWifiAvailable: Boolean = true,
    val isDemoMode: Boolean = false,
    val lastSavedIp: String = "",
    val manualIpInput: String = "",
    val manualIpError: String? = null,
    val isStatusHeaderExpanded: Boolean = true,
    val currentTab: MainTab = MainTab.PLAYER,
    val uploadSubTab: UploadSubTab = UploadSubTab.MUSIC,
    val isSettingsOpen: Boolean = false,
    val status: DeviceStatus = DeviceStatus(),
    val sliderVolume: Int = 70,
    val sliderBrightness: Int = 80,
    val tracks: List<TrackItem> = emptyList(),
    val isLoadingTracks: Boolean = false,
    val trackSearchQuery: String = "",
    // Music upload queue
    val audioQueue: List<AudioQueueItem> = emptyList(),
    val isAudioUploadRunning: Boolean = false,
    val hasUploadInterruption: Boolean = false,
    val volumeGain: Float = SettingsDataStore.DEFAULT_VOLUME_GAIN,
    // Wallpaper upload state
    val wallpaperSourceBitmap: Bitmap? = null,
    val wallpaperPreviewBitmap: Bitmap? = null,
    val wallpaperRgb565Bytes: ByteArray? = null,
    val wallpaperNameInput: String = "",
    val wallpaperSanitizedName: String = "wallpaper",
    val wallpaperZoom: Float = 1f,
    val wallpaperOffsetX: Float = 0f,
    val wallpaperOffsetY: Float = 0f,
    val wallpaperDither: Boolean = true,
    val isWallpaperUploading: Boolean = false,
    val wallpaperUploadPercent: Int = 0,
    val wallpaperUploadSpeedKbps: Double = 0.0
) {
    val isAnyUploadActive: Boolean
        get() = isAudioUploadRunning || isWallpaperUploading

    val filteredTracks: List<TrackItem>
        get() {
            val q = trackSearchQuery.trim()
            return if (q.isEmpty()) {
                tracks
            } else {
                tracks.filter { it.name.contains(q, ignoreCase = true) }
            }
        }
}

class PocketAudioViewModel(
    private val appContext: Context,
    private val repository: PocketAudioRepository,
    private val settingsDataStore: SettingsDataStore,
    private val wifiNetworkBinder: WifiNetworkBinder,
    private val nsdDiscoveryManager: NsdDiscoveryManager
) : ViewModel() {

    private val _uiState = MutableStateFlow(PocketAudioUiState())
    val uiState: StateFlow<PocketAudioUiState> = _uiState.asStateFlow()

    private val _snackbarFlow = MutableSharedFlow<String>(
        extraBufferCapacity = 8,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val snackbarFlow: SharedFlow<String> = _snackbarFlow.asSharedFlow()

    private var discoveryJob: Job? = null
    private var pollingJob: Job? = null
    private var volumeDebounceJob: Job? = null
    private var brightnessDebounceJob: Job? = null
    private var audioQueueJob: Job? = null
    private var wallpaperQuantizeJob: Job? = null
    private var wallpaperUploadJob: Job? = null

    private var isDraggingVolume: Boolean = false
    private var volumeHoldUntilMs: Long = 0L
    private var isDraggingBrightness: Boolean = false
    private var brightnessHoldUntilMs: Long = 0L

    private val cancelUploadFlag = AtomicBoolean(false)

    init {
        UploadForegroundService.onCancelRequested = {
            cancelAllActiveUploads()
        }

        // Observe WiFi availability
        viewModelScope.launch {
            wifiNetworkBinder.isWifiConnected.collect { wifiOk ->
                _uiState.update { it.copy(isWifiAvailable = wifiOk) }
            }
        }

        // Load saved preferences and begin discovery or demo connection
        viewModelScope.launch {
            val prefs = settingsDataStore.settingsFlow.first()
            _uiState.update {
                it.copy(
                    lastSavedIp = prefs.lastConnectedIp,
                    manualIpInput = prefs.manualIp.ifEmpty { prefs.lastConnectedIp },
                    isDemoMode = prefs.demoMode,
                    volumeGain = prefs.volumeGain
                )
            }
            if (prefs.demoMode) {
                connectToHost(
                    host = PocketAudioRepository.DEMO_HOST,
                    deviceName = "PocketAudio ESP32 (Demo)",
                    isDemo = true
                )
            } else {
                startDeviceDiscovery()
            }
        }
    }

    fun showSnackbar(message: String) {
        if (message.isNotBlank()) {
            _snackbarFlow.tryEmit(message)
        }
    }

    fun selectTab(tab: MainTab) {
        _uiState.update { it.copy(currentTab = tab, isSettingsOpen = false) }
        if (tab == MainTab.LIBRARY && _uiState.value.connectionPhase == ConnectionPhase.CONNECTED) {
            refreshTracks()
        }
    }

    fun selectUploadSubTab(subTab: UploadSubTab) {
        _uiState.update { it.copy(uploadSubTab = subTab) }
    }

    fun setSettingsOpen(open: Boolean) {
        _uiState.update { it.copy(isSettingsOpen = open) }
    }

    fun toggleStatusHeaderExpanded() {
        _uiState.update { it.copy(isStatusHeaderExpanded = !it.isStatusHeaderExpanded) }
    }

    // --- Device Discovery & Manual IP ---

    fun startDeviceDiscovery() {
        if (_uiState.value.isDemoMode) {
            connectToHost(
                host = PocketAudioRepository.DEMO_HOST,
                deviceName = "PocketAudio ESP32 (Demo)",
                isDemo = true
            )
            return
        }

        discoveryJob?.cancel()
        pollingJob?.cancel()
        nsdDiscoveryManager.stopDiscovery()
        wifiNetworkBinder.refreshWifiState()

        _uiState.update {
            it.copy(
                connectionPhase = ConnectionPhase.SEARCHING,
                isLiveConnected = false,
                isRetryingConnection = false,
                isC3Offline = false,
                manualIpError = null
            )
        }

        val wonAtomic = AtomicBoolean(false)

        fun tryCandidateHost(candidateHost: String, candidateName: String) {
            viewModelScope.launch {
                val res = repository.probeDeviceStatus(candidateHost, isDemo = false)
                val isReachable = res is ApiResult.Success || res is ApiResult.C3Offline
                if (isReachable && wonAtomic.compareAndSet(false, true)) {
                    nsdDiscoveryManager.stopDiscovery()
                    discoveryJob?.cancel()
                    settingsDataStore.saveLastConnectedIp(candidateHost)
                    val initialStatus = (res as? ApiResult.Success)?.data ?: DeviceStatus()
                    onEndpointConnected(
                        host = candidateHost,
                        deviceName = candidateName,
                        initialStatus = initialStatus,
                        c3Offline = res is ApiResult.C3Offline,
                        isDemo = false
                    )
                }
            }
        }

        // Start NSD scan for _http._tcp "PocketAudio"
        nsdDiscoveryManager.startDiscovery { endpoint: DiscoveredEndpoint ->
            if (!wonAtomic.get()) {
                tryCandidateHost(endpoint.hostWithPort, endpoint.serviceName)
            }
        }

        // In parallel, probe last saved IP and fallback musicplayer.local
        discoveryJob = viewModelScope.launch {
            val savedIp = _uiState.value.lastSavedIp
            if (savedIp.isNotBlank()) {
                tryCandidateHost(savedIp, "PocketAudio ESP32")
            }
            tryCandidateHost(NsdDiscoveryManager.FALLBACK_MDNS_HOST, "PocketAudio ESP32")

            // Retry probing saved IP and musicplayer.local once more during the 8s window
            delay(3000L)
            if (!wonAtomic.get()) {
                if (savedIp.isNotBlank()) {
                    tryCandidateHost(savedIp, "PocketAudio ESP32")
                }
                tryCandidateHost(NsdDiscoveryManager.FALLBACK_MDNS_HOST, "PocketAudio ESP32")
            }

            // Wait until 8 seconds total have elapsed
            delay(5000L)
            if (!wonAtomic.get()) {
                nsdDiscoveryManager.stopDiscovery()
                _uiState.update {
                    it.copy(
                        connectionPhase = ConnectionPhase.NOT_FOUND,
                        isLiveConnected = false
                    )
                }
            }
        }
    }

    fun updateManualIpInput(input: String) {
        _uiState.update { it.copy(manualIpInput = input, manualIpError = null) }
    }

    fun connectManualIp(rawInput: String) {
        val normalized = FileNameSanitizer.normalizeAndValidateHost(rawInput)
        if (normalized == null) {
            _uiState.update {
                it.copy(manualIpError = "Please enter a valid IPv4 address (e.g. 192.168.1.50) or hostname")
            }
            return
        }

        discoveryJob?.cancel()
        nsdDiscoveryManager.stopDiscovery()

        _uiState.update {
            it.copy(
                manualIpInput = normalized,
                manualIpError = null,
                connectionPhase = ConnectionPhase.SEARCHING
            )
        }

        viewModelScope.launch {
            settingsDataStore.saveManualIp(normalized)
            if (_uiState.value.isDemoMode) {
                settingsDataStore.setDemoMode(false)
                _uiState.update { it.copy(isDemoMode = false) }
            }
            val result = repository.probeDeviceStatus(normalized, isDemo = false)
            when (result) {
                is ApiResult.Success -> {
                    settingsDataStore.saveLastConnectedIp(normalized)
                    onEndpointConnected(
                        host = normalized,
                        deviceName = "PocketAudio ESP32",
                        initialStatus = result.data,
                        c3Offline = false,
                        isDemo = false
                    )
                }
                is ApiResult.C3Offline -> {
                    settingsDataStore.saveLastConnectedIp(normalized)
                    onEndpointConnected(
                        host = normalized,
                        deviceName = "PocketAudio ESP32",
                        initialStatus = DeviceStatus(),
                        c3Offline = true,
                        isDemo = false
                    )
                }
                is ApiResult.ApiError -> {
                    _uiState.update {
                        it.copy(
                            connectionPhase = ConnectionPhase.NOT_FOUND,
                            manualIpError = result.message
                        )
                    }
                    showSnackbar(result.message)
                }
                is ApiResult.NetworkError -> {
                    _uiState.update {
                        it.copy(
                            connectionPhase = ConnectionPhase.NOT_FOUND,
                            manualIpError = "Could not reach PocketAudio at $normalized"
                        )
                    }
                    showSnackbar("Could not reach PocketAudio at $normalized")
                }
            }
        }
    }

    private fun connectToHost(host: String, deviceName: String, isDemo: Boolean) {
        discoveryJob?.cancel()
        nsdDiscoveryManager.stopDiscovery()
        viewModelScope.launch {
            val res = repository.probeDeviceStatus(host, isDemo = isDemo)
            val status = (res as? ApiResult.Success)?.data ?: DeviceStatus()
            onEndpointConnected(
                host = host,
                deviceName = deviceName,
                initialStatus = status,
                c3Offline = res is ApiResult.C3Offline,
                isDemo = isDemo
            )
        }
    }

    private fun onEndpointConnected(
        host: String,
        deviceName: String,
        initialStatus: DeviceStatus,
        c3Offline: Boolean,
        isDemo: Boolean
    ) {
        _uiState.update {
            it.copy(
                connectionPhase = ConnectionPhase.CONNECTED,
                connectedHost = host,
                connectedDeviceName = deviceName,
                isLiveConnected = true,
                isRetryingConnection = false,
                isC3Offline = c3Offline,
                isDemoMode = isDemo,
                lastSavedIp = if (isDemo) it.lastSavedIp else host,
                status = initialStatus,
                sliderVolume = initialStatus.player.volume,
                sliderBrightness = initialStatus.display.brightness
            )
        }
        startStatusPolling()
        refreshTracks()
    }

    fun disconnectAndFindAnother() {
        cancelAllActiveUploads()
        pollingJob?.cancel()
        discoveryJob?.cancel()
        nsdDiscoveryManager.stopDiscovery()

        viewModelScope.launch {
            if (_uiState.value.isDemoMode) {
                settingsDataStore.setDemoMode(false)
            }
            _uiState.update {
                it.copy(
                    isDemoMode = false,
                    isSettingsOpen = false,
                    connectedHost = "",
                    isLiveConnected = false,
                    isRetryingConnection = false,
                    connectionPhase = ConnectionPhase.SEARCHING
                )
            }
            startDeviceDiscovery()
        }
    }

    fun setDemoMode(enabled: Boolean) {
        cancelAllActiveUploads()
        pollingJob?.cancel()
        discoveryJob?.cancel()
        nsdDiscoveryManager.stopDiscovery()

        viewModelScope.launch {
            settingsDataStore.setDemoMode(enabled)
            _uiState.update { it.copy(isDemoMode = enabled) }
            if (enabled) {
                connectToHost(
                    host = PocketAudioRepository.DEMO_HOST,
                    deviceName = "PocketAudio ESP32 (Demo)",
                    isDemo = true
                )
                showSnackbar("Demo mode enabled (virtual ESP32 player)")
            } else {
                _uiState.update { it.copy(isSettingsOpen = false) }
                startDeviceDiscovery()
            }
        }
    }

    // --- Status Polling (1000 ms, paused during uploads) ---

    private fun startStatusPolling() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            var consecutiveFailures = 0
            while (isActive) {
                val state = _uiState.value
                if (state.connectionPhase != ConnectionPhase.CONNECTED) break

                // Do NOT poll /api/status while audio or wallpaper upload is active
                if (state.isAnyUploadActive) {
                    delay(500L)
                    continue
                }

                val result = repository.fetchStatus(
                    host = state.connectedHost,
                    isDemo = state.isDemoMode
                )

                val now = System.currentTimeMillis()
                when (result) {
                    is ApiResult.Success -> {
                        consecutiveFailures = 0
                        val newStatus = result.data
                        _uiState.update { curr ->
                            val newVol = if (isDraggingVolume || now < volumeHoldUntilMs) {
                                curr.sliderVolume
                            } else {
                                newStatus.player.volume
                            }
                            val newBri = if (isDraggingBrightness || now < brightnessHoldUntilMs) {
                                curr.sliderBrightness
                            } else {
                                newStatus.display.brightness
                            }
                            curr.copy(
                                isLiveConnected = true,
                                isRetryingConnection = false,
                                isC3Offline = false,
                                status = newStatus,
                                sliderVolume = newVol,
                                sliderBrightness = newBri
                            )
                        }
                    }

                    is ApiResult.C3Offline -> {
                        consecutiveFailures = 0
                        _uiState.update {
                            it.copy(
                                isLiveConnected = true,
                                isRetryingConnection = false,
                                isC3Offline = true
                            )
                        }
                    }

                    is ApiResult.ApiError -> {
                        consecutiveFailures++
                        if (consecutiveFailures >= 2) {
                            _uiState.update {
                                it.copy(
                                    isLiveConnected = false,
                                    isRetryingConnection = true
                                )
                            }
                        }
                    }

                    is ApiResult.NetworkError -> {
                        consecutiveFailures++
                        _uiState.update {
                            it.copy(
                                isLiveConnected = false,
                                isRetryingConnection = true,
                                isC3Offline = false
                            )
                        }
                    }
                }

                delay(1000L)
            }
        }
    }

    // --- Player Transport & Sliders ---

    fun togglePlayPause() {
        val currentState = _uiState.value.status.player.state
        val cmd = if (currentState == PlaybackState.PLAYING) "pause" else "play"
        sendPlayerCommand(cmd)
    }

    fun stopPlayback() = sendPlayerCommand("stop")
    fun nextTrack() = sendPlayerCommand("next")
    fun previousTrack() = sendPlayerCommand("prev")

    fun playSpecificTrack(trackName: String) {
        sendPlayerCommand(cmd = "play_track", name = trackName)
    }

    fun deleteTrack(trackName: String) {
        val state = _uiState.value
        viewModelScope.launch {
            when (val res = repository.sendCommand(
                host = state.connectedHost,
                isDemo = state.isDemoMode,
                cmd = "delete_track",
                name = trackName
            )) {
                is ApiResult.Success -> {
                    showSnackbar("Deleted $trackName")
                    refreshTracks()
                }
                is ApiResult.C3Offline -> {
                    _uiState.update { it.copy(isC3Offline = true) }
                    showSnackbar(res.message)
                }
                is ApiResult.ApiError -> showSnackbar(res.message)
                is ApiResult.NetworkError -> showSnackbar(res.message)
            }
        }
    }

    private fun sendPlayerCommand(cmd: String, value: Int? = null, name: String? = null) {
        val state = _uiState.value
        if (state.connectionPhase != ConnectionPhase.CONNECTED) return
        viewModelScope.launch {
            when (val res = repository.sendCommand(
                host = state.connectedHost,
                isDemo = state.isDemoMode,
                cmd = cmd,
                value = value,
                name = name
            )) {
                is ApiResult.Success -> {
                    // Immediate status refresh for responsive UI
                    if (!state.isAnyUploadActive) {
                        val statusRes = repository.fetchStatus(state.connectedHost, state.isDemoMode)
                        if (statusRes is ApiResult.Success) {
                            _uiState.update { it.copy(status = statusRes.data, isC3Offline = false) }
                        }
                    }
                }
                is ApiResult.C3Offline -> {
                    _uiState.update { it.copy(isC3Offline = true) }
                    showSnackbar(res.message)
                }
                is ApiResult.ApiError -> showSnackbar(res.message)
                is ApiResult.NetworkError -> showSnackbar(res.message)
            }
        }
    }

    fun onVolumeSliderChange(newValue: Float) {
        val v = newValue.toInt().coerceIn(0, 100)
        isDraggingVolume = true
        _uiState.update { it.copy(sliderVolume = v) }

        volumeDebounceJob?.cancel()
        volumeDebounceJob = viewModelScope.launch {
            delay(250L)
            dispatchVolume(v)
        }
    }

    fun onVolumeSliderFinished() {
        isDraggingVolume = false
        volumeHoldUntilMs = System.currentTimeMillis() + 1500L
        volumeDebounceJob?.cancel()
        val finalVolume = _uiState.value.sliderVolume
        viewModelScope.launch {
            dispatchVolume(finalVolume)
        }
    }

    private suspend fun dispatchVolume(v: Int) {
        val state = _uiState.value
        val res = repository.sendCommand(
            host = state.connectedHost,
            isDemo = state.isDemoMode,
            cmd = "volume",
            value = v
        )
        if (res is ApiResult.ApiError) {
            showSnackbar(res.message)
        } else if (res is ApiResult.C3Offline) {
            showSnackbar(res.message)
        }
    }

    fun onBrightnessSliderChange(newValue: Float) {
        val b = newValue.toInt().coerceIn(10, 100)
        isDraggingBrightness = true
        _uiState.update { it.copy(sliderBrightness = b) }

        brightnessDebounceJob?.cancel()
        brightnessDebounceJob = viewModelScope.launch {
            delay(250L)
            dispatchBrightness(b)
        }
    }

    fun onBrightnessSliderFinished() {
        isDraggingBrightness = false
        brightnessHoldUntilMs = System.currentTimeMillis() + 1500L
        brightnessDebounceJob?.cancel()
        val finalBrightness = _uiState.value.sliderBrightness
        viewModelScope.launch {
            dispatchBrightness(finalBrightness)
        }
    }

    private suspend fun dispatchBrightness(b: Int) {
        val state = _uiState.value
        val res = repository.sendCommand(
            host = state.connectedHost,
            isDemo = state.isDemoMode,
            cmd = "brightness",
            value = b
        )
        if (res is ApiResult.ApiError) {
            showSnackbar(res.message)
        } else if (res is ApiResult.C3Offline) {
            showSnackbar(res.message)
        }
    }

    // --- Library ---

    fun updateTrackSearchQuery(query: String) {
        _uiState.update { it.copy(trackSearchQuery = query) }
    }

    fun refreshTracks() {
        val state = _uiState.value
        if (state.connectionPhase != ConnectionPhase.CONNECTED) return
        _uiState.update { it.copy(isLoadingTracks = true) }

        viewModelScope.launch {
            when (val res = repository.fetchTracks(state.connectedHost, state.isDemoMode)) {
                is ApiResult.Success -> {
                    _uiState.update {
                        it.copy(
                            tracks = res.data,
                            isLoadingTracks = false,
                            isC3Offline = false
                        )
                    }
                }
                is ApiResult.C3Offline -> {
                    _uiState.update {
                        it.copy(
                            isLoadingTracks = false,
                            isC3Offline = true
                        )
                    }
                    showSnackbar(res.message)
                }
                is ApiResult.ApiError -> {
                    _uiState.update { it.copy(isLoadingTracks = false) }
                    showSnackbar(res.message)
                }
                is ApiResult.NetworkError -> {
                    _uiState.update { it.copy(isLoadingTracks = false) }
                }
            }
        }
    }

    // --- Music Upload Queue (Convert to 44.1 kHz 16-bit Mono WAV + Fixed Content-Length Upload) ---

    fun updateVolumeGain(rawGain: Float) {
        val stepped = (kotlin.math.round(rawGain * 20f) / 20f).coerceIn(0.1f, 1.5f)
        _uiState.update { it.copy(volumeGain = stepped) }
        viewModelScope.launch {
            settingsDataStore.saveVolumeGain(stepped)
        }
    }

    fun resetVolumeGain() {
        updateVolumeGain(SettingsDataStore.DEFAULT_VOLUME_GAIN)
    }

    fun enqueueAudioUris(uris: List<Uri>) {
        if (uris.isEmpty()) return
        val newItems = uris.map { uri ->
            val displayName = queryDisplayName(uri) ?: "track.mp3"
            val sanitized = FileNameSanitizer.sanitizeAudioFileName(displayName)
            AudioQueueItem(
                id = UUID.randomUUID().toString(),
                uriString = uri.toString(),
                originalName = displayName,
                sanitizedName = sanitized
            )
        }

        _uiState.update { curr ->
            curr.copy(
                audioQueue = curr.audioQueue + newItems,
                hasUploadInterruption = false
            )
        }

        if (!_uiState.value.isAudioUploadRunning) {
            processAudioQueue()
        }
    }

    fun updateQueuedAudioName(itemId: String, newNameRaw: String) {
        val sanitized = FileNameSanitizer.sanitizeAudioFileName(newNameRaw)
        _uiState.update { curr ->
            curr.copy(
                audioQueue = curr.audioQueue.map { item ->
                    if (item.id == itemId && item.stage == AudioUploadStage.QUEUED) {
                        item.copy(sanitizedName = sanitized)
                    } else {
                        item
                    }
                }
            )
        }
    }

    fun retryFailedAudioUploads() {
        _uiState.update { curr ->
            curr.copy(
                hasUploadInterruption = false,
                audioQueue = curr.audioQueue.map { item ->
                    if (item.stage == AudioUploadStage.FAILED || item.stage == AudioUploadStage.CANCELLED) {
                        item.copy(
                            stage = AudioUploadStage.QUEUED,
                            progressPercent = 0,
                            speedKbps = 0.0,
                            errorMessage = null
                        )
                    } else {
                        item
                    }
                }
            )
        }
        if (!_uiState.value.isAudioUploadRunning) {
            processAudioQueue()
        }
    }

    fun clearCompletedAudioQueue() {
        _uiState.update { curr ->
            curr.copy(
                audioQueue = curr.audioQueue.filter {
                    it.stage == AudioUploadStage.CONVERTING ||
                        it.stage == AudioUploadStage.UPLOADING ||
                        it.stage == AudioUploadStage.QUEUED
                },
                hasUploadInterruption = false
            )
        }
    }

    private fun processAudioQueue() {
        if (audioQueueJob?.isActive == true) return
        cancelUploadFlag.set(false)

        audioQueueJob = viewModelScope.launch {
            _uiState.update { it.copy(isAudioUploadRunning = true, hasUploadInterruption = false) }

            try {
                while (isActive && !cancelUploadFlag.get()) {
                    val nextItem = _uiState.value.audioQueue.firstOrNull {
                        it.stage == AudioUploadStage.QUEUED
                    } ?: break

                    val sanitizedName = nextItem.sanitizedName
                    if (!FileNameSanitizer.isFirmwareSafeName(sanitizedName)) {
                        updateQueueItem(nextItem.id) {
                            it.copy(
                                stage = AudioUploadStage.FAILED,
                                errorMessage = "Invalid file name: $sanitizedName"
                            )
                        }
                        showSnackbar("Invalid file name: $sanitizedName")
                        continue
                    }

                    // Step 1: Convert to 44,100 Hz 16-bit Mono WAV in cacheDir
                    val tempWavFile = File(appContext.cacheDir, "upload_${nextItem.id}.wav")
                    updateQueueItem(nextItem.id) {
                        it.copy(
                            stage = AudioUploadStage.CONVERTING,
                            progressPercent = 0,
                            errorMessage = null
                        )
                    }
                    UploadForegroundService.updateProgress(
                        context = appContext,
                        title = "Converting ${nextItem.sanitizedName}",
                        subtitle = "Transcoding to 44.1 kHz 16-bit Mono WAV...",
                        progressPercent = 0
                    )

                    val currentGain = _uiState.value.volumeGain
                    val conversionResult = runCatching {
                        withContext(Dispatchers.IO) {
                            WavTranscoder.transcodeToMono44kWav(
                                context = appContext,
                                sourceUri = Uri.parse(nextItem.uriString),
                                outputWavFile = tempWavFile,
                                gain = currentGain,
                                isCancelled = { cancelUploadFlag.get() },
                                onProgress = { pct ->
                                    updateQueueItem(nextItem.id) { item ->
                                        item.copy(progressPercent = pct)
                                    }
                                }
                            )
                        }
                    }

                    if (cancelUploadFlag.get()) {
                        tempWavFile.delete()
                        updateQueueItem(nextItem.id) {
                            it.copy(
                                stage = AudioUploadStage.CANCELLED,
                                errorMessage = "Cancelled"
                            )
                        }
                        break
                    }

                    val wavBytes = conversionResult.getOrElse { err ->
                        tempWavFile.delete()
                        val msg = err.message ?: "Unable to decode audio file"
                        updateQueueItem(nextItem.id) {
                            it.copy(
                                stage = AudioUploadStage.FAILED,
                                errorMessage = msg
                            )
                        }
                        showSnackbar(msg)
                        continue
                    }

                    // Check SD free space and 200 MB limit before uploading
                    val sdStatus = _uiState.value.status.sd
                    val wavSizeMb = wavBytes.toDouble() / (1024.0 * 1024.0)
                    if (sdStatus.ok && sdStatus.freeMb > 0 && wavSizeMb > sdStatus.freeMb.toDouble()) {
                        tempWavFile.delete()
                        val noSpaceMsg = "Not enough space on the SD card"
                        updateQueueItem(nextItem.id) {
                            it.copy(
                                stage = AudioUploadStage.FAILED,
                                wavSizeBytes = wavBytes,
                                errorMessage = noSpaceMsg
                            )
                        }
                        showSnackbar(noSpaceMsg)
                        continue
                    }

                    if (wavBytes > WavTranscoder.MAX_AUDIO_BYTES) {
                        tempWavFile.delete()
                        val limitMsg = "Converted WAV exceeds 200 MB maximum size"
                        updateQueueItem(nextItem.id) {
                            it.copy(
                                stage = AudioUploadStage.FAILED,
                                wavSizeBytes = wavBytes,
                                errorMessage = limitMsg
                            )
                        }
                        showSnackbar(limitMsg)
                        continue
                    }

                    // Step 2: Upload via POST /api/upload/audio?name=<sanitized>.wav
                    updateQueueItem(nextItem.id) {
                        it.copy(
                            stage = AudioUploadStage.UPLOADING,
                            wavSizeBytes = wavBytes,
                            progressPercent = 0,
                            speedKbps = 0.0
                        )
                    }

                    var lastNotifPct = -1
                    val uploadRes = try {
                        repository.uploadAudioFile(
                            host = _uiState.value.connectedHost,
                            isDemo = _uiState.value.isDemoMode,
                            sanitizedFileName = sanitizedName,
                            wavFile = tempWavFile,
                            isCancelled = { cancelUploadFlag.get() },
                            onProgress = { pct, kbps ->
                                updateQueueItem(nextItem.id) { item ->
                                    item.copy(
                                        progressPercent = pct,
                                        speedKbps = kbps
                                    )
                                }
                                if (pct - lastNotifPct >= 5 || pct == 100) {
                                    lastNotifPct = pct
                                    UploadForegroundService.updateProgress(
                                        context = appContext,
                                        title = "Uploading $sanitizedName",
                                        subtitle = String.format(
                                            java.util.Locale.US,
                                            "%d%% • %.0f KB/s",
                                            pct,
                                            kbps
                                        ),
                                        progressPercent = pct
                                    )
                                }
                            }
                        )
                    } finally {
                        // Always delete temporary WAV file after upload finishes or fails
                        tempWavFile.delete()
                    }

                    when (uploadRes) {
                        is ApiResult.Success -> {
                            updateQueueItem(nextItem.id) {
                                it.copy(
                                    stage = AudioUploadStage.DONE,
                                    progressPercent = 100
                                )
                            }
                            showSnackbar("Uploaded $sanitizedName")
                            refreshTracks()
                        }

                        is ApiResult.C3Offline -> {
                            updateQueueItem(nextItem.id) {
                                it.copy(
                                    stage = AudioUploadStage.FAILED,
                                    errorMessage = uploadRes.message
                                )
                            }
                            _uiState.update {
                                it.copy(isC3Offline = true, hasUploadInterruption = true)
                            }
                            showSnackbar(uploadRes.message)
                            break
                        }

                        is ApiResult.ApiError -> {
                            updateQueueItem(nextItem.id) {
                                it.copy(
                                    stage = AudioUploadStage.FAILED,
                                    errorMessage = uploadRes.message
                                )
                            }
                            showSnackbar(uploadRes.message)
                        }

                        is ApiResult.NetworkError -> {
                            if (cancelUploadFlag.get()) {
                                updateQueueItem(nextItem.id) {
                                    it.copy(
                                        stage = AudioUploadStage.CANCELLED,
                                        errorMessage = "Cancelled"
                                    )
                                }
                            } else {
                                val interruptedMsg =
                                    "Upload interrupted. Check that the player is on the same WiFi, then retry."
                                updateQueueItem(nextItem.id) {
                                    it.copy(
                                        stage = AudioUploadStage.FAILED,
                                        errorMessage = interruptedMsg
                                    )
                                }
                                _uiState.update { it.copy(hasUploadInterruption = true) }
                                showSnackbar(interruptedMsg)
                            }
                            break
                        }
                    }
                }
            } finally {
                UploadForegroundService.stop(appContext)
                _uiState.update { it.copy(isAudioUploadRunning = false) }
            }
        }
    }

    private fun updateQueueItem(itemId: String, transform: (AudioQueueItem) -> AudioQueueItem) {
        _uiState.update { curr ->
            curr.copy(
                audioQueue = curr.audioQueue.map { item ->
                    if (item.id == itemId) transform(item) else item
                }
            )
        }
    }

    // --- Wallpaper Crop, RGB565 Quantization & Upload ---

    fun onWallpaperImagePicked(uri: Uri) {
        val displayName = queryDisplayName(uri) ?: "wallpaper.jpg"
        val sanitized = FileNameSanitizer.sanitizeWallpaperName(displayName)

        viewModelScope.launch {
            val bitmap = withContext(Dispatchers.IO) {
                decodeSampledBitmap(uri, maxDimension = 1280)
            }
            if (bitmap == null) {
                showSnackbar("Unable to load selected image")
                return@launch
            }
            _uiState.update {
                it.copy(
                    wallpaperSourceBitmap = bitmap,
                    wallpaperNameInput = sanitized,
                    wallpaperSanitizedName = sanitized,
                    wallpaperZoom = 1f,
                    wallpaperOffsetX = 0f,
                    wallpaperOffsetY = 0f
                )
            }
            scheduleWallpaperQuantization()
        }
    }

    fun updateWallpaperTransform(zoom: Float, offsetX: Float, offsetY: Float) {
        _uiState.update {
            it.copy(
                wallpaperZoom = zoom.coerceIn(1f, 5f),
                wallpaperOffsetX = offsetX.coerceIn(-1f, 1f),
                wallpaperOffsetY = offsetY.coerceIn(-1f, 1f)
            )
        }
        scheduleWallpaperQuantization()
    }

    fun resetWallpaperTransform() {
        _uiState.update {
            it.copy(
                wallpaperZoom = 1f,
                wallpaperOffsetX = 0f,
                wallpaperOffsetY = 0f
            )
        }
        scheduleWallpaperQuantization()
    }

    fun setWallpaperDithering(enabled: Boolean) {
        _uiState.update { it.copy(wallpaperDither = enabled) }
        scheduleWallpaperQuantization()
    }

    fun updateWallpaperNameInput(raw: String) {
        val sanitized = FileNameSanitizer.sanitizeWallpaperName(raw)
        _uiState.update {
            it.copy(
                wallpaperNameInput = raw,
                wallpaperSanitizedName = sanitized
            )
        }
    }

    private fun scheduleWallpaperQuantization() {
        val src = _uiState.value.wallpaperSourceBitmap ?: return
        val zoom = _uiState.value.wallpaperZoom
        val ox = _uiState.value.wallpaperOffsetX
        val oy = _uiState.value.wallpaperOffsetY
        val dither = _uiState.value.wallpaperDither

        wallpaperQuantizeJob?.cancel()
        wallpaperQuantizeJob = viewModelScope.launch {
            delay(40L)
            val result = withContext(Dispatchers.Default) {
                WallpaperConverter.cropAndQuantizeBitmap(
                    source = src,
                    zoom = zoom,
                    offsetXNormalized = ox,
                    offsetYNormalized = oy,
                    dither = dither
                )
            }
            _uiState.update {
                it.copy(
                    wallpaperPreviewBitmap = result.previewBitmap,
                    wallpaperRgb565Bytes = result.rgb565Bytes
                )
            }
        }
    }

    fun uploadWallpaper() {
        val state = _uiState.value
        val rgb565 = state.wallpaperRgb565Bytes
        if (rgb565 == null || rgb565.size != WallpaperConverter.EXPECTED_RGB565_BYTES) {
            showSnackbar("Please choose an image first")
            return
        }
        val sanitizedName = state.wallpaperSanitizedName
        if (!FileNameSanitizer.isFirmwareSafeName(sanitizedName)) {
            showSnackbar("Invalid wallpaper name")
            return
        }

        cancelUploadFlag.set(false)
        wallpaperUploadJob?.cancel()
        wallpaperUploadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isWallpaperUploading = true,
                    wallpaperUploadPercent = 0,
                    wallpaperUploadSpeedKbps = 0.0,
                    hasUploadInterruption = false
                )
            }
            UploadForegroundService.updateProgress(
                context = appContext,
                title = "Sending wallpaper $sanitizedName",
                subtitle = "240×320 RGB565 (153,600 bytes)",
                progressPercent = 0
            )

            try {
                val res = repository.uploadWallpaperBytes(
                    host = state.connectedHost,
                    isDemo = state.isDemoMode,
                    sanitizedName = sanitizedName,
                    rgb565Bytes = rgb565,
                    isCancelled = { cancelUploadFlag.get() },
                    onProgress = { pct, kbps ->
                        _uiState.update {
                            it.copy(
                                wallpaperUploadPercent = pct,
                                wallpaperUploadSpeedKbps = kbps
                            )
                        }
                    }
                )

                when (res) {
                    is ApiResult.Success -> {
                        showSnackbar("Wallpaper sent")
                    }
                    is ApiResult.C3Offline -> {
                        _uiState.update { it.copy(isC3Offline = true, hasUploadInterruption = true) }
                        showSnackbar(res.message)
                    }
                    is ApiResult.ApiError -> {
                        showSnackbar(res.message)
                    }
                    is ApiResult.NetworkError -> {
                        if (!cancelUploadFlag.get()) {
                            val msg = "Upload interrupted. Check that the player is on the same WiFi, then retry."
                            _uiState.update { it.copy(hasUploadInterruption = true) }
                            showSnackbar(msg)
                        }
                    }
                }
            } finally {
                UploadForegroundService.stop(appContext)
                _uiState.update { it.copy(isWallpaperUploading = false) }
            }
        }
    }

    fun cancelAllActiveUploads() {
        cancelUploadFlag.set(true)
        repository.cancelActiveUpload()
        UploadForegroundService.stop(appContext)
        _uiState.update { curr ->
            curr.copy(
                isAudioUploadRunning = false,
                isWallpaperUploading = false,
                audioQueue = curr.audioQueue.map { item ->
                    if (item.stage == AudioUploadStage.CONVERTING || item.stage == AudioUploadStage.UPLOADING) {
                        item.copy(stage = AudioUploadStage.CANCELLED, errorMessage = "Cancelled")
                    } else {
                        item
                    }
                }
            )
        }
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            appContext.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (idx >= 0) cursor.getString(idx) else null
                    } else {
                        null
                    }
                } ?: uri.lastPathSegment
        } catch (_: Exception) {
            uri.lastPathSegment
        }
    }

    private fun decodeSampledBitmap(uri: Uri, maxDimension: Int): Bitmap? {
        return try {
            val boundsOptions = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, boundsOptions)
            }
            var sampleSize = 1
            val w = boundsOptions.outWidth
            val h = boundsOptions.outHeight
            if (w > maxDimension || h > maxDimension) {
                val halfW = w / 2
                val halfH = h / 2
                while ((halfW / sampleSize) >= maxDimension || (halfH / sampleSize) >= maxDimension) {
                    sampleSize *= 2
                }
            }
            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            appContext.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream, null, decodeOptions)
            }
        } catch (_: Exception) {
            null
        }
    }

    override fun onCleared() {
        super.onCleared()
        nsdDiscoveryManager.stopDiscovery()
        repository.cancelActiveUpload()
    }

    class Factory(private val context: Context) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            val appCtx = context.applicationContext
            val wifiBinder = WifiNetworkBinder(appCtx)
            val repository = PocketAudioRepository(wifiBinder)
            val dataStore = SettingsDataStore(appCtx)
            val nsdManager = NsdDiscoveryManager(appCtx)
            return PocketAudioViewModel(
                appContext = appCtx,
                repository = repository,
                settingsDataStore = dataStore,
                wifiNetworkBinder = wifiBinder,
                nsdDiscoveryManager = nsdManager
            ) as T
        }
    }
}
