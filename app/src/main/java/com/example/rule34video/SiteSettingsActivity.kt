package com.example.rule34video

import android.os.Bundle
import okhttp3.MultipartBody
import okhttp3.FormBody
import com.example.rule34video.data.Preferences
import com.example.rule34video.data.Http
import com.example.rule34video.data.Account
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.example.rule34video.data.SiteForm
import com.example.rule34video.data.Suggestions
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import com.google.android.material.switchmaterial.SwitchMaterial
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** One settings page; which one comes from the intent. */
class SiteSettingsActivity : ScaledActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = column(this)
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
        when (intent.getStringExtra(EXTRA_PAGE)) {
            "account" -> section(column, "Account and password", "my/settings/", "#rdm-account-form", ::account)
            "filters" -> section(
                column, "Content filters", "my/settings/filters/", "form[data-rdm-profile-form=filters]", ::filters
            )
            "privacy" -> section(column, "Privacy", "my/settings/?tab=privacy", "form[data-rd-people-listed]", ::privacy)
            "notifications" -> panel(column, "Notifications") { notifications(it) }
            "foryou" -> panel(column, "For you") { forYou(it) }
            else -> finish()
        }
    }

    companion object {
        const val EXTRA_PAGE = "page"
    }

    /** A page filled from the site's data, rebuilt after every change so it shows what was kept. */
    private fun panel(parent: LinearLayout, title: String, build: suspend (LinearLayout) -> Unit) {
        parent.removeAllViews()
        text(parent, title, true)
        lifecycleScope.launch {
            try {
                build(parent)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                text(parent, "Could not load. Check that you're logged in. (${e.message})")
                button(parent, "Retry") { panel(parent, title, build) }
            }
        }
    }

    private fun toggle(parent: LinearLayout, label: String, help: String, on: Boolean, change: (Boolean) -> Unit) {
        parent.addView(SwitchMaterial(this).apply {
            text = label
            textSize = 15f
            setTextColor(android.graphics.Color.BLACK)
            isChecked = on
            setPadding(0, 32, 0, 0)
            setOnCheckedChangeListener { _, checked -> change(checked) }
        }, LinearLayout.LayoutParams(-1, -2))
        text(parent, help)
    }

    private fun run(after: () -> Unit, action: suspend () -> Unit) {
        lifecycleScope.launch {
            try {
                action()
                toast("Saved")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Not saved: ${e.message}")
            }
            after()
        }
    }

    private suspend fun notifications(parent: LinearLayout) {
        val state = Preferences.history()
        if (state.optInt("logged_in") != 1) return text(parent, "Log in first to change these.")
        val reload = { panel(parent, "Notifications") { notifications(it) } }
        toggle(
            parent, "Watch history", "Keep a list of the videos you watch on the site.",
            state.optInt("paused") == 0
        ) { on ->
            run(reload) {
                Preferences.setHistoryPaused(!on, state.getInt("revision"), state.getString("csrf_token"))
            }
        }
    }

    private suspend fun forYou(parent: LinearLayout) {
        val state = Preferences.forYou()
        val settings = state.getJSONObject("settings")
        val token = state.getString("token")
        val reload = { panel(parent, "For you") { forYou(it) } }
        fun option(key: String, label: String, help: String) =
            toggle(parent, label, help, settings.optInt(key) == 1) { on ->
                run(reload) { Preferences.setForYou(key, on, token) }
            }
        option("use_history", "Use my watch history", "What you watch shapes your For you page. Turning it off deletes what was kept.")
        option("show_home", "Show “Recommended for you” on the homepage", "One row above Newest on the website.")
        option("paused", "Pause For you", "Hides your picks until you turn it back on.")
        button(parent, "Reset my taste") {
            AlertDialog.Builder(this)
                .setTitle("Forget what For you has learned?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Reset") { _, _ -> run(reload) { Preferences.resetForYou(token) } }
                .show()
        }
    }

    private fun column(owner: AppCompatActivity) = LinearLayout(owner).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(32, 24, 32, 24)
    }

    private fun text(parent: LinearLayout, value: String, accent: Boolean = false) {
        parent.addView(TextView(this).apply {
            text = value
            textSize = if (accent) 16f else 13f
            setTextColor(if (accent) ContextCompat.getColor(context, R.color.accent) else -1)
            setPadding(0, 20, 0, 8)
        })
    }

    private fun button(parent: LinearLayout, label: String, onClick: () -> Unit) {
        parent.addView(MaterialButton(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { onClick() }
        })
    }

    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_LONG).show()

    private fun section(
        parent: LinearLayout, title: String, path: String, selector: String,
        build: (LinearLayout, SiteForm) -> Unit
    ) {
        val card = column(this).apply { setBackgroundResource(R.drawable.card_bg) }
        parent.addView(card, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = 24 })
        fun load() {
            card.removeAllViews()
            text(card, title, true)
            lifecycleScope.launch {
                try {
                    val form = SiteForm.load(path, selector)
                    if (form == null) text(card, "Log in first to change these.") else build(card, form)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    text(card, "Load failed: ${e.message}")
                    button(card, "Retry") { load() }
                }
            }
        }
        load()
    }

    /** Sends the form, then reads it again to see whether the site kept the change. */
    private fun save(form: SiteForm, path: String, selector: String, check: (SiteForm) -> Boolean) {
        lifecycleScope.launch {
            try {
                form.submit()
                val after = SiteForm.load(path, selector)
                toast(if (after != null && check(after)) "Saved" else "The site didn't keep the change")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                toast("Save failed: ${e.message}")
            }
        }
    }

    private fun input(parent: LinearLayout, label: String, value: String, type: Int): EditText {
        text(parent, label)
        val box = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_TEXT or type
            setText(value)
            setTextColor(android.graphics.Color.BLACK)
        }
        parent.addView(box, LinearLayout.LayoutParams(-1, -2))
        return box
    }

    private fun account(card: LinearLayout, form: SiteForm) {
        val name = input(card, "Display name", form.fields["display_name"].orEmpty(), 0)
        val email = input(card, "E-mail", form.fields["email"].orEmpty(), InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS)
        val secret = InputType.TYPE_TEXT_VARIATION_PASSWORD
        val old = input(card, "Current password (needed to change e-mail or password)", "", secret)
        val new = input(card, "New password (at least 8 characters)", "", secret)
        val repeat = input(card, "Repeat new password", "", secret)
        button(card, "Save account") {
            val password = new.text.toString()
            if (password.isNotEmpty() && (password.length < 8 || password != repeat.text.toString())) {
                toast("The new passwords must match and have at least 8 characters")
                return@button
            }
            val wanted = name.text.toString()
            form.fields["display_name"] = wanted
            form.fields["email"] = email.text.toString()
            form.fields["old_pass"] = old.text.toString()
            form.fields["pass"] = password
            form.fields["pass2"] = repeat.text.toString()
            save(form, "my/settings/", "#rdm-account-form") { it.fields["display_name"] == wanted }
            if (password.isNotEmpty() || old.text.isNotEmpty()) {
                toast("For a new e-mail, check your inbox. For a new password, try logging in with it.")
            }
        }
        button(card, "Log out other devices") {
            AlertDialog.Builder(this)
                .setTitle("Log out all other devices?")
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Log out") { _, _ ->
                    lifecycleScope.launch {
                        try {
                            val other = SiteForm.load("my/settings/", "#rdm-logout-others")
                            other?.submit()
                            toast(if (other == null) "Log in first" else "Request sent")
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: Exception) {
                            toast("Failed: ${e.message}")
                        }
                    }
                }
                .show()
        }
    }

    private fun privacy(card: LinearLayout, form: SiteForm) {
        toggle(
            card, "Show me in community lists",
            "Lists you on the Community page, in Find people and in name search.", form.switchOn
        ) { checked ->
            lifecycleScope.launch {
                val token = form.fields["rd_csrf"].orEmpty()
                val body = FormBody.Builder().add("action", "rd_people_listed").add("rd_csrf", token)
                    .add("listed", if (checked) "1" else "0").build()
                val error = Account.post("${Http.SITE}my/settings/?tab=privacy", body).error
                toast(error ?: "Saved")
            }
        }
    }

    private fun filters(card: LinearLayout, form: SiteForm) {
        picker(card, form, "Artists", "custom11", "custom12", "A")
        picker(card, form, "Tags", "custom2", "custom3", "T")
        picker(card, form, "Categories", "custom13", "custom14", "C")
        val uploaders = input(card, "Uploaders (member IDs, separated by commas)", form.fields["custom8"].orEmpty(), 0)
        button(card, "Save filters") {
            form.fields["custom8"] = uploaders.text.toString().trim()
            val body = MultipartBody.Builder().setType(MultipartBody.FORM)
            val sent = LinkedHashMap(form.fields)
            sent["action"] = "change_profile"
            sent["mode"] = "async"
            sent["format"] = "json"
            sent.forEach { (name, value) -> body.addFormDataPart(name, value) }
            lifecycleScope.launch {
                toast(Account.post("${Http.SITE}edit-profile/", body.build()).error ?: "Saved")
            }
        }
    }

    /** Chosen names are chips; tap one to remove it. The site keeps names and IDs in step. */
    private fun picker(
        card: LinearLayout, form: SiteForm, label: String, names: String, ids: String, badge: String
    ) {
        fun items(key: String) = form.fields[key].orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }
        text(card, label)
        val group = ChipGroup(this)
        card.addView(group)
        fun draw() {
            group.removeAllViews()
            items(names).forEachIndexed { index, name ->
                val chip = Chip(this)
                chip.text = "$name  ✕"
                chip.setOnClickListener {
                    form.fields[names] = items(names).filterIndexed { i, _ -> i != index }.joinToString(",")
                    form.fields[ids] = items(ids).filterIndexed { i, _ -> i != index }.joinToString(",")
                    draw()
                }
                group.addView(chip)
            }
        }
        draw()
        button(card, "Add to $label") {
            val box = EditText(this)
            AlertDialog.Builder(this)
                .setTitle("Search $label")
                .setView(box)
                .setNegativeButton("Cancel", null)
                .setPositiveButton("Search") { _, _ ->
                    lifecycleScope.launch {
                        val found = Suggestions.fetch(box.text.toString().trim())
                            .filter { it.badge == badge && it.id.isNotEmpty() }
                        if (found.isEmpty()) toast("Nothing found")
                        else AlertDialog.Builder(this@SiteSettingsActivity)
                            .setItems(found.map { it.title }.toTypedArray()) { _, i ->
                                if (found[i].title !in items(names)) {
                                    form.fields[names] = (items(names) + found[i].title).joinToString(",")
                                    form.fields[ids] = (items(ids) + found[i].id).joinToString(",")
                                    draw()
                                }
                            }
                            .show()
                    }
                }
                .show()
        }
    }
}
