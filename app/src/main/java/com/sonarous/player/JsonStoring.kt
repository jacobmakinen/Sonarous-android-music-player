package com.sonarous.player

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.sonarous.player.screens.changeBrightness
import com.sonarous.player.ui.theme.LcdBlueWhite
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class SettingsData(
    val backgroundColor: Int = Color.Black.toArgb(),
    val textColor: Int = Color.White.toArgb(),
    val iconColor: Int = Color.White.toArgb(),
    val visualizerLevelColor: Int = Color.White.toArgb(),
    val visualizerTextColor: Int = LcdBlueWhite.toArgb(),
    val sliderThumbColor: Int = Color.White.toArgb(),
    val sliderTrackColor: Int = changeBrightness(Color.White.toArgb(), 0.8f).toArgb(),
    val customColors: Map<String, Int>,
    val showVisualizer: Boolean = true,
    val showLargeVisualizer: Boolean = true
)

class SettingsManager(context: Context) {
    private val settingsFilePath = File(context.filesDir, "app_settings.json")
    private val json = Json { prettyPrint = true }
    fun saveSettings(settingsData: SettingsData) {
        settingsFilePath.writeText(json.encodeToString(settingsData))
    }

    fun loadSettings(): SettingsData {
        val isFileCreated = settingsFilePath.createNewFile()
        if (isFileCreated) {
            // Fills with default data if json does not exist
            val settingsData = SettingsData(
                customColors = mapOf()
            )
            saveSettings(settingsData)
        }
        return json.decodeFromString<SettingsData>(settingsFilePath.readText())
    }
}

class PlaylistManager(context: Context) {
    private val playlistsFilePath = File(context.filesDir, "playlists.json")
    private val json = Json { prettyPrint = true }
    /** songs array should contain the following ["song-album-artist", ...] to identify each song*/
    fun savePlaylist(playlistName: String, songs: List<String>) {
        val playlists = getPlaylists().toMutableMap()
        playlists[playlistName] = songs
        playlistsFilePath.writeText(json.encodeToString(playlists))
    }

    fun deletePlaylist(playlistName: String) {
        val playlists = getPlaylists().toMutableMap()
        playlists.remove(playlistName)
        playlistsFilePath.writeText(json.encodeToString(playlists))
    }

    /** Song should be "song-album-artist" to identify it */
    fun addSongToPlaylist(playlistName: String, song: String) {
        val playlists = getPlaylists().toMutableMap()
        val playlist = playlists[playlistName]!!.toMutableList()
        playlist.add(song)
        playlists[playlistName] = playlist
        playlistsFilePath.writeText(json.encodeToString(playlists))
    }

    /** names should be "song-album-artist" to identify them */
    fun updateSongName(playlistName: String, oldName: String, newName: String) {
        val playlists = getPlaylists().toMutableMap()
        val playlist = playlists[playlistName]!!.toMutableList()
        playlist.remove(oldName)
        playlist.add(newName)
        playlists[playlistName] = playlist
        playlistsFilePath.writeText(json.encodeToString(playlists))
    }

    fun getPlaylists(): Map<String, List<String>> {
        val newFile = playlistsFilePath.createNewFile()
        if (newFile) {
            playlistsFilePath.writeText(json.encodeToString(emptyMap<String, List<String>>()))
        }
        return json.decodeFromString<Map<String, List<String>>>(playlistsFilePath.readText())
    }

    /** song should be "song-album-artist" to identify them */
    fun removeSongFromPlaylist(song: String, playlistName: String) {
        val playlists = getPlaylists().toMutableMap()
        val playlist = playlists[playlistName]!!.toMutableList()
        playlist.remove(song)
        playlists[playlistName] = playlist
        playlistsFilePath.writeText(json.encodeToString(playlists))
    }
}