package com.example.rule34video

import android.widget.EditText
import android.widget.Toast
import org.json.JSONObject
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.rule34video.data.Account
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private fun AppCompatActivity.toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

private fun AppCompatActivity.choose(title: String, choices: List<Pair<String, () -> Unit>>) {
    AlertDialog.Builder(this)
        .setTitle(title)
        .setItems(choices.map { it.first }.toTypedArray()) { _, index -> choices[index].second() }
        .show()
}

private fun AppCompatActivity.send(url: String, done: String, vararg params: Pair<String, String>) {
    lifecycleScope.launch { toast(Account.send(url, *params) ?: done) }
}

fun AppCompatActivity.subscribeMenu(memberUrl: String) {
    val id = Regex("""/members/(\d+)""").find(memberUrl)?.groupValues?.get(1) ?: return
    choose("Subscription", listOf(
        "Subscribe" to { send(memberUrl, "Subscribed", "action" to "subscribe", "subscribe_user_id" to id) },
        "Unsubscribe" to { send(memberUrl, "Unsubscribed", "action" to "unsubscribe", "unsubscribe_user_id" to id) }
    ))
}

fun AppCompatActivity.videoMenu(pageUrl: String) {
    val id = Regex("""/videos?/(\d+)""").find(pageUrl)?.groupValues?.get(1) ?: return
    val video = "video_id" to id
    fun favourite(add: Boolean, type: String, done: String) = send(
        pageUrl, done,
        "action" to if (add) "add_to_favourites" else "delete_from_favourites", video,
        "album_id" to "", "fav_type" to type, "playlist_id" to "0"
    )
    choose("Save and rate", listOf(
        "👍 Like" to { send(pageUrl, "Liked", "action" to "rate", video, "vote" to "5") },
        "👎 Dislike" to { send(pageUrl, "Disliked", "action" to "rate", video, "vote" to "0") },
        "Add to favourites" to { favourite(true, "0", "Added to favourites") },
        "Remove from favourites" to { favourite(false, "0", "Removed from favourites") },
        "Watch later" to { favourite(true, "1", "Added to Watch later") },
        "Remove from Watch later" to { favourite(false, "1", "Removed from Watch later") },
        "Add to a playlist…" to { playlistMenu(pageUrl, video, true) },
        "Remove from a playlist…" to { playlistMenu(pageUrl, video, false) },
        "Write a comment…" to {
            ask("Comment") { text ->
                send(pageUrl, "Comment sent. It may wait for approval.", "comment" to text, "action" to "add_comment", video)
            }
        }
    ))
}

private fun AppCompatActivity.ask(title: String, onText: (String) -> Unit) {
    val input = EditText(this)
    AlertDialog.Builder(this)
        .setTitle(title)
        .setView(input)
        .setPositiveButton("OK") { _, _ ->
            val text = input.text.toString().trim()
            if (text.isNotEmpty()) onText(text)
        }
        .setNegativeButton("Cancel", null)
        .show()
}

private fun AppCompatActivity.inPlaylist(pageUrl: String, video: Pair<String, String>, id: String, add: Boolean) =
    send(
        pageUrl, if (add) "Added to the playlist" else "Removed from the playlist",
        "action" to if (add) "add_to_favourites" else "delete_from_favourites",
        video, "fav_type" to "10", "playlist_id" to id
    )

private fun AppCompatActivity.newPlaylist(pageUrl: String, video: Pair<String, String>) {
    ask("New private playlist") { title ->
        lifecycleScope.launch {
            val result = Account.request(
                "${Http.SITE}create-playlist/", "action" to "add_new_complete",
                "title" to title, "description" to "", "is_private" to "1"
            )
            val id = Regex("""data-playlist-id=\\?"(\d+)""").find(result.body)?.groupValues?.get(1)
            if (result.error != null || id == null) toast(result.error ?: "Could not create the playlist")
            else inPlaylist(pageUrl, video, id, true)
        }
    }
}

private fun AppCompatActivity.playlistMenu(pageUrl: String, video: Pair<String, String>, add: Boolean) {
    lifecycleScope.launch {
        try {
            val json = VideoRepository().html("${Http.SITE}my_playlists.php?video_id=${video.second}")
            val lists = JSONObject(json).getJSONArray("playlists")
            val choices = (0 until lists.length()).map { index ->
                val list = lists.getJSONObject(index)
                val id = list.optString("playlist_id").ifEmpty { list.optString("id") }
                val title = list.optString("title").ifEmpty { list.optString("name", "Playlist $id") }
                title to { inPlaylist(pageUrl, video, id, add) }
            }
            val create: Pair<String, () -> Unit> = "➕ New playlist" to { newPlaylist(pageUrl, video) }
            when {
                add -> choose("Add to playlist", listOf(create) + choices)
                choices.isEmpty() -> toast("No playlists found")
                else -> choose("Remove from playlist", choices)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast("Could not load playlists. Are you logged in?")
        }
    }
}
