package com.example.rule34video

import android.content.Intent
import android.graphics.Color
import android.widget.LinearLayout

/** New videos from subscriptions, in the same layout as Favourites. */
class SubscriptionsActivity : FavouritesActivity() {
    override val paths: List<Pair<String, String>> get() = listOf("New videos" to "my/subscriptions/")

    override fun extraTabs(row: LinearLayout) {
        val members = button("Members", Color.WHITE, 9.5f, 8f, 2.5f, 2.5f) {
            startActivity(Intent(this, MembersActivity::class.java))
        }
        row.addView(members, LinearLayout.LayoutParams(0, dp(33), 1f))
    }
}
