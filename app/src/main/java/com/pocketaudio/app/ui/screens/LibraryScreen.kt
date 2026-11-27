package com.pocketaudio.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.pocketaudio.app.model.TrackItem
import com.pocketaudio.app.ui.PocketAudioUiState
import com.pocketaudio.app.ui.theme.PocketAmber
import com.pocketaudio.app.ui.theme.PocketAmberContainer
import com.pocketaudio.app.ui.theme.PocketBorder
import com.pocketaudio.app.ui.theme.PocketError
import com.pocketaudio.app.ui.theme.PocketSurface
import com.pocketaudio.app.ui.theme.PocketSurfaceElevated
import com.pocketaudio.app.ui.theme.PocketTextPrimary
import com.pocketaudio.app.ui.theme.PocketTextSecondary

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    uiState: PocketAudioUiState,
    onSearchQueryChange: (String) -> Unit,
    onRefreshTracks: () -> Unit,
    onPlayTrack: (String) -> Unit,
    onDeleteTrack: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var trackPendingDelete by remember { mutableStateOf<TrackItem?>(null) }
    val activeTrackName = uiState.status.player.track
    val filteredTracks = uiState.filteredTracks

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Search & Refresh Row
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp)
        ) {
            OutlinedTextField(
                value = uiState.trackSearchQuery,
                onValueChange = onSearchQueryChange,
                placeholder = { Text("Filter tracks by name...") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = null,
                        tint = PocketTextSecondary
                    )
                },
                trailingIcon = {
                    if (uiState.trackSearchQuery.isNotEmpty()) {
                        IconButton(
                            onClick = { onSearchQueryChange("") },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Clear search",
                                tint = PocketTextSecondary
                            )
                        }
                    }
                },
                modifier = Modifier
                    .weight(1f)
                    .testTag("library_search_input")
            )

            Spacer(modifier = Modifier.width(8.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = PocketSurface,
                border = BorderStroke(1.dp, PocketBorder)
            ) {
                IconButton(
                    onClick = onRefreshTracks,
                    modifier = Modifier
                        .size(52.dp)
                        .testTag("library_refresh_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = "Refresh track list",
                        tint = PocketAmber
                    )
                }
            }
        }

        PullToRefreshBox(
            isRefreshing = uiState.isLoadingTracks,
            onRefresh = onRefreshTracks,
            modifier = Modifier
                .fillMaxSize()
                .weight(1f)
        ) {
            if (uiState.tracks.isEmpty() && !uiState.isLoadingTracks) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp)
                ) {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = PocketSurface),
                        border = BorderStroke(1.dp, PocketBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("library_empty_card")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.LibraryMusic,
                                contentDescription = null,
                                tint = PocketAmber,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = "No tracks on the SD card yet. Go to Upload to add some.",
                                style = MaterialTheme.typography.bodyLarge,
                                color = PocketTextPrimary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("library_track_list")
                ) {
                    items(filteredTracks, key = { it.name }) { track ->
                        val isCurrentTrack = track.name.equals(activeTrackName, ignoreCase = true)
                        TrackRowCard(
                            track = track,
                            isCurrentTrack = isCurrentTrack,
                            onPlayClick = { onPlayTrack(track.name) },
                            onDeleteClick = { trackPendingDelete = track }
                        )
                    }
                }
            }
        }
    }

    // Delete Confirmation Dialog
    val targetDelete = trackPendingDelete
    if (targetDelete != null) {
        AlertDialog(
            onDismissRequest = { trackPendingDelete = null },
            containerColor = PocketSurface,
            titleContentColor = PocketTextPrimary,
            textContentColor = PocketTextPrimary,
            title = {
                Text(
                    text = "Delete track",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Text(
                    text = "Delete ${targetDelete.name}? This cannot be undone.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = PocketTextPrimary
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteTrack(targetDelete.name)
                        trackPendingDelete = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PocketError),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("confirm_delete_track_button")
                ) {
                    Text("Delete", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { trackPendingDelete = null },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Cancel", color = PocketTextSecondary)
                }
            }
        )
    }
}

@Composable
private fun TrackRowCard(
    track: TrackItem,
    isCurrentTrack: Boolean,
    onPlayClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isCurrentTrack) PocketAmberContainer else PocketSurface
        ),
        border = BorderStroke(
            width = 1.dp,
            color = if (isCurrentTrack) PocketAmber else PocketBorder
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onPlayClick() }
            .testTag("track_item_${track.name}")
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = PocketSurfaceElevated,
                border = BorderStroke(1.dp, if (isCurrentTrack) PocketAmber else PocketBorder),
                modifier = Modifier.size(44.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (isCurrentTrack) Icons.Default.Equalizer else Icons.Default.MusicNote,
                        contentDescription = if (isCurrentTrack) "Currently playing" else null,
                        tint = if (isCurrentTrack) PocketAmber else PocketTextSecondary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = if (isCurrentTrack) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isCurrentTrack) PocketAmber else PocketTextPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = track.formattedSizeMb,
                    style = MaterialTheme.typography.bodySmall,
                    color = PocketTextSecondary
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier
                        .size(48.dp)
                        .testTag("track_menu_${track.name}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Track options for ${track.name}",
                        tint = PocketTextSecondary
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = PocketSurfaceElevated
                ) {
                    DropdownMenuItem(
                        text = {
                            Text(
                                text = "Delete",
                                color = PocketError,
                                fontWeight = FontWeight.SemiBold
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.Delete,
                                contentDescription = null,
                                tint = PocketError
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onDeleteClick()
                        }
                    )
                }
            }
        }
    }
}
