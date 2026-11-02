package app.kurumi.ui.settings

import androidx.compose.foundation.layout.statusBarsPadding

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.BuildConfig
import app.kurumi.R
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.SettingsViewModel
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.library.ScanStatusBanner
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GlassPill
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.PixelFont
import app.kurumi.ui.theme.glass
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenBrowser: () -> Unit,
    onSignOut: () -> Unit,
    vm: SettingsViewModel = koinViewModel(),
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val context = LocalContext.current

    var tmdbDraft by remember(state.tmdbToken) { mutableStateOf(state.tmdbToken) }
    var langDraft by remember(state.metadataLanguage) { mutableStateOf(state.metadataLanguage) }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = Color.Transparent,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            Text(
                "Settings",
                style = MaterialTheme.typography.titleLarge,
                fontFamily = PixelFont,
                color = KurumiText,
                modifier = Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 6.dp),
            )
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 48.dp,
                start = 16.dp,
                end = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(key = "scan_banner") {
                ScanStatusBanner(
                    scanState = state.scanState,
                    onRetry = vm::scanAll,
                )
            }

            // 1. Connected cloud account
            item(key = "account_card") {
                SettingsCard(title = "Cloud account") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Image(
                                painter = painterResource(R.drawable.kurumi_expr_happy),
                                contentDescription = "Kurumi",
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .border(1.5.dp, KurumiRed, RoundedCornerShape(12.dp)),
                            )
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Text(
                                    "Connected (read-only)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = KurumiText,
                                )
                                Text(
                                    "Root folder: ${BuildConfig.DRIVE_ROOT_FOLDER}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = KurumiTextDim,
                                )
                            }
                        }
                        GlassPill(onClick = onSignOut, modifier = Modifier.fillMaxWidth()) {
                            Spacer(Modifier.weight(1f))
                            PixelIcon(
                                painter = painterResource(R.drawable.px_logout),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Sign Out", color = KurumiText, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }

            // 2. Library Sections & Sync
            item(key = "sections_header") {
                val canScan = state.scanState == ScanState.Idle || state.scanState is ScanState.Error
                SettingsCard(title = "Library folders & sync") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GradientButton(
                                text = "Quick Sync",
                                onClick = vm::syncIncremental,
                                icon = R.drawable.px_cloud,
                                enabled = canScan,
                                modifier = Modifier.weight(1f),
                            )
                            GlassPill(
                                onClick = { if (canScan) vm.scanAll() },
                                modifier = Modifier.weight(1f),
                            ) {
                                Spacer(Modifier.weight(1f))
                                PixelIcon(
                                    painter = painterResource(R.drawable.px_reload),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    "Re-scan",
                                    color = if (canScan) KurumiText else KurumiTextDim,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Spacer(Modifier.weight(1f))
                            }
                        }

                        GlassPill(onClick = onOpenBrowser, modifier = Modifier.fillMaxWidth()) {
                            Spacer(Modifier.weight(1f))
                            PixelIcon(
                                painter = painterResource(R.drawable.px_plus),
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Add / Assign Folder from Cloud", color = KurumiText, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.weight(1f))
                        }

                        if (state.sections.isNotEmpty()) {
                            HorizontalDivider(color = KurumiEdge)
                            state.sections.forEach { section ->
                                SectionRow(
                                    section = section,
                                    onRescan = { vm.scanSection(section.folderId) },
                                    onRemove = { vm.removeSection(section.folderId) },
                                )
                            }
                        }
                    }
                }
            }

            // 3. Metadata & TMDB Settings
            item(key = "metadata_card") {
                SettingsCard(title = "Metadata (TMDB / AniList)") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(
                            "Metadata is matched automatically from AniList and public sources. Optionally add a free TMDB Read Token or API Key for multi-language metadata.",
                            style = MaterialTheme.typography.bodySmall,
                            color = KurumiTextDim,
                        )
                        OutlinedTextField(
                            value = tmdbDraft,
                            onValueChange = { tmdbDraft = it },
                            label = { Text("TMDB Read Token or v3 API Key") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(14.dp),
                            colors = kurumiFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = langDraft,
                            onValueChange = { langDraft = it },
                            label = { Text("Metadata Language (e.g. en-US, ja-JP, ka-GE)") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            colors = kurumiFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GradientButton(
                                text = "Save",
                                onClick = {
                                    vm.saveTmdbToken(tmdbDraft)
                                    vm.saveMetadataLanguage(langDraft)
                                    savedBanner = "Saved metadata settings."
                                },
                                icon = R.drawable.px_settings_cog,
                            )
                            GlassPill(onClick = vm::retryUnmatchedMetadata) {
                                PixelIcon(
                                    painter = painterResource(R.drawable.px_reload),
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(Modifier.width(8.dp))
                                Text("Match Unmatched", color = KurumiText, fontWeight = FontWeight.SemiBold)
                            }
                        }
                        savedBanner?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelSmall, color = KurumiRed)
                        }
                    }
                }
            }

            // 4. Kurumi Mascot Footer
            item(key = "mascot_footer") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp, bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        painter = painterResource(R.drawable.kurumi_sprite_standing),
                        contentDescription = "Kurumi",
                        modifier = Modifier.size(72.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Kurumi",
                        style = MaterialTheme.typography.titleMedium,
                        fontFamily = PixelFont,
                        color = KurumiText,
                    )
                    Text(
                        text = "Midnight Violet Streamer · v1.0.0",
                        style = MaterialTheme.typography.labelSmall,
                        color = KurumiTextDim,
                    )
                }
            }
        }
    }
}

@Composable
private fun kurumiFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = KurumiRed,
    unfocusedBorderColor = KurumiEdge,
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    focusedTextColor = KurumiText,
    unfocusedTextColor = KurumiText,
    focusedLabelColor = KurumiRed,
    unfocusedLabelColor = KurumiTextDim,
    cursorColor = KurumiRed,
)

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glass(RoundedCornerShape(22.dp), solid = true)
            .padding(18.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontFamily = PixelFont,
            color = KurumiText,
        )
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
private fun SectionRow(
    section: LibrarySection,
    onRescan: () -> Unit,
    onRemove: () -> Unit,
) {
    val scannedText = section.lastScannedAt?.let { ts ->
        val fmt = SimpleDateFormat("MMM d, HH:mm", Locale.US)
        "Scanned ${fmt.format(Date(ts))}"
    } ?: "Not scanned yet"

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PixelIcon(
            painter = painterResource(if (section.type.defaultEpisodic) R.drawable.px_tv else R.drawable.px_video),
            contentDescription = null,
            modifier = Modifier.size(26.dp),
        )
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = if (section.name.equals(section.type.displayName, ignoreCase = true)) {
                    section.name
                } else {
                    "${section.name} · ${section.type.displayName}"
                },
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = KurumiText,
            )
            Text(
                text = scannedText,
                style = MaterialTheme.typography.labelSmall,
                color = KurumiTextDim,
            )
        }
        GlassCircle(size = 36.dp, onClick = onRescan) {
            PixelIcon(
                painter = painterResource(R.drawable.px_reload),
                contentDescription = "Re-scan section",
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        GlassCircle(size = 36.dp, onClick = onRemove) {
            PixelIcon(
                painter = painterResource(R.drawable.px_trash),
                contentDescription = "Remove section",
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
