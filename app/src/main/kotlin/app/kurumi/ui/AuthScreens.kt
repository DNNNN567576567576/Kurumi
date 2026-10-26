package app.kurumi.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurumi.auth.AuthState
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.KurumiRed

@Composable
fun KurumiWordmark(size: Int = 44) {
    Text(
        "KURUMI",
        color = KurumiRed,
        fontSize = size.sp,
        fontWeight = FontWeight.Black,
        letterSpacing = (size / 8).sp,
    )
}

@Composable
fun SplashScreen() {
    Box(Modifier.fillMaxSize().background(KurumiBg), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            KurumiWordmark()
            Spacer(Modifier.height(24.dp))
            CircularProgressIndicator(color = KurumiRed, strokeWidth = 2.dp)
        }
    }
}

@Composable
fun SignInScreen(
    state: AuthState.NeedsSignIn,
    onSignIn: () -> Unit,
    onConsentResult: (android.content.Intent?) -> Unit,
) {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        onConsentResult(result.data)
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF2A0306), KurumiBg, KurumiBg))),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.padding(32.dp).widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            KurumiWordmark(52)
            Text(
                "Your movies, shows and anime, streamed straight from your Google Drive.",
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    val consent = state.consent
                    if (consent != null) {
                        launcher.launch(IntentSenderRequest.Builder(consent.intentSender).build())
                    } else {
                        onSignIn()
                    }
                },
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text("Sign in with Google", fontWeight = FontWeight.SemiBold)
            }
            Text(
                "Kurumi only asks for read-only access to Drive.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.error?.let {
                Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
            }
        }
    }
}
