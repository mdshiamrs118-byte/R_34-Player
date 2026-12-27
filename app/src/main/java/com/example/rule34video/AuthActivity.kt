package com.example.rule34video

import android.annotation.SuppressLint
import android.graphics.BitmapFactory
import android.os.Bundle
import android.text.InputType
import android.util.Base64
import android.webkit.CookieManager
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import com.example.rule34video.data.Http
import org.json.JSONObject

/** Native log in, sign up, password reset and resend. A hidden page sends the site's own form. */
class AuthActivity : AppCompatActivity() {
    private lateinit var web: WebView
    private lateinit var column: LinearLayout
    private lateinit var message: TextView
    private var captcha: ImageView? = null
    private var path = "login/"
    private var round = 0

    // Finds the account form on the hidden page
    private val find = "var f=Array.from(document.forms).find(function(f){return f.id!=='search_form'&&" +
        "f.querySelector('input[type=password],input[name=email],input[name=username]')});" +
        "var all=f?Array.from(f.querySelectorAll('input:not([type=hidden]):not([type=submit]):not([type=button])')):[];"

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.userAgentString = Http.USER_AGENT
        web.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) { read(round, 0) }
        }
        column = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(16), dp(16), dp(16), dp(32)) }
        val screen = FrameLayout(this).apply { fitsSystemWindows = true }
        screen.addView(web)
        screen.addView(ScrollView(this).apply { setBackgroundColor(BG); addView(column) })
        setContentView(screen)
        load("login/")
    }

    override fun onDestroy() { round++; web.destroy(); super.onDestroy() }

    private fun load(next: String) {
        path = next
        round++
        column.removeAllViews()
        column.label("←   Back", 14f, MUTED).setOnClickListener { if (path == "login/") finish() else load("login/") }
        column.label(when (path) {
            "signup/" -> "Create your free account"
            "reset-password/" -> "Reset your password"
            "resend-confirmation/" -> "Resend the confirmation e-mail"
            else -> "Welcome back"
        }, 20f, bold = true)
        if (path == "login/" || path == "signup/") {
            val tabs = column.box(row = true)
            tabs.pill("Log in", if (path == "login/") ON else CHIP) { load("login/") }
            tabs.pill("Sign up", if (path == "signup/") ON else CHIP) { load("signup/") }
        }
        message = column.label("Loading…", 13f, MUTED)
        web.loadUrl(Http.SITE + path)
    }

    private fun js(code: String, done: (JSONObject) -> Unit) = web.evaluateJavascript("(function(){$code})()") {
        try { done(JSONObject(it)) } catch (e: org.json.JSONException) { done(JSONObject()) }
    }

    private fun loggedIn() {
        CookieManager.getInstance().flush()
        Toast.makeText(this, "Logged in", Toast.LENGTH_SHORT).show()
        finish()
    }

    private val user = "var u=window.pageContext&&String(pageContext.userId||'');u=u&&u!=='0'?u:'';"

    private fun read(mine: Int, tries: Int) {
        if (mine != round || captcha?.tag == mine) return
        js(user + find + "return {user:u,fields:all.map(function(i){var l=i.labels&&i.labels[0];" +
            "return {type:i.type,name:i.name,checked:i.checked,label:(l&&l.innerText.trim())||i.placeholder||i.name}})," +
            "button:f?((f.querySelector('[type=submit]')||{}).innerText||(f.querySelector('[type=submit]')||{}).value||''):''}") { page ->
            if (mine != round || captcha?.tag == mine) return@js
            val fields = page.optJSONArray("fields")
            when {
                page.optString("user").isNotEmpty() -> loggedIn()
                fields != null && fields.length() > 0 -> build(page, mine)
                tries < 10 -> web.postDelayed({ read(mine, tries + 1) }, 700)
                else -> message.text = "Couldn't find the form. Check your connection and try again."
            }
        }
    }

    private fun build(page: JSONObject, mine: Int) {
        message.text = ""
        val image = ImageView(this).apply { tag = mine; adjustViewBounds = true }
        captcha = image
        val inputs = mutableListOf<TextView>()
        val fields = page.getJSONArray("fields")
        for (n in 0 until fields.length()) {
            val field = fields.getJSONObject(n)
            val type = field.optString("type")
            if (type == "checkbox" || type == "radio") {
                val box = CheckBox(this).apply { text = field.optString("label"); setTextColor(-1); isChecked = field.optBoolean("checked") }
                column.addView(box); inputs.add(box)
                continue
            }
            column.label(field.optString("label"), 14f, bold = true)
            if ("code" in field.optString("name")) {
                column.addView(image, LinearLayout.LayoutParams(dp(160), -2))
                showCaptcha(mine, 0)
            }
            val input = column.field(field.optString("label"))
            if (type == "password") {
                val hidden = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                input.inputType = hidden
                column.addView(CheckBox(this).apply {
                    text = "Show password"; setTextColor(MUTED)
                    setOnCheckedChangeListener { _, show ->
                        input.inputType = if (show) InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD else hidden
                    }
                })
            }
            inputs.add(input)
        }
        if (path == "signup/") column.label("Terms of Use ↗", 13f, MUTED).setOnClickListener {
            WebActivity.open(this, "${Http.SITE}terms/")
        }
        column.box(row = true).pill(page.optString("button").ifBlank { "Continue" }, RED, 1f) { submit(inputs, mine) }
        if (path == "login/") {
            column.label("Forgot password?", 14f, MUTED, true).setOnClickListener { load("reset-password/") }
            column.label("Resend confirmation e-mail", 14f, MUTED, true).setOnClickListener { load("resend-confirmation/") }
        }
    }

    private fun showCaptcha(mine: Int, tries: Int) {
        if (mine != round) return
        js(find + "var i=f&&f.querySelector('img');if(!i||!i.complete||!i.naturalWidth)return {};" +
            "var c=document.createElement('canvas');c.width=i.naturalWidth;c.height=i.naturalHeight;" +
            "c.getContext('2d').drawImage(i,0,0);return {data:c.toDataURL().split(',')[1]}") {
            val data = it.optString("data")
            if (data.isNotEmpty()) {
                val bytes = Base64.decode(data, Base64.DEFAULT)
                captcha?.setImageBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.size))
            } else if (tries < 10) web.postDelayed({ showCaptcha(mine, tries + 1) }, 700)
        }
    }

    private fun submit(inputs: List<TextView>, mine: Int) {
        val values = org.json.JSONArray()
        inputs.forEach { values.put(if (it is CheckBox) it.isChecked else it.text.toString()) }
        message.text = "Sending…"
        js(find + "if(!f)return {};var v=$values;document.querySelectorAll('.generic-error,.field-error').forEach(function(e){e.textContent=''});" +
            "all.forEach(function(i,n){if(typeof v[n]==='boolean'){if(i.checked!==v[n])i.click()}else{i.value=v[n];" +
            "i.dispatchEvent(new Event('input',{bubbles:true}));i.dispatchEvent(new Event('change',{bubbles:true}))}});" +
            "var b=f.querySelector('[type=submit]');if(b)b.click();else f.requestSubmit();return {}") { check(mine, 0) }
    }

    private fun check(mine: Int, tries: Int) {
        web.postDelayed({
            if (mine != round) return@postDelayed
            js(user + find + "function t(s){return Array.from(document.querySelectorAll(s)).filter(function(e){return e.offsetParent})" +
                ".map(function(e){return e.innerText.trim()}).filter(Boolean).join('\\n')}" +
                "return {user:u,error:t('.generic-error,.field-error'),ok:t('.success')}") {
                val error = it.optString("error")
                val ok = it.optString("ok")
                when {
                    it.optString("user").isNotEmpty() -> loggedIn()
                    error.isNotEmpty() -> { message.text = error; showCaptcha(mine, 0) }
                    ok.isNotEmpty() -> message.text = ok
                    tries < 20 -> check(mine, tries + 1)
                    else -> message.text = "No answer from the website. Try again."
                }
            }
        }, 1000)
    }
}
