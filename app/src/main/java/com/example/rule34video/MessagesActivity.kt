package com.example.rule34video

import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.rule34video.data.Account
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import kotlinx.coroutines.*
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/** The conversation list, or one chat when started with a "url". */
class MessagesActivity : ScaledActivity() {
    private var chat: String? = null
    private lateinit var top: LinearLayout
    private lateinit var list: LinearLayout
    private lateinit var scroll: ScrollView
    private lateinit var input: EditText
    private var rows = listOf<Element>()
    private var unreadOnly = false
    private var query = ""
    private var editing = ""
    private var shown = ""
    private var job: Job? = null
    private val block = "list_messages_my_conversation_messages"
    private val userId get() = chat.orEmpty().trimEnd('/').substringAfterLast('/')

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chat = intent.getStringExtra("url")
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; fitsSystemWindows = true; setBackgroundColor(BG)
            setPadding(dp(8), dp(8), dp(8), dp(8))
        }
        top = root.box(top = 0)
        scroll = ScrollView(this)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(list)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        if (chat == null) root.setPadding(0, 0, 0, 0)
        if (chat == null) listHeader() else chatScreen(root)
    }

    private fun listHeader() {
        top.removeAllViews()
        pageBanner(top, "Messages") { finish() }
        val body = top.box(top = 0)
        body.setPadding(dp(12), dp(12), dp(12), 0)
        val tabs = body.box(row = true, top = 0)
        val unread = rows.count { it.attr("data-unread") != "0" }
        fun tab(label: String, unreadTab: Boolean) {
            val on = unreadOnly == unreadTab
            val view = key(label, if (on) RED else CARD, 9.5f, 8f, 2.5f, if (on) 1.5f else 2.5f) {
                unreadOnly = unreadTab; listHeader(); drawList()
            }
            tabs.addView(view, LinearLayout.LayoutParams(0, dp(33), 1f).apply { marginEnd = dp(4) })
        }
        tab("All", false)
        tab("Unread ($unread)", true)
        val search = body.field("🔍  Search conversations")
        search.setText(query)
        search.background = hardShadow(CARD, 9f, 3f, 3f)
        search.setSingleLine()
        search.textSize = 11.5f
        search.setPadding(dp(12), 0, dp(12), dp(3))
        search.layoutParams = LinearLayout.LayoutParams(-1, dp(39)).apply { topMargin = dp(10) }
        search.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable) { query = s.toString(); drawList() }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }

    private fun chatScreen(root: LinearLayout) {
        val head = top.box(CARD, row = true)
        head.backButton { finish() }
        head.label(intent.getStringExtra("name").orEmpty() + "\nView profile", 15f, bold = true).apply {
            layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8) }
            setOnClickListener { WebActivity.open(this@MessagesActivity, "${Http.SITE}members/$userId/") }
        }
        val options = key("⋮", CARD, 15f, 6f, 2.5f, 2f) {
            AlertDialog.Builder(this).setItems(arrayOf("Ignore", "Delete history")) { _, which ->
                val action = if (which == 0) "ignore_conversation" else "delete_conversation"
                AlertDialog.Builder(this)
                    .setMessage(if (which == 0) "Ignore this user? You won't receive their messages." else "Delete all your messages with this user?")
                    .setNegativeButton("Cancel", null)
                    .setPositiveButton("Yes") { _, _ ->
                        lifecycleScope.launch {
                            val error = Account.send(chat!!, "function" to "get_block", "block_id" to block,
                                "action" to action, "${action}_user_id" to userId)
                            toast(error ?: "Done")
                            if (error == null) finish()
                        }
                    }.show()
            }.show()
        }
        head.addView(options, LinearLayout.LayoutParams(dp(32), dp(32)))
        head.background = hardShadow(CARD, 12f, 3f, 4f)
        head.gravity = Gravity.CENTER_VERTICAL
        head.setPadding(dp(10), dp(8), dp(14), dp(12))
        val bar = root.box(row = true)
        bar.gravity = Gravity.CENTER_VERTICAL
        input = bar.field("Write a message")
        input.layoutParams = LinearLayout.LayoutParams(0, dp(39), 1f)
        input.background = hardShadow(CARD, 9f, 3f, 3f)
        input.textSize = 12f
        input.setPadding(dp(12), 0, dp(12), dp(3))
        val go = key("➤", RED, 14f, 8f, 2.5f, 2.5f) { send() }
        bar.addView(go, LinearLayout.LayoutParams(dp(42), dp(39)).apply { marginStart = dp(6) })
    }

    /** The same bordered, press-down button as the other pages. */
    private fun key(label: String, color: Int, size: Float, radius: Float, border: Float, shadow: Float,
                    click: () -> Unit) = TextView(this).apply {
        text = label
        textSize = size
        setTextColor(android.graphics.Color.BLACK)
        typeface = android.graphics.Typeface.create("sans-serif-black", android.graphics.Typeface.NORMAL)
        includeFontPadding = false
        gravity = Gravity.CENTER
        background = hardShadow(color, radius, border, shadow)
        setPadding(0, 0, dp(2), dp(2))
        setOnClickListener { click() }
        sink()
    }

    private fun send() {
        val text = input.text.toString().trim()
        if (text.isEmpty()) return
        input.setText("")
        val id = editing
        editing = ""
        lifecycleScope.launch {
            val error = Account.send(chat!!, "action" to "send", "message" to text, "message_id" to id,
                "function" to "get_block", "block_id" to block, "reply_to_user_id" to userId)
            if (error != null) { toast(error); input.setText(text); editing = id }
            refresh()
        }
    }

    private fun toast(text: String) = Toast.makeText(this, text, Toast.LENGTH_LONG).show()

    override fun onResume() {
        super.onResume()
        job = lifecycleScope.launch {
            while (isActive) {
                refresh()
                delay(8000)
            }
        }
    }

    override fun onPause() { job?.cancel(); super.onPause() }

    private suspend fun refresh() {
        try {
            val doc = Jsoup.parse(VideoRepository().html(chat ?: "${Http.SITE}my/messages/"), Http.SITE)
            if (chat == null) {
                val unread = rows.count { it.attr("data-unread") != "0" }
                rows = doc.select("a[data-rdm-conv]").toList()
                if (rows.count { it.attr("data-unread") != "0" } != unread) listHeader()
                drawList()
            } else drawChat(doc.getElementById("${block}_items") ?: return)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (list.childCount == 0) list.label("Load failed: ${e.message}", 12f, MUTED)
        }
    }

    private fun drawList() {
        list.removeAllViews()
        for (row in rows) {
            val name = row.select(".ma-msg__n").text()
            if (!name.contains(query, true) || (unreadOnly && row.attr("data-unread") == "0")) continue
            val card = list.box(CARD, row = true, top = 12)
            card.background = hardShadow(CARD, 10f, 3f, 4f)
            card.setPadding(dp(10), dp(10), dp(14), dp(14))
            (card.layoutParams as LinearLayout.LayoutParams).apply { leftMargin = dp(12); rightMargin = dp(12) }
            card.sink()
            val avatar = ImageView(this)
            card.addView(avatar, LinearLayout.LayoutParams(dp(44), dp(44)))
            val source = row.selectFirst("img")?.absUrl("src").orEmpty()
            if (source.isNotEmpty()) Glide.with(this).load(source).circleCrop().into(avatar)
            card.label("$name\n${row.select(".ma-msg__s").text()}", 15f, bold = row.attr("data-unread") != "0").apply {
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = dp(8) }
            }
            card.label(row.select("time").text(), 12f, MUTED)
            card.setOnClickListener {
                startActivity(Intent(this, MessagesActivity::class.java)
                    .putExtra("url", row.absUrl("href")).putExtra("name", name))
            }
        }
        if (list.childCount == 0) list.label("No conversations", 12f, MUTED)
    }

    private fun drawChat(items: Element) {
        if (items.html() == shown) return
        shown = items.html()
        list.removeAllViews()
        for (item in items.children()) {
            if (item.hasClass("ma-day")) {
                list.label(item.text(), 12f, MUTED).gravity = Gravity.CENTER
                continue
            }
            val mine = item.hasClass("ma-bub--me")
            val text = item.select(".original-text").text().ifEmpty { item.ownText() }
            val bubble = TextView(this).apply {
                this.text = "$text\n${item.select("small").text()}" + if (mine) "  ✎" else ""
                textSize = 15f
                setTextColor(android.graphics.Color.BLACK)
                maxWidth = resources.displayMetrics.widthPixels * 3 / 4
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = GradientDrawable().apply { setColor(if (mine) ON else CARD); cornerRadius = dp(10).toFloat(); setStroke(dp(2), android.graphics.Color.BLACK) }
            }
            list.addView(bubble, LinearLayout.LayoutParams(-2, -2).apply {
                gravity = if (mine) Gravity.END else Gravity.START
                topMargin = dp(6)
            })
            if (mine) bubble.setOnClickListener {
                editing = item.attr("data-message-id")
                input.setText(text)
                input.requestFocus()
                toast("Editing: change the text and send")
            }
        }
        scroll.post { scroll.fullScroll(View.FOCUS_DOWN); if (editing.isNotEmpty()) input.requestFocus() }
    }
}
