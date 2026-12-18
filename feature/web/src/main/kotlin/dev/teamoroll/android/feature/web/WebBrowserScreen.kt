package dev.teamoroll.android.feature.web

import android.annotation.SuppressLint
import android.graphics.Color
import android.net.Uri
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import java.io.ByteArrayInputStream

/**
 * Constant cosmetic filters and network block list used by the WebView stack.
 * The list is intentionally generic (ad hosts and ad containers), not a
 * source-specific bypass.
 */
object WebAdBlock {
    val blockedHostSuffixes = listOf(
        "doubleclick.net",
        "googlesyndication.com",
        "googleadservices.com",
        "adservice.google.com",
        "amazon-adsystem.com",
        "taboola.com",
        "outbrain.com",
        "popads.net",
        "propellerads.com",
        "cpmstar.com",
        "adsterra.com",
        "onclickads.net",
        "adsystem.com",
    )

    val blockedPathParts = listOf("/ads/", "/adserver/", "/popunder", "/banner_ad")

    fun isBlocked(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        val host = runCatching { Uri.parse(url).host }.getOrNull()?.lowercase().orEmpty()
        if (blockedHostSuffixes.any { host == it || host.endsWith(".$it") }) return true
        val path = runCatching { Uri.parse(url).path }.getOrNull()?.lowercase().orEmpty()
        return blockedPathParts.any { path.contains(it) }
    }

    /** Cosmetic filters + "using an ad blocker" notice dismisser. Re-run on every page finish. */
    const val COSMETIC_JS = """
        (function() {
          try {
            var SELECTORS = [
              '[id*="ad-slot"]', '[id*="adslot"]', '[id*="banner-ad"]', '[class*="ad-banner"]',
              '[class*="adsbygoogle"]', 'iframe[src*="doubleclick"]', 'iframe[src*="googlesyndication"]',
              'iframe[src*="cpmstar"]', '[id*="google_ads"]', 'ins.adsbygoogle', 'div[id^="ad-"]'
            ];
            SELECTORS.forEach(function(sel) {
              try {
                document.querySelectorAll(sel).forEach(function(el) {
                  el.style.display = 'none';
                  el.style.height = '0px';
                  el.setAttribute('aria-hidden', 'true');
                });
              } catch (e) {}
            });
            var patterns = [/using an ad blocker/i, /ad ?block(er)? detected/i, /disable (your )?ad ?block/i, /whitelist/i];
            var all = document.querySelectorAll('div, dialog, section, p, span, button');
            all.forEach(function(el) {
              try {
                var text = (el.innerText || '').trim();
                if (text.length > 0 && text.length < 320) {
                  for (var i = 0; i < patterns.length; i++) {
                    if (patterns[i].test(text)) {
                      var box = el.closest('div[class*="modal"], div[class*="popup"], div[class*="overlay"], dialog, section') || el;
                      box.style.display = 'none';
                      var close = box.querySelector('button, [role="button"], .close, [class*="close"]');
                      if (close) { try { close.click(); } catch (e) {} }
                      break;
                    }
                  }
                }
              } catch (e) {}
            });
            var style = document.getElementById('teamoroll-adblock-style');
            if (!style) {
              style = document.createElement('style');
              style.id = 'teamoroll-adblock-style';
              style.textContent = '.adsbygoogle, ins.adsbygoogle, [id^="google_ads"], iframe[src*="cpmstar"] { display: none !important; }';
              (document.head || document.documentElement).appendChild(style);
            }
            document.documentElement.setAttribute('data-teamoroll-adblock', '1');
          } catch (e) {}
        })();
    """

    /** If the page body is blank after filters, undo aggressive hiding so the site is not broken. */
    const val WHITE_PAGE_FALLBACK_JS = """
        (function() {
          try {
            var body = document.body;
            if (!body) return;
            var text = (body.innerText || '').trim();
            if (text.length === 0 && body.children.length > 0) {
              var flooded = document.querySelectorAll('[data-teamoroll-hidden="1"]');
              flooded.forEach(function(el) { el.style.display = ''; el.removeAttribute('data-teamoroll-hidden'); });
            }
          } catch (e) {}
        })();
    """
}

data class WebBrowserState(
    val currentUrl: String = "https://github.com",
    val isLoading: Boolean = true,
    val progress: Int = 0,
)

