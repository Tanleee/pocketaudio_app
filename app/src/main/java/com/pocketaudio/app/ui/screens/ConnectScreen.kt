package com.pocketaudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.pocketaudio.app.ui.ConnectionPhase
import com.pocketaudio.app.ui.PocketAudioUiState
import com.pocketaudio.app.ui.components.StatusAlertBanner
import com.pocketaudio.app.ui.theme.PocketAmber
import com.pocketaudio.app.ui.theme.PocketBorder
import com.pocketaudio.app.ui.theme.PocketError
import com.pocketaudio.app.ui.theme.PocketSurface
import com.pocketaudio.app.ui.theme.PocketTextPrimary
import com.pocketaudio.app.ui.theme.PocketTextSecondary

@Composable
fun ConnectScreen(
    uiState: PocketAudioUiState,
    onRetryDiscovery: () -> Unit,
    onConnectManualIp: (String) -> Unit,
    onManualIpInputChanged: (String) -> Unit,
    onEnableDemoMode: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showManualIpDialog by rememberSaveable { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top bar with Brand & Settings gear
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_fg_img),
                    contentDescription = "PocketAudio Icon",
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(8.dp))
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "PocketAudio",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = PocketTextPrimary
                )
            }

            IconButton(
                onClick = onOpenSettings,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("connect_settings_button")
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = "Settings",
                    tint = PocketTextPrimary
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxWidth()
        ) {
            if (!uiState.isWifiAvailable) {
                StatusAlertBanner(
                    text = "Connect your phone to the same WiFi as the player",
                    isError = true,
                    testTag = "connect_wifi_banner"
                )
                Spacer(modifier = Modifier.height(20.dp))
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = PocketSurface),
                border = BorderStroke(1.dp, PocketBorder),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("connect_status_card")
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(28.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.ic_launcher_fg_img),
                        contentDescription = null,
                        modifier = Modifier.size(84.dp)
                    )
                    Spacer(modifier = Modifier.height(20.dp))

                    if (uiState.connectionPhase == ConnectionPhase.SEARCHING) {
                        CircularProgressIndicator(
                            color = PocketAmber,
                            strokeWidth = 3.dp,
                            modifier = Modifier
                                .size(44.dp)
                                .testTag("searching_progress_indicator")
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        Text(
                            text = "Searching for your PocketAudio on this WiFi...",
                            style = MaterialTheme.typography.titleMedium,
                            color = PocketTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Scanning mDNS (_http._tcp \"PocketAudio ESP32\") and musicplayer.local",
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketTextSecondary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(20.dp))
                        OutlinedButton(
                            onClick = { showManualIpDialog = true },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, PocketBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("enter_ip_while_searching_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                tint = PocketAmber
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Enter IP manually",
                                color = PocketTextPrimary
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Default.Router,
                            contentDescription = null,
                            tint = PocketError,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Device not found",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = PocketTextPrimary,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "Make sure your PocketAudio player is powered on and connected to the same WiFi network.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = PocketTextSecondary,
                            textAlign = TextAlign.Center
                        )
                        if (uiState.manualIpError != null) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = uiState.manualIpError,
                                style = MaterialTheme.typography.bodySmall,
                                color = PocketError,
                                textAlign = TextAlign.Center
                            )
                        }
                        Spacer(modifier = Modifier.height(24.dp))

                        Button(
                            onClick = onRetryDiscovery,
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = PocketAmber),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("retry_discovery_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = null
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Retry",
                                fontWeight = FontWeight.Bold
                            )
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedButton(
                            onClick = { showManualIpDialog = true },
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, PocketBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .testTag("enter_ip_manually_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = null,
                                tint = PocketAmber
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Enter IP manually",
                                color = PocketTextPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }

        // Demo mode quick action for testing without physical ESP32 hardware
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PocketSurface),
            border = BorderStroke(1.dp, PocketBorder),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "No ESP32 hardware nearby?",
                        style = MaterialTheme.typography.labelLarge,
                        color = PocketTextPrimary
                    )
                    Text(
                        text = "Try Demo mode to preview Player, Library, and Upload.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketTextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                TextButton(
                    onClick = onEnableDemoMode,
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("enable_demo_mode_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayCircleOutline,
                        contentDescription = null,
                        tint = PocketAmber
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = "Demo mode",
                        color = PocketAmber,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }

    if (showManualIpDialog) {
        AlertDialog(
            onDismissRequest = { showManualIpDialog = false },
            containerColor = PocketSurface,
            titleContentColor = PocketTextPrimary,
            textContentColor = PocketTextPrimary,
            title = {
                Text(
                    text = "Enter IP manually",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column {
                    Text(
                        text = "Enter the IPv4 address shown on your PocketAudio TFT screen (for example, 192.168.1.50):",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PocketTextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    OutlinedTextField(
                        value = uiState.manualIpInput,
                        onValueChange = onManualIpInputChanged,
                        label = { Text("Manual IP address") },
                        placeholder = { Text("192.168.1.50") },
                        singleLine = true,
                        isError = uiState.manualIpError != null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(
                            onDone = {
                                onConnectManualIp(uiState.manualIpInput)
                                showManualIpDialog = false
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("manual_ip_input")
                    )
                    if (uiState.manualIpError != null) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = uiState.manualIpError,
                            style = MaterialTheme.typography.bodySmall,
                            color = PocketError
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onConnectManualIp(uiState.manualIpInput)
                        showManualIpDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PocketAmber),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("manual_ip_connect_button")
                ) {
                    Text("Connect", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showManualIpDialog = false },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = PocketTextSecondary)
                }
            }
        )
    }
}
