package com.sonarous.player.screens

import android.content.Context
import androidx.compose.animation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import com.sonarous.player.*
import com.sonarous.player.R
import com.sonarous.player.components.PlayerViewModel
import kotlinx.coroutines.*

@Composable
fun Playlists(viewModel: PlayerViewModel, songInfo: List<SongInfo>, context: Context, allowPlaylistEditing: Boolean = true, onClick: (String, List<String>) -> Unit) {
    val scope = rememberCoroutineScope()
    // Whether playlists or songs are shown depends on viewmodel.currentPlaylist:
        // >> So for animations use a separate local variable
    var localCurrentPlaylist by remember { mutableStateOf<String?>(viewModel.previousSelectedPlaylist ?: "All") }
    var animatedHeight by remember { mutableStateOf(60.dp) }
    val animateHeightTransition = animateDpAsState(animatedHeight)
    val ANIMATION_DELAY = 400L

    Box {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.Top
        ) {
            // All songs
            item {
                AnimatedVisibility(
                    localCurrentPlaylist == "All" || !viewModel.selectedPlaylist,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Playlist(
                        viewModel,
                        context,
                        "All",
                        List(songInfo.size) { songInfo[it].name },
                        allowPlaylistEditing,
                        Modifier.height(animateHeightTransition.value)
                    ) { _, _ ->
                        // Prevent animations when opened in more options
                        if (!allowPlaylistEditing) return@Playlist
                        viewModel.selectedPlaylist = true
                        localCurrentPlaylist = "All"
                        animatedHeight = 50.dp
                        scope.launch {
                            delay(ANIMATION_DELAY)
                            viewModel.playlistAllSongs = true
                            viewModel.currentPlaylist = "All"
                            // Reset selected variable
                            viewModel.selectedPlaylist = false
                        }
                    }
                }
            }
            // Playlists
            items(viewModel.playlists.toList()) { (playlist, songs) ->
                AnimatedVisibility(
                    localCurrentPlaylist == playlist || !viewModel.selectedPlaylist,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Playlist(
                        viewModel, context, playlist,
                        songs, allowPlaylistEditing,
                        Modifier.height(animateHeightTransition.value)
                    ) { playlist, songs ->
                        // Prevent animations when opened in more options
                        if (!allowPlaylistEditing) {
                            onClick(playlist, songs)
                            return@Playlist
                        }
                        // Animation
                        viewModel.selectedPlaylist = true
                        localCurrentPlaylist = playlist
                        animatedHeight = 50.dp
                        scope.launch {
                            delay(ANIMATION_DELAY)
                            onClick(playlist, songs)
                            viewModel.selectedPlaylist = false
                        }
                    }
                }
            }
            // Add a new playlist
            item {
                AnimatedVisibility(
                    !allowPlaylistEditing || !viewModel.selectedPlaylist,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    NewPlaylist(viewModel, context)
                }
            }
        }
    }
}

@Composable
private fun NewPlaylist(viewModel: PlayerViewModel, context: Context) {
    var settingText by remember { mutableStateOf(false) }
    val playlistName = remember { mutableStateOf("") }
    Row(
        Modifier
            .fillMaxWidth()
            .height(60.dp)
            // Row is only clickable when not setting text
            .clickable(!settingText) { settingText = true }
            .padding(vertical = 5.dp)
            .border(0.dp, viewModel.iconColor)
            .padding(horizontal = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!settingText) {
            Text("[+] New Playlist", viewModel = viewModel)
        } else {
            TextField(viewModel, playlistName)
            // Done setting name button
            Row(verticalAlignment = Alignment.CenterVertically) {
                ApplyChangesButton(viewModel) {
                    val playlistManager = PlaylistManager(context)
                    playlistManager.savePlaylist(playlistName.value, listOf())
                    settingText = false
                    viewModel.playlists = playlistManager.getPlaylists()
                }
                CancelChangeButton(viewModel) {
                    settingText = false
                    playlistName.value = ""
                }
            }
        }
    }
}

