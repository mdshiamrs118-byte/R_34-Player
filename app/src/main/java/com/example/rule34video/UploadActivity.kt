package com.example.rule34video

import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.text.InputFilter
import android.view.View
import android.widget.*
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.lifecycle.lifecycleScope
import com.example.rule34video.data.Http
import kotlinx.coroutines.*
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okio.BufferedSink
import okio.source
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.TimeUnit

class UploadActivity : AppCompatActivity() {
    private val url = "${Http.SITE}upload-video/"
    private val client = Http.client.newBuilder()
        .writeTimeout(5, TimeUnit.MINUTES).readTimeout(5, TimeUnit.MINUTES).build()
    private val videos = mutableListOf<Uri>()
    private var thumb: Uri? = null
    private var busy = false
    private lateinit var column: LinearLayout

    private val pickVideos = registerForActivityResult(GetMultipleContents()) { list ->
        if (list.isNotEmpty()) { videos.clear(); videos.addAll(list); videoLabel.text = list.joinToString("\n") { name(it) } }
    }
    private val pickThumb = registerForActivityResult(GetContent()) {
        thumb = it; thumbLabel.text = it?.let(::name) ?: "Chosen automatically"
    }
    private lateinit var videoLabel: TextView
    private lateinit var thumbLabel: TextView
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(32, 32, 32, 96) }
        setContentView(ScrollView(this).apply { fitsSystemWindows = true; addView(column) })

        label("Upload video\nMP4, MOV, WEBM or MKV · at least 720p")
        button("Choose video (select several for more versions)") { pickVideos.launch("video/*") }
        videoLabel = label("No file chosen")
        val title = input("Title", 85)
        val description = input("Description (optional)", 2000)
        val artists = picker("Artist", "models_json.php", 10, false)
        val categories = picker("Categories (optional)", "categories_json.php", 3, false)
        val tags = picker("Tags (at least 5)", "tags_json.php", 100, true)
        button("Upload a thumbnail (JPG, optional)") { pickThumb.launch("image/jpeg") }
        thumbLabel = label("Chosen automatically")
        button("Upload rules") {
            AlertDialog.Builder(this).setMessage(RULES).setPositiveButton("OK", null).show()
        }
        val agree = CheckBox(this).apply { text = "I have read the upload rules and this video follows them." }
        column.addView(agree)
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal)
        column.addView(bar)
        status = label("")
        lateinit var submit: Button
        submit = button("Submit for review") {
            val problem = when {
                videos.isEmpty() -> "Choose a video"
                title.text.isBlank() -> "Enter a title"
                tags.size < 5 -> "Add at least 5 tags"
                !agree.isChecked -> "Accept the upload rules"
                else -> null
            }
            if (problem != null) { status.text = problem; return@button }
            busy = true; submit.isEnabled = false; column.keepScreenOn = true
            lifecycleScope.launch {
                var done = 0
                try {
                    for (video in videos.toList()) {
                        val file = name(video)
                        val hash = UUID.randomUUID().toString().replace("-", "")
                        status.text = "Uploading $file (${done + 1}/${videos.size})"
                        send({ form().addFormDataPart("action", "upload_file")
                            .addFormDataPart("upload_option", "file").addFormDataPart("filename", hash)
                            .addFormDataPart("content", file, body(video) { p -> runOnUiThread { bar.progress = p } }).build() })
                        status.text = "Sending details"
                        send({ form().apply {
                            addFormDataPart("action", "add_new_complete")
                            addFormDataPart("file", file); addFormDataPart("file_hash", hash)
                            addFormDataPart("title", title.text.toString().trim())
                            addFormDataPart("description", description.text.toString().trim())
                            addFormDataPart("is_private", "0")
                            artists.keys.forEach { addFormDataPart("model_ids[]", it) }
                            categories.keys.forEach { addFormDataPart("category_ids[]", it) }
                            tags.keys.filter { !it.startsWith("new:") }.forEach { addFormDataPart("tag_ids[]", it) }
                            addFormDataPart("tags", tags.filterKeys { it.startsWith("new:") }.values.joinToString(","))
                            thumb?.let { addFormDataPart("screenshot", "thumb.jpg", body(it) {}) }
                        }.build() })
                        done++
                        videos.remove(video)
                    }
                    status.text = "Submitted. A moderator usually checks it within 24 hours."
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    status.text = "Failed after $done video(s): ${e.message}"
                    submit.isEnabled = true
                }
                busy = false; column.keepScreenOn = false
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!busy) finish() else AlertDialog.Builder(this@UploadActivity)
                    .setMessage("Cancel the upload?")
                    .setPositiveButton("Cancel upload") { _, _ -> finish() }
                    .setNegativeButton("Stay", null).show()
            }
        })
    }

    private fun label(value: String) = TextView(this).apply { text = value; setPadding(0, 24, 0, 8); column.addView(this) }
    private fun button(value: String, click: () -> Unit) =
        Button(this).apply { text = value; setOnClickListener { click() }; column.addView(this) }
    private fun input(hintText: String, max: Int) = EditText(this).apply {
        hint = hintText; filters = arrayOf(InputFilter.LengthFilter(max)); column.addView(this)
    }

    /** Search the site's list, tap a result to add it, tap the chosen line to remove. */
    private fun picker(title: String, path: String, max: Int, allowNew: Boolean): LinkedHashMap<String, String> {
        val chosen = LinkedHashMap<String, String>()
        label(title)
        val shown = label("None")
        fun refresh() { shown.text = if (chosen.isEmpty()) "None" else chosen.values.joinToString(", ") + "  ✕" }
        shown.setOnClickListener {
            val keys = chosen.keys.toList()
            AlertDialog.Builder(this).setTitle("Remove")
                .setItems(chosen.values.toTypedArray()) { _, i -> chosen.remove(keys[i]); refresh() }.show()
        }
        val query = input("Type to search", 100)
        button("Search $title") {
            val q = query.text.toString().trim()
            if (q.length < 2) return@button
            lifecycleScope.launch {
                val found = try { search(path, q) } catch (e: CancellationException) { throw e }
                catch (e: Exception) { status.text = "Search failed: ${e.message}"; emptyList() }
                val all = if (allowNew) found + ("new:$q" to q) else found
                if (all.isEmpty()) { Toast.makeText(this@UploadActivity, "Nothing found", Toast.LENGTH_SHORT).show(); return@launch }
                AlertDialog.Builder(this@UploadActivity)
                    .setItems(all.map { if (it.first.startsWith("new:")) "Add \"${it.second}\"" else it.second }.toTypedArray()) { _, i ->
                        if (chosen.size < max) { chosen[all[i].first] = all[i].second; query.setText(""); refresh() }
                    }.show()
            }
        }
        return chosen
    }

    private suspend fun search(path: String, q: String): List<Pair<String, String>> = withContext(Dispatchers.IO) {
        val address = "${Http.SITE}$path?q=${Uri.encode(q)}&term=${Uri.encode(q)}"
        client.newCall(request(address).build()).execute().use { response ->
            val text = response.body!!.string().trim()
            val list = if (text.startsWith("[")) JSONArray(text)
            else JSONObject(text).let { it.optJSONArray("results") ?: it.optJSONArray("items") ?: JSONArray() }
            (0 until list.length()).mapNotNull { list.optJSONObject(it) }
                .map { it.optString("id") to it.optString("text").ifEmpty { it.optString("title") } }
        }
    }

    private fun request(address: String) = Request.Builder().url(address)
        .header("User-Agent", Http.USER_AGENT).header("Referer", url)
        .header("X-Requested-With", "XMLHttpRequest")

    private fun form() = MultipartBody.Builder().setType(MultipartBody.FORM)
        .addFormDataPart("mode", "async").addFormDataPart("format", "json")

    private suspend fun send(make: () -> RequestBody) = withContext(Dispatchers.IO) {
        client.newCall(request(url).post(make()).build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            val answer = runCatching { JSONObject(text) }.getOrNull()
            if (answer?.optString("status") != "success") {
                val error = answer?.optJSONArray("errors")?.optJSONObject(0)
                error("HTTP ${response.code} " + (error?.toString() ?: text.take(200)))
            }
        }
    }

    private fun name(uri: Uri) = contentResolver.query(uri, null, null, null, null)?.use {
        if (it.moveToFirst()) it.getString(it.getColumnIndexOrThrow(OpenableColumns.DISPLAY_NAME)) else null
    } ?: "video.mp4"

    private fun body(uri: Uri, progress: (Int) -> Unit) = object : RequestBody() {
        val size = contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: -1L
        override fun contentType() = contentResolver.getType(uri)?.toMediaTypeOrNull()
        override fun contentLength() = size
        override fun writeTo(sink: BufferedSink) {
            contentResolver.openInputStream(uri)!!.source().use { source ->
                var sent = 0L
                while (true) {
                    val read = source.read(sink.buffer, 65536L)
                    if (read < 0) break
                    sink.emitCompleteSegments()
                    sent += read
                    if (size > 0) progress((sent * 100 / size).toInt())
                }
            }
        }
    }

    private companion object {
        const val RULES = "• Only videos you made or may use.\n• The whole video is the original artist's work.\n• No picture-only slideshows.\n• At most 2 versions back to back.\n• No third-party watermarks.\n• No 360p or very poor quality.\n• Add tags.\n• Name unlisted artists in the description.\n• No studio 2D hentai or PMV/HMV of it.\n• Titles, tags and categories in English.\n• No trailers or paid-content ads (verified artists excepted).\n• No AI-generated videos.\n• Staff may remove any video."
    }
}
