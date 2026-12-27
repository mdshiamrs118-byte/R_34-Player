package com.example.rule34video

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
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
    private val texts = mutableMapOf<String, EditText>()
    private lateinit var steps: LinearLayout
    private lateinit var filePage: LinearLayout
    private lateinit var details: LinearLayout
    private lateinit var donePage: LinearLayout
    private lateinit var doneBar: ProgressBar
    private lateinit var doneTitle: TextView
    private lateinit var doneInfo: TextView
    private lateinit var fileName: TextView
    private lateinit var fileState: TextView
    private lateinit var bar: ProgressBar
    private var submitted = false
    private var editId: String? = null
    private val refreshers = mutableListOf<() -> Unit>()

    private val videos = registerForActivityResult(GetMultipleContents()) { list ->
        if (list.isEmpty()) return@registerForActivityResult
        if (target == "#file_wrap") {
            fileName.text = contentResolver.query(list[0], arrayOf("_display_name"), null, null, null)
                ?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Video"
            step(2)
            web.postDelayed({ js("(function(){var f=document.querySelector('[data-rdm-upload-file]');var b=f.querySelector('[data-rdm-upload-start]');if(b&&b.offsetParent&&!/%/.test(f.parentElement.innerText))b.click()})()") }, 3000)
        }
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
        editId = intent.getStringExtra("edit")
        val root = FrameLayout(this).apply { fitsSystemWindows = true }
        web = WebView(this)
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(8), dp(8), dp(32)) }
        panel = ScrollView(this).apply { setBackgroundColor(BG); addView(column) }
        root.addView(web); root.addView(panel)
        setContentView(root)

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
        web.loadUrl(Http.SITE + (editId?.let { "edit-video/$it/" } ?: "upload-video/"))

        column.label(if (editId == null) "Upload video" else "Edit video", 20f, bold = true)
        steps = column.box(row = true)
        filePage = column.box(top = 0)
        details = column.box(top = 0)

        filePage.box(CARD).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            label("⬆", 34f, MUTED)
            label("Drop a video here", 16f, bold = true)
            label("MP4, MOV, WEBM or MKV · at least 720p", 13f, MUTED)
            pill("Choose a file", RED) { target = "#file_wrap"; videos.launch("video/*") }
        }

        details.box(CARD).apply {
            fileName = label("", 15f, bold = true)
            fileState = label("Starting…", 12f, MUTED)
            bar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)
            addView(bar, LinearLayout.LayoutParams(-1, -2))
        }
        details.label("You can fill in the details while the file uploads. A dropped connection is retried automatically.", 13f, MUTED)
        val uploadOnly = (0 until details.childCount).map { details.getChildAt(it) }.toMutableList()
        val preview = details.box(top = 0)
        input("Title", "#edit_video_title", "", 85)
        input("Description · optional", "#edit_video_description", "What is it, who made it, links to the artist", 2000)
        picker("Artist", "#edit_video_models", "Type an artist")
        details.label("Artist not listed? Name them in the description.", 13f, MUTED)
        picker("Categories · optional · pick all that fit", "#edit_video_categories", "Type a category")
        picker("Tags · at least 5", "#edit_video_tags", "Add a tag")
        val first = details.childCount
        details.label("More versions", 17f, bold = true)
        details.label("Another outfit, nude or censored, other sound? Add the other files here: each becomes its own video with the details above and goes through review.", 13f, MUTED)
        details.pill("Add another version") { target = "#rdm_upv_more"; videos.launch("video/*") }
        for (i in first until details.childCount) uploadOnly.add(details.getChildAt(i))
        details.label("Thumbnail", 14f, bold = true)
        details.box(CARD).apply {
            label("Chosen automatically", bold = true)
            label("You can pick another frame or upload your own once processing is done.", 12f, MUTED)
            pill("Upload a picture") { target = "#edit_video_screenshot"; image.launch("image/jpeg") }
        }
        val agree = CheckBox(this).apply {
            text = "I have read the upload rules and this video follows them."; setTextColor(Color.WHITE)
        }
        agree.setOnClickListener { js("(function(){var a=document.querySelector('#rdm_upload_agree');if(a.checked!==${agree.isChecked})a.click()})()") }
        details.addView(agree)
        uploadOnly.add(agree)
        val frames = details.box(top = 0)
        val buttons = details.box(row = true)
        buttons.pill(if (editId == null) "Cancel" else "Back", CHIP, 1f) { finish() }
        buttons.pill(if (editId == null) "Submit for review" else "Save changes", RED, 1f) {
            sync()
            js("(function(){var b=document.querySelector('#video_info_form input[type=submit]');if(b.disabled)return 'Not ready yet';b.click();return ''})()") {
                if (it.isEmpty()) { submitted = true; if (editId != null) saved() else { doneTitle.text = "Uploading…"; doneInfo.text = ""; doneBar.progress = bar.progress; step(3) } } else Toast.makeText(this, it, Toast.LENGTH_LONG).show()
            }
        }
        column.pill("ⓘ  Upload rules", CARD) {
            js("(function(){var l=document.querySelectorAll('[data-rdm-rules] li');if(l.length)return Array.from(l).map(function(x){return '• '+x.textContent}).join('\\n');var t=document.body.innerText,i=t.lastIndexOf('Upload rules');return t.slice(i,i+1400)})()") {
                AlertDialog.Builder(this).setMessage(it).setPositiveButton("OK", null).show()
            }
        }.layoutParams = LinearLayout.LayoutParams(-1, -2)
        val status = column.label("", 12f, MUTED)
        donePage = column.box(top = 0)
        donePage.box(CARD).apply {
            doneTitle = label("Uploading…", 17f, bold = true)
            doneBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal)
            addView(doneBar, LinearLayout.LayoutParams(-1, -2))
            doneInfo = label("", 13f, MUTED)
        }
        donePage.pill("Close") { finish() }
        // Right below the step tabs
        column.removeView(donePage)
        column.addView(donePage, column.indexOfChild(steps) + 1)
        column.label("Show website", 12f, MUTED).setOnClickListener { panel.visibility = View.GONE }
        step(if (editId == null) 1 else 2)
        if (editId != null) {
            steps.visibility = View.GONE
            uploadOnly.forEach { it.visibility = View.GONE }
            status.text = "Loading the video…"
            loadEdit(preview, frames, status)
        } else lifecycleScope.launch {
            while (isActive) {
                delay(1000)
                sync()
                js("(function(){var f=document.querySelector('[data-rdm-upload-file]');if(!f)return 'Upload form not found. Are you logged in?';return f.parentElement.innerText.slice(0,500)})()") { page ->
                    val percent = Regex("""(\d{1,3})%""").find(page)?.groupValues?.get(1)?.toInt()
                    if (percent != null) { bar.progress = percent; fileState.text = "$percent%" }
                    status.text = if (!submitted && "not found" in page) page else ""
                    if (submitted) {
                        if (percent != null) doneBar.progress = percent
                        doneInfo.text = page
                        js("(function(){var e=Array.from(document.querySelectorAll('.generic-error,.field-error')).filter(function(x){return x.offsetParent}).map(function(x){return x.innerText.trim()}).filter(Boolean).join(', ');if(e)return e;var f=document.querySelector('#video_info_form');return !f||f.offsetParent===null?'OK':''})()") {
                            if (it == "OK") {
                                doneTitle.text = "Sent for review"
                                doneBar.progress = 100
                            } else if (it.isNotEmpty() && it != "null") {
                                // The website refused it, so go back to fix the details
                                submitted = false
                                step(2)
                                Toast.makeText(this@UploadActivity, it, Toast.LENGTH_LONG).show()
                            }
                        }
                    }
                }
            }
        }
    }

    /** Copies what the site's edit page holds into the app, once the page is ready. */
    private fun loadEdit(preview: LinearLayout, frames: LinearLayout, status: TextView) {
        js("""(function(){
            var t=document.querySelector('#edit_video_title');
            if(!t||!window.jQuery||!jQuery('#edit_video_tags').data('select2'))return '';
            var s=Array.from(document.scripts).map(function(x){return x.text}).join(' ');
            var m=s.match(/"video_url":"([^"]+)"/), i=document.querySelector('.ma-up__info');
            return JSON.stringify({title:t.value,description:document.querySelector('#edit_video_description').value,
                video:m?m[1].split('\\/').join('/'):'',info:i?i.textContent:'',
                frames:Array.from(document.querySelectorAll('#tab_screenshots label')).map(function(l){return {src:l.querySelector('img').src,on:l.querySelector('input').checked}})});
        })()""") { json ->
            val data = runCatching { JSONObject(json) }.getOrNull()
            if (data == null) {
                status.text = "Waiting for the edit page. If this stays, tap Show website."
                web.postDelayed({ loadEdit(preview, frames, status) }, 1000)
                return@js
            }
            status.text = ""
            texts["#edit_video_title"]?.setText(data.getString("title"))
            texts["#edit_video_description"]?.setText(data.getString("description"))
            refreshers.forEach { it() }
            val address = data.getString("video")
            if (address.isNotEmpty()) {
                val player = VideoView(this)
                preview.addView(player, LinearLayout.LayoutParams(-1, dp(220)))
                player.setVideoURI(Uri.parse(address), mapOf("Referer" to Http.SITE, "User-Agent" to Http.USER_AGENT,
                    "Cookie" to CookieManager.getInstance().getCookie(Http.SITE).orEmpty()))
                player.setMediaController(MediaController(this).apply { setAnchorView(player) })
                player.setOnPreparedListener { player.seekTo(1) }
                preview.pill("▶  Play / pause") { if (player.isPlaying) player.pause() else player.start() }
            }
            preview.label(data.getString("info"), 12f, MUTED)
            val shots = data.getJSONArray("frames")
            if (shots.length() > 0) frames.label("Video Images", 16f, bold = true)
            val tiles = mutableListOf<ImageView>()
            var row = frames
            for (i in 0 until shots.length()) {
                if (i % 4 == 0) row = frames.box(row = true, top = 0)
                val tile = ImageView(this).apply {
                    scaleType = ImageView.ScaleType.CENTER_CROP; setPadding(dp(2), dp(2), dp(2), dp(2))
                    if (shots.getJSONObject(i).getBoolean("on")) setBackgroundColor(ON)
                }
                tiles.add(tile)
                row.addView(tile, LinearLayout.LayoutParams(0, dp(52), 1f))
                com.bumptech.glide.Glide.with(this).load(shots.getJSONObject(i).getString("src")).into(tile)
                tile.setOnClickListener {
                    js("document.querySelectorAll('#tab_screenshots label')[$i].click()")
                    tiles.forEach { it.setBackgroundColor(0) }
                    tile.setBackgroundColor(ON)
                }
            }
            for (i in shots.length() until (shots.length() + 3) / 4 * 4) row.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))
        }
    }

    /** Reports what the website answered after Save changes. */
    private fun saved() {
        web.postDelayed({
            js("Array.from(document.querySelectorAll('.generic-error,.field-error')).map(function(e){return e.innerText.trim()}).filter(Boolean).join(', ')") {
                val text = if (it.isEmpty() || it == "null") "Changes sent" else it
                Toast.makeText(this, text, Toast.LENGTH_LONG).show()
            }
        }, 3000)
    }

    private fun step(n: Int) {
        steps.removeAllViews()
        listOf("File", "Details", "Done").forEachIndexed { i, name ->
            steps.pill("${if (i + 1 < n) "✓" else (i + 1).toString()}  $name", if (i + 1 == n) ON else CHIP, 1f) {}
        }
        filePage.visibility = if (n == 1) View.VISIBLE else View.GONE
        details.visibility = if (n == 2) View.VISIBLE else View.GONE
        donePage.visibility = if (n == 3) View.VISIBLE else View.GONE
    }

    /** Copies the typed text to the page again, in case the page wasn't ready or replaced it. */
    private fun sync() = texts.forEach { (selector, box) ->
        val value = box.text.toString()
        if (value.isNotEmpty() || box.tag == true) js("(function(){var e=document.querySelector('$selector'),v=${JSONObject.quote(value)};if(!e||e.value===v)return;e.value=v;e.dispatchEvent(new Event('input',{bubbles:true}));e.dispatchEvent(new Event('change',{bubbles:true}))})()")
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

    private fun watch(box: EditText, changed: () -> Unit) = box.addTextChangedListener(object : android.text.TextWatcher {
        override fun afterTextChanged(s: android.text.Editable) = changed()
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
    })

    private fun input(name: String, selector: String, hint: String, max: Int) {
        details.label(name, bold = true)
        val box = details.field(hint)
        box.filters = arrayOf(android.text.InputFilter.LengthFilter(max))
        texts[selector] = box
        watch(box) { box.tag = true; sync() }
    }

    /** Types into the website's own search box and lists its results under the app's field. */
    private fun picker(name: String, selector: String, hint: String) {
        details.label(name, bold = true)
        val chosen = details.box(top = 0)
        val results = details.box(top = 0)
        val box = details.field(hint)
        fun refresh(): Unit = js("JSON.stringify(jQuery('$selector').find('option:selected').map(function(){return jQuery(this).text()}).get())") { json ->
            chosen.removeAllViews()
            val list = runCatching { JSONArray(json) }.getOrDefault(JSONArray())
            for (i in 0 until list.length()) chosen.pill("${list.getString(i)}  ✕") {
                js("(function(){var s=jQuery('$selector');s.find('option:selected').eq($i).prop('selected',false);s.trigger('change')})()") { refresh() }
            }
        }
        fun add(id: String, text: String) {
            js("(function(){var s=jQuery('$selector'),id=${JSONObject.quote(id)};var o=s.find('option').filter(function(){return this.value===id});if(o.length)o.prop('selected',true);else s.append(new Option(${JSONObject.quote(text)},id,true,true));s.trigger('change')})()") {
                box.setText(""); results.removeAllViews(); refresh()
            }
        }
        fun offerNew(typed: String) {
            val word = typed.trim()
            if (selector == "#edit_video_tags" && word.length >= 2) results.pill("＋ Add new tag \"$word\"", CHIP) { add(word, word) }
        }
        /* Waits for the answer, which arrives after the page's own request finishes. */
        fun poll(typed: String, tries: Int) {
            if (box.text.toString() != typed) return
            js("JSON.stringify(window.__sug&&window.__sug['$selector']||null)") { json ->
                val answer = runCatching { JSONObject(json) }.getOrNull()
                if (box.text.toString() != typed) return@js
                if (answer == null || answer.optString("q") != typed) {
                    if (tries < 20) box.postDelayed({ poll(typed, tries + 1) }, 400)
                    else { results.removeAllViews(); offerNew(typed); results.label("No answer from the website", 12f, MUTED) }
                    return@js
                }
                results.removeAllViews()
                val found = answer.optJSONArray("list") ?: JSONArray()
                for (i in 0 until minOf(found.length(), 8)) {
                    val item = found.getJSONObject(i)
                    results.pill(item.optString("text"), FIELD) { add(item.optString("id"), item.optString("text")) }
                }
                if ((0 until found.length()).none { found.getJSONObject(it).optString("text").equals(typed.trim(), true) }) offerNew(typed)
                if (found.length() == 0) results.label(answer.optString("error").ifEmpty { "No matches" }, 12f, MUTED)
            }
        }
        refreshers.add { refresh() }
        val search = Runnable {
            val typed = box.text.toString()
            results.removeAllViews()
            results.label("Searching…", 12f, MUTED)
            offerNew(typed)
            js("""(function(){
                var key='$selector', q=${JSONObject.quote(typed)};
                window.__sug=window.__sug||{};
                function done(items,error){
                    var out=[];
                    (function walk(a){(a||[]).forEach(function(x){
                        if(x.children)return walk(x.children);
                        var t=x.text||x.title||x.name;
                        if(t&&!x.loading&&!x.disabled)out.push({id:String(x.id!==undefined?x.id:t),text:String(t)});
                    })})(items);
                    window.__sug[key]={q:q,list:out,error:error||''};
                }
                function direct(){
                    var u=document.querySelector(key).getAttribute('data-ajax--url');
                    fetch(u+'?term='+encodeURIComponent(q)+'&q='+encodeURIComponent(q),{credentials:'same-origin',headers:{'X-Requested-With':'XMLHttpRequest'}})
                    .then(function(r){return r.text()})
                    .then(function(t){var j=JSON.parse(t);done(Array.isArray(j)?j:(j.results||j.items||[]))})
                    .catch(function(e){done([],'Search failed: '+e.message)});
                }
                try{
                    jQuery(key).data('select2').dataAdapter.query({term:q},function(d){
                        if(d&&d.results&&d.results.length)done(d.results);else direct();
                    });
                    setTimeout(function(){if(!window.__sug[key]||window.__sug[key].q!==q)direct()},3000);
                }catch(e){direct()}
            })()""")
            poll(typed, 0)
        }
        watch(box) {
            box.removeCallbacks(search)
            if (box.text.length >= 2) box.postDelayed(search, 500) else results.removeAllViews()
        }
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }
}
