package dev.garden.reader.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.garden.reader.account.GardenAccountSession
import dev.garden.reader.features.CommentSession
import kotlinx.coroutines.launch

@Composable
fun AccountLoginScreen(session: GardenAccountSession, onBack: () -> Unit) {
    val profile by session.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)) {
            GlassIconButton(Icons.AutoMirrored.Outlined.ArrowBack, "返回", onBack)
            Text("账号状态", style = MaterialTheme.typography.headlineLarge)
            Text("暂不开放新登录，已有登录仍可使用。")
            if (profile.checking) LinearProgressIndicator(Modifier.fillMaxWidth())
            if (CommentSession.enabled) {
                profile.message?.let { Text(it) }
                GlassButton("重新验证当前账号", { scope.launch { session.refresh() } }, enabled = !profile.checking)
                GlassButton("退出后暂不能重新登录，确认退出", { scope.launch { session.logout(); onBack() } }, enabled = !profile.checking)
            }
        }
    }
}
