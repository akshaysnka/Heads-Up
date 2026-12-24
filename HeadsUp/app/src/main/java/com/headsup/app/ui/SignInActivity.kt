package com.headsup.app.ui

import android.annotation.SuppressLint
import android.graphics.Bitmap
import android.net.Uri
import android.os.Bundle
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.lifecycleScope
import com.headsup.app.App
import com.headsup.app.BuildHooks
import com.headsup.app.core.CalendarLink
import com.headsup.app.core.SourceId
import com.headsup.app.source.Http
import com.headsup.app.source.SessionJar
import com.headsup.app.sync.Syncer
import kotlinx.coroutines.launch
import okhttp3.HttpUrl
import org.json.JSONTokener

enum class SignInMode { UB_LEARNS, TOP_HAT, CALENDAR }

/** Shows the site's real sign-in page. The app reads only the resulting session, never what is typed. */
@OptIn(ExperimentalMaterial3Api::class)
class SignInActivity : ComponentActivity() {
    private val app get() = application as App
    private lateinit var mode: SignInMode
    private lateinit var base: HttpUrl
    private var web: WebView? = null
    private var host by mutableStateOf("")
    private var loaded by mutableIntStateOf(0)
    private var error by mutableStateOf<String?>(null)
    private var canGoBack by mutableStateOf(false)
    private var checking = false

