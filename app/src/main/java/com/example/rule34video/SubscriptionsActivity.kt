package com.example.rule34video

import android.app.AlertDialog
import android.graphics.Color
import android.view.Gravity
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.Toast
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.rule34video.data.Account
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jsoup.Jsoup

class Person(val name: String, val url: String, val avatar: String)

/** Everyone you're subscribed to, from all pages of the site's list. */
suspend fun fetchMembers(): List<Person> {
    val people = LinkedHashMap<String, Person>()
    var page = 1
    var pageName: String? = null
    do {
        val more = if (page > 1) "&$pageName=$page" else ""
        val html = VideoRepository().html("${Http.SITE}my/subscriptions/?view=members$more")
        if (page == 1) pageName = Regex("""(from[a-z_]*)[:=]0?2\b""").find(html)?.groupValues?.get(1)
        val fresh = Jsoup.parse(html, Http.SITE)
            .select("#list_members_subscriptions_my_subscriptions_items .item.ma-subrow")
            .toList().map {
                Person(it.attr("data-title"), it.selectFirst("a.ma-row__t")?.absUrl("href").orEmpty(),
                    it.selectFirst("img")?.absUrl("src").orEmpty())
            }.filter { it.url !in people }
        fresh.forEach { people[it.url] = it }
        page++
    } while (fresh.isNotEmpty() && pageName != null && page <= 50)
    return people.values.toList()
}

/** New videos and subscribed members, as two tabs of one page. */
class SubscriptionsActivity : FavouritesActivity() {
    override val paths: List<Pair<String, String>> get() = listOf("New videos" to "my/subscriptions/")
    override fun paged(target: String) = true

    private val people = LinkedHashMap<String, Person>()
    private var state = "LOADING..."
    private var job: Job? = null

    override fun extraTabs(row: LinearLayout) {
        val label = if (state.isEmpty()) "Members (${people.size})" else "Members"
        val tab = button(label, if (other) RED else Color.WHITE, 9.5f, 8f, 2.5f, if (other) 1.5f else 2.5f) {
            other = true
            draw()
        }
        row.addView(tab, LinearLayout.LayoutParams(0, dp(33), 1f))
    }

    override fun load() {
        super.load()
        job?.cancel()
        people.clear()
        state = "LOADING..."
        job = lifecycleScope.launch {
            try {
                fetchMembers().forEach { people[it.url] = it }
                MenuData.members = people.size
                state = ""
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                state = "LOAD FAILED: ${e.message}"
            }
            draw()
        }
    }

    override fun drawOther(list: LinearLayout, query: String) {
        val shown = people.values.filter { it.name.contains(query, true) }
        if (shown.isEmpty()) {
            val empty = plain(state.ifEmpty { "NO SUBSCRIPTIONS" }, 12f).apply {
                gravity = Gravity.CENTER
                background = hard(Color.WHITE, 10f, 3f, 4f)
                setPadding(dp(16), dp(16), dp(20), dp(20))
            }
            list.addView(empty, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        }
        for (person in shown) {
            val card = LinearLayout(this).apply {
                gravity = Gravity.CENTER_VERTICAL
                background = hard(Color.WHITE, 10f, 3f, 4f)
                setPadding(dp(10), dp(10), dp(14), dp(14))
                setOnClickListener { MemberActivity.open(this@SubscriptionsActivity, person.url) }
                sink()
            }
            list.addView(card, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
            val face = ImageView(this)
            card.addView(face, LinearLayout.LayoutParams(dp(48), dp(48)).apply { marginEnd = dp(10) })
            val picture = if (person.avatar.isEmpty()) null else GlideUrl(person.avatar,
                LazyHeaders.Builder().addHeader("Referer", Http.SITE).build())
            Glide.with(this).load(picture).placeholder(R.drawable.logo).error(R.drawable.logo)
                .circleCrop().into(face)
            card.addView(plain(person.name, 12.5f), LinearLayout.LayoutParams(0, -2, 1f))
            val stop = button("Unsubscribe", RED, 10f, 6f, 2f, 2f) { confirm(person) }
            stop.setPadding(dp(10), 0, dp(12), dp(2))
            card.addView(stop, LinearLayout.LayoutParams(-2, dp(29)))
        }
    }

    private fun confirm(person: Person) {
        val id = Regex("""/members/(\d+)""").find(person.url)?.groupValues?.get(1) ?: return
        AlertDialog.Builder(this)
            .setTitle("Unsubscribe from ${person.name}?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Unsubscribe") { _, _ ->
                lifecycleScope.launch {
                    val error = Account.send(person.url, "action" to "unsubscribe", "unsubscribe_user_id" to id)
                    if (error == null) {
                        people.remove(person.url)
                        draw()
                    }
                    Toast.makeText(this@SubscriptionsActivity, error ?: "Unsubscribed", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }
}
