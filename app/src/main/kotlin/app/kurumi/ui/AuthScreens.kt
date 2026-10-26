package app.kurumi.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurumi.R
import app.kurumi.auth.AuthState
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.KurumiPink
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiViolet

@Composable
fun KurumiWordmark(size: Int = 28) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Image(
            bitmap = ImageBitmap.imageResource(R.drawable.kurumi_icon_avatar),
            contentDescription = "Kurumi",
            filterQuality = FilterQuality.None,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size((size + 8).dp)
                .clip(RoundedCornerShape(8.dp))
                .border(1.5.dp, KurumiRed, RoundedCornerShape(8.dp)),
        )
        Image(
            bitmap = ImageBitmap.imageResource(R.drawable.kurumi_cat_logo),
            contentDescription = "Kurumi Logo",
            filterQuality = FilterQuality.None,
            contentScale = ContentScale.FillHeight,
            modifier = Modifier.height((size + 6).dp),
        )
    }
}

@Composable
fun SplashScreen() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF230F3D), KurumiBg, Color(0xFF090510)),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Image(
                bitmap = ImageBitmap.imageResource(R.drawable.kurumi_hero_mascot),
                contentDescription = "Kurumi — Your personal movie companion",
                filterQuality = FilterQuality.None,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .width(260.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(2.dp, KurumiRed.copy(alpha = 0.65f), RoundedCornerShape(18.dp)),
            )
            Text(
                text = "✦ Your personal movie companion ✦",
                color = KurumiPink,
                fontFamily = FontFamily.Monospace,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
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
        Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF2A1048), KurumiBg, KurumiBg))),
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
                bitmap = ImageBitmap.imageResource(R.drawable.kurumi_hero_mascot),
                contentDescription = "Kurumi",
                filterQuality = FilterQuality.None,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .height(340.dp)
                    .clip(RoundedCornerShape(18.dp))
                    .border(2.dp, KurumiRed.copy(alpha = 0.7f), RoundedCornerShape(18.dp)),
            )
            Text(
                "Small anime girl · Big movie dreams ♡",
                style = MaterialTheme.typography.labelLarge,
                color = KurumiPink,
                textAlign = TextAlign.Center,
            )
            Text(
                "Your movies, shows, and anime — streamed straight from your Google Drive.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(4.dp))
            Button(
                onClick = {
                    val consent = state.consent
                    if (consent != null) {
                        launcher.launch(IntentSenderRequest.Builder(consent.intentSender).build())
                    } else {
                        onSignIn()
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = KurumiRed,
                    contentColor = Color(0xFF12071F),
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text("✦ Sign in with Google Drive ✦", fontWeight = FontWeight.ExtraBold)
            }
            Text(
                "Kurumi only asks for read-only access to Drive.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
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
