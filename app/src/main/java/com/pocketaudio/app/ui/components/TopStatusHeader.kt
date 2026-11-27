package com.pocketaudio.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.SdStorage
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketaudio.app.ui.PocketAudioUiState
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TopStatusHeader(
    uiState: PocketAudioUiState,
    onToggleExpanded: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val status = uiState.status
    val isConnected = uiState.isLiveConnected && !uiState.isRetryingConnection
    val displayIp = status.wifi.ip.ifBlank { uiState.connectedHost }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        // WiFi Missing Banner
        if (!uiState.isWifiAvailable && !uiState.isDemoMode) {
            StatusAlertBanner(
                text = "Connect your phone to the same WiFi as the player",
                isError = true,
                testTag = "wifi_missing_banner"
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // Disconnected - retrying banner
        if (uiState.isRetryingConnection) {
            StatusAlertBanner(
                text = "Disconnected - retrying...",
                isError = true,
                testTag = "disconnected_retrying_banner"
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        // ESP32-C3 HTTP 503 Offline Banner
        if (uiState.isC3Offline) {
            StatusAlertBanner(
                text = "Player is not responding (ESP32-C3 offline)",
                isError = true,
                testTag = "c3_offline_banner"
            )
            Spacer(modifier = Modifier.height(8.dp))
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PocketSurface),
            border = BorderStroke(1.dp, PocketBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("top_status_header_card")
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onToggleExpanded() }
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
                        .testTag("status_header_toggle")
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(if (isConnected) PocketGood else PocketError)
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = if (isConnected) "Connected" else "Disconnected",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (isConnected) PocketGood else PocketError
                                )
                                if (displayIp.isNotBlank()) {
                                    Text(
                                        text = " • $displayIp",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = PocketTextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (!uiState.isStatusHeaderExpanded) {
                                val btSummary = if (status.bt.connected && status.bt.device.isNotBlank()) {
                                    "Speaker: ${status.bt.device}"
                                } else {
                                    "No speaker"
                                }
                                Text(
                                    text = "WiFi RSSI: ${status.wifi.rssi} dBm • $btSummary",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = PocketTextSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(
                            onClick = onToggleExpanded,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("expand_status_button")
                        ) {
                            Icon(
                                imageVector = if (uiState.isStatusHeaderExpanded) {
                                    Icons.Default.ExpandLess
                                } else {
                                    Icons.Default.ExpandMore
                                },
                                contentDescription = if (uiState.isStatusHeaderExpanded) {
                                    "Collapse connection details"
                                } else {
                                    "Expand connection details"
                                },
                                tint = PocketTextSecondary
                            )
                        }
                        IconButton(
                            onClick = onOpenSettings,
                            modifier = Modifier
                                .size(48.dp)
                                .testTag("open_settings_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Settings,
                                contentDescription = "Settings",
                                tint = PocketTextPrimary
                            )
                        }
                    }
                }

                AnimatedVisibility(visible = uiState.isStatusHeaderExpanded) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 16.dp, bottom = 14.dp)
                    ) {
                        TelemetryBadge(
                            icon = Icons.Default.Wifi,
                            text = "WiFi RSSI: ${status.wifi.rssi} dBm",
                            tint = PocketAmber
                        )

                        val btText = if (status.bt.connected && status.bt.device.isNotBlank()) {
                            "Speaker: ${status.bt.device}"
                        } else {
                            "No speaker"
                        }
                        TelemetryBadge(
                            icon = Icons.Default.Bluetooth,
                            text = btText,
                            tint = if (status.bt.connected) PocketGood else PocketTextSecondary
                        )

                        val sdText = if (status.sd.ok) {
                            "SD: ${status.sd.freeMb} MB free of ${status.sd.totalMb} MB"
                        } else {
                            "SD card unavailable"
                        }
                        TelemetryBadge(
                            icon = Icons.Default.SdStorage,
                            text = sdText,
                            tint = if (status.sd.ok) PocketTextPrimary else PocketError
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TelemetryBadge(
    icon: ImageVector,
    text: String,
    tint: androidx.compose.ui.graphics.Color
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = PocketSurfaceElevated,
        border = BorderStroke(1.dp, PocketBorder)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(15.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = PocketTextPrimary
            )
        }
    }
}

@Composable
fun StatusAlertBanner(
    text: String,
    isError: Boolean,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isError) PocketErrorContainer else PocketAmberContainer,
        border = BorderStroke(1.dp, if (isError) PocketError else PocketAmber),
        modifier = modifier
            .fillMaxWidth()
            .testTag(testTag)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Icon(
                imageVector = Icons.Default.Warning,
                contentDescription = null,
                tint = if (isError) PocketError else PocketAmber,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = PocketTextPrimary,
                fontWeight = FontWeight.Medium
            )
        }
    }
}
