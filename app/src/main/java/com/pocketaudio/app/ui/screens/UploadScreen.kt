package com.pocketaudio.app.ui.screens

import android.app.Activity
import android.net.Uri
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketaudio.app.model.AudioQueueItem
import com.pocketaudio.app.model.AudioUploadStage
import com.pocketaudio.app.ui.PocketAudioUiState
import com.pocketaudio.app.ui.UploadSubTab
import com.pocketaudio.app.ui.theme.PocketAmber
import com.pocketaudio.app.ui.theme.PocketAmberContainer
import com.pocketaudio.app.ui.theme.PocketBorder
import com.pocketaudio.app.ui.theme.PocketError
import com.pocketaudio.app.ui.theme.PocketErrorContainer
import com.pocketaudio.app.ui.theme.PocketGood
import com.pocketaudio.app.ui.theme.PocketSurface
import com.pocketaudio.app.ui.theme.PocketSurfaceElevated
import com.pocketaudio.app.ui.theme.PocketTextPrimary
import com.pocketaudio.app.ui.theme.PocketTextSecondary
import com.pocketaudio.app.util.WallpaperConverter

@Composable
fun UploadScreen(
    uiState: PocketAudioUiState,
    onSelectSubTab: (UploadSubTab) -> Unit,
    onAudioFilesPicked: (List<Uri>) -> Unit,
    onVolumeGainChanged: (Float) -> Unit,
    onResetVolumeGain: () -> Unit,
    onCancelUploads: () -> Unit,
    onRetryFailedAudio: () -> Unit,
    onClearCompletedAudio: () -> Unit,
    onWallpaperImagePicked: (Uri) -> Unit,
    onWallpaperTransformChanged: (zoom: Float, offsetX: Float, offsetY: Float) -> Unit,
    onResetWallpaperTransform: () -> Unit,
    onWallpaperDitherChanged: (Boolean) -> Unit,
    onWallpaperNameChanged: (String) -> Unit,
    onSendWallpaper: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Keep screen on while converting or uploading
    DisposableEffect(uiState.isAnyUploadActive) {
        val window = (context as? Activity)?.window
        if (uiState.isAnyUploadActive) {
            window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // SAF multi-file audio picker
    val audioPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            onAudioFilesPicked(uris)
        }
    }

    // Photo Picker for Wallpaper
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onWallpaperImagePicked(uri)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Sub-tab selector: "Music" | "Wallpaper"
        Row(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = uiState.uploadSubTab == UploadSubTab.MUSIC,
                onClick = { onSelectSubTab(UploadSubTab.MUSIC) },
                label = {
                    Text(
                        text = "Music",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.AudioFile,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PocketAmberContainer,
                    selectedLabelColor = PocketAmber,
                    selectedLeadingIconColor = PocketAmber,
                    containerColor = PocketSurface,
                    labelColor = PocketTextSecondary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("upload_subtab_music")
            )

            FilterChip(
                selected = uiState.uploadSubTab == UploadSubTab.WALLPAPER,
                onClick = { onSelectSubTab(UploadSubTab.WALLPAPER) },
                label = {
                    Text(
                        text = "Wallpaper",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(vertical = 6.dp)
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Image,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = PocketAmberContainer,
                    selectedLabelColor = PocketAmber,
                    selectedLeadingIconColor = PocketAmber,
                    containerColor = PocketSurface,
                    labelColor = PocketTextSecondary
                ),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("upload_subtab_wallpaper")
            )
        }

        // Upload interrupted banner with Retry button
        if (uiState.hasUploadInterruption) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PocketErrorContainer),
                border = BorderStroke(1.dp, PocketError),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("upload_interrupted_card")
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = PocketError
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "Upload interrupted. Check that the player is on the same WiFi, then retry.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PocketTextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(
                        onClick = {
                            if (uiState.uploadSubTab == UploadSubTab.MUSIC) {
                                onRetryFailedAudio()
                            } else {
                                onSendWallpaper()
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PocketAmber),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .align(Alignment.End)
                            .heightIn(min = 48.dp)
                            .testTag("upload_retry_button")
                    ) {
                        Icon(imageVector = Icons.Default.Refresh, contentDescription = null)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Retry", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }

        if (uiState.uploadSubTab == UploadSubTab.MUSIC) {
            MusicUploadSection(
                uiState = uiState,
                onChooseAudioClick = {
                    audioPickerLauncher.launch(arrayOf("audio/*"))
                },
                onVolumeGainChanged = onVolumeGainChanged,
                onResetVolumeGain = onResetVolumeGain,
                onCancelUploads = onCancelUploads,
                onRetryFailed = onRetryFailedAudio,
                onClearCompleted = onClearCompletedAudio
            )
        } else {
            WallpaperUploadSection(
                uiState = uiState,
                onChooseImageClick = {
                    photoPickerLauncher.launch(
                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                    )
                },
                onTransformChanged = onWallpaperTransformChanged,
                onResetTransform = onResetWallpaperTransform,
                onDitherChanged = onWallpaperDitherChanged,
                onNameChanged = onWallpaperNameChanged,
                onSendWallpaper = onSendWallpaper,
                onCancelUpload = onCancelUploads
            )
        }
    }
}

@Composable
private fun MusicUploadSection(
    uiState: PocketAudioUiState,
    onChooseAudioClick: () -> Unit,
    onVolumeGainChanged: (Float) -> Unit,
    onResetVolumeGain: () -> Unit,
    onCancelUploads: () -> Unit,
    onRetryFailed: () -> Unit,
    onClearCompleted: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PocketSurface),
        border = BorderStroke(1.dp, PocketBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Convert & Upload Audio",
                style = MaterialTheme.typography.titleLarge,
                color = PocketTextPrimary
            )
            Text(
                text = "Select MP3, WAV, FLAC, M4A, or OGG files. Each file is automatically converted on your phone to 44,100 Hz • 16-bit • Mono WAV before streaming to the player's SD card.",
                style = MaterialTheme.typography.bodyMedium,
                color = PocketTextSecondary
            )

            val sd = uiState.status.sd
            if (sd.ok) {
                Text(
                    text = "Available SD space: ${sd.freeMb} MB free of ${sd.totalMb} MB (Max 200 MB per WAV)",
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketAmber
                )
            }

            // Volume gain slider (0.1 to 1.5, step 0.05, default 0.5) + "0.50x" value + "Reset" button
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PocketSurfaceElevated,
                border = BorderStroke(1.dp, PocketBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Volume gain",
                                style = MaterialTheme.typography.titleMedium,
                                color = PocketTextPrimary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = String.format(java.util.Locale.US, "%.2fx", uiState.volumeGain),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = PocketAmber,
                                modifier = Modifier.testTag("volume_gain_value_text")
                            )
                        }
                        TextButton(
                            onClick = onResetVolumeGain,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("reset_volume_gain_button")
                        ) {
                            Text(
                                text = "Reset",
                                color = PocketAmber,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }

                    Slider(
                        value = uiState.volumeGain,
                        onValueChange = onVolumeGainChanged,
                        valueRange = 0.1f..1.5f,
                        steps = 27,
                        colors = SliderDefaults.colors(
                            thumbColor = PocketAmber,
                            activeTrackColor = PocketAmber,
                            inactiveTrackColor = PocketSurface
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("slider_volume_gain")
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onChooseAudioClick,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PocketAmber,
                        contentColor = Color(0xFF1F1A0C)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("choose_audio_file_button")
                ) {
                    Icon(imageVector = Icons.Default.CloudUpload, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Choose audio file",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (uiState.isAudioUploadRunning) {
                    OutlinedButton(
                        onClick = onCancelUploads,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, PocketError),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("cancel_audio_upload_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Cancel,
                            contentDescription = null,
                            tint = PocketError
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Cancel",
                            color = PocketError,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }

    if (uiState.audioQueue.isNotEmpty()) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PocketSurface),
            border = BorderStroke(1.dp, PocketBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("audio_upload_queue_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Upload Queue (${uiState.audioQueue.size})",
                        style = MaterialTheme.typography.titleMedium,
                        color = PocketTextPrimary
                    )
                    Row {
                        if (uiState.audioQueue.any {
                                it.stage == AudioUploadStage.FAILED || it.stage == AudioUploadStage.CANCELLED
                            } && !uiState.isAudioUploadRunning
                        ) {
                            TextButton(
                                onClick = onRetryFailed,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Retry", color = PocketAmber)
                            }
                        }
                        if (uiState.audioQueue.any { it.stage == AudioUploadStage.DONE }) {
                            TextButton(
                                onClick = onClearCompleted,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Clear finished", color = PocketTextSecondary)
                            }
                        }
                    }
                }

                uiState.audioQueue.forEach { item ->
                    AudioQueueRow(item = item)
                }
            }
        }
    }
}

