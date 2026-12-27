package com.example.rule34video

import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.widget.ArrayAdapter
import android.view.View
import android.widget.Button
import android.widget.EditText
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
class ProfileActivity : ScaledActivity() {

    private lateinit var column: LinearLayout
    private val values = mutableListOf<Pair<String, () -> String>>()
    private val files = mutableMapOf<String, Uri>()
    private var picking = ""
    private var pickButton: Button? = null

    private val picker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            files[picking] = uri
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
        column.addView(TextView(this).apply {
            text = "Edit profile"
            textSize = 22f
            setTextColor(android.graphics.Color.BLACK)
        })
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
        for (field in form.select("input[name], select[name], textarea[name]")) {
            val name = field.attr("name")
            val type = field.attr("type").lowercase()
            when {
                type == "file" -> column.addView(MaterialButton(this).apply {
                    isAllCaps = false
                    text = "Choose $name"
                    setOnClickListener {
                        picking = name
                        pickButton = this
                        picker.launch("image/*")
                    }
                })
                type == "hidden" || type == "submit" || type == "button" -> {
                    if (type == "hidden") values.add(name to { field.attr("value") })
                }
                name == "avatar_delete" || name == "cover_delete" -> {
                    val remove = SwitchMaterial(this).apply {
                        text = if (name == "avatar_delete") "Remove the picture" else "Remove the cover"
                        setTextColor(android.graphics.Color.BLACK)
                    }
                    column.addView(remove)
                    values.add(name to { if (remove.isChecked) field.attr("value").ifEmpty { "1" } else "" })
                }
                type == "checkbox" || type == "radio" -> {
                    if (field.hasAttr("checked")) values.add(name to { field.attr("value").ifEmpty { "1" } })
                }
                field.tagName() == "select" -> addChoice(name, field)
                else -> addText(name, field)
            }
        }
        column.addView(MaterialButton(this).apply {
            isAllCaps = false
            text = "Save changes"
            setOnClickListener { save() }
        })
    }

    private fun addChoice(name: String, field: Element) {
        val options = field.select("option").toList()
        title(label(name))
        val spinner = Spinner(this)
        spinner.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, options.map { it.text() })
        spinner.setSelection(options.indexOfFirst { it.hasAttr("selected") }.coerceAtLeast(0))
        box(spinner)
        values.add(name to { options.getOrNull(spinner.selectedItemPosition)?.attr("value").orEmpty() })
    }

    private fun addText(name: String, field: Element) {
        title(label(name))
        val input = EditText(this)
        val long = field.tagName() == "textarea"
        if (long) input.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        input.setText(if (long) field.wholeText() else field.attr("value"))
        input.setTextColor(android.graphics.Color.BLACK)
        input.textSize = 15f
        box(input)
        values.add(name to { input.text.toString() })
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
            Toast.makeText(this@ProfileActivity, message, Toast.LENGTH_LONG).show()
        }
    }
}
