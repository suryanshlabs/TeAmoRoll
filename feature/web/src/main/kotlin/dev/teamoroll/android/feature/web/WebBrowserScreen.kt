package dev.teamoroll.android.feature.web

import android.annotation.SuppressLint
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.OpenInBrowser
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.teamoroll.android.core.designsystem.theme.TeAmoSpacing

data class WebBrowserState(
    val currentUrl: String = "https://github.com",
    val webViewUrl: String = "",
    val isLoading: Boolean = true,
    val progress: Int = 0,
    val canGoBack: Boolean = false,
    val canGoForward: Boolean = false,
)

@Composable
fun WebBrowserRoute(
    onBack: () -> Unit,
    initialUrl: String?,
) {
    val state = remember {
        WebBrowserState(
            currentUrl = initialUrl?.takeIf { it.isNotBlank() } ?: "https://github.com",
        )
    }
    var urlInput by remember { mutableStateOf(state.currentUrl) }
    WebBrowserScreen(
        state = state,
        urlInput = urlInput,
        onUrlInputChange = { urlInput = it },
        onGo = { },
        onBack = { },
        onForward = { },
        onReload = { },
        onStop = { },
        onHome = { },
        onOpenExternal = { url -> },
        onBackPage = onBack,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WebBrowserScreen(
    state: WebBrowserState,
    urlInput: String,
    onUrlInputChange: (String) -> Unit,
    onGo: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onReload: () -> Unit,
    onStop: () -> Unit,
    onHome: () -> Unit,
    onOpenExternal: (String) -> Unit,
    onBackPage: () -> Unit,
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
                IconButton(onClick = onBack, enabled = state.canGoBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                }
                IconButton(onClick = onForward, enabled = state.canGoForward) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowForward, "Forward")
                }
                IconButton(onClick = onReload, enabled = state.isLoading) {
                    Icon(Icons.Rounded.Refresh, "Reload")
                }
                IconButton(onClick = onStop, enabled = state.isLoading) {
                    Icon(Icons.Rounded.Stop, "Stop")
                }
                IconButton(onClick = onHome) {
                    Icon(Icons.Outlined.Home, "Home")
                }
                Spacer(Modifier.width(TeAmoSpacing.sm))
                OutlinedTextField(
                    value = urlInput,
                    onValueChange = onUrlInputChange,
                    modifier = Modifier.weight(1f),
                    placeholder = { Text("Enter URL") },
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
                    Text(
                        "Go",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                IconButton(onClick = { onOpenExternal(state.currentUrl) }) {
                    Icon(Icons.Outlined.OpenInBrowser, "Open externally")
                }
            }

            if (state.isLoading && state.progress > 0) {
                LinearProgressIndicator(
                    progress = { state.progress / 100f },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = TeAmoSpacing.sm),
                )
            }

            Box(modifier = Modifier.fillMaxSize()) {
                if (state.isLoading && state.progress <= 0) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.Center),
                        strokeWidth = 3.dp,
                    )
                } else {
                    SimpleWebView(url = state.webViewUrl)
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SimpleWebView(url: String?) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val webView = remember {
        WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.cacheMode = WebSettings.LOAD_DEFAULT
            settings.loadWithOverviewMode = true
            settings.useWideViewPort = true
            settings.setSupportZoom(true)
            settings.builtInZoomControls = true
            settings.displayZoomControls = false
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
            setWebViewClient(object : WebViewClient() {})
            loadUrl(url ?: "about:blank")
        }
    }
    DisposableEffect(Unit) {
        onDispose { webView.destroy() }
    }
    AndroidView(
        factory = { webView },
        modifier = Modifier.fillMaxSize(),
    )
}
