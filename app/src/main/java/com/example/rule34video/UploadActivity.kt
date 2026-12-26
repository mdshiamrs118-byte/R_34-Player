package com.example.rule34video

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.webkit.*
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.rule34video.data.Http
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/** Native controls that fill in and press the website's own upload page, hidden underneath. */
class UploadActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var panel: ScrollView
    private lateinit var column: LinearLayout
    private var pending = emptyList<Uri>()
    private var target = ""
    private var manual: ValueCallback<Array<Uri>>? = null

    private val videos = registerForActivityResult(GetMultipleContents()) { list ->
        if (list.isEmpty()) return@registerForActivityResult
        if (target == "#rdm_upv_more" || list.size == 1) give(list)
        else {
            give(list.take(1))
            web.postDelayed({ target = "#rdm_upv_more"; give(list.drop(1)) }, 2000)
        }
    }
    private val image = registerForActivityResult(GetContent()) { if (it != null) give(listOf(it)) }
    private val other = registerForActivityResult(GetContent()) {
        manual?.onReceiveValue(if (it == null) null else arrayOf(it)); manual = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(this).apply { fitsSystemWindows = true }
        web = WebView(this)
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 96) }
        panel = ScrollView(this).apply { setBackgroundColor(Color.rgb(16, 16, 18)); addView(column) }
        val toggle = Button(this).apply { text = "Show website / app" }
        toggle.setOnClickListener { panel.visibility = if (panel.visibility == View.VISIBLE) View.GONE else View.VISIBLE }
        val screen = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(web); root.addView(panel)
        screen.addView(toggle)
        screen.addView(root, LinearLayout.LayoutParams(-1, 0, 1f))
        screen.fitsSystemWindows = true
        setContentView(screen)

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.userAgentString = Http.USER_AGENT
        web.keepScreenOn = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                request.isForMainFrame && request.url.host?.endsWith("rule34video.com") != true
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                if (pending.isNotEmpty()) { callback.onReceiveValue(pending.toTypedArray()); pending = emptyList() }
                else { manual = callback; other.launch("*/*") }
                return true
            }
        }
        web.loadUrl("${Http.SITE}upload-video/")

        button("Choose video") { target = "#file_wrap"; videos.launch("video/*") }
        button("Start upload") { js("document.querySelector('[data-rdm-upload-start]').click()") }
        val status = label("Loading the website…")
        field("Title", "#edit_video_title")
        field("Description (optional)", "#edit_video_description")
        picker("Artist", "#edit_video_models")
        picker("Categories", "#edit_video_categories")
        picker("Tags (at least 5)", "#edit_video_tags")
        button("Add another version") { target = "#rdm_upv_more"; videos.launch("video/*") }
        button("Upload a thumbnail") { target = "#edit_video_screenshot"; image.launch("image/jpeg") }
        button("I have read the upload rules and this video follows them") {
            js("document.querySelector('#rdm_upload_agree').click()")
        }
        button("Submit for review") {
            js("(function(){var b=document.querySelector('#video_info_form input[type=submit]');if(b.disabled)return 'Not ready: finish the upload and accept the rules';b.click();return 'Submitted to the page'})()") {
                Toast.makeText(this, it, Toast.LENGTH_LONG).show()
            }
        }
        // Mirrors whatever the website is showing: progress, errors and the agreement state
        lifecycleScope.launch {
            while (isActive) {
                delay(1000)
                js("(function(){var f=document.querySelector('[data-rdm-upload-file]');if(!f)return 'Upload form not found. Tap Show website and check you are logged in.';var a=document.querySelector('#rdm_upload_agree');return (a&&a.checked?'✓ Rules accepted\\n':'')+f.parentElement.innerText.slice(0,500)})()") {
                    status.text = it
                }
            }
        }
    }

    /** A page only opens its file picker after a real touch, so put a button under one. */
    private fun give(files: List<Uri>) {
        pending = files
        js("(function(){var b=document.createElement('div');b.style.cssText='position:fixed;left:0;top:0;width:100vw;height:100vh;z-index:2147483647';b.onclick=function(e){e.stopPropagation();b.remove();document.querySelector('$target').click()};document.body.appendChild(b)})()") {
            web.postDelayed({
                val time = SystemClock.uptimeMillis()
                for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
                    val event = MotionEvent.obtain(time, time + if (action == MotionEvent.ACTION_UP) 50 else 0, action, 30f, 30f, 0)
                    web.dispatchTouchEvent(event)
                    event.recycle()
                }
            }, 400)
        }
    }

    private fun js(code: String, result: (String) -> Unit = {}) =
        web.evaluateJavascript(code) { result(JSONTokener(it).nextValue().toString()) }

    private fun field(name: String, selector: String) {
        val input = EditText(this).apply { hint = name; column.addView(this) }
        input.addTextChangedListener(object : android.text.TextWatcher {
            override fun afterTextChanged(s: android.text.Editable) {
                js("(function(){var e=document.querySelector('$selector');if(!e)return;e.value=${JSONObject.quote(s.toString())};e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))})()")
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
    }

    /** Types into the website's own search box and offers its results here. */
    private fun picker(name: String, selector: String) {
        label(name)
        val input = EditText(this).apply { hint = "Type at least 2 letters"; column.addView(this) }
        val chosen = label("None")
        fun refresh() = js("jQuery('$selector').find('option:selected').map(function(){return jQuery(this).text()}).get().join(', ')") {
            chosen.text = it.ifEmpty { "None" }
        }
        button("Search $name") {
            val q = JSONObject.quote(input.text.toString().trim())
            js("(function(){var s=jQuery('$selector');s.select2('open');var d=s.data('select2');var f=d.selection.\$search||d.dropdown.\$search;f.val($q).trigger('input').trigger('keyup')})()")
            web.postDelayed({
                js("JSON.stringify(jQuery('.select2-results__option[aria-selected]').map(function(){return this.textContent}).get())") { json ->
                    val found = runCatching { JSONArray(json) }.getOrDefault(JSONArray())
                    val names = Array(found.length()) { found.getString(it) }
                    if (names.isEmpty()) Toast.makeText(this, "No results yet, try again", Toast.LENGTH_SHORT).show()
                    else AlertDialog.Builder(this).setTitle(name).setItems(names) { _, i ->
                        js("jQuery('.select2-results__option[aria-selected]').eq($i).trigger('mouseup')") {
                            input.setText(""); refresh()
                        }
                    }.show()
                }
            }, 2000)
        }
        button("Remove last from $name") {
            js("(function(){var s=jQuery('$selector');s.find('option:selected').last().prop('selected',false);s.trigger('change')})()") { refresh() }
        }
    }

    private fun label(value: String) = TextView(this).apply {
        text = value; setTextColor(Color.WHITE); setPadding(0, 24, 0, 8); column.addView(this)
    }
    private fun button(value: String, click: () -> Unit) =
        Button(this).apply { text = value; setOnClickListener { click() }; column.addView(this) }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
