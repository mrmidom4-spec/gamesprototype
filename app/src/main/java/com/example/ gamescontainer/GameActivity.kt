package com.example.gamescontainer

import android.annotation.SuppressLint
import android.content.pm.ActivityInfo
import android.graphics.Color
import android.os.Bundle
import android.util.Log
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.io.File

class GameActivity : ComponentActivity() {

    companion object {
        private const val HOST = "appassets.androidplatform.net"

        // الواجهة التي تراها اللعبة: window.Platform
        private const val PLATFORM_JS = """
            window.Platform = {
              ready: function () { PlatformNative.ready(); },
              send: function (d) { PlatformNative.send(JSON.stringify(d)); },
              exit: function () { PlatformNative.exit(); },
              onInit: null,
              onMessage: null,
              onPlayerLeft: null,
              onPlayerReturned: null
            };
        """
    }

    private lateinit var web: WebView
    private lateinit var game: GameInfo
    private lateinit var mode: String

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val id = intent.getStringExtra("id")
        if (id == null) { finish(); return }
        mode = intent.getStringExtra("mode") ?: "vs_computer"
        val found = GameRepository(this).find(id)
        if (found == null) { finish(); return }
        game = found

        requestedOrientation = when (game.orientation) {
            "landscape" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
            "portrait" -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }

        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        if (!WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            Toast.makeText(this, "حدّث Android System WebView ثم أعد المحاولة", Toast.LENGTH_LONG).show()
            finish()
            return
        }

        web = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            addJavascriptInterface(Bridge(), "PlatformNative")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?
                ): WebResourceResponse? {
                    val url = request?.url ?: return null
                    val path = url.path ?: return null
                    if (url.host != HOST || !path.startsWith("/game/")) return null
                    return serve(path.removePrefix("/game/"))
                }
            }
        }
        WebViewCompat.addDocumentStartJavaScript(web, PLATFORM_JS, setOf("https://$HOST"))
        setContentView(web)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { finish() }
        })

        web.loadUrl("https://$HOST/game/${game.entry}")
    }

    override fun onDestroy() {
        if (::web.isInitialized) web.destroy()
        super.onDestroy()
    }

    /** يخدم ملفات اللعبة من مساحة التطبيق بأنواع MIME الصحيحة (مهم لـ wasm). */
    private fun serve(rel: String): WebResourceResponse {
        val file = File(game.dir, rel)
        val safe = file.isFile &&
            file.canonicalPath.startsWith(game.dir.canonicalPath + File.separator)
        if (!safe) {
            return WebResourceResponse(
                "text/plain", "utf-8", 404, "Not Found",
                emptyMap(), ByteArrayInputStream(ByteArray(0))
            )
        }
        val mime = when (file.extension.lowercase()) {
            "html", "htm" -> "text/html"
            "js", "mjs" -> "text/javascript"
            "css" -> "text/css"
            "json" -> "application/json"
            "wasm" -> "application/wasm"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            "svg" -> "image/svg+xml"
            "ogg" -> "audio/ogg"
            "mp3" -> "audio/mpeg"
            "wav" -> "audio/wav"
            else -> "application/octet-stream"
        }
        val encoding = if (mime.startsWith("text/") || mime == "application/json") "utf-8" else null
        val headers = mapOf(
            "Cross-Origin-Opener-Policy" to "same-origin",
            "Cross-Origin-Embedder-Policy" to "require-corp",
            "Cross-Origin-Resource-Policy" to "same-origin"
        )
        return WebResourceResponse(mime, encoding, 200, "OK", headers, file.inputStream())
    }

    private fun initJson(): String {
        val players = JSONArray()
        for (i in 0 until game.minPlayers) {
            val isBot = mode == "vs_computer" && i > 0
            val name = when {
                i == 0 -> "أنت"
                mode == "vs_computer" -> "الحاسوب $i"
                else -> "لاعب ${i + 1}"
            }
            players.put(JSONObject().put("index", i).put("name", name).put("isBot", isBot))
        }
        return JSONObject()
            .put("mode", mode)
            .put("myIndex", 0)
            .put("players", players)
            .toString()
    }

    private fun dispatch(fn: String, argJson: String) {
        web.evaluateJavascript(
            "if(window.Platform && typeof window.Platform.$fn === 'function'){ window.Platform.$fn($argJson); }",
            null
        )
    }

    /** الجسر بين اللعبة والحاوية. */
    inner class Bridge {
        @JavascriptInterface
        fun ready() {
            runOnUiThread { dispatch("onInit", initJson()) }
        }

        @JavascriptInterface
        fun send(json: String) {
            // في الأوضاع المحلية لا توجد شبكة بعد؛ سنوصلها بخادم الـ Hotspot لاحقًا.
            Log.d("Platform", "send: $json")
        }

        @JavascriptInterface
        fun exit() {
            runOnUiThread { finish() }
        }
    }
}
