package com.sonarous.player.screens

import android.content.Context
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.PagerState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.*
import androidx.compose.ui.util.fastRoundToInt
import androidx.media3.common.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaController
import com.sonarous.player.*
import com.sonarous.player.R
import com.sonarous.player.components.PlayerViewModel
import kotlinx.coroutines.*

@ExperimentalFoundationApi
@OptIn(UnstableApi::class)
@Composable
fun SongsScreen(
    songInfo: List<SongInfo>,
    mediaController: MediaController?,
    viewModel: PlayerViewModel,
    pagerState: PagerState,
    context: Context
) {
    val songs = if (viewModel.playlistAllSongs) songInfo else viewModel.playlistSongs
    val mediaItemList by remember(songs) {
        derivedStateOf {
            getMediaItemList(songs)
        }
    }

    val playSongCallback = remember(songs) {
        { i: Int ->
            viewModel.queueingSongs = false
            viewModel.shuffleMode = false

            mediaController?.clearMediaItems()
            mediaController?.addMediaItems(mediaItemList)
            mediaController?.prepare()
            mediaController?.seekTo(i, 0L)
            mediaController?.play()

            pagerState.requestScrollToPage(1)
            viewModel.queuedSongs = songs.toMutableStateList()
            viewModel.updateSongDuration((songs[i].duration).toLong())
            viewModel.songIndex = i
            viewModel.playingFromSongsScreen = true
        }
    }

    val searchText = remember { mutableStateOf("") }
    var searchedSongs by remember { mutableStateOf<List<SongInfo>>(listOf()) }

    val searchedSongsMediaList by remember(searchedSongs, songs) {
        derivedStateOf {
            val tmpList = mutableListOf<MediaItem>()
            for (song in searchedSongs) {
                tmpList.add(MediaItem.fromUri(song.uri))
            }
            tmpList
        }
    }

    val playSearchedSongCallback = remember(searchedSongsMediaList) {
        { i: Int ->
            viewModel.queueingSongs = true
            viewModel.shuffleMode = false

            mediaController?.clearMediaItems()
            // May want to change what songs are played after a searched one
            mediaController?.addMediaItem(MediaItem.fromUri(searchedSongs[i].uri))
            mediaController?.prepare()
//            mediaController?.seekTo(i, 0L)
            mediaController?.play()

            pagerState.requestScrollToPage(1)
            searchText.value = ""
            viewModel.showSearchBar = false
//            viewModel.queuedSongs = searchedSongs.toMutableStateList()
            viewModel.queuedSongs = mutableStateListOf(searchedSongs[i])
            viewModel.updateSongDuration((searchedSongs[i].duration).toLong())
            viewModel.songIndex = 0
            viewModel.playingFromSongsScreen = true
        }
    }

    LaunchedEffect(searchText.value) {
        this.launch(Dispatchers.Default) {
            searchedSongs = Search.searchSongs(songs, searchText.value)
        }
    }

    if (viewModel.currentPlaylist == null) {
        Playlists(viewModel, songInfo, context) { playlist: String, songs: List<String> ->
            viewModel.currentPlaylist = playlist
            viewModel.playlistSongs = formPlaylist(songs, songInfo)
            viewModel.playlistAllSongs = false
        }
    } else {
        Box {
            Column {
                PlaylistBar(viewModel)
                if (viewModel.showSearchBar) {
                    SearchBar(
                        searchText,
                        viewModel,
                        Modifier
                            .padding(5.dp)
                            .border(0.dp, Color.White)
                            .padding(start = 10.dp),
                    )
                } else {
                    searchText.value = ""
                }
                SongsColumn(
                    viewModel,
                    searchText,
                    songs,
                    searchedSongs,
                    playSongCallback,
                    playSearchedSongCallback
                )
            }
            if (viewModel.showMoreSongOptions) {
                MoreSongOptions(viewModel, songInfo, mediaController, context)
            }
        }
    }
}

@Composable
private fun PlaylistBar(viewModel: PlayerViewModel) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .padding(5.dp)
            .border(0.dp, viewModel.iconColor),
        horizontalArrangement = Arrangement.Start,
        verticalAlignment = Alignment.CenterVertically
    ) {
        ReturnPlaylistButton(viewModel)
        Text("[${viewModel.currentPlaylist}]", viewModel = viewModel, maxTextLength = 40)
    }
}

@Composable
private fun ReturnPlaylistButton(viewModel: PlayerViewModel) {
    IconButton(
        {
            viewModel.closingSongs = true
            CoroutineScope(Dispatchers.Main).launch {
                // Set for the playlists screen
                viewModel.previousSelectedPlaylist = viewModel.currentPlaylist
                delay(1000)
                viewModel.currentPlaylist = null
                // Reset animation variable
                viewModel.closingSongs = false
                // Trigger playlist's enter animation
                viewModel.selectedPlaylist = true
                delay(100)
                viewModel.selectedPlaylist = false
            }
        },
        modifier = Modifier.size(24.dp)
    ) {
        Icon(
            painterResource(R.drawable.subdirectory_arrow),
            tint = viewModel.iconColor,
            contentDescription = "Return"
        )
    }
}