    private val startPath get() = when (mode) {
        SignInMode.UB_LEARNS -> "/d2l/home"
        SignInMode.TOP_HAT -> "/e"
        SignInMode.CALENDAR -> "/d2l/le/calendar/$UB_ORG"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        mode = SignInMode.entries.find { it.name == intent.getStringExtra(MODE) } ?: return finish()
        val ends = BuildHooks.endpoints(this)
        base = if (mode == SignInMode.TOP_HAT) ends.topHat else ends.ubLearns
        host = base.host
        val view = createWeb().also { web = it }
        if (savedInstanceState == null || view.restoreState(savedInstanceState) == null) view.loadUrl(start())

        setContent {
            AppTheme {
                BackHandler(canGoBack) { web?.goBack() }
                Scaffold(
                    topBar = {
                        TopAppBar(
                            title = {
                                Column {
                                    Text(if (mode == SignInMode.CALENDAR) "Your calendar" else "Sign in", style = MaterialTheme.typography.titleMedium)
                                    // Always shown, so a look-alike page can be spotted.
                                    Text(host, style = MaterialTheme.typography.bodySmall)
                                }
                            },
                            navigationIcon = { IconButton(::finish) { Icon(Icons.Default.Close, "Close") } },
                            actions = { if (mode == SignInMode.CALENDAR) TextButton(::takeLink) { Text("Use this link") } },
                        )
                    },
                ) { padding ->
                    Column(Modifier.padding(padding).imePadding().fillMaxSize()) {
                        if (loaded in 1..99) LinearProgressIndicator({ loaded / 100f }, Modifier.fillMaxWidth())
                        Box(Modifier.weight(1f)) {
                            AndroidView({ view }, Modifier.fillMaxSize())
                            error?.let {
                                Column(Modifier.fillMaxSize().padding(32.dp).align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(it, textAlign = TextAlign.Center)
                                    Button({ error = null; view.visibility = android.view.View.VISIBLE; view.loadUrl(start()) }, Modifier.padding(top = 16.dp)) { Text("Try again") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun start() = base.resolve(startPath).toString()

    @SuppressLint("SetJavaScriptEnabled")
    private fun createWeb() = WebView(this).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        settings.useWideViewPort = true
        settings.loadWithOverviewMode = true
        settings.builtInZoomControls = true
        settings.displayZoomControls = false
        settings.userAgentString = Syncer.userAgent(this@SignInActivity)
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView, value: Int) { loaded = value }
        }
        webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
                request.url.scheme != "https" && request.url.host != base.host

            override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) { host = Uri.parse(url).host.orEmpty() }
            override fun onPageFinished(view: WebView, url: String) = arrived(url)
            override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) { canGoBack = view.canGoBack(); arrived(url) }

            override fun onReceivedError(view: WebView, request: WebResourceRequest, problem: WebResourceError) {
                if (!request.isForMainFrame) return
                view.visibility = android.view.View.INVISIBLE
                error = "Couldn't load ${request.url.host}. Check your connection."
            }
        }
    }

    /** On the site's own signed-in page, checks that the session really works before saving it. */
    private fun arrived(url: String) {
        val at = Uri.parse(url)
        if (mode == SignInMode.CALENDAR || checking || at.host != base.host) return
        val path = at.path.orEmpty()
        if (path != startPath && !path.startsWith("$startPath/")) return
        val cookies = CookieManager.getInstance().getCookie(base.toString())?.takeIf { SessionJar.decode(it).isNotEmpty() } ?: return
        checking = true
        lifecycleScope.launch {
            val probe = if (mode == SignInMode.UB_LEARNS) "/d2l/api/lp/1.30/users/whoami" else "/enrollments/"
            val trial = SessionJar(OneSecret(cookies), "", base.host)
            val works = runCatching { Http(Syncer.userAgent(app), trial).json(base.resolve(probe)!!) != null }.getOrDefault(false)
            // Pages report arrival more than once. After a success, stay closed to repeats.
            checking = works
            if (works) save(cookies)
        }
    }

    private fun save(cookies: String) {
        val source = if (mode == SignInMode.UB_LEARNS) SourceId.UB_LEARNS else SourceId.TOP_HAT
        val app = app
        app.secrets.set(if (source == SourceId.UB_LEARNS) Syncer.UB_SESSION else Syncer.TOP_HAT_SESSION, cookies)
        app.scope.launch { app.engine.connect(source); app.syncer.sync() }
        Toast.makeText(this, "Signed in to ${source.label}", Toast.LENGTH_SHORT).show()
        finish()
    }

    /** Finds the private link in the Subscribe window, so it never has to pass through the clipboard. */
    private fun takeLink() {
        if (Uri.parse(web?.url.orEmpty()).host != base.host) return hint()
        web?.evaluateJavascript(FIND_LINK) { json ->
            val found = runCatching { JSONTokener(json).nextValue() as? String }.getOrNull().orEmpty()
            val link = CalendarLink.clean(found, base.host, base.scheme) ?: return@evaluateJavascript hint()
            val app = app
            app.secrets.set(Syncer.CALENDAR_LINK, link)
            app.scope.launch { app.engine.connect(SourceId.CALENDAR); app.syncer.sync() }
            Toast.makeText(this, "Calendar link added", Toast.LENGTH_SHORT).show()
            finish()
        }
    }

    private fun hint() = Toast.makeText(this, "Tap Subscribe on the calendar page first, then tap Use this link.", Toast.LENGTH_LONG).show()

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web?.saveState(outState)
    }

    override fun onDestroy() {
        CookieManager.getInstance().flush()
        web?.destroy()
        web = null
        super.onDestroy()
    }

    private class OneSecret(private val value: String) : com.headsup.app.data.Secrets {
        override fun get(name: String) = value
        override fun set(name: String, value: String?) = Unit
    }

    companion object {
        const val MODE = "mode"
        private const val UB_ORG = 6606
        private const val FIND_LINK = """(function(){var hit='';function walk(r){r.querySelectorAll('*').forEach(function(e){
            if(hit)return;var s=(e.value||'')+' '+(e.href||'')+' '+(e.children.length?'':(e.textContent||''));
            var m=s.match(/(https?|webcal):\/\/[^\s"'<]*feed\.ics\?[^\s"'<]*/i);if(m){hit=m[0];return}
            if(e.shadowRoot)walk(e.shadowRoot);if(e.tagName==='IFRAME'){try{if(e.contentDocument)walk(e.contentDocument)}catch(x){}}})}
            walk(document);return hit})()"""
    }
}
