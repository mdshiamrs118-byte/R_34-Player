package com.example.rule34video

import android.annotation.SuppressLint
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import com.example.rule34video.data.Http

/** The site's own login and account pages. The login is shared with the rest of the app. */
class WebActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private var upload: ValueCallback<Array<Uri>>? = null

    // Lets the site's "choose file" buttons work: videos, thumbnails and avatars
    private val picker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data.takeIf { result.resultCode == Activity.RESULT_OK }
        val clip = data?.clipData
        val uris = if (clip != null) Array(clip.itemCount) { clip.getItemAt(it).uri }
        else data?.data?.let { arrayOf(it) }
        upload?.onReceiveValue(uris)
        upload = null
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(this)
        web.fitsSystemWindows = true
        setContentView(web)

        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        // The same identity as the app's own requests, so the site sees one session
        web.settings.userAgentString = Http.USER_AGENT
        CookieManager.getInstance().setAcceptCookie(true)

        web.webViewClient = object : WebViewClient() {
            // Stops the phone sleeping in the middle of an upload
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                view.keepScreenOn = "/upload-video/" in url
            }

            // Keeps ads from taking over the page
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                val host = request.url.host.orEmpty()
                return request.isForMainFrame && host != "rule34video.com" && !host.endsWith(".rule34video.com")
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams
            ): Boolean {
                upload?.onReceiveValue(null)
                upload = callback
                val accept = params.acceptTypes.joinToString(",")
                val type = when {
                    "video" in accept -> "video/*"
                    "image" in accept -> "image/*"
                    else -> "*/*"
                }
                val intent = Intent(Intent.ACTION_GET_CONTENT)
                    .addCategory(Intent.CATEGORY_OPENABLE)
                    .setType(type)
                    .putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                try {
                    picker.launch(intent)
                } catch (e: ActivityNotFoundException) {
                    upload = null
                    return false
                }
                return true
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val leave = { if (web.canGoBack()) web.goBack() else finish() }
                if ("/upload-video/" !in web.url.orEmpty()) leave()
                else AlertDialog.Builder(this@WebActivity)
                    .setMessage("Leave the upload page? An unfinished upload will be lost.")
                    .setPositiveButton("Leave") { _, _ -> leave() }
                    .setNegativeButton("Stay", null)
                    .show()
            }
        })

        web.loadUrl(intent.getStringExtra(EXTRA_URL) ?: "${Http.SITE}my/")
    }

    override fun onPause() {
        // Writes the login to storage so it survives closing the app
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    companion object {
        private const val EXTRA_URL = "url"

        fun open(context: Context, url: String) {
            context.startActivity(Intent(context, WebActivity::class.java).putExtra(EXTRA_URL, url))
        }
    }
}