@Composable
private fun AudioQueueRow(item: AudioQueueItem) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = PocketSurfaceElevated,
        border = BorderStroke(1.dp, PocketBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.sanitizedName,
                        style = MaterialTheme.typography.titleMedium,
                        color = PocketTextPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Source: ${item.originalName}",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketTextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                when (item.stage) {
                    AudioUploadStage.QUEUED -> {
                        Text(
                            text = "Queued",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketTextSecondary
                        )
                    }
                    AudioUploadStage.CONVERTING -> {
                        Text(
                            text = "Converting ${item.progressPercent}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = PocketAmber
                        )
                    }
                    AudioUploadStage.UPLOADING -> {
                        val speedLabel = if (item.speedKbps > 0) {
                            String.format(java.util.Locale.US, " • %.0f KB/s", item.speedKbps)
                        } else {
                            ""
                        }
                        Text(
                            text = "${item.progressPercent}%$speedLabel",
                            style = MaterialTheme.typography.labelLarge,
                            color = PocketAmber
                        )
                    }
                    AudioUploadStage.DONE -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = "Done",
                                tint = PocketGood,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "Done",
                                style = MaterialTheme.typography.labelLarge,
                                color = PocketGood
                            )
                        }
                    }
                    AudioUploadStage.FAILED, AudioUploadStage.CANCELLED -> {
                        Text(
                            text = if (item.stage == AudioUploadStage.CANCELLED) "Cancelled" else "Failed",
                            style = MaterialTheme.typography.labelLarge,
                            color = PocketError
                        )
                    }
                }
            }

            if (item.stage == AudioUploadStage.CONVERTING || item.stage == AudioUploadStage.UPLOADING) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (item.progressPercent / 100f).coerceIn(0f, 1f) },
                    color = PocketAmber,
                    trackColor = PocketSurface,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                )
            }

            if (item.errorMessage != null) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = item.errorMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketError
                )
            }
        }
    }
}

