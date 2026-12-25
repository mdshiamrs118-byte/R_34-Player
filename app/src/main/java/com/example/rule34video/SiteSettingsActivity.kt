package com.example.rule34video

import android.os.Bundle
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

/** Account, password, privacy and content filter settings. */
class SiteSettingsActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val column = column(this)
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
        section(column, "Account and password", "my/settings/", "#rdm-account-form", ::account)
        section(column, "Privacy", "my/settings/?tab=privacy", "form[data-rd-people-listed]", ::privacy)
        section(column, "Hidden from your lists", "my/settings/filters/", "form[data-rdm-profile-form=filters]", ::filters)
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
            setTextColor(-1)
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
        val toggle = SwitchMaterial(this).apply {
            text = "Show me in community lists"
            setTextColor(-1)
            isChecked = form.switchOn
            setOnCheckedChangeListener { _, checked ->
                form.fields["listed"] = if (checked) "1" else "0"
                save(form, "my/settings/?tab=privacy", "form[data-rd-people-listed]") { it.switchOn == checked }
            }
        }
        card.addView(toggle, LinearLayout.LayoutParams(-1, -2))
    }

    private fun filters(card: LinearLayout, form: SiteForm) {
        picker(card, form, "Artists", "custom11", "custom12", "A")
        picker(card, form, "Tags", "custom2", "custom3", "T")
        picker(card, form, "Categories", "custom13", "custom14", "C")
        val uploaders = input(card, "Uploaders (member IDs, separated by commas)", form.fields["custom8"].orEmpty(), 0)
        button(card, "Save filters") {
            form.fields["custom8"] = uploaders.text.toString().trim()
            val sent = LinkedHashMap(form.fields)
            save(form, "my/settings/filters/", "form[data-rdm-profile-form=filters]") { after ->
                listOf("custom2", "custom8", "custom11", "custom13")
                    .all { after.fields[it].orEmpty() == sent[it].orEmpty() }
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
