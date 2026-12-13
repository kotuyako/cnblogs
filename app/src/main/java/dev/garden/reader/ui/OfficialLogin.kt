package dev.garden.reader.ui

import android.webkit.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import dev.garden.reader.features.LoginRoute
import dev.garden.reader.features.loginRoute

@Suppress("SetJavaScriptEnabled")
@Composable
internal fun OfficialLogin(finish: (Boolean) -> Unit) {
    var done by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    fun exit(verify: Boolean) {
        if (done) return
        done = true
        finish(verify)
    }
    BackHandler { exit(false) }
    Column(Modifier.fillMaxSize().systemBarsPadding().imePadding()) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            TextButton({ exit(false) }) { Text("取消") }
            TextButton({ exit(true) }) { Text("完成并验证") }
        }
        Text("博客园官方登录 · account.cnblogs.com", Modifier.padding(12.dp))
        if (failed) TextButton({ failed = false; retry++ }) { Text("登录页加载失败或跳转受限，点击重试") }
        key(retry) {
            AndroidView(factory = { context ->
                WebView(context).apply {
                    settings.allowFileAccess = false
                    settings.allowContentAccess = false
                    settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    settings.cacheMode = WebSettings.LOAD_NO_CACHE
                    CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
                    webViewClient = object : WebViewClient() {
                        private fun block(url: String): Boolean = when (loginRoute(url)) {
                            LoginRoute.LOGIN -> false
                            LoginRoute.RETURN -> { exit(true); true }
                            LoginRoute.BLOCK -> { failed = true; true }
                        }
                        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                            request.isForMainFrame && block(request.url.toString())
                        override fun onPageStarted(view: WebView, url: String, icon: android.graphics.Bitmap?) {
                            if (block(url)) view.stopLoading()
                        }
                        override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                            if (request.isForMainFrame && !done) failed = true
                        }
                    }
                    loadUrl("https://account.cnblogs.com/signin?returnUrl=https%3A%2F%2Fwww.cnblogs.com%2F")
                }
            }, modifier = Modifier.weight(1f).fillMaxWidth(), onRelease = {
                it.stopLoading()
                it.webViewClient = WebViewClient()
                it.destroy()
            })
        }
    }
}