@Composable
private fun WallpaperUploadSection(
    uiState: PocketAudioUiState,
    onChooseImageClick: () -> Unit,
    onTransformChanged: (zoom: Float, offsetX: Float, offsetY: Float) -> Unit,
    onResetTransform: () -> Unit,
    onDitherChanged: (Boolean) -> Unit,
    onNameChanged: (String) -> Unit,
    onSendWallpaper: () -> Unit,
    onCancelUpload: () -> Unit
) {
    val currentZoom by rememberUpdatedState(uiState.wallpaperZoom)
    val currentOffsetX by rememberUpdatedState(uiState.wallpaperOffsetX)
    val currentOffsetY by rememberUpdatedState(uiState.wallpaperOffsetY)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = PocketSurface),
        border = BorderStroke(1.dp, PocketBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "TFT Screen Wallpaper (240×320 RGB565)",
                style = MaterialTheme.typography.titleLarge,
                color = PocketTextPrimary
            )
            Text(
                text = "Choose any photo, drag and pinch to frame it inside the 3:4 portrait display, and preview the 16-bit RGB565 quantization (153,600 bytes).",
                style = MaterialTheme.typography.bodyMedium,
                color = PocketTextSecondary
            )

            Button(
                onClick = onChooseImageClick,
                shape = RoundedCornerShape(16.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = PocketAmber,
                    contentColor = Color(0xFF1F1A0C)
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 52.dp)
                    .testTag("choose_image_button")
            ) {
                Icon(imageVector = Icons.Default.Image, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Choose image",
                    fontWeight = FontWeight.Bold
                )
            }

            // Interactive 3:4 preview box (240x320 aspect ratio)
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .fillMaxWidth(0.75f)
                    .aspectRatio(3f / 4f)
                    .align(Alignment.CenterHorizontally)
                    .clip(RoundedCornerShape(16.dp))
                    .background(PocketSurfaceElevated)
                    .border(2.dp, PocketBorder, RoundedCornerShape(16.dp))
                    .pointerInput(uiState.wallpaperSourceBitmap) {
                        if (uiState.wallpaperSourceBitmap != null) {
                            detectTransformGestures { _, pan, zoomChange, _ ->
                                val newZoom = (currentZoom * zoomChange).coerceIn(1f, 5f)
                                val panSensitivity = 2.2f / size.width.coerceAtLeast(1)
                                val newOx = (currentOffsetX + pan.x * panSensitivity).coerceIn(-1f, 1f)
                                val newOy = (currentOffsetY + pan.y * panSensitivity).coerceIn(-1f, 1f)
                                onTransformChanged(newZoom, newOx, newOy)
                            }
                        }
                    }
                    .testTag("wallpaper_preview_box")
            ) {
                val previewBmp = uiState.wallpaperPreviewBitmap
                if (previewBmp != null) {
                    Image(
                        bitmap = previewBmp.asImageBitmap(),
                        contentDescription = "16-bit RGB565 240x320 wallpaper preview",
                        contentScale = ContentScale.FillBounds,
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(16.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Image,
                            contentDescription = null,
                            tint = PocketTextSecondary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "240 × 320 Portrait Preview\n(Drag & pinch to crop)",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketTextSecondary,
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center
                        )
                    }
                }
            }

            if (uiState.wallpaperSourceBitmap != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = String.format(
                            java.util.Locale.US,
                            "Zoom: %.1fx • Payload: %,d bytes",
                            uiState.wallpaperZoom,
                            uiState.wallpaperRgb565Bytes?.size ?: WallpaperConverter.EXPECTED_RGB565_BYTES
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketTextSecondary
                    )
                    TextButton(
                        onClick = onResetTransform,
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.RestartAlt,
                            contentDescription = null,
                            tint = PocketAmber,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset crop", color = PocketAmber)
                    }
                }
            }

            // Floyd-Steinberg Dithering Toggle
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = PocketSurfaceElevated,
                border = BorderStroke(1.dp, PocketBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Floyd-Steinberg dithering",
                            style = MaterialTheme.typography.titleMedium,
                            color = PocketTextPrimary
                        )
                        Text(
                            text = "Smooths gradients on 16-bit RGB565 TFT display",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketTextSecondary
                        )
                    }
                    Switch(
                        checked = uiState.wallpaperDither,
                        onCheckedChange = onDitherChanged,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF1F1A0C),
                            checkedTrackColor = PocketAmber
                        ),
                        modifier = Modifier.testTag("switch_dithering")
                    )
                }
            }

            // Wallpaper name input (sanitized without extension)
            OutlinedTextField(
                value = uiState.wallpaperNameInput,
                onValueChange = onNameChanged,
                label = { Text("Wallpaper name") },
                supportingText = {
                    Text(
                        text = "Sanitized query name: ?name=${uiState.wallpaperSanitizedName}",
                        color = PocketTextSecondary
                    )
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("wallpaper_name_input")
            )

            if (uiState.isWallpaperUploading) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Sending ${uiState.wallpaperSanitizedName}...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PocketAmber
                        )
                        Text(
                            text = "${uiState.wallpaperUploadPercent}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = PocketAmber
                        )
                    }
                    LinearProgressIndicator(
                        progress = { (uiState.wallpaperUploadPercent / 100f).coerceIn(0f, 1f) },
                        color = PocketAmber,
                        trackColor = PocketSurfaceElevated,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(4.dp))
                    )
                }
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Button(
                    onClick = onSendWallpaper,
                    enabled = uiState.wallpaperRgb565Bytes != null && !uiState.isWallpaperUploading,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PocketAmber,
                        contentColor = Color(0xFF1F1A0C)
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 52.dp)
                        .testTag("send_wallpaper_button")
                ) {
                    Icon(imageVector = Icons.AutoMirrored.Filled.Send, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Send to player",
                        fontWeight = FontWeight.Bold
                    )
                }

                if (uiState.isWallpaperUploading) {
                    OutlinedButton(
                        onClick = onCancelUpload,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, PocketError),
                        modifier = Modifier
                            .heightIn(min = 52.dp)
                            .testTag("cancel_wallpaper_upload_button")
                    ) {
                        Text("Cancel", color = PocketError, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
