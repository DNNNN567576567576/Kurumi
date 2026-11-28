package app.kurumi.ui.settings

import app.kurumi.ui.res.*
import androidx.compose.foundation.layout.statusBarsPadding

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import org.jetbrains.compose.resources.imageResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import org.jetbrains.compose.resources.painterResource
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
import app.kurumi.ui.theme.navBarInset
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.glass
import app.kurumi.ui.theme.hardShadow
import app.kurumi.ui.theme.VcrKey
import app.kurumi.ui.theme.OsdText
import app.kurumi.auth.GoogleDriveAuth
import app.kurumi.core.sync.SyncManager
import app.kurumi.core.sync.SyncStatus
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.produceState
import kotlinx.coroutines.delay
import org.koin.compose.koinInject
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onOpenBrowser: () -> Unit,
    onBack: () -> Unit,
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
            Row(
                modifier = Modifier.statusBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                GlassCircle(size = 40.dp, onClick = onBack) {
                    PixelIcon(
                        painter = painterResource(Res.drawable.px_arrow_left),
                        contentDescription = "Back",
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(Modifier.width(12.dp))
                Text("Settings", style = MaterialTheme.typography.titleLarge, color = KurumiText)
            }
        },
    ) { padding ->
        LazyColumn(
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = padding.calculateBottomPadding() + 48.dp + navBarInset(),
                start = 16.dp,
                end = 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
            modifier = Modifier.padding(top = padding.calculateTopPadding()).fillMaxSize(),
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
                        VcrKey("Sign out", onSignOut, Modifier.fillMaxWidth(), painterResource(Res.drawable.px_logout), primary = false)
                    }
                }
            }

            item(key = "sync_card") { SyncCard() }

            item(key = "folders_card") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .hardShadow(3.dp, 3.dp)
                        .glass()
                        .clickable(onClick = onOpenBrowser)
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Image(imageResource(Res.drawable.nav_folder), null, Modifier.size(28.dp), filterQuality = FilterQuality.None)
                    Column(Modifier.weight(1f)) {
                        Text("Folders", style = MaterialTheme.typography.titleMedium, color = KurumiText)
                        Text("Browse your Drive and set library sections", style = MaterialTheme.typography.bodySmall, color = KurumiTextDim)
                    }
                    PixelIcon(painterResource(Res.drawable.px_chevron_right), null, Modifier.size(22.dp))
                }
            }

            // 2. Library Sections & Sync
            item(key = "sections_header") {
                val canScan = state.scanState == ScanState.Idle || state.scanState is ScanState.Error
                SettingsCard(title = "Library folders and sync") {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            GradientButton(
                                text = "Quick sync",
                                onClick = vm::syncIncremental,
                                icon = painterResource(Res.drawable.px_cloud),
                                enabled = canScan,
                                modifier = Modifier.weight(1f),
                            )
                            VcrKey(
                                label = "Re-scan",
                                onClick = { if (canScan) vm.scanAll() },
                                modifier = Modifier.weight(1f),
                                icon = painterResource(Res.drawable.px_reload),
                                primary = false,
                            )
                        }

                        VcrKey("Add folder from Drive", onOpenBrowser, Modifier.fillMaxWidth(), painterResource(Res.drawable.px_plus), primary = false)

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
                            label = { Text("TMDB read token or v3 API key") },
                            singleLine = true,
                            visualTransformation = PasswordVisualTransformation(),
                            shape = RoundedCornerShape(3.dp),
                            colors = kurumiFieldColors(),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        OutlinedTextField(
                            value = langDraft,
                            onValueChange = { langDraft = it },
                            label = { Text("Metadata language (e.g. en-US, ja-JP, ka-GE)") },
                            singleLine = true,
                            shape = RoundedCornerShape(3.dp),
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
                                icon = painterResource(Res.drawable.px_settings_cog),
                            )
                            VcrKey("Match unmatched", vm::retryUnmatchedMetadata, icon = painterResource(Res.drawable.px_reload), primary = false)
                        }
                        savedBanner?.let { msg ->
                            Text(msg, style = MaterialTheme.typography.labelSmall, color = KurumiRed)
                        }
                    }
                }
            }

            item(key = "version") {
                Text(
                    text = "Version 1.0.0",
                    style = MaterialTheme.typography.labelSmall,
                    color = KurumiTextDim,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp),
                    textAlign = TextAlign.Center,
                )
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

/** Cross-device sync of watch progress and lists through Drive's hidden app-data folder. */
@Composable
private fun SyncCard(sync: SyncManager = koinInject(), auth: GoogleDriveAuth = koinInject()) {
    val status by sync.status.collectAsStateWithLifecycle()
    val consent by auth.syncConsent.collectAsStateWithLifecycle()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
        if (auth.onSyncConsentResult(result.data)) sync.requestSync(0)
    }
    // re-render the relative time once a minute
    val now by produceState(System.currentTimeMillis()) { while (true) { delay(60_000); value = System.currentTimeMillis() } }
    val (line, isError) = when (val s = status) {
        SyncStatus.Idle -> "Not synced yet" to false
        SyncStatus.Syncing -> "Syncing…" to false
        is SyncStatus.LastSynced -> {
            val min = ((now - s.epochMs).coerceAtLeast(0) / 60_000).toInt()
            (if (min < 1) "Synced just now" else if (min < 60) "Synced $min min ago" else "Synced ${min / 60} h ago") to false
        }
        SyncStatus.NeedsPermission -> "Sync is off: allow Kurumi to keep its data in your Drive" to true
        is SyncStatus.Error -> s.message to true
    }
    SettingsCard(title = "Sync") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "Watch progress, Watchlist and Liked follow you across devices.",
                style = MaterialTheme.typography.bodySmall,
                color = KurumiTextDim,
            )
            OsdText(line, color = if (isError) KurumiRed else KurumiText)
            if (status == SyncStatus.NeedsPermission) {
                VcrKey(
                    "Turn on sync",
                    onClick = {
                        val intent = consent
                        if (intent != null) launcher.launch(IntentSenderRequest.Builder(intent.intentSender).build())
                        else sync.requestSync(0) // fetches the consent intent
                    },
                    modifier = Modifier.fillMaxWidth(),
                    icon = painterResource(Res.drawable.px_cloud),
                )
            } else {
                VcrKey(
                    "Sync now",
                    onClick = { sync.requestSync(0) },
                    modifier = Modifier.fillMaxWidth(),
                    icon = painterResource(Res.drawable.px_reload),
                    primary = false,
                    enabled = status != SyncStatus.Syncing,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .hardShadow(3.dp, 3.dp)
            .glass()
            .padding(18.dp),
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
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
            painter = painterResource(if (section.type.defaultEpisodic) Res.drawable.px_tv else Res.drawable.px_video),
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
                painter = painterResource(Res.drawable.px_reload),
                contentDescription = "Re-scan section",
                modifier = Modifier.size(18.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        GlassCircle(size = 36.dp, onClick = onRemove) {
            PixelIcon(
                painter = painterResource(Res.drawable.px_trash),
                contentDescription = "Remove section",
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
