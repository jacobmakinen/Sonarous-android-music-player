package com.sonarous.player.screens

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import android.util.Log
import androidx.activity.result.IntentSenderRequest
import androidx.annotation.DrawableRes
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.*
import androidx.media3.common.MediaItem
import androidx.media3.session.MediaController
import com.sonarous.player.PlaylistManager
import com.sonarous.player.R
import com.sonarous.player.SongInfo
import com.sonarous.player.Text
import com.sonarous.player.components.PlayerViewModel
import org.jaudiotagger.audio.AudioFileIO
import org.jaudiotagger.tag.FieldKey
import org.jaudiotagger.tag.images.ArtworkFactory
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException

@Composable
fun MoreSongOptions(
    viewModel: PlayerViewModel,
    songInfo: List<SongInfo>,
    mediaController: MediaController?,
    context: Context,
) {
    val showEditSong = remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0x44000000)),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Popup(
            onDismissRequest = {
                viewModel.showMoreSongOptions = !viewModel.showMoreSongOptions
            },
            properties = PopupProperties(
                dismissOnBackPress = true,
                dismissOnClickOutside = true,
                focusable = true
            ),
            alignment = Alignment.Center,
        ) {
            val showPlaylists = remember { mutableStateOf(false) }
            Column(
                Modifier
                    .fillMaxHeight(0.7f)
                    .fillMaxWidth(0.75f)
                    .padding(horizontal = 5.dp)
                    .background(viewModel.backgroundColor)
            ) {
                MoreOptionsTopRow(viewModel, showPlaylists, showEditSong)
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .fillMaxWidth()
                        .border(0.dp, viewModel.iconColor)
                        .padding(10.dp),
                    horizontalAlignment = Alignment.Start,
                    verticalArrangement = Arrangement.Top
                ) {
                    if (!showPlaylists.value) {
                        if (!showEditSong.value) {
                            AddSongToQueue(viewModel, mediaController)
                            ReplicateAlbumArt(viewModel)
                            ReplaceAlbumArt(viewModel, context)
                            EditSongTags(viewModel, showEditSong)
                            DeleteSong(viewModel, context.contentResolver)
                            AddToPlaylist(viewModel, showPlaylists)
                        } else {
                            EditSongTagScreen(viewModel, context)
                        }
                    } else {
                        Playlists(
                            viewModel,
                            songInfo,
                            context,
                            false
                        ) { playlist: String, songs: List<String> ->
                            val song = viewModel.moreOptionsSelectedSong
                            PlaylistManager(context).apply {
                                if (viewModel.moreOptionsSelectedSong.id() !in songs) {
                                    addSongToPlaylist(playlist, song.id())
                                } else {
                                    removeSongFromPlaylist(song.id(), playlist)
                                }
                                viewModel.playlists = getPlaylists()
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MoreOptionsTopRow(viewModel: PlayerViewModel, showPlaylists: MutableState<Boolean>, showEditSong: MutableState<Boolean>) {
    Row(
        Modifier
            .fillMaxWidth()
            .height(35.dp)
            .border(0.dp, viewModel.iconColor)
            .padding(horizontal = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text("// ${viewModel.moreOptionsSelectedSong.name}", viewModel = viewModel)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OptionsWindowBackButton(viewModel, showPlaylists, showEditSong)
            CloseOptionsWindowButton(viewModel)
        }
    }
}

@Composable
private fun OptionsWindowBackButton(viewModel: PlayerViewModel, showPlaylists: MutableState<Boolean>, showEditSong: MutableState<Boolean>) {
    IconButton(
        {
            showPlaylists.value = false
            showEditSong.value = false
        },
        Modifier.size(24.dp),
        enabled = showPlaylists.value || showEditSong.value
    ) {
        Icon(
            painterResource(R.drawable.arrow_back),
            contentDescription = "Back arrow",
            tint = viewModel.iconColor
        )
    }
}

@Composable
private fun CloseOptionsWindowButton(viewModel: PlayerViewModel) {
    IconButton(
        { viewModel.showMoreSongOptions = false },
        Modifier.size(24.dp)
    ) {
        Icon(
            painterResource(R.drawable.clear),
            contentDescription = "Cancel changes",
            tint = viewModel.iconColor
        )
    }
}

@Composable
private fun AddToPlaylist(viewModel: PlayerViewModel, showPlaylists: MutableState<Boolean>) {
    MoreOptionRow(
        viewModel,
        true,
        "Add to playlist",
        R.drawable.playlist_add,
        "Add to playlist"
    ) {
        showPlaylists.value = true
    }
}

@Composable
fun EditSongTagScreen(viewModel: PlayerViewModel, context: Context) {
    val songUri = viewModel.moreOptionsSelectedSong.uri
    val songTitle = remember { mutableStateOf(viewModel.moreOptionsSelectedSong.name) }
    val albumName = remember { mutableStateOf(viewModel.moreOptionsSelectedSong.album) }
    val artistName = remember { mutableStateOf(viewModel.moreOptionsSelectedSong.artist) }
    SongTagTextRow(songTitle, viewModel, "Title: ")
    SongTagTextRow(albumName, viewModel, "Album: ")
    SongTagTextRow(artistName, viewModel, "Artist: ")
    Spacer(Modifier.height(15.dp))
    ApplySongTags(viewModel, songTitle, albumName, artistName, context, songUri)
}

@Composable
fun ApplySongTags(
    viewModel: PlayerViewModel,
    songTitle: MutableState<String>,
    albumName: MutableState<String>,
    artistName: MutableState<String>,
    context: Context, songUri: Uri
) {
    TextButton(
        onClick = {
            viewModel.editSongTags = arrayOf(
                Pair(FieldKey.TITLE, songTitle.value),
                Pair(FieldKey.ALBUM, albumName.value),
                Pair(FieldKey.ARTIST, artistName.value)
            )

            val writeRequest = MediaStore.createWriteRequest(context.contentResolver, listOf(songUri))
            viewModel.editSongTagLauncher?.launch(
                IntentSenderRequest.Builder(writeRequest.intentSender).build()
            )

            viewModel.showMoreSongOptions = false
        },
        modifier = Modifier.border(0.dp, viewModel.iconColor)
    ) {
        Text("Apply", viewModel = viewModel)
    }
}

@Composable
fun SongTagTextRow(value: MutableState<String>, viewModel: PlayerViewModel, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(5.dp)
            .height(80.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start
        ) {
            Text(text, viewModel = viewModel)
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
                            .fillMaxSize(),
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
    }
}

fun editSongTag(
    context: Context,
    songUri: Uri,
    fields: Array<Pair<FieldKey, String>>,
    viewModel: PlayerViewModel,
) {
    val tempFile = File(context.cacheDir, "temp_${viewModel.moreOptionsSelectedSong.fileName}")

    try {
        // Copy original to temp file
        context.contentResolver.openInputStream(songUri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw IOException("Failed to open input stream for $songUri")

        // Edit metadata on temp file
        val audioFile = AudioFileIO.read(tempFile)
        val tag = audioFile.tagOrCreateAndSetDefault

        fields.forEach { field ->
            // field ::= <FieldKey> <FieldValue>
            tag.setField(field.first, field.second)
        }
        audioFile.commit()

        // "rwt" mode: opens for read/write and truncates only after opening,
        // preventing corruption if the stream fails to open
        context.contentResolver.openOutputStream(songUri, "rwt")?.use { output ->
            tempFile.inputStream().use { input ->
                input.copyTo(output)
            }
        } ?: throw IOException("Failed to open output stream for $songUri")
    } catch (e: IOException) {
        Log.e("SonarousLogs", "${e.message}")
    } finally {
        tempFile.delete()
    }
}

@Composable
fun EditSongTags(viewModel: PlayerViewModel, showEditSong: MutableState<Boolean>) {
    MoreOptionRow(
        viewModel,
        true,
        "Edit song tags",
        R.drawable.edit,
        "Edit song tags"
    ) {
        showEditSong.value = true
    }
}

@Composable
fun ReplicateAlbumArt(viewModel: PlayerViewModel) {
    MoreOptionRow(
        viewModel,
        true,
        "Copy album art",
        R.drawable.copy_album_art,
        "Copy album art",
    ) {
        viewModel.replicatedAlbumArt = viewModel.moreOptionsSelectedSong.albumArt.asAndroidBitmap()
        viewModel.showMoreSongOptions = false
    }
}

@Composable
fun DeleteSong(viewModel: PlayerViewModel, contentResolver: ContentResolver) {
    val songUri = viewModel.moreOptionsSelectedSong.uri
    MoreOptionRow(
        viewModel,
        true,
        "Delete song",
        R.drawable.delete,
        "Delete song",
    ) {
        val request = MediaStore.createDeleteRequest(contentResolver, listOf(songUri))
        viewModel.editAlbumArtLauncher?.launch(IntentSenderRequest.Builder(request).build())
        viewModel.showMoreSongOptions = false
    }
}

@Composable
fun MoreOptionRow(
    viewModel: PlayerViewModel,
    enabled: Boolean = true,
    contentDescription: String,
    @DrawableRes iconId: Int,
    text: String,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(40.dp)
            .clickable(
                onClick = onClick,
                enabled = enabled
            )
            .padding(start = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Icon(
            painter = painterResource(iconId),
            contentDescription = contentDescription,
            tint = viewModel.iconColor,
            modifier = Modifier.size(24.dp)
        )
        Spacer(Modifier.width(5.dp))
        Text(text, viewModel = viewModel)
    }
}

@Composable
fun ReplaceAlbumArt(viewModel: PlayerViewModel, context: Context) {
    val songUri = viewModel.moreOptionsSelectedSong.uri
    MoreOptionRow(
        viewModel,
        viewModel.replicatedAlbumArt != null,
        "Replace album art",
        R.drawable.replace_image,
        "Replace album art"
    ) {
        val writeRequest = MediaStore.createWriteRequest(context.contentResolver, listOf(songUri))
        viewModel.editAlbumArtLauncher?.launch(
            IntentSenderRequest.Builder(writeRequest.intentSender).build()
        )
        viewModel.showMoreSongOptions = false
    }
}

fun editSongAlbumArt(context: Context, songUri: Uri, bitmap: Bitmap, viewModel: PlayerViewModel) {
    val tempFile = File(context.cacheDir, "temp_${viewModel.moreOptionsSelectedSong.fileName}")

    try {
        // Copy original to temp file
        context.contentResolver.openInputStream(songUri)?.use { input ->
            tempFile.outputStream().use { output ->
                input.copyTo(output)
            }
        } ?: throw IOException("Failed to open input stream for $songUri")

        // Edit metadata on temp file
        val audioFile = AudioFileIO.read(tempFile)
        val tag = audioFile.tagOrCreateAndSetDefault

        val stream = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 95, stream)

        val artwork = ArtworkFactory.getNew().apply {
            binaryData = stream.toByteArray()
            mimeType = "image/jpeg"
            pictureType = 3
        }

        tag.deleteArtworkField()
        tag.setField(artwork)
        audioFile.commit()

        // "rwt" mode: opens for read/write and truncates only after opening,
        // preventing corruption if the stream fails to open
        context.contentResolver.openOutputStream(songUri, "rwt")?.use { output ->
            tempFile.inputStream().use { input ->
                input.copyTo(output)
            }
        } ?: throw IOException("Failed to open output stream for $songUri")

    } finally {
        tempFile.delete()
    }
}

@Composable
fun AddSongToQueue(viewModel: PlayerViewModel, mediaController: MediaController?) {
    val song = viewModel.moreOptionsSelectedSong
    MoreOptionRow(
        viewModel,
        true,
        "Add song to queue",
        R.drawable.queue_music,
        "Add song to queue"
    ) {
        addSongToQueueLogic(mediaController, song, viewModel)
    }
}

fun addSongToQueueLogic(mediaController: MediaController?, song: SongInfo, viewModel: PlayerViewModel) {
    if (viewModel.queueingSongs) {
        val metadata = getMediaItemList(listOf(song)).first().mediaMetadata
        mediaController?.addMediaItem(MediaItem.Builder().setUri(song.uri).setMediaMetadata(metadata).build())
        viewModel.queuedSongs.add(song)
    } else {
        viewModel.queueingSongs = true
        // Remove all songs except the currently playing one
        if (viewModel.queuedSongs.isNotEmpty()) {
            mediaController?.removeMediaItems(
                viewModel.songIndex + 1,
                viewModel.queuedSongs.size
            )
            mediaController?.removeMediaItems(0, viewModel.songIndex)

            viewModel.queuedSongs.removeAll { song ->
                song != viewModel.queuedSongs[viewModel.songIndex]
            }
        }
        viewModel.queuedSongs.add(song)
        val metadata = getMediaItemList(listOf(song)).first().mediaMetadata
        mediaController?.addMediaItem(MediaItem.Builder().setUri(song.uri).setMediaMetadata(metadata).build())
        viewModel.songIndex = 0
    }
    viewModel.showMoreSongOptions = false
}