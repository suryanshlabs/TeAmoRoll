package dev.teamoroll.android.feature.web

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Environment
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.teamoroll.android.core.database.BrowserBookmarkEntity
import dev.teamoroll.android.core.database.BrowserHistoryEntity
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing
import dev.teamoroll.android.core.network.PrivacyPrefs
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
        val parsed = runCatching { Uri.parse(url) }.getOrNull()
        val host = parsed?.host?.lowercase().orEmpty()
        if (isHostBlocked(url)) return true
        val path = parsed?.path?.lowercase().orEmpty()
        return blockedPathParts.any { path.contains(it) }
    }

    fun isHostBlocked(url: String?): Boolean {
        if (url.isNullOrBlank()) return false
        if (!PrivacyPrefs.adBlockEnabled) return false
        val host = runCatching { Uri.parse(url).host }.getOrNull()?.lowercase().orEmpty()
        if (host.isEmpty()) return false
        if (blockedHostSuffixes.any { host == it || host.endsWith(".$it") }) return true
        return PrivacyPrefs.isHostBlocked(host)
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

    /** Build the cosmetic JS from the enabled toggle and user-picked selectors. */
    fun cosmeticScript(): String {
        if (!PrivacyPrefs.cosmeticEnabled) return ""
        val extra = PrivacyPrefs.cosmeticSelectors.joinToString(",") { selector ->
            runCatching { org.json.JSONObject.quote(selector) }.getOrDefault("\"\"")
        }
        val hide = if (extra.isBlank()) "" else
            "try { document.querySelectorAll([$extra].join(',')).forEach(function(el){ el.style.display='none'; el.setAttribute('data-teamoroll-hidden','1'); }); } catch (e) {}"
        return COSMETIC_JS + "\n(function(){ $hide })();"
    }

    /** Detect an HLS URL on the current page and hand it to the player. */
    const val FIND_HLS_JS = """
        (function() {
          try {
            var found = '';
            document.querySelectorAll('video, source').forEach(function(el) {
              if (found) return;
              var src = el.currentSrc || el.src || '';
              if (src.indexOf('.m3u8') >= 0) found = src;
            });
            if (!found) {
              var html = document.documentElement ? document.documentElement.innerHTML : '';
              var match = html.match(/https?:\/\/[^"'\s<>\\]+\.m3u8[^"'\s<>\\]*/);
              if (match) found = match[0];
            }
            if (!found && location.href.indexOf('.m3u8') >= 0) found = location.href;
            if (window.TeAmoPlayer) window.TeAmoPlayer.found(found);
          } catch (e) {
            if (window.TeAmoPlayer) window.TeAmoPlayer.found('');
          }
        })();
    """

    /** Long-press element picker. The next tap returns a CSS selector to the app. */
    const val PICKER_JS = """
        (function() {
          try {
            if (window.__teamoPicker) return;
            window.__teamoPicker = true;
            function selectorFor(el) {
              if (!el || !el.tagName) return '';
              if (el.id) return '#' + el.id;
              var cls = (el.className && typeof el.className === 'string') ? el.className.trim().split(/\s+/).slice(0, 2) : [];
              if (cls.length) return el.tagName.toLowerCase() + '.' + cls.join('.');
              var path = [];
              while (el && el.nodeType === 1 && path.length < 4) {
                var index = el.parentNode ? Array.prototype.indexOf.call(el.parentNode.children, el) + 1 : 1;
                path.unshift(el.tagName.toLowerCase() + ':nth-child(' + index + ')');
                el = el.parentElement;
              }
              return path.join(' > ');
            }
            function onOver(e) { try { e.target.style.outline = '2px solid #ff4081'; } catch (x) {} }
            function onClick(e) {
              e.preventDefault();
              e.stopPropagation();
              var el = e.target;
              var sel = selectorFor(el);
              try { el.style.outline = ''; } catch (x) {}
              document.removeEventListener('mouseover', onOver, true);
              document.removeEventListener('click', onClick, true);
              window.__teamoPicker = false;
              if (window.TeAmoPicker) window.TeAmoPicker.pick(sel);
            }
            document.addEventListener('mouseover', onOver, true);
            document.addEventListener('click', onClick, true);
          } catch (e) {}
        })();
    """
}

private data class BrowserTab(
    val id: Int,
    var url: String,
    var title: String,
)

private fun normalizeInput(raw: String): String? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    if (trimmed.startsWith("https://")) return trimmed
    if (trimmed.startsWith("http://")) return trimmed.replaceFirst("http://", "https://")
    val looksLikeUrl = !trimmed.contains(" ") && trimmed.contains(".")
    return if (looksLikeUrl) "https://$trimmed" else "https://duckduckgo.com/?q=${Uri.encode(trimmed)}"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebBrowserRoute(
    onBack: () -> Unit,
    initialUrl: String?,
    onOpenPlayer: (String, String) -> Unit = { _, _ -> },
    viewModel: BrowserViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
    val history by viewModel.history.collectAsStateWithLifecycle()
    val rawStart = initialUrl?.takeIf { it.isNotBlank() } ?: "https://duckduckgo.com"
    val safeStart = normalizeInput(rawStart) ?: "https://duckduckgo.com"
    PrivacyPrefs.init(context)

    val tabs = remember { mutableStateListOf(BrowserTab(1, safeStart, "New tab")) }
    var activeTabId by remember { mutableIntStateOf(1) }
    var nextTabId by remember { mutableIntStateOf(2) }
    var currentUrl by remember { mutableStateOf(safeStart) }
    var currentTitle by remember { mutableStateOf("") }
    var urlInput by remember { mutableStateOf(safeStart) }
    var loading by remember { mutableStateOf(true) }
    var progress by remember { mutableIntStateOf(0) }
    var canGoBack by remember { mutableStateOf(false) }
    var canGoForward by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var incognito by remember { mutableStateOf(false) }
    var desktopMode by remember { mutableStateOf(false) }
    var adBlockOn by remember { mutableStateOf(PrivacyPrefs.adBlockEnabled) }
    var cosmeticOn by remember { mutableStateOf(PrivacyPrefs.cosmeticEnabled) }
    var showTabs by remember { mutableStateOf(false) }
    var showBookmarks by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var desktopCounter by remember { mutableIntStateOf(0) }
    val activity = remember(context) { context as? android.app.Activity }
    val activeTab = tabs.firstOrNull { it.id == activeTabId } ?: tabs.first()

    fun loadUrl(raw: String) {
        val url = normalizeInput(raw) ?: return
        if (!url.startsWith("https://")) {
            errorText = "Only https:// pages load in this WebView."
            return
        }
        errorText = null
        urlInput = url
        currentUrl = url
        activeTab.url = url
        webViewRef?.loadUrl(url)
    }

    fun switchTab(tab: BrowserTab) {
        activeTabId = tab.id
        currentUrl = tab.url
        urlInput = tab.url
        currentTitle = tab.title
        webViewRef?.loadUrl(tab.url)
    }

    fun closeTab(tab: BrowserTab) {
        if (tabs.size <= 1) return
        val index = tabs.indexOfFirst { it.id == tab.id }
        tabs.remove(tab)
        if (tab.id == activeTabId) {
            val next = tabs.getOrNull(index.coerceAtMost(tabs.lastIndex)) ?: tabs.first()
            switchTab(next)
        }
    }

    fun newTab() {
        if (tabs.size >= 5) {
            message = "Maximum 5 tabs are open. Close one first."
            return
        }
        val tab = BrowserTab(nextTabId++, "https://duckduckgo.com", "New tab")
        tabs.add(tab)
        switchTab(tab)
    }

    // Privacy toggles are read by the WebView network layer on every request.
    fun applyToggles(adBlock: Boolean, cosmetic: Boolean) {
        adBlockOn = adBlock
        cosmeticOn = cosmetic
        PrivacyPrefs.adBlockEnabled = adBlock
        PrivacyPrefs.cosmeticEnabled = cosmetic
        webViewRef?.reload()
    }

    WebBrowserScaffold(
        currentUrl = currentUrl,
        title = activeTab.title.ifBlank { currentTitle },
        urlInput = urlInput,
        loading = loading,
        progress = progress,
        canGoBack = canGoBack,
        canGoForward = canGoForward,
        incognito = incognito,
        desktopMode = desktopMode,
        adBlockOn = adBlockOn,
        cosmeticOn = cosmeticOn,
        tabCount = tabs.size,
        errorText = errorText,
        message = message,
        onBack = onBack,
        onUrlInputChange = { urlInput = it },
        onGo = { loadUrl(urlInput) },
        onBackPage = { if (canGoBack) webViewRef?.goBack() else onBack() },
        onForward = { webViewRef?.goForward() },
        onReload = { webViewRef?.reload() },
        onStop = { webViewRef?.stopLoading() },
        onToggleIncognito = {
            incognito = !incognito
            message = if (incognito) "Incognito on: visited pages are not saved to history." else "Incognito off."
        },
        onToggleDesktop = {
            desktopMode = !desktopMode
            desktopCounter++
            val view = webViewRef ?: return@WebBrowserScaffold
            view.settings.userAgentString = if (desktopMode) {
                "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0 Safari/537.36"
            } else {
                WebSettings.getDefaultUserAgent(context)
            }
            view.reload()
        },
        onToggleAdBlock = { applyToggles(!adBlockOn, cosmeticOn) },
        onToggleCosmetic = { applyToggles(adBlockOn, !cosmeticOn) },
        onTabs = { showTabs = true },
        onNewTab = { newTab() },
        onBookmark = {
            viewModel.addBookmark(currentUrl, currentTitle)
            message = "Bookmarked: ${currentTitle.ifBlank { currentUrl }}"
        },
        onBookmarks = { showBookmarks = true },
        onHistory = { showHistory = true },
        onPickElement = {
            val view = webViewRef
            if (view == null) {
                message = "No page is loaded."
            } else {
                view.evaluateJavascript(WebAdBlock.PICKER_JS, null)
                message = "Element picker is on: tap the element to hide it."
            }
        },
        onOpenPlayer = {
            val view = webViewRef
            if (view == null) {
                message = "No page is loaded."
            } else {
                view.evaluateJavascript(WebAdBlock.FIND_HLS_JS, null)
            }
        },
        onDismissMessage = { message = null },
    ) {
        WebViewHost(
            initialUrl = safeStart,
            onWebView = { webViewRef = it },
            onTitle = { title ->
                currentTitle = title
                activeTab.title = title
            },
            onUrlChanged = { url ->
                currentUrl = url
                urlInput = url
                activeTab.url = url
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
            onPageFinished = { url, title ->
                if (!incognito) viewModel.recordVisit(url, title)
            },
            onElementPicked = { selector ->
                PrivacyPrefs.addCosmeticSelector(selector)
                message = "Hidden element: $selector"
                webViewRef?.reload()
            },
            onPlayerFound = { url ->
                if (url.isNotBlank()) {
                    onOpenPlayer(url, currentTitle.ifBlank { "Browser stream" })
                } else {
                    message = "No HLS (.m3u8) stream URL was found on this page."
                }
            },
            activity = activity,
            desktopTrigger = desktopCounter,
            onDownloadStarted = { name -> message = "Download started: $name" },
        )
    }

    if (showTabs) {
        BrowserListDialog(
            title = "Tabs (${tabs.size}/5)",
            onDismiss = { showTabs = false },
            onNewTab = {
                newTab()
                showTabs = false
            },
        ) {
            items(tabs.toList(), key = { it.id }) { tab ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            switchTab(tab)
                            showTabs = false
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(
                            text = (if (tab.id == activeTabId) "● " else "") + tab.title.ifBlank { tab.url },
                            maxLines = 1,
                        )
                    }
                    if (tabs.size > 1) {
                        TextButton(onClick = { closeTab(tab) }) { Text("Close") }
                    }
                }
            }
        }
    }

    if (showBookmarks) {
        BrowserListDialog(title = "Bookmarks", onDismiss = { showBookmarks = false }) {
            if (bookmarks.isEmpty()) {
                item { Text("No bookmarks yet. Tap Bookmark on a page.", style = MaterialTheme.typography.bodySmall) }
            }
            items(bookmarks, key = { it.url }) { bookmark: BrowserBookmarkEntity ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(
                        onClick = {
                            loadUrl(bookmark.url)
                            showBookmarks = false
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(bookmark.title.ifBlank { bookmark.url }, maxLines = 2)
                    }
                    TextButton(onClick = { viewModel.removeBookmark(bookmark.url) }) { Text("Remove") }
                }
            }
        }
    }

    if (showHistory) {
        BrowserListDialog(
            title = "History",
            onDismiss = { showHistory = false },
            onClear = {
                viewModel.clearHistory()
                showHistory = false
            },
        ) {
            if (history.isEmpty()) {
                item { Text("No history yet.", style = MaterialTheme.typography.bodySmall) }
            }
            items(history, key = { it.id }) { entry: BrowserHistoryEntity ->
                TextButton(
                    onClick = {
                        loadUrl(entry.url)
                        showHistory = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(entry.title.ifBlank { entry.url }, maxLines = 2)
                }
            }
        }
    }
}

@Composable
private fun BrowserListDialog(
    title: String,
    onDismiss: () -> Unit,
    onClear: (() -> Unit)? = null,
    onNewTab: (() -> Unit)? = null,
    content: LazyListScope.() -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                content()
            }
        },
        confirmButton = {
            if (onNewTab != null) {
                TextButton(onClick = onNewTab) { Text("New tab") }
            } else {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
        dismissButton = {
            if (onClear != null) {
                TextButton(onClick = onClear) { Text("Clear all") }
            }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WebBrowserScaffold(
    currentUrl: String,
    title: String,
    urlInput: String,
    loading: Boolean,
    progress: Int,
    canGoBack: Boolean,
    canGoForward: Boolean,
    incognito: Boolean,
    desktopMode: Boolean,
    adBlockOn: Boolean,
    cosmeticOn: Boolean,
    tabCount: Int,
    errorText: String?,
    message: String?,
    onBack: () -> Unit,
    onUrlInputChange: (String) -> Unit,
    onGo: () -> Unit,
    onBackPage: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    onToggleIncognito: () -> Unit,
    onToggleDesktop: () -> Unit,
    onToggleAdBlock: () -> Unit,
    onToggleCosmetic: () -> Unit,
    onTabs: () -> Unit,
    onNewTab: () -> Unit,
    onBookmark: () -> Unit,
    onBookmarks: () -> Unit,
    onHistory: () -> Unit,
    onPickElement: () -> Unit,
    onOpenPlayer: () -> Unit,
    onDismissMessage: () -> Unit,
    webViewContent: @Composable () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (incognito) "Incognito · $title" else title.ifBlank { currentUrl },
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
                    .padding(horizontal = TeAmoSpacing.sm, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = onUrlInputChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Search or https:// URL") },
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                )
                TextButton(onClick = onGo) { Text("Go") }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(0.dp),
            ) {
                IconButton(onClick = onBackPage, enabled = canGoBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                }
                IconButton(onClick = onForward, enabled = canGoForward) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward")
                }
                IconButton(onClick = { if (loading) onStop() else onReload() }) {
                    Icon(Icons.Rounded.Refresh, if (loading) "Stop" else "Reload")
                }
                TextButton(onClick = onTabs) { Text("Tabs $tabCount") }
                TextButton(onClick = onNewTab) { Text("+") }
                TextButton(onClick = onBookmark) { Text("Save") }
                TextButton(onClick = onBookmarks) { Text("Marks") }
                TextButton(onClick = onHistory) { Text("History") }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TeAmoSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                FilterChip(selected = desktopMode, onClick = onToggleDesktop, label = { Text("Desktop") })
                FilterChip(selected = incognito, onClick = onToggleIncognito, label = { Text("Incognito") })
                FilterChip(selected = adBlockOn, onClick = onToggleAdBlock, label = { Text("Ad block") })
                FilterChip(selected = cosmeticOn, onClick = onToggleCosmetic, label = { Text("Cosmetic") })
                TextButton(onClick = onPickElement) { Text("Pick") }
                TextButton(onClick = onOpenPlayer) { Text("Player") }
            }
            if (loading && progress > 0) {
                LinearProgressIndicator(
                    progress = { progress / 100f },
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
            message?.let {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.sm),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onDismissMessage) { Text("OK") }
                }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                webViewContent()
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "JavascriptInterface")
@Composable
private fun WebViewHost(
    initialUrl: String,
    onWebView: (WebView?) -> Unit,
    onTitle: (String) -> Unit,
    onUrlChanged: (String) -> Unit,
    onLoading: (Boolean, Int) -> Unit,
    onHistory: (Boolean, Boolean) -> Unit,
    onError: (String?) -> Unit,
    onPageFinished: (String, String) -> Unit,
    onElementPicked: (String) -> Unit,
    onPlayerFound: (String) -> Unit,
    activity: android.app.Activity?,
    desktopTrigger: Int,
    onDownloadStarted: (String) -> Unit,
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
            // No third-party cookies.
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            // Long press starts the element picker.
            setOnLongClickListener {
                evaluateJavascript(WebAdBlock.PICKER_JS, null)
                true
            }
            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun pick(selector: String) {
                        post { onElementPicked(selector) }
                    }
                },
                "TeAmoPicker",
            )
            addJavascriptInterface(
                object {
                    @JavascriptInterface
                    fun found(url: String) {
                        post { onPlayerFound(url) }
                    }
                },
                "TeAmoPlayer",
            )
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
                val title = view?.title.orEmpty()
                onTitle(title)
                if (url != null) onPageFinished(url, title)
                val cosmetic = WebAdBlock.cosmeticScript()
                if (cosmetic.isNotBlank()) {
                    view?.evaluateJavascript(cosmetic, null)
                    view?.evaluateJavascript(WebAdBlock.WHITE_PAGE_FALLBACK_JS, null)
                }
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: android.webkit.WebResourceError?) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) onError("Page failed to load: ${error?.description ?: "network error"}")
            }
        }
        val chrome = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                super.onProgressChanged(view, newProgress)
                onLoading(newProgress < 100, newProgress)
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                super.onReceivedTitle(view, title)
                if (title != null) onTitle(title)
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
        webView.setDownloadListener { url, _, _, mimetype, _ ->
            runCatching {
                val name = Uri.parse(url).lastPathSegment?.takeIf { it.isNotBlank() } ?: "download.bin"
                val request = DownloadManager.Request(Uri.parse(url))
                    .setMimeType(mimetype)
                    .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                    .setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, name)
                val manager = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                manager.enqueue(request)
                onDownloadStarted(name)
            }.onFailure { onError("Download could not start: ${it.message ?: "error"}") }
        }
        onWebView(webView)
        webView.loadUrl(initialUrl)
        onDispose {
            webView.stopLoading()
            webView.destroy()
            onWebView(null)
        }
    }

    AndroidView(
        factory = { webView },
        modifier = Modifier.fillMaxSize().semantics { contentDescription = "Web content" },
    )
}
