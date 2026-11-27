package com.pocketaudio.app

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.pocketaudio.app.ui.ConnectionPhase
import com.pocketaudio.app.ui.MainTab
import com.pocketaudio.app.ui.PocketAudioViewModel
import com.pocketaudio.app.ui.components.TopStatusHeader
import com.pocketaudio.app.ui.screens.ConnectScreen
import com.pocketaudio.app.ui.screens.LibraryScreen
import com.pocketaudio.app.ui.screens.PlayerScreen
import com.pocketaudio.app.ui.screens.SettingsScreen
import com.pocketaudio.app.ui.screens.UploadScreen
import com.pocketaudio.app.ui.theme.PocketAmber
import com.pocketaudio.app.ui.theme.PocketAmberContainer
import com.pocketaudio.app.ui.theme.PocketAudioTheme
import com.pocketaudio.app.ui.theme.PocketBackground
import com.pocketaudio.app.ui.theme.PocketSurface
import com.pocketaudio.app.ui.theme.PocketTextPrimary
import com.pocketaudio.app.ui.theme.PocketTextSecondary

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PocketAudioTheme {
                PocketAudioApp()
            }
        }
    }
}

@Composable
fun PocketAudioApp(
    viewModel: PocketAudioViewModel = viewModel(
        factory = PocketAudioViewModel.Factory(LocalContext.current)
    )
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    // Request Android 13+ nearby WiFi devices / notifications permissions gracefully
    val permissionsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        // Proceed with NSD discovery regardless
    }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permsToRequest = mutableListOf<String>()
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.NEARBY_WIFI_DEVICES
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permsToRequest.add(Manifest.permission.NEARBY_WIFI_DEVICES)
            }
            if (ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                permsToRequest.add(Manifest.permission.POST_NOTIFICATIONS)
            }
            if (permsToRequest.isNotEmpty()) {
                permissionsLauncher.launch(permsToRequest.toTypedArray())
            }
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarFlow.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    Scaffold(
        containerColor = PocketBackground,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = {
            SnackbarHost(hostState = snackbarHostState) { data ->
                Snackbar(
                    snackbarData = data,
                    containerColor = PocketSurface,
                    contentColor = PocketTextPrimary,
                    actionColor = PocketAmber
                )
            }
        },
        bottomBar = {
            if (uiState.connectionPhase == ConnectionPhase.CONNECTED && !uiState.isSettingsOpen) {
                NavigationBar(
                    containerColor = PocketSurface,
                    tonalElevation = 0.dp
                ) {
                    NavigationBarItem(
                        selected = uiState.currentTab == MainTab.PLAYER,
                        onClick = { viewModel.selectTab(MainTab.PLAYER) },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.PlayCircle,
                                contentDescription = "Player"
                            )
                        },
                        label = { Text("Player") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PocketAmber,
                            selectedTextColor = PocketAmber,
                            indicatorColor = PocketAmberContainer,
                            unselectedIconColor = PocketTextSecondary,
                            unselectedTextColor = PocketTextSecondary
                        ),
                        modifier = Modifier.testTag("nav_tab_player")
                    )

                    NavigationBarItem(
                        selected = uiState.currentTab == MainTab.LIBRARY,
                        onClick = { viewModel.selectTab(MainTab.LIBRARY) },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.LibraryMusic,
                                contentDescription = "Library"
                            )
                        },
                        label = { Text("Library") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PocketAmber,
                            selectedTextColor = PocketAmber,
                            indicatorColor = PocketAmberContainer,
                            unselectedIconColor = PocketTextSecondary,
                            unselectedTextColor = PocketTextSecondary
                        ),
                        modifier = Modifier.testTag("nav_tab_library")
                    )

                    NavigationBarItem(
                        selected = uiState.currentTab == MainTab.UPLOAD,
                        onClick = { viewModel.selectTab(MainTab.UPLOAD) },
                        icon = {
                            Icon(
                                imageVector = Icons.Default.CloudUpload,
                                contentDescription = "Upload"
                            )
                        },
                        label = { Text("Upload") },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = PocketAmber,
                            selectedTextColor = PocketAmber,
                            indicatorColor = PocketAmberContainer,
                            unselectedIconColor = PocketTextSecondary,
                            unselectedTextColor = PocketTextSecondary
                        ),
                        modifier = Modifier.testTag("nav_tab_upload")
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            when {
                uiState.isSettingsOpen -> {
                    SettingsScreen(
                        uiState = uiState,
                        onBack = { viewModel.setSettingsOpen(false) },
                        onDisconnectAndFindAnother = { viewModel.disconnectAndFindAnother() },
                        onManualIpInputChanged = { viewModel.updateManualIpInput(it) },
                        onApplyManualIp = { ip ->
                            viewModel.setSettingsOpen(false)
                            viewModel.connectManualIp(ip)
                        },
                        onToggleDemoMode = { viewModel.setDemoMode(it) }
                    )
                }

                uiState.connectionPhase != ConnectionPhase.CONNECTED -> {
                    ConnectScreen(
                        uiState = uiState,
                        onRetryDiscovery = { viewModel.startDeviceDiscovery() },
                        onConnectManualIp = { viewModel.connectManualIp(it) },
                        onManualIpInputChanged = { viewModel.updateManualIpInput(it) },
                        onEnableDemoMode = { viewModel.setDemoMode(true) },
                        onOpenSettings = { viewModel.setSettingsOpen(true) }
                    )
                }

                else -> {
                    // Fixed collapsible connection status bar on top
                    TopStatusHeader(
                        uiState = uiState,
                        onToggleExpanded = { viewModel.toggleStatusHeaderExpanded() },
                        onOpenSettings = { viewModel.setSettingsOpen(true) }
                    )

                    when (uiState.currentTab) {
                        MainTab.PLAYER -> {
                            PlayerScreen(
                                uiState = uiState,
                                onPrevious = { viewModel.previousTrack() },
                                onPlayPause = { viewModel.togglePlayPause() },
                                onStop = { viewModel.stopPlayback() },
                                onNext = { viewModel.nextTrack() },
                                onVolumeChange = { viewModel.onVolumeSliderChange(it) },
                                onVolumeFinished = { viewModel.onVolumeSliderFinished() },
                                onBrightnessChange = { viewModel.onBrightnessSliderChange(it) },
                                onBrightnessFinished = { viewModel.onBrightnessSliderFinished() }
                            )
                        }

                        MainTab.LIBRARY -> {
                            LibraryScreen(
                                uiState = uiState,
                                onSearchQueryChange = { viewModel.updateTrackSearchQuery(it) },
                                onRefreshTracks = { viewModel.refreshTracks() },
                                onPlayTrack = { viewModel.playSpecificTrack(it) },
                                onDeleteTrack = { viewModel.deleteTrack(it) }
                            )
                        }

                        MainTab.UPLOAD -> {
                            UploadScreen(
                                uiState = uiState,
                                onSelectSubTab = { viewModel.selectUploadSubTab(it) },
                                onAudioFilesPicked = { viewModel.enqueueAudioUris(it) },
                                onVolumeGainChanged = { viewModel.updateVolumeGain(it) },
                                onResetVolumeGain = { viewModel.resetVolumeGain() },
                                onCancelUploads = { viewModel.cancelAllActiveUploads() },
                                onRetryFailedAudio = { viewModel.retryFailedAudioUploads() },
                                onClearCompletedAudio = { viewModel.clearCompletedAudioQueue() },
                                onWallpaperImagePicked = { viewModel.onWallpaperImagePicked(it) },
                                onWallpaperTransformChanged = { z, ox, oy ->
                                    viewModel.updateWallpaperTransform(z, ox, oy)
                                },
                                onResetWallpaperTransform = { viewModel.resetWallpaperTransform() },
                                onWallpaperDitherChanged = { viewModel.setWallpaperDithering(it) },
                                onWallpaperNameChanged = { viewModel.updateWallpaperNameInput(it) },
                                onSendWallpaper = { viewModel.uploadWallpaper() }
                            )
                        }
                    }
                }
            }
        }
    }
}