@Composable
private fun SongsColumn(
    viewModel: PlayerViewModel,
    searchText: MutableState<String>,
    songs: List<SongInfo>,
    searchedSongs: List<SongInfo>,
    playSongCallback: (Int) -> Unit,
    playSearchedSongCallback: (Int) -> Unit
) {
    var targetItems by remember { mutableIntStateOf(0) }
    val animatedItems = animateIntAsState(
        targetItems,
        tween(1000, 50)
    )
    val ANIMATED_ITEMS_BUFFER = 0
    val APPROX_ITEMS_IN_VIEWPORT = 10
    val currentSongs = if (searchText.value == "") songs else searchedSongs
    Row(
        modifier = Modifier
            .fillMaxSize()
            .background(viewModel.backgroundColor)
            .windowInsetsPadding(WindowInsets.statusBars)
            .windowInsetsPadding(WindowInsets.navigationBars),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.Start
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(0.955f),
            verticalArrangement = Arrangement.Top,
            horizontalAlignment = Alignment.Start,
            state = viewModel.songsScreenLazyColumnState,
        ) {
            items(currentSongs.size) { i ->
                // Only apply animated visibility to what's likely the viewable items for performance
                if (i < APPROX_ITEMS_IN_VIEWPORT + ANIMATED_ITEMS_BUFFER) {
                    AnimatedVisibility(
                        i < animatedItems.value,
                        enter = fadeIn() + expandVertically(),
                        exit = fadeOut() + shrinkVertically()
                    ) {
                        SongRow(
                            currentSongs[i],
                            viewModel,
                            i,
                            (if (searchText.value == "") playSongCallback else playSearchedSongCallback)
                        )
                    }
                } else if (animatedItems.value == APPROX_ITEMS_IN_VIEWPORT) {
                    SongRow(
                        currentSongs[i],
                        viewModel,
                        i,
                        (if (searchText.value == "") playSongCallback else playSearchedSongCallback)
                    )
                }
            }
        }
        ScrollBar(
            viewModel.songsScreenLazyColumnState,
            viewModel,
            currentSongs.size.toFloat()
        )
        LaunchedEffect(viewModel.closingSongs) {
            targetItems = if (viewModel.closingSongs) {
                // Exit view
                0
            } else {
                // Enter view
                APPROX_ITEMS_IN_VIEWPORT
            }
        }
    }
}

fun getMediaItemList(songs: List<SongInfo>): List<MediaItem> {
    val tmpList = mutableListOf<MediaItem>()
    for (song in songs) {
        val metadata = MediaMetadata.Builder()
            .setTitle(song.name)
            .setArtist(song.artist)
            .setAlbumTitle(song.album)
            .setDurationMs(song.duration.toLong())
            .setExtras(Bundle().apply {
                putString("MEDIA_URI", song.uri.toString())
            })
            .build()

        tmpList.add(MediaItem.Builder().setUri(song.uri).setMediaMetadata(metadata).build())
    }
    return tmpList
}

@Composable
fun SongRow(
    songInfo: SongInfo,
    viewModel: PlayerViewModel,
    i: Int,
    playSongCallback: (Int) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(80.dp)
            .padding(5.dp)
            .clickable(
                onClick = {
                    playSongCallback(i)
                }
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(Modifier.fillMaxWidth(0.8f)) {
            AlbumCover(songInfo)
            Spacer(modifier = Modifier.width(10.dp))
            SongTextColumn(songInfo, viewModel)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.End) {
            SongDurationText(songInfo, viewModel)
            MoreOptionsButton(songInfo, viewModel)
        }
    }
}

@Composable
fun SongDurationText(song: SongInfo, viewModel: PlayerViewModel) {
    Text(getTextSongDuration(song.duration), viewModel = viewModel)
}

@Composable
fun AlbumCover(songInfo: SongInfo, size: Dp = 65.dp) {
    Image( // Album art
        bitmap = remember(songInfo.albumArt) { songInfo.albumArt },
        modifier = Modifier
            .size(size),
        contentDescription = null,
        contentScale = ContentScale.Crop
    )
}

@Composable
fun SongTextColumn(songInfo: SongInfo, viewModel: PlayerViewModel) {
    Column(
        modifier = Modifier
            .fillMaxHeight(),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.Start
    ) {
        LargeText( // Song name
            text = songInfo.name,
            viewModel = viewModel,
            maxLength = 20
        )
        Spacer(
            modifier = Modifier
                .height(3.dp)
        )
        Text( // Artist name
            text = songInfo.artist,
            viewModel = viewModel
        )
        Spacer(Modifier.height(1.5.dp))
        Text( // Album name
            text = songInfo.album,
            viewModel = viewModel
        )
    }
}

@Composable
fun MoreOptionsButton(song: SongInfo, viewModel: PlayerViewModel) {
    IconButton(
        modifier = Modifier
            .size(30.dp),
        onClick = {
            viewModel.showMoreSongOptions = !viewModel.showMoreSongOptions
            viewModel.moreOptionsSelectedSong = song
        },
        colors = IconButtonDefaults.iconButtonColors(
            contentColor = viewModel.iconColor,
        ),
        enabled = !viewModel.showMoreSongOptions
    ) {
        Icon(
            painter = painterResource(R.drawable.more_menu),
            contentDescription = "More options",
        )
    }
}