@Composable
private fun TextField(viewModel: PlayerViewModel, value: MutableState<String>) {
    BasicTextField(
        value = value.value,
        onValueChange = {
            value.value = it
        },
        textStyle = TextStyle(
            fontSize = 18.sp,
            color = viewModel.iconColor
        ),
        cursorBrush = SolidColor(viewModel.iconColor),
        decorationBox = { innerTextField ->
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.7f)
                    .padding(start = 5.dp),
                horizontalAlignment = Alignment.Start,
                verticalArrangement = Arrangement.Bottom
            ) {
                innerTextField()
                Canvas(
                    modifier = Modifier
                        .fillMaxHeight(0.5f)
                        .fillMaxWidth()
                ) {
                    drawLine(
                        color = viewModel.iconColor,
                        start = Offset(0f, 0f),
                        end = Offset(
                            x = size.width,
                            0f
                        )
                    )
                }
            }
        },
    )
}

@Composable
private fun Playlist(
    viewModel: PlayerViewModel,
    context: Context,
    playlist: String,
    songs: List<String>,
    allowPlaylistEditing: Boolean,
    modifier: Modifier = Modifier,
    onClick: (String, List<String>) -> Unit
) {
    val editingName = remember { mutableStateOf(false) }
    val tmpPlaylistName = remember { mutableStateOf(playlist) }
    Row(
        modifier
            .fillMaxWidth()
            .height(60.dp)
            .clickable { onClick(playlist, songs) }
            .padding(vertical = 5.dp)
            .border(0.dp, viewModel.iconColor)
            .padding(horizontal = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (!editingName.value) {
            Text(playlist, viewModel = viewModel)
            Row(
                Modifier.width(100.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("[${songs.size}]", viewModel = viewModel)
                if (allowPlaylistEditing) {
                    EditPlaylistName(viewModel, editingName)
                    DeletePlaylist(viewModel, context, playlist)
                } else {
                    Text(
                        if (viewModel.moreOptionsSelectedSong.id() !in songs) "[+]" else "[-]",
                        viewModel = viewModel
                    )
                }
            }
        } else {
            TextField(viewModel, tmpPlaylistName)
            Row(
                Modifier.width(100.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("[${songs.size}]", viewModel = viewModel)
                // Done setting name button

                ApplyChangesButton(viewModel) {
                    val playlistManager = PlaylistManager(context)
                    playlistManager.savePlaylist(tmpPlaylistName.value, listOf())
                    editingName.value = false
                    viewModel.playlists = playlistManager.getPlaylists()
                }
                CancelChangeButton(viewModel) {
                    editingName.value = false
                    tmpPlaylistName.value = ""
                }
            }
        }
    }
}

fun SongInfo.id(): String = "$name-$album-$artist"

@Composable
private fun CancelChangeButton(viewModel: PlayerViewModel, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(24.dp)) {
        Icon(
            painterResource(R.drawable.clear),
            contentDescription = "Cancel changes",
            tint = viewModel.iconColor
        )
    }
}

@Composable
private fun ApplyChangesButton(viewModel: PlayerViewModel, onClick: () -> Unit) {
    IconButton(onClick, Modifier.size(24.dp)) {
        Icon(
            painterResource(R.drawable.done_tick),
            contentDescription = "Apply changes",
            tint = viewModel.iconColor
        )
    }
}

@Composable
private fun DeletePlaylist(viewModel: PlayerViewModel, context: Context, playlistName: String) {
    IconButton(
        {
            PlaylistManager(context).apply {
                deletePlaylist(playlistName)
                viewModel.playlists = getPlaylists()
            }
        },
        Modifier.size(24.dp)
    ) {
        Icon(
            painterResource(R.drawable.delete),
            tint = viewModel.iconColor,
            contentDescription = "Delete playlist"
        )
    }
}

@Composable
private fun EditPlaylistName(viewModel: PlayerViewModel, editingName: MutableState<Boolean>) {
    IconButton({ editingName.value = true }, Modifier.size(24.dp)) {
        Icon(
            painterResource(R.drawable.edit),
            tint = viewModel.iconColor,
            contentDescription = "Edit playlist name"
        )
    }
}

fun formPlaylist(playlistSongs: List<String>, songInfo: List<SongInfo>): List<SongInfo> {
    val tmpSongs = mutableListOf<SongInfo>()

    for (song in songInfo) {
        song.apply {
            if ("$name-$album-$artist" in playlistSongs) {
                tmpSongs.add(song)
            }
        }
    }

    return tmpSongs
}