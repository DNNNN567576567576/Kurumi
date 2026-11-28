package app.kurumi.desktop.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurumi.desktop.auth.DesktopTokenProvider
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.px_cloud
import app.kurumi.ui.theme.GlitchTitle
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiError
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.OsdText
import app.kurumi.ui.theme.VcrKey
import app.kurumi.ui.theme.glass
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource

@Composable
fun SignInGate(auth: DesktopTokenProvider) {
    val scope = rememberCoroutineScope()
    var waiting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var job by remember { mutableStateOf<Job?>(null) }
    val configured = auth.isConfigured

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(32.dp).widthIn(max = 460.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            GlitchTitle("Kurumi", MaterialTheme.typography.displayLarge.copy(fontSize = 84.sp, lineHeight = 92.sp), KurumiRed)
            OsdText("MIDNIGHT VIDEO", KurumiTextDim)
            Text(
                "Your movies, shows and anime, streamed straight from your Google Drive.",
                style = MaterialTheme.typography.bodyMedium, color = KurumiTextDim, textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))

            if (!configured) {
                Column(Modifier.fillMaxWidth().glass().padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OsdText("NOT SET UP", KurumiError)
                    Text(
                        "Google sign-in isn't configured in this build. Add desktopOAuthClientId and " +
                            "desktopOAuthClientSecret to local.properties and rebuild.",
                        style = MaterialTheme.typography.bodySmall, color = KurumiText,
                    )
                }
            }

            if (waiting) {
                CircularProgressIndicator(color = KurumiRed, trackColor = KurumiEdge, strokeWidth = 2.5.dp)
                OsdText("Waiting for your browser…", KurumiRed)
                VcrKey("Cancel", onClick = { job?.cancel(); waiting = false }, primary = false, modifier = Modifier.focusRing().handCursor())
            } else {
                VcrKey(
                    label = "Sign in with Google",
                    enabled = configured,
                    icon = painterResource(Res.drawable.px_cloud),
                    modifier = Modifier.fillMaxWidth().focusRing().handCursor(),
                    onClick = {
                        error = null
                        waiting = true
                        job = scope.launch {
                            auth.signIn().onFailure { error = it.message ?: "Sign-in failed." }
                            waiting = false
                        }
                    },
                )
                Text(
                    "Read-only access to your Drive, plus a private Kurumi folder for syncing progress",
                    style = MaterialTheme.typography.bodySmall, color = KurumiTextDim, textAlign = TextAlign.Center,
                )
            }
            error?.let {
                Text(it, color = KurumiError, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        }
    }
}
