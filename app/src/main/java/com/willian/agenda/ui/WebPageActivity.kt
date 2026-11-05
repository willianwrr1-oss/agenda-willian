package com.willian.agenda.ui

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.willian.agenda.MainActivity
import com.willian.agenda.alarm.AlarmScheduler
import com.willian.agenda.data.ActivityDb
import com.willian.agenda.data.Atividade
import com.willian.agenda.data.Repeat
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Hospeda as telas Notas e Calendário (páginas locais em assets/web).
 * Nada é carregado da internet: o endereço abaixo é atendido pelo próprio app.
 */
class WebPageActivity : AppCompatActivity() {

    private lateinit var web: WebView
    private var fileCb: ValueCallback<Array<Uri>>? = null

    private val fileLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            val res = WebChromeClient.FileChooserParams.parseResult(r.resultCode, r.data)
            fileCb?.onReceiveValue(res)
            fileCb = null
        }

    private fun isNight(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = if (intent.getStringExtra(EXTRA_PAGE) == "calendar") "calendar" else "notes"

        web = WebView(this)
        web.setBackgroundColor(if (isNight()) 0xFF0E1116.toInt() else 0xFFF3F4F6.toInt())
        val s = web.settings
        s.javaScriptEnabled = true
        s.domStorageEnabled = true
        s.allowFileAccess = false
        s.allowContentAccess = false
        s.setSupportZoom(false)

        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val u = request?.url ?: return null
                if (u.host != HOST) return empty(403, "Forbidden")
                val path = (u.path ?: "/").removePrefix("/")
                if (path.contains("..")) return empty(403, "Forbidden")
                return try {
                    WebResourceResponse(mime(path), "utf-8", assets.open("web/$path"))
                } catch (e: Exception) {
                    empty(404, "Not Found")
                }
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url ?: return true
                if (u.host == HOST) return false
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, u))
                } catch (_: Exception) {
                }
                return true
            }
        }

        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: WebChromeClient.FileChooserParams?
            ): Boolean {
                fileCb?.onReceiveValue(null)
                fileCb = filePathCallback
                return try {
                    fileLauncher.launch(fileChooserParams!!.createIntent())
                    true
                } catch (e: Exception) {
                    fileCb = null
                    false
                }
            }
        }

        web.addJavascriptInterface(Bridge(), "Native")
        // Página + barra de botões inferior (a mesma das outras telas)
        val root = android.widget.LinearLayout(this)
        root.orientation = android.widget.LinearLayout.VERTICAL
        root.addView(web, android.widget.LinearLayout.LayoutParams(
            android.widget.LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f
        ))
        layoutInflater.inflate(com.willian.agenda.R.layout.view_nav_bar, root, true)
        setContentView(root)
        NavBar.setup(this, if (page == "calendar") NavBar.CALENDAR else NavBar.NOTES)

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (web.canGoBack()) web.goBack() else finish()
            }
        })

        web.loadUrl("https://$HOST/$page.html")
    }

    override fun onPause() {
        super.onPause()
        web.onPause()
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
    }

    override fun onDestroy() {
        web.destroy()
        super.onDestroy()
    }

    private fun empty(code: Int, msg: String) =
        WebResourceResponse("text/plain", "utf-8", code, msg, emptyMap(), ByteArrayInputStream(ByteArray(0)))

    private fun mime(path: String): String = when (path.substringAfterLast('.', "").lowercase()) {
        "html" -> "text/html"
        "js" -> "application/javascript"
        "css" -> "text/css"
        "png" -> "image/png"
        "json", "webmanifest" -> "application/json"
        else -> "application/octet-stream"
    }

    /** Pontes chamadas pelas páginas (objeto "Native" no JavaScript). */
    inner class Bridge {
        @JavascriptInterface
        fun theme(): String {
            val p = AppTheme.primary(this@WebPageActivity)
            val s = AppTheme.secondary(this@WebPageActivity)
            return JSONObject()
                .put("pri", String.format("#%06X", 0xFFFFFF and p))
                .put("sec", String.format("#%06X", 0xFFFFFF and s))
                .put("dark", isNight())
                .put("lang", Lang.current(this@WebPageActivity))
                .toString()
        }

        @JavascriptInterface
        fun activities(): String {
            val arr = JSONArray()
            ActivityDb.of(this@WebPageActivity).all().forEach { a ->
                arr.put(
                    JSONObject()
                        .put("id", a.id)
                        .put("title", a.title)
                        .put("date", a.date.toString())
                        .put("time", a.time.toString().take(5))
                        .put("repeat", a.repeat.name.lowercase())
                        .put("done", a.done)
                )
            }
            return arr.toString()
        }

        @JavascriptInterface
        fun pickDay(ds: String) {
            runOnUiThread {
                val i = Intent(this@WebPageActivity, MainActivity::class.java)
                    .putExtra(MainActivity.EXTRA_DATE, ds)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                startActivity(i)
                finish()
            }
        }

        @JavascriptInterface
        fun close() {
            runOnUiThread { finish() }
        }

        /** Lembrete de nota = atividade normal da agenda (com alarme, pop-up e adiar). */
        @JavascriptInterface
        fun setReminder(oldId: String, title: String, desc: String, millis: String): String {
            return try {
                if (oldId.isNotEmpty()) clearReminder(oldId)
                val ms = millis.toDouble().toLong()
                val dt = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
                val base = Atividade(
                    title = title.ifBlank { "Nota" },
                    description = desc,
                    date = dt.toLocalDate(),
                    time = dt.toLocalTime().withSecond(0).withNano(0),
                    repeat = Repeat.NONE,
                    sound = true
                )
                val saved = base.copy(id = ActivityDb.of(this@WebPageActivity).insert(base))
                try {
                    AlarmScheduler.schedule(this@WebPageActivity, saved)
                } catch (_: Exception) {
                }
                saved.id.toString()
            } catch (e: Exception) {
                ""
            }
        }

        @JavascriptInterface
        fun clearReminder(id: String) {
            try {
                val n = id.toLong()
                AlarmScheduler.cancel(this@WebPageActivity, n)
                ActivityDb.of(this@WebPageActivity).delete(n)
            } catch (_: Exception) {
            }
        }
    }

    companion object {
        const val EXTRA_PAGE = "extra_page"
        const val HOST = "appassets.agenda.local"
    }
}
