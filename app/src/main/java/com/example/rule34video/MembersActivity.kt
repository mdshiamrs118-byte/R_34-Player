package com.example.rule34video

import android.content.Intent
import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.updatePadding
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ConcatAdapter
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.load.model.LazyHeaders
import com.example.rule34video.data.Account
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.jsoup.Jsoup

private class Subscription(val name: String, val url: String, val avatar: String)

/** The "New videos" and "Members" buttons shared by both subscription screens. */
fun AppCompatActivity.subscriptionTabs(parent: LinearLayout, onMembers: Boolean): TextView {
    val row = LinearLayout(this)
    val buttons = listOf("New videos", "Members").mapIndexed { index, label ->
        val button = layoutInflater.inflate(R.layout.tag_pill, row, false) as TextView
        button.text = label
        button.isSelected = (index == 1) == onMembers
        row.addView(button)
        button
    }
    buttons[if (onMembers) 0 else 1].setOnClickListener {
        if (onMembers) startActivity(Intent(this, SubscriptionsActivity::class.java))
        else startActivity(Intent(this, MembersActivity::class.java))
        finish()
    }
    parent.addView(row)
    return buttons[1]
}

class MembersActivity : ScaledActivity() {

    private val all = mutableListOf<Subscription>()
    private var shown = listOf<Subscription>()
    private var filter = ""
    private lateinit var membersTab: TextView
    private lateinit var status: TextView

    private val adapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
            val view = LayoutInflater.from(parent.context).inflate(R.layout.item_member, parent, false)
            return object : RecyclerView.ViewHolder(view) {}
        }

        override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
            val member = shown[position]
            val row = holder.itemView
            row.background = hardShadow(android.graphics.Color.WHITE, 10f, 3f, 4f)
            row.findViewById<TextView>(R.id.tvName).text = member.name
            val avatar = GlideUrl(member.avatar.ifEmpty { Http.SITE }, LazyHeaders.Builder().addHeader("Referer", Http.SITE).build())
            Glide.with(row).load(avatar).circleCrop().error(R.drawable.logo)
                .into(row.findViewById<ImageView>(R.id.ivAvatar))
            row.setOnClickListener { MemberActivity.open(this@MembersActivity, member.url) }
            row.findViewById<View>(R.id.btnUnsubscribe).setOnClickListener { confirm(member) }
        }

        override fun getItemCount() = shown.size
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_member)
        drawBehindNavigationBar()
        BottomBar(findViewById(R.id.bottomNav)) { tab ->
            startActivity(
                Intent(this, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_TAB, tab)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            )
        }

        val header = layoutInflater.inflate(R.layout.header_members, null) as LinearLayout
        header.layoutParams = RecyclerView.LayoutParams(-1, -2)
        membersTab = subscriptionTabs(header.findViewById(R.id.tabs), true)
        status = header.findViewById(R.id.tvStatus)
        header.findViewById<EditText>(R.id.searchInput).addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) {
                filter = s.toString().trim()
                refresh()
            }
        })
        val headerAdapter = object : RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
                object : RecyclerView.ViewHolder(header) {}
            override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) = Unit
            override fun getItemCount() = 1
            override fun getItemViewType(position: Int) = 1
        }

        val list = findViewById<RecyclerView>(R.id.recyclerView)
        list.layoutManager = LinearLayoutManager(this)
        list.adapter = ConcatAdapter(headerAdapter, adapter)
        val side = list.paddingLeft
        drawBehindStatusBar(list) { list.updatePadding(top = it + side) }
        load()
    }

    private fun load() {
        status.text = "Loading…"
        lifecycleScope.launch {
            try {
                var page = 1
                var pageName: String? = null
                while (page <= 50) {
                    val more = if (page > 1) "&$pageName=$page" else ""
                    val html = VideoRepository().html("${Http.SITE}my/subscriptions/?view=members$more")
                    if (page == 1) pageName = Regex("""(from[a-z_]*)[:=]0?2\b""").find(html)?.groupValues?.get(1)
                    val found = Jsoup.parse(html, Http.SITE)
                        .select("#list_members_subscriptions_my_subscriptions_items .item.ma-subrow")
                        .toList().map {
                            Subscription(
                                it.attr("data-title"),
                                it.selectFirst("a.ma-row__t")?.absUrl("href").orEmpty(),
                                it.selectFirst("img")?.absUrl("src").orEmpty()
                            )
                        }
                        .filter { new -> all.none { it.url == new.url } }
                    all.addAll(found)
                    refresh()
                    if (found.isEmpty() || pageName == null) break
                    page++
                }
                refresh()
                if (all.isEmpty()) status.text = "No subscriptions found. Are you logged in?"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status.text = "Load failed: ${e.message}"
            }
        }
    }

    private fun refresh() {
        shown = all.filter { it.name.contains(filter, ignoreCase = true) }
        adapter.notifyDataSetChanged()
        membersTab.text = "Members (${all.size})"
        status.text = ""
    }

    private fun confirm(member: Subscription) {
        val id = Regex("""/members/(\d+)""").find(member.url)?.groupValues?.get(1) ?: return
        AlertDialog.Builder(this)
            .setTitle("Unsubscribe from ${member.name}?")
            .setNegativeButton("Cancel", null)
            .setPositiveButton("Unsubscribe") { _, _ ->
                lifecycleScope.launch {
                    val error = Account.send(member.url, "action" to "unsubscribe", "unsubscribe_user_id" to id)
                    if (error == null) {
                        all.remove(member)
                        refresh()
                    }
                    Toast.makeText(this@MembersActivity, error ?: "Unsubscribed", Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }
}
