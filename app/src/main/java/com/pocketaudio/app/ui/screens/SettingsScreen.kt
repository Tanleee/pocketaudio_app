package com.pocketaudio.app.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.R
import com.pocketaudio.app.ui.PocketAudioUiState
import com.pocketaudio.app.ui.theme.PocketAmber
import com.pocketaudio.app.ui.theme.PocketBorder
import com.pocketaudio.app.ui.theme.PocketError
import com.pocketaudio.app.ui.theme.PocketGood
import com.pocketaudio.app.ui.theme.PocketSurface
import com.pocketaudio.app.ui.theme.PocketTextPrimary
import com.pocketaudio.app.ui.theme.PocketTextSecondary

@Composable
fun SettingsScreen(
    uiState: PocketAudioUiState,
    onBack: () -> Unit,
    onDisconnectAndFindAnother: () -> Unit,
    onManualIpInputChanged: (String) -> Unit,
    onApplyManualIp: (String) -> Unit,
    onToggleDemoMode: (Boolean) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler {
        onBack()
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Header Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("settings_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = "Back",
                    tint = PocketTextPrimary
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "Settings",
                style = MaterialTheme.typography.headlineMedium,
                color = PocketTextPrimary
            )
        }

        // Connected Device Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PocketSurface),
            border = BorderStroke(1.dp, PocketBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_device_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Router,
                        contentDescription = null,
                        tint = PocketAmber
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Current Device",
                        style = MaterialTheme.typography.titleLarge,
                        color = PocketTextPrimary
                    )
                }

                val activeIp = uiState.status.wifi.ip.ifBlank { uiState.connectedHost.ifBlank { "Not connected" } }
                Text(
                    text = "Name: ${uiState.connectedDeviceName}",
                    style = MaterialTheme.typography.bodyLarge,
                    color = PocketTextPrimary
                )
                Text(
                    text = "IP Address: $activeIp",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (uiState.isLiveConnected) PocketGood else PocketTextSecondary
                )

                OutlinedButton(
                    onClick = onDisconnectAndFindAnother,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, PocketBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("disconnect_find_another_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.LinkOff,
                        contentDescription = null,
                        tint = PocketAmber
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Disconnect / Find another device",
                        color = PocketTextPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // Manual IP Address Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PocketSurface),
            border = BorderStroke(1.dp, PocketBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_manual_ip_card")
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Manual IP address",
                    style = MaterialTheme.typography.titleLarge,
                    color = PocketTextPrimary
                )
                Text(
                    text = "Connect directly to your PocketAudio ESP32 by entering its local IPv4 address or hostname.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = PocketTextSecondary
                )

                OutlinedTextField(
                    value = uiState.manualIpInput,
                    onValueChange = onManualIpInputChanged,
                    label = { Text("Manual IP address") },
                    placeholder = { Text("192.168.1.50") },
                    singleLine = true,
                    isError = uiState.manualIpError != null,
                    shape = RoundedCornerShape(14.dp),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(
                        onDone = { onApplyManualIp(uiState.manualIpInput) }
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("settings_manual_ip_input")
                )

                if (uiState.manualIpError != null) {
                    Text(
                        text = uiState.manualIpError,
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketError
                    )
                }

                Button(
                    onClick = { onApplyManualIp(uiState.manualIpInput) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = PocketAmber,
                        contentColor = Color(0xFF1F1A0C)
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 52.dp)
                        .testTag("settings_connect_ip_button")
                ) {
                    Text(
                        text = "Connect to IP",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // Demo Mode Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PocketSurface),
            border = BorderStroke(1.dp, PocketBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_demo_mode_card")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Memory,
                            contentDescription = null,
                            tint = PocketAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Demo mode",
                            style = MaterialTheme.typography.titleLarge,
                            color = PocketTextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Simulates a virtual ESP32 + ESP32-C3 player so you can test playback, track management, and WAV/RGB565 uploads without physical hardware.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PocketTextSecondary
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Switch(
                    checked = uiState.isDemoMode,
                    onCheckedChange = onToggleDemoMode,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color(0xFF1F1A0C),
                        checkedTrackColor = PocketAmber
                    ),
                    modifier = Modifier.testTag("settings_demo_mode_switch")
                )
            }
        }

        // About Card
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = PocketSurface),
            border = BorderStroke(1.dp, PocketBorder),
            modifier = Modifier
                .fillMaxWidth()
                .testTag("settings_about_card")
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.ic_launcher_fg_img),
                    contentDescription = "PocketAudio logo",
                    modifier = Modifier
                        .size(56.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = PocketAmber,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "About",
                            style = MaterialTheme.typography.labelLarge,
                            color = PocketAmber
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "PocketAudio",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = PocketTextPrimary
                    )
                    Text(
                        text = "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
                        style = MaterialTheme.typography.bodyMedium,
                        color = PocketTextSecondary
                    )
                    Text(
                        text = "Local WiFi Controller for DIY ESP32 + ESP32-C3 + TFT Player",
                        style = MaterialTheme.typography.bodySmall,
                        color = PocketTextSecondary
                    )
                }
            }
        }
    }
}
