package app.kurumi.ui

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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurumi.R
import app.kurumi.auth.AuthState
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.KurumiGradient
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.PixelFont

@Composable
fun KurumiWordmark(size: Int = 28) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Image(
            painter = painterResource(R.drawable.kurumi_icon_avatar),
            contentDescription = "Kurumi",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size((size * 1.4f).dp)
                .clip(RoundedCornerShape(10.dp))
                .border(1.5.dp, KurumiRed, RoundedCornerShape(10.dp)),
        )
        Text(
            text = "Kurumi",
            fontFamily = PixelFont,
            fontWeight = FontWeight.Bold,
            fontSize = (size * 1.1f).sp,
            style = LocalTextStyle.current.copy(brush = Brush.horizontalGradient(listOf(Color(0xFFEBC4FF), Color(0xFFE040FB), Color(0xFFB026FF)))),
        )
    }
}

@Composable
private fun GradientTitle(text: String, fontSize: Int) {
    Text(
        text = text,
        fontFamily = PixelFont,
        fontWeight = FontWeight.Bold,
        fontSize = fontSize.sp,
        textAlign = TextAlign.Center,
        style = LocalTextStyle.current.copy(brush = Brush.horizontalGradient(listOf(Color(0xFFEBC4FF), Color(0xFFE040FB), Color(0xFFB026FF)))),
    )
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
            Image(
                painter = painterResource(R.drawable.kurumi_hero_mascot),
                contentDescription = "Kurumi",
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(220.dp),
            )
            GradientTitle("Kurumi", 40)
            Text(
                text = "Your personal movie companion",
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
            Image(
                painter = painterResource(R.drawable.kurumi_hero_mascot),
                contentDescription = "Kurumi",
                contentScale = ContentScale.Fit,
                modifier = Modifier.height(260.dp),
            )
            GradientTitle("Kurumi", 44)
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
                icon = R.drawable.px_cloud,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Kurumi only asks for read-only access.",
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
