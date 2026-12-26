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
    private lateinit var fileName: TextView
    private lateinit var fileState: TextView
    private lateinit var bar: ProgressBar
    private var submitted = false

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
        web.loadUrl("${Http.SITE}upload-video/")

        column.label("Upload video", 20f, bold = true)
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
        input("Title", "#edit_video_title", "", 85)
        input("Description · optional", "#edit_video_description", "What is it, who made it, links to the artist", 2000)
        picker("Artist", "#edit_video_models", "Type an artist")
        details.label("Artist not listed? Name them in the description.", 13f, MUTED)
        picker("Categories · optional · pick all that fit", "#edit_video_categories", "Type a category")
        picker("Tags · at least 5", "#edit_video_tags", "Add a tag")
        details.label("More versions", 17f, bold = true)
        details.label("Another outfit, nude or censored, other sound? Add the other files here: each becomes its own video with the details above and goes through review.", 13f, MUTED)
        details.pill("Add another version") { target = "#rdm_upv_more"; videos.launch("video/*") }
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
        val buttons = details.box(row = true)
        buttons.pill("Cancel", CHIP, 1f) { finish() }
        buttons.pill("Submit for review", RED, 1f) {
            sync()
            js("(function(){var b=document.querySelector('#video_info_form input[type=submit]');if(b.disabled)return 'Not ready: wait for the upload and accept the rules';b.click();return ''})()") {
                if (it.isEmpty()) submitted = true else Toast.makeText(this, it, Toast.LENGTH_LONG).show()
            }
        }
        column.pill("ⓘ  Upload rules", CARD) {
            js("(function(){var t=document.body.innerText,i=t.lastIndexOf('Upload rules');return t.slice(i,i+1400)})()") {
                AlertDialog.Builder(this).setMessage(it).setPositiveButton("OK", null).show()
            }
        }.layoutParams = LinearLayout.LayoutParams(-1, -2)
        val status = column.label("", 12f, MUTED)
        column.label("Show website", 12f, MUTED).setOnClickListener { panel.visibility = View.GONE }
        step(1)

        lifecycleScope.launch {
            while (isActive) {
                delay(1000)
                sync()
                js("(function(){var f=document.querySelector('[data-rdm-upload-file]');if(!f)return 'Upload form not found. Are you logged in?';return f.parentElement.innerText.slice(0,500)})()") { page ->
                    val percent = Regex("""(\d{1,3})%""").find(page)?.groupValues?.get(1)?.toInt()
                    if (percent != null) { bar.progress = percent; fileState.text = "$percent%" }
                    status.text = if (submitted || "not found" in page) page else ""
                    if (submitted) js("String(document.querySelector('#video_info_form').offsetParent===null)") {
                        if (it == "true") step(3)
                    }
                }
            }
        }
    }

    private fun step(n: Int) {
        steps.removeAllViews()
        listOf("File", "Details", "Done").forEachIndexed { i, name ->
            steps.pill("${if (i + 1 < n) "✓" else (i + 1).toString()}  $name", if (i + 1 == n) ON else CHIP, 1f) {}
        }
        filePage.visibility = if (n == 1) View.VISIBLE else View.GONE
        details.visibility = if (n == 2) View.VISIBLE else View.GONE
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
        /* Waits for the answer, which arrives after the page's own request finishes. */
        fun poll(typed: String, tries: Int) {
            if (box.text.toString() != typed) return
            js("JSON.stringify(window.__sug&&window.__sug['$selector']||null)") { json ->
                val answer = runCatching { JSONObject(json) }.getOrNull()
                if (box.text.toString() != typed) return@js
                if (answer == null || answer.optString("q") != typed) {
                    if (tries < 20) box.postDelayed({ poll(typed, tries + 1) }, 400)
                    else { results.removeAllViews(); results.label("No answer from the website", 12f, MUTED) }
                    return@js
                }
                results.removeAllViews()
                val found = answer.optJSONArray("list") ?: JSONArray()
                for (i in 0 until minOf(found.length(), 8)) {
                    val item = found.getJSONObject(i)
                    results.pill(item.optString("text"), FIELD) { add(item.optString("id"), item.optString("text")) }
                }
                if (found.length() == 0) results.label(answer.optString("error").ifEmpty { "No matches" }, 12f, MUTED)
            }
        }
        val search = Runnable {
            val typed = box.text.toString()
            results.removeAllViews()
            results.label("Searching…", 12f, MUTED)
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
