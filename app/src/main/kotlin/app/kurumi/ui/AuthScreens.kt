package app.kurumi.ui

import app.kurumi.ui.res.*
import androidx.compose.ui.graphics.Color

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurumi.R
import app.kurumi.auth.AuthState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.KurumiDisplay
import app.kurumi.ui.theme.OsdText
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiTextDim

private val WordmarkShadow = Shadow(KurumiEdge, Offset(4f, 4f), blurRadius = 0f)

@Composable
fun KurumiWordmark(size: Int = 28) {
    Text(
        text = "KURUMI",
        fontFamily = KurumiDisplay,
        fontWeight = FontWeight.Normal,
        fontSize = size.sp,
        color = KurumiRed,
        style = LocalTextStyle.current.copy(shadow = WordmarkShadow),
    )
}

/** Wordmark with its tagline underneath. */
@Composable
private fun WordmarkBlock(size: Int) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        KurumiWordmark(size)
        OsdText("MIDNIGHT VIDEO", KurumiTextDim)
    }
}

@Composable
fun SplashScreen() {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            WordmarkBlock(44)
            Text(
                text = "Your movies and shows, from Google Drive",
                color = KurumiTextDim,
                style = MaterialTheme.typography.bodyMedium,
            )
            Spacer(Modifier.height(4.dp))
            CircularProgressIndicator(color = KurumiRed, strokeWidth = 2.5.dp)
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
        Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .padding(28.dp)
                .widthIn(max = 420.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            WordmarkBlock(48)
            Text(
                "Your movies, shows and anime, streamed straight from your cloud storage.",
                style = MaterialTheme.typography.bodyMedium,
                color = KurumiTextDim,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            GradientButton(
                text = "Sign in",
                onClick = {
                    val consent = state.consent
                    if (consent != null) {
                        launcher.launch(IntentSenderRequest.Builder(consent.intentSender).build())
                    } else {
                        onSignIn()
                    }
                },
                icon = painterResource(Res.drawable.px_cloud),
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Read-only access to your Drive, plus a private Kurumi folder for syncing progress.",
                style = MaterialTheme.typography.bodySmall,
                color = KurumiTextDim,
            )
            state.error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}
