package com.yourbridgehome.music

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.database.Cursor
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private lateinit var webView: WebView
    private val uriByName = mutableMapOf<String, String>()
    private val audioUriPreferences by lazy { getSharedPreferences("bridge_music_library", MODE_PRIVATE) }
    private val assetLoader by lazy {
        WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(this))
            .build()
    }
    private val audioPicker = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val callback = filePathCallback
        filePathCallback = null
        if (callback == null) return@registerForActivityResult
        val data = result.data
        val uris = if (result.resultCode == RESULT_OK && data != null) {
            val selected = mutableListOf<Uri>()
            data.clipData?.let { clip -> for (i in 0 until clip.itemCount) selected.add(clip.getItemAt(i).uri) }
            if (selected.isEmpty()) data.data?.let { selected.add(it) }
            selected.distinct().toTypedArray()
        } else null

        uris?.forEach { uri ->
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) { }
            val name = queryDisplayName(uri)
            if (name.isNotBlank()) {
                uriByName[name] = uri.toString()
                audioUriPreferences.edit().putString(name, uri.toString()).apply()
            }
        }
        callback.onReceiveValue(uris)
    }
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        audioUriPreferences.all.forEach { (name, value) ->
            if (value is String && value.isNotBlank()) uriByName[name] = value
        }
        activeWebView = null
        webView = WebView(this)
        activeWebView = webView
        webView.setBackgroundColor(android.graphics.Color.rgb(10, 10, 15))
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            allowContentAccess = true
            allowFileAccess = false
            mediaPlaybackRequiresUserGesture = false
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
        }
        webView.addJavascriptInterface(NativePlaybackBridge(), "BridgeNative")
        webView.webViewClient = object : WebViewClientCompat() {
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest) =
                assetLoader.shouldInterceptRequest(request.url) ?: super.shouldInterceptRequest(view, request)
        }
        webView.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                view: WebView?,
                callback: ValueCallback<Array<Uri>>?,
                params: FileChooserParams?
            ): Boolean {
                filePathCallback?.onReceiveValue(null)
                filePathCallback = callback
                val picker = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "audio/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
                }
                return try {
                    audioPicker.launch(picker)
                    true
                } catch (_: Exception) {
                    filePathCallback?.onReceiveValue(null)
                    filePathCallback = null
                    false
                }
            }
        }
        setContentView(webView)
        webView.loadUrl("https://appassets.androidplatform.net/assets/index.html")
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })
    }

    private fun queryDisplayName(uri: Uri): String {
        var cursor: Cursor? = null
        return try {
            cursor = contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index).orEmpty() else uri.lastPathSegment.orEmpty()
            } else uri.lastPathSegment.orEmpty()
        } catch (_: Exception) {
            uri.lastPathSegment.orEmpty()
        } finally {
            cursor?.close()
        }
    }

    private fun sendServiceCommand(action: String, extras: Intent.() -> Unit = {}) {
        val intent = Intent(this, BridgePlaybackService::class.java).setAction(action).apply(extras)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) startForegroundService(intent) else startService(intent)
    }

    inner class NativePlaybackBridge {
        @JavascriptInterface
        fun getUriForName(name: String): String =
            uriByName[name] ?: audioUriPreferences.getString(name, "").orEmpty()

        @JavascriptInterface
        fun playQueue(queueJson: String, startIndex: Int) {
            runOnUiThread {
                sendServiceCommand(BridgePlaybackService.ACTION_SET_QUEUE) {
                    putExtra(BridgePlaybackService.EXTRA_QUEUE, queueJson)
                    putExtra(BridgePlaybackService.EXTRA_INDEX, startIndex)
                }
            }
        }

        @JavascriptInterface
        fun playStream(url: String, title: String, artist: String) {
            runOnUiThread {
                val queue = JSONArray().put(
                    org.json.JSONObject()
                        .put("uri", url)
                        .put("title", title)
                        .put("artist", artist)
                ).toString()
                sendServiceCommand(BridgePlaybackService.ACTION_SET_QUEUE) {
                    putExtra(BridgePlaybackService.EXTRA_QUEUE, queue)
                    putExtra(BridgePlaybackService.EXTRA_INDEX, 0)
                }
            }
        }

        @JavascriptInterface fun pause() { runOnUiThread { sendServiceCommand(BridgePlaybackService.ACTION_PAUSE) } }
        @JavascriptInterface fun resume() { runOnUiThread { sendServiceCommand(BridgePlaybackService.ACTION_RESUME) } }
        @JavascriptInterface fun seekTo(positionMs: Long) {
            runOnUiThread { sendServiceCommand(BridgePlaybackService.ACTION_SEEK) { putExtra(BridgePlaybackService.EXTRA_POSITION, positionMs) } }
        }
        @JavascriptInterface fun setVolume(value: Float) {
            runOnUiThread { sendServiceCommand(BridgePlaybackService.ACTION_VOLUME) { putExtra(BridgePlaybackService.EXTRA_VOLUME, value) } }
        }
        @JavascriptInterface fun getCurrentPosition(): Long = BridgePlaybackService.instance?.player?.currentPosition ?: 0L
        @JavascriptInterface fun getDuration(): Long {
            val duration = BridgePlaybackService.instance?.player?.duration ?: 0L
            return if (duration < 0L) 0L else duration
        }
        @JavascriptInterface fun isPlaying(): Boolean = BridgePlaybackService.instance?.player?.isPlaying == true
        @JavascriptInterface fun isActive(): Boolean = BridgePlaybackService.instance?.player?.currentMediaItem != null
        @JavascriptInterface fun getCurrentTitle(): String = BridgePlaybackService.instance?.player?.currentMediaItem?.mediaMetadata?.title?.toString().orEmpty()
        @JavascriptInterface fun getCurrentArtist(): String = BridgePlaybackService.instance?.player?.currentMediaItem?.mediaMetadata?.artist?.toString().orEmpty()
    }

    override fun onDestroy() {
        filePathCallback?.onReceiveValue(null)
        filePathCallback = null
        if (activeWebView === webView) activeWebView = null
        webView.stopLoading()
        webView.removeJavascriptInterface("BridgeNative")
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        @Volatile private var activeWebView: WebView? = null

        fun dispatchToWeb(script: String) {
            activeWebView?.post { activeWebView?.evaluateJavascript(script, null) }
        }
    }
}
