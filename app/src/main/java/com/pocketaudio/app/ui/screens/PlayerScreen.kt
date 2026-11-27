package com.pocketaudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.BrightnessMedium
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedIconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.pocketaudio.app.model.PlaybackState
import com.pocketaudio.app.ui.PocketAudioUiState
import com.pocketaudio.app.ui.theme.PocketAmber
import com.pocketaudio.app.ui.theme.PocketAmberContainer
import com.pocketaudio.app.ui.theme.PocketAmberSecondary
import com.pocketaudio.app.ui.theme.PocketBorder
import com.pocketaudio.app.ui.theme.PocketGood
import com.pocketaudio.app.ui.theme.PocketSurface
import com.pocketaudio.app.ui.theme.PocketSurfaceElevated
import com.pocketaudio.app.ui.theme.PocketTextPrimary
import com.pocketaudio.app.ui.theme.PocketTextSecondary

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PlayerScreen(
    uiState: PocketAudioUiState,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onNext: () -> Unit,
    onVolumeChange: (Float) -> Unit,
    onVolumeFinished: () -> Unit,
    onBrightnessChange: (Float) -> Unit,
    onBrightnessFinished: () -> Unit,
    modifier: Modifier = Modifier
) {
    val player = uiState.status.player
    val bt = uiState.status.bt
    val isPlaying = player.state == PlaybackState.PLAYING

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Bluetooth Speaker Warning if not connected
        if (!bt.connected) {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PocketAmberContainer),
                border = BorderStroke(1.dp, PocketAmber),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("bt_no_speaker_warning_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.BluetoothDisabled,
                        contentDescription = null,
                        tint = PocketAmber,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "No Bluetooth speaker connected - pair one on the player's screen.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PocketTextPrimary
                    )
                }
            }
        }

        // Now Playing & Transport Controls Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PocketSurface),
            border = BorderStroke(1.dp, PocketBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player_now_playing_card")
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                // State badge
                val badgeText = when (player.state) {
                    PlaybackState.PLAYING -> "Playing"
                    PlaybackState.PAUSED -> "Paused"
                    PlaybackState.STOPPED -> "Stopped"
                }
                val badgeColor = when (player.state) {
                    PlaybackState.PLAYING -> PocketGood
                    PlaybackState.PAUSED -> PocketAmber
                    PlaybackState.STOPPED -> PocketTextSecondary
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = PocketSurfaceElevated,
                    border = BorderStroke(1.dp, PocketBorder)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(badgeColor)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = badgeText,
                            style = MaterialTheme.typography.labelLarge,
                            color = badgeColor
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Artwork icon badge
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = PocketSurfaceElevated,
                    border = BorderStroke(1.dp, PocketBorder),
                    modifier = Modifier.size(88.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.MusicNote,
                            contentDescription = null,
                            tint = if (isPlaying) PocketAmber else PocketTextSecondary,
                            modifier = Modifier.size(44.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                // Marquee track title
                val trackDisplay = player.track.ifBlank { "No track selected" }
                Text(
                    text = trackDisplay,
                    style = MaterialTheme.typography.headlineMedium,
                    color = PocketTextPrimary,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .basicMarquee()
                        .testTag("player_track_title")
                )

                Spacer(modifier = Modifier.height(20.dp))

                // Read-only progress bar & mm:ss / mm:ss (firmware has no seek command)
                val progressFraction = if (player.durationS > 0) {
                    (player.positionS.toFloat() / player.durationS.toFloat()).coerceIn(0f, 1f)
                } else {
                    0f
                }

                LinearProgressIndicator(
                    progress = { progressFraction },
                    color = PocketAmber,
                    trackColor = PocketSurfaceElevated,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .testTag("player_progress_bar")
                )

                Spacer(modifier = Modifier.height(8.dp))

                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = formatSeconds(player.positionS),
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketTextSecondary
                    )
                    Text(
                        text = "${formatSeconds(player.positionS)} / ${formatSeconds(player.durationS)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = PocketTextPrimary,
                        modifier = Modifier.testTag("player_time_label")
                    )
                    Text(
                        text = formatSeconds(player.durationS),
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketTextSecondary
                    )
                }

                Spacer(modifier = Modifier.height(24.dp))

                // Transport buttons: Previous, Play/Pause (amber), Stop, Next
                Row(
                    horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    OutlinedIconButton(
                        onClick = onPrevious,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, PocketBorder),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("btn_previous")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipPrevious,
                            contentDescription = "Previous",
                            tint = PocketTextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    FilledIconButton(
                        onClick = onPlayPause,
                        shape = RoundedCornerShape(20.dp),
                        colors = IconButtonDefaults.filledIconButtonColors(
                            containerColor = PocketAmber,
                            contentColor = Color(0xFF1F1A0C)
                        ),
                        modifier = Modifier
                            .size(68.dp)
                            .testTag("btn_play_pause")
                    ) {
                        Icon(
                            imageVector = if (isPlaying) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isPlaying) "Pause" else "Play",
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    OutlinedIconButton(
                        onClick = onStop,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, PocketBorder),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("btn_stop")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Stop,
                            contentDescription = "Stop",
                            tint = PocketTextPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }

                    OutlinedIconButton(
                        onClick = onNext,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, PocketBorder),
                        modifier = Modifier
                            .size(56.dp)
                            .testTag("btn_next")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SkipNext,
                            contentDescription = "Next",
                            tint = PocketTextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }
        }

        // Volume & Brightness Sliders Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PocketSurface),
            border = BorderStroke(1.dp, PocketBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("player_sliders_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp)
            ) {
                // Volume Slider (0..100)
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.VolumeUp,
                                contentDescription = null,
                                tint = PocketAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Volume",
                                style = MaterialTheme.typography.titleMedium,
                                color = PocketTextPrimary
                            )
                        }
                        Text(
                            text = "${uiState.sliderVolume}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = PocketAmberSecondary
                        )
                    }

                    Slider(
                        value = uiState.sliderVolume.toFloat(),
                        onValueChange = onVolumeChange,
                        onValueChangeFinished = onVolumeFinished,
                        valueRange = 0f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = PocketAmber,
                            activeTrackColor = PocketAmber,
                            inactiveTrackColor = PocketSurfaceElevated
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("slider_volume")
                    )
                }

                // Screen Brightness Slider (10..100)
                Column {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.BrightnessMedium,
                                contentDescription = null,
                                tint = PocketAmber,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Screen brightness",
                                style = MaterialTheme.typography.titleMedium,
                                color = PocketTextPrimary
                            )
                        }
                        Text(
                            text = "${uiState.sliderBrightness}%",
                            style = MaterialTheme.typography.labelLarge,
                            color = PocketAmberSecondary
                        )
                    }

                    Slider(
                        value = uiState.sliderBrightness.toFloat(),
                        onValueChange = onBrightnessChange,
                        onValueChangeFinished = onBrightnessFinished,
                        valueRange = 10f..100f,
                        colors = SliderDefaults.colors(
                            thumbColor = PocketAmber,
                            activeTrackColor = PocketAmber,
                            inactiveTrackColor = PocketSurfaceElevated
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("slider_brightness")
                    )
                }
            }
        }
    }
}

private fun formatSeconds(totalSeconds: Int): String {
    val safe = totalSeconds.coerceAtLeast(0)
    val mins = safe / 60
    val secs = safe % 60
    return String.format(java.util.Locale.US, "%02d:%02d", mins, secs)
}
