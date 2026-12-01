package com.ramia.app

import android.os.Bundle
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.moussaram.jarvis.ui.theme.RamColors
import com.moussaram.jarvis.ui.theme.RamTypography
import com.ramia.phone.PublicUrlPolicy
import kotlinx.coroutines.launch
import java.io.ByteArrayInputStream
import java.net.URI

/** Isolated WebView for user-led browsing. It does not automate sites or log into accounts. */
class WebAgentActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme(colorScheme = darkColorScheme(primary = RamColors.TerminalCyan, onSurface = RamColors.TerminalGreen, onBackground = RamColors.TerminalGreen), typography = RamTypography) { ControlledWebScreen(intent.getStringExtra("initial_target").orEmpty(), onBack = ::finish) } }
    }
}

@Composable
private fun ControlledWebScreen(initialTarget: String, onBack: () -> Unit) {
    var query by remember { mutableStateOf(initialTarget) }
    var address by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Navigation dans un navigateur intégré isolé. Les clics et saisies sont manuels.") }
    val visited = remember { mutableStateListOf<String>() }
    var webView by remember { mutableStateOf<WebView?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(initialTarget, webView) {
        if (initialTarget.isNotBlank() && webView != null) {
            val parsed = runCatching { URI(initialTarget) }.getOrNull()
            val url = if (parsed != null && parsed.scheme == "https" && parsed.host != null) initialTarget
                else "https://html.duckduckgo.com/html/?q=" + java.net.URLEncoder.encode(initialTarget, "UTF-8")
            val validated = PublicUrlPolicy.validateHttps(url)
            if (validated == null) status = "Navigation bloquée : l’adresse n’est pas HTTPS publique."
            else { address = validated; webView?.loadUrl(validated) }
        }
    }
    DisposableEffect(Unit) { onDispose {
        webView?.stopLoading(); webView?.clearHistory(); webView?.clearCache(true); webView?.destroy(); webView = null
        android.webkit.CookieManager.getInstance().removeAllCookies(null)
        android.webkit.CookieManager.getInstance().flush()
        android.webkit.WebStorage.getInstance().deleteAllData()
    } }
    Column(Modifier.fillMaxSize().background(Color(0xFF070B12)).safeDrawingPadding().padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Rounded.ArrowBack, "Retour", tint = RamColors.TerminalCyan) }
            Text("AGENT WEB", color = RamColors.TerminalGreen, style = MaterialTheme.typography.titleMedium)
        }
        Text(status, color = RamColors.TerminalGreen.copy(alpha = 0.78f), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(query, { query = it }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Recherche ou adresse HTTPS") })
            IconButton(onClick = {
                val raw = query.trim()
                if (raw.isNotEmpty()) {
                    val target = runCatching { URI(raw) }.getOrNull()
                    val url = if (target != null && target.scheme == "https" && target.host != null) raw
                        else "https://html.duckduckgo.com/html/?q=" + java.net.URLEncoder.encode(raw, "UTF-8")
                    scope.launch {
                        val validated = PublicUrlPolicy.validateHttps(url)
                        if (validated == null) status = "Navigation bloquée : l’adresse n’est pas HTTPS publique."
                        else { address = validated; webView?.loadUrl(validated) }
                    }
                }
            }) { Icon(Icons.Rounded.Search, "Rechercher", tint = Color(0xFF45DDF4)) }
        }
        Text("Cette session n’utilise pas les cookies du navigateur personnel. JavaScript est désactivé. RAM ne lit, ne résume ni ne soumet aucun formulaire.", color = RamColors.TerminalGreen.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(8.dp))
        AndroidView(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            factory = { ctx ->
                WebView(ctx).apply {
                    settings.javaScriptEnabled = false
                    settings.domStorageEnabled = false
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.setSupportMultipleWindows(false)
                    CookieManagerCompat.removeAll(this)
                    webViewClient = object : WebViewClient() {
                        override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                            val target = request?.url?.toString() ?: return true
                            if (request.url.scheme != "https") return true
                            scope.launch {
                                val validated = PublicUrlPolicy.validateHttps(target)
                                if (validated == null) status = "Navigation bloquée : destination privée ou non HTTPS."
                                else webView?.loadUrl(validated)
                            }
                            return true
                        }
                        override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                            val target = request?.url?.toString() ?: return blockedWebResponse()
                            return if (PublicUrlPolicy.validateHttpsBlocking(target) == null) blockedWebResponse() else null
                        }
                        override fun onPageFinished(view: WebView?, url: String?) {
                            if (url != null) {
                                address = url
                                if (visited.lastOrNull() != url) visited.add(url)
                                status = "Page ouverte dans cette session."
                            }
                        }
                    }
                    webView = this
                }
            },
            update = { webView = it },
        )
        Text("Pages visitées dans cette session (${visited.size})", color = RamColors.TerminalCyan, style = MaterialTheme.typography.labelMedium)
        LazyColumn(Modifier.heightIn(max = 72.dp)) { items(visited.takeLast(8)) { Text(it, color = RamColors.TerminalGreen.copy(alpha = 0.78f), style = MaterialTheme.typography.labelSmall, maxLines = 1) } }
    }
}

private object CookieManagerCompat {
    fun removeAll(view: WebView) {
        android.webkit.CookieManager.getInstance().removeAllCookies(null)
        android.webkit.CookieManager.getInstance().flush()
    }
}

private fun blockedWebResponse() = WebResourceResponse(
    "text/plain", "UTF-8", 403, "Blocked by RAM IA URL policy",
    mapOf("Cache-Control" to "no-store"),
    ByteArrayInputStream("Navigation bloquée par la politique de sécurité RAM IA.".toByteArray())
)