@Composable
fun WebBrowserRoute(
    onBack: () -> Unit,
    initialUrl: String?,
) {
    val context = LocalContext.current
    val startUrl = initialUrl?.takeIf { it.isNotBlank() } ?: "https://github.com"
    val safeStart = if (startUrl.startsWith("https://")) startUrl else startUrl.replaceFirst("http://", "https://")
    var currentUrl by remember { mutableStateOf(safeStart) }
    var urlInput by remember { mutableStateOf(safeStart) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    val activity = remember(context) { context as? android.app.Activity }

    WebBrowserScreen(
        state = WebBrowserState(currentUrl = currentUrl, isLoading = loading, progress = progress),
        urlInput = urlInput,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        errorText = errorText,
        onUrlInputChange = { urlInput = it },
        onGo = { raw ->
            val url = raw.trim().let { if (it.startsWith("https://")) it else "https://$it" }
            if (url.startsWith("https://")) {
                errorText = null
                webViewRef?.loadUrl(url)
            } else {
                errorText = "Only https:// pages load in this WebView."
            }
        },
        onBackPage = {
            if (canGoBack) webViewRef?.goBack() else onBack()
        },
        onForward = { webViewRef?.goForward() },
        onReload = { webViewRef?.reload() },
        onStop = { webViewRef?.stopLoading() },
        onHome = onBack,
        onOpenExternal = { url ->
            runCatching {
                context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse(url)))
            }
        },
    ) {
        WebViewHost(
            initialUrl = safeStart,
            onWebView = { webViewRef = it },
            onUrlChanged = { url ->
                currentUrl = url
                urlInput = url
            },
            onLoading = { isLoading, percent ->
                loading = isLoading
                if (percent >= 0) progress = percent
            },
            onHistory = { back, forward ->
                canGoBack = back
                canGoForward = forward
            },
            onError = { errorText = it },
            activity = activity,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WebBrowserScreen(
    state: WebBrowserState,
    urlInput: String,
    canGoBack: Boolean,
    canGoForward: Boolean,
    errorText: String?,
    onUrlInputChange: (String) -> Unit,
    onGo: (String) -> Unit,
    onBackPage: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    onHome: () -> Unit,
    onOpenExternal: (String) -> Unit,
    webViewContent: @Composable () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        state.currentUrl,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1,
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackPage) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                ),
            )
        },
    ) { padding ->
        Column(modifier = Modifier.padding(padding).fillMaxSize()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = TeAmoSpacing.sm, vertical = TeAmoSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBackPage, enabled = canGoBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                }
                IconButton(onClick = onForward, enabled = canGoForward) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward")
                }
                IconButton(onClick = onReload) {
                    Icon(Icons.Rounded.Refresh, "Reload")
                }
                IconButton(onClick = onStop, enabled = state.isLoading) {
                    Icon(Icons.Rounded.Stop, "Stop")
                }
                IconButton(onClick = onHome) {
                    Icon(Icons.Rounded.Refresh, "Close")
                }
                Spacer(Modifier.width(TeAmoSpacing.sm))
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = onUrlInputChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("https:// URL") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        cursorColor = MaterialTheme.colorScheme.primary,
                    ),
                )
                IconButton(onClick = { onGo(urlInput) }) {
                    Text("Go", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                IconButton(onClick = { onOpenExternal(state.currentUrl) }) {
                    Text("Open", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.tertiary)
                }
            }
            if (state.isLoading && state.progress > 0) {
                LinearProgressIndicator(
                    progress = { state.progress / 100f },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.sm),
                )
            }
            errorText?.let {
                Text(
                    text = it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(horizontal = TeAmoSpacing.sm, vertical = 4.dp),
                )
            }
            Box(modifier = Modifier.fillMaxSize()) {
                webViewContent()
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun WebViewHost(
    initialUrl: String,
    onWebView: (WebView?) -> Unit,
    onUrlChanged: (String) -> Unit,
    onLoading: (Boolean, Int) -> Unit,
    onHistory: (Boolean, Boolean) -> Unit,
    onError: (String?) -> Unit,
    activity: android.app.Activity?,
) {
    val context = LocalContext.current
    val webView = remember {
        WebView(context).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            // EME/Widevine needs a real https origin and no proxy. The app never decrypts DRM.
            settings.domStorageEnabled = true
        }
    }

    DisposableEffect(Unit) {
        val client = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val url = request?.url?.toString()
                if (WebAdBlock.isBlocked(url)) {
                    return WebResourceResponse(
                        "text/plain",
                        "utf-8",
                        204,
                        "No Content",
                        emptyMap(),
                        ByteArrayInputStream(ByteArray(0)),
                    )
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                super.onPageStarted(view, url, favicon)
                if (url != null) onUrlChanged(url)
                onLoading(true, -1)
                onError(null)
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (url != null) onUrlChanged(url)
                onLoading(false, 100)
                onHistory(view?.canGoBack() == true, view?.canGoForward() == true)
                // Cosmetic filters + the "using an ad blocker" notice dismisser.
                // Re-injected on every finish, so SPA navigations are covered too.
                view?.evaluateJavascript(WebAdBlock.COSMETIC_JS, null)
                view?.evaluateJavascript(WebAdBlock.WHITE_PAGE_FALLBACK_JS, null)
            }
        }
        val chrome = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                onLoading(newProgress < 100, newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
            }

            override fun onShowCustomView(view: View?, callback: CustomViewCallback?) {
                super.onShowCustomView(view, callback)
                val host = activity ?: return
                val root = host.window.decorView as? FrameLayout ?: return
                val fullscreen = FrameLayout(host).apply {
                    setBackgroundColor(Color.BLACK)
                    addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
                }
                root.addView(fullscreen)
            }

            override fun onHideCustomView() {
                super.onHideCustomView()
                val host = activity ?: return
                val root = host.window.decorView as? FrameLayout ?: return
                root.removeViewAt(root.childCount - 1)
            }

            override fun onJsAlert(view: WebView?, url: String?, message: String?, result: android.webkit.JsResult?): Boolean {
                result?.confirm()
                return true
            }
        }
        webView.webViewClient = client
        webView.webChromeClient = chrome
        onWebView(webView)
        webView.loadUrl(initialUrl)
        onDispose {
            webView.stopLoading()
            onWebView(null)
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier.fillMaxSize().semantics { contentDescription = "Web content" },
    )
}
