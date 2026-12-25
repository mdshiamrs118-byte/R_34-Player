package com.example.rule34video

import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.rule34video.data.Account
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import com.example.rule34video.util.MemberParser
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
        "action" to if (add) "add_to_favourites" else "delete_from_favourites", video, "fav_type" to type
    )
    choose("Save and rate", listOf(
        "👍 Like" to { send(pageUrl, "Liked", "action" to "rate", video, "vote" to "5") },
        "👎 Dislike" to { send(pageUrl, "Disliked", "action" to "rate", video, "vote" to "0") },
        "Add to favourites" to { favourite(true, "0", "Added to favourites") },
        "Remove from favourites" to { favourite(false, "0", "Removed from favourites") },
        "Watch later" to { favourite(true, "1", "Added to Watch later") },
        "Remove from Watch later" to { favourite(false, "1", "Removed from Watch later") },
        "Add to a playlist…" to { playlistMenu(pageUrl, video) }
    ))
}

private fun AppCompatActivity.playlistMenu(pageUrl: String, video: Pair<String, String>) {
    lifecycleScope.launch {
        try {
            val lists = MemberParser.playlists(VideoRepository().html("${Http.SITE}my/playlists/"))
            if (lists.isEmpty()) toast("No playlists found. Check that you're logged in.")
            else choose("Add to playlist", lists.map { list ->
                list.title to {
                    val id = Regex("""/playlists/(\d+)""").find(list.url)?.groupValues?.get(1).orEmpty()
                    send(
                        pageUrl, "Added to ${list.title}", "action" to "add_to_favourites",
                        video, "fav_type" to "10", "playlist_id" to id
                    )
                }
            })
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            toast("Could not load playlists: ${e.message}")
        }
    }
}
