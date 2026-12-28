package com.example.rule34video

import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.ArrayAdapter
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.view.ViewGroup
import android.widget.FrameLayout
import com.bumptech.glide.load.model.LazyHeaders
import com.bumptech.glide.load.model.GlideUrl
import com.bumptech.glide.Glide
import android.widget.ImageView
import android.view.Gravity
import android.graphics.drawable.GradientDrawable
import android.graphics.Typeface
import android.graphics.Color
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.rule34video.data.Account
import com.google.android.material.button.MaterialButton
import com.google.android.material.switchmaterial.SwitchMaterial
import com.example.rule34video.data.Http
import com.example.rule34video.data.VideoRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.jsoup.Jsoup
import org.jsoup.nodes.Element

/** Edits your profile. The fields and current values are read from the site's own form. */
class ProfileActivity : NeoActivity() {

    override val autoStyle: Boolean get() = false
    private val previews = mutableMapOf<String, ImageView>()

    private lateinit var column: LinearLayout
    private val values = mutableListOf<Pair<String, () -> String>>()
    private val files = mutableMapOf<String, Uri>()
    private var picking = ""
    private var pickButton: Button? = null

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            files[picking] = uri
            previews[picking]?.setImageURI(uri)
            pickButton?.text = "New $picking chosen"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(32, 32, 32, 64)
        }
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
        supportActionBar?.hide()
        val head = column.backRow("👤 PROFILE") { finish() }
        (head.layoutParams as LinearLayout.LayoutParams).bottomMargin = dp(12)
        title("Loading…")

        lifecycleScope.launch {
            try {
                val html = VideoRepository().html("${Http.SITE}my/settings/profile/")
                val form = Jsoup.parse(html).selectFirst("[name=action][value=change_profile]")?.closest("form")
                column.removeViews(1, column.childCount - 1)
                if (form == null) title("Log in first, then open this again.") else build(form)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                column.removeViews(1, column.childCount - 1)
                title("Load failed: ${e.message}")
            }
        }
    }

    private fun title(text: String) {
        column.addView(TextView(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(ContextCompat.getColor(context, R.color.accent))
            setPadding(4, 40, 0, 12)
        })
    }

    private fun box(view: View) {
        view.setBackgroundResource(R.drawable.card_bg)
        view.setPadding(36, 32, 36, 32)
        column.addView(view, LinearLayout.LayoutParams(-1, -2))
    }

    private fun label(name: String) = name.removeSuffix("_id").replace('_', ' ')
        .replaceFirstChar { it.uppercase() }

    // Every field is sent back, so anything left unchanged keeps its value
    private fun build(form: Element) {
        val fields = form.select("input[name], select[name], textarea[name]").toList()
        fields.filter { it.attr("type").lowercase() == "hidden" }.forEach { field ->
            values.add(field.attr("name") to { field.attr("value") })
        }
        // Ticked boxes are sent back unchanged
        fields.filter { it.attr("type").lowercase() in listOf("checkbox", "radio") && it.hasAttr("checked") &&
            !it.attr("name").endsWith("_delete") }.forEach { field ->
            values.add(field.attr("name") to { field.attr("value").ifEmpty { "1" } })
        }
        val left = fields.filter { it.attr("type").lowercase() !in
            listOf("hidden", "submit", "button", "checkbox", "radio", "file") &&
            !it.attr("name").endsWith("_delete") }.toMutableList()
        fun take(pattern: String): List<Element> {
            val found = left.filter { Regex(pattern, RegexOption.IGNORE_CASE).containsMatchIn(it.attr("name")) }
            left.removeAll(found)
            return found
        }

        picture(fields, "avatar", "Avatar")
        picture(fields, "cover", "Banner")
        val about = take("about|descr|bio")
        val place = take("country|city")
        val personal = take("gender|relation|orient")
        val birth = take("birth|dob|_day|_month|_year")
        val links = take("custom|web|url|site|link|twitter|discord|patreon|tube|insta|social|reddit|telegram")

        if (about.isNotEmpty()) section(null).let { card -> about.forEach { add(card, it) } }
        if (place.isNotEmpty()) pairUp(section(null), place)
        if (personal.isNotEmpty()) section(null).let { card -> personal.forEach { add(card, it) } }
        if (birth.isNotEmpty()) pairUp(section("Date of Birth"), birth, labels = false)
        if (links.isNotEmpty()) section("Social Media Links (Optional)").let { card -> links.forEachIndexed { i, it -> add(card, it, false, "Social Link ${i + 1} (https://...)") } }
        if (left.isNotEmpty()) section("More").let { card -> left.forEach { add(card, it) } }

        val save = text("SAVE CHANGES", 13f).apply {
            gravity = Gravity.CENTER
            background = hardShadow(Color.parseColor("#00F0B5"), 10f, 3f, 4f)
            setPadding(0, dp(15), dp(4), dp(19))
            setOnClickListener { save() }
            sink()
        }
        column.addView(save, LinearLayout.LayoutParams(-1, -2))
    }

    private fun text(value: String, size: Float) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.BLACK)
        typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
        includeFontPadding = false
    }

    private fun flat(color: Int, radius: Float, border: Float) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = radius * resources.displayMetrics.density
        setStroke((border * resources.displayMetrics.density).toInt(), Color.BLACK)
    }

    /** .pf-section: a white card with its label on top. */
    private fun section(title: String?): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            background = hardShadow(Color.WHITE, 12f, 3f, 4f)
            setPadding(dp(14), dp(14), dp(18), dp(18))
        }
        column.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(12) })
        if (title != null) card.addView(text(title.uppercase(), 10f))
        return card
    }

    private fun picture(fields: List<Element>, name: String, title: String) {
        if (fields.none { it.attr("name") == name }) return
        val card = section(title)
        val round = name == "avatar"
        val preview = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            background = flat(Color.parseColor(if (round) "#FFE966" else "#FF5CA8"), if (round) 28f else 8f, 3f)
            foreground = flat(Color.TRANSPARENT, if (round) 28f else 8f, 3f)
            clipToOutline = true
        }
        previews[name] = preview
        val current = if (round) MenuData.avatar else MenuData.cover
        if (current.isNotEmpty()) Glide.with(this)
            .load(GlideUrl(current, LazyHeaders.Builder().addHeader("Referer", Http.SITE).build())).into(preview)
        val buttons = LinearLayout(this)
        fun key(label: String, color: String, click: (TextView) -> Unit) = text(label, 10f).apply {
            gravity = Gravity.CENTER
            background = hardShadow(Color.parseColor(color), 7f, 2.5f, 2.5f)
            setPadding(dp(6), dp(9), dp(8), dp(11))
            setOnClickListener { click(this) }
            sink()
            buttons.addView(this, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
        }
        key("CHOOSE ${title.uppercase()}", "#5CE1E6") {
            picking = name
            pickButton = null
            picker.launch("image/*")
        }
        fields.firstOrNull { it.attr("name") == "${name}_delete" }?.let { field ->
            var remove = false
            key("REMOVE", "#FF5CA8") { button ->
                remove = !remove
                button.text = if (remove) "UNDO REMOVE" else "REMOVE"
                preview.alpha = if (remove) 0.3f else 1f
            }
            values.add("${name}_delete" to { if (remove) field.attr("value").ifEmpty { "1" } else "" })
        }
        if (round) {
            val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            row.addView(preview, LinearLayout.LayoutParams(dp(56), dp(56)).apply { marginEnd = dp(10) })
            row.addView(buttons, LinearLayout.LayoutParams(0, -2, 1f))
            card.addView(row, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })
        } else {
            card.addView(preview, LinearLayout.LayoutParams(-1, dp(68)).apply { topMargin = dp(6) })
            card.addView(buttons, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(9) })
        }
    }

    /** Fields side by side, as in .pf-grid-2 and .pf-grid-3. */
    private fun pairUp(card: LinearLayout, fields: List<Element>, labels: Boolean = true) {
        for (chunk in fields.chunked(if (fields.size == 3) 3 else 2)) {
            val row = LinearLayout(this)
            card.addView(row, LinearLayout.LayoutParams(-1, -2))
            for (field in chunk) {
                val cell = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                row.addView(cell, LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(6) })
                add(cell, field, labels)
            }
        }
    }

    // Every field is sent back, so anything left unchanged keeps its value
    private fun add(parent: LinearLayout, field: Element, labelled: Boolean = true, hint: String? = null) {
        val name = field.attr("name")
        val label = when {
            name.contains("relation", true) -> "RELATIONSHIP"
            name.contains("orient", true) -> "SEXUAL ORIENTATION"
            else -> name.removeSuffix("_id").replace('_', ' ').uppercase()
        }
        if (labelled) parent.addView(text(label, 10f),
            LinearLayout.LayoutParams(-2, -2).apply { topMargin = dp(8); bottomMargin = dp(4) })
        val view: View
        if (field.tagName() == "select") {
            val options = field.select("option").toList()
            val spinner = Spinner(this)
            // Our own rows, so a drop-down is exactly as tall as a text box
            spinner.adapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item,
                options.map { it.text() }) {
                private fun row(view: View) = (view as TextView).apply {
                    textSize = 11.5f
                    setTextColor(Color.BLACK)
                    typeface = Typeface.DEFAULT_BOLD
                    maxLines = 1
                }
                override fun getView(position: Int, convertView: View?, parent: ViewGroup) =
                    row(super.getView(position, convertView, parent)).apply { setPadding(0, 0, 0, 0) }
                override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup) =
                    row(super.getDropDownView(position, convertView, parent)).apply {
                        setPadding(dp(12), dp(10), dp(12), dp(10))
                    }
            }
            spinner.setSelection(options.indexOfFirst { it.hasAttr("selected") }.coerceAtLeast(0))
            values.add(name to { options.getOrNull(spinner.selectedItemPosition)?.attr("value").orEmpty() })
            view = spinner
        } else {
            val input = EditText(this)
            val long = field.tagName() == "textarea"
            if (long) {
                input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
                input.minHeight = dp(70)
                input.gravity = Gravity.TOP
            } else input.setSingleLine()
            input.setText(if (long) field.wholeText() else field.attr("value"))
            input.hint = hint ?: when {
                long -> "Write something about yourself..."
                name.contains("city", true) -> "Type your city"
                else -> ""
            }
            input.setHintTextColor(Color.parseColor("#777777"))
            input.includeFontPadding = false
            input.setTextColor(Color.BLACK)
            input.textSize = 11.5f
            input.typeface = Typeface.DEFAULT_BOLD
            values.add(name to { input.text.toString() })
            view = input
        }
        view.background = flat(Color.WHITE, 8f, 2.5f)
        // One height for every single-line box; About Me is taller
        val long = field.tagName() == "textarea"
        val pad = if (long) dp(8) else 0
        view.setPadding(dp(9), pad, dp(9), pad)
        val box = FrameLayout(this)
        box.addView(view, FrameLayout.LayoutParams(-1, if (long) dp(70) else dp(35)))
        if (view is Spinner) box.addView(ImageView(this).apply { setImageResource(R.drawable.ic_chevron) },
            FrameLayout.LayoutParams(dp(10), dp(10), Gravity.END or Gravity.CENTER_VERTICAL).apply { marginEnd = dp(9) })
        parent.addView(box, LinearLayout.LayoutParams(-1, -2).apply { if (!labelled) topMargin = dp(8) })
    }

    private fun save() {
        lifecycleScope.launch {
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            val sent = values.map { it.first to it.second() }.toMutableList()
            if (sent.none { it.first == "action" }) sent.add("action" to "change_profile")
            sent.removeAll { it.first == "mode" || it.first == "format" || (it.first.endsWith("_delete") && it.second.isEmpty()) }
            for ((name, value) in sent + listOf("mode" to "async", "format" to "json")) {
                body.addFormDataPart(name, value)
            }
            for (name in listOf("avatar", "cover")) {
                val uri = files[name]
                val bytes = uri?.let { contentResolver.openInputStream(it)?.use { stream -> stream.readBytes() } }
                val type = uri?.let { contentResolver.getType(it) } ?: "application/octet-stream"
                body.addFormDataPart(
                    name, if (bytes == null) "" else "$name.jpg",
                    (bytes ?: ByteArray(0)).toRequestBody(type.toMediaTypeOrNull())
                )
            }
            val error = Account.post("${Http.SITE}edit-profile/", body.build()).error
            val message = when {
                error == null -> "Profile saved"
                error.startsWith("invalid_size") -> "That picture is the wrong size. Try a larger one."
                else -> error
            }
            // The new pictures have the old addresses, so ask for them again
            if (error == null) MenuData.stamp = System.currentTimeMillis()
            Toast.makeText(this@ProfileActivity, message, Toast.LENGTH_LONG).show()
        }
    }
}
