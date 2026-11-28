package app.kurumi.desktop.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.repository.ScanState
import app.kurumi.desktop.AppGraph
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.nav_folder
import app.kurumi.ui.res.px_arrow_left
import app.kurumi.ui.res.px_chevron_right
import app.kurumi.ui.res.px_cloud
import app.kurumi.ui.res.px_logout
import app.kurumi.ui.res.px_plus
import app.kurumi.ui.res.px_reload
import app.kurumi.ui.res.px_settings_cog
import app.kurumi.ui.res.px_trash
import app.kurumi.ui.res.px_tv
import app.kurumi.ui.res.px_video
import app.kurumi.ui.theme.GlassCircle
import app.kurumi.ui.theme.GradientButton
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiRed
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.VcrKey
import app.kurumi.ui.theme.OsdText
import app.kurumi.ui.theme.KurumiPink
import app.kurumi.core.sync.SyncStatus
import kotlinx.coroutines.launch
import app.kurumi.ui.theme.glass
import app.kurumi.ui.theme.hardShadow
import org.jetbrains.compose.resources.imageResource
import org.jetbrains.compose.resources.painterResource
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SettingsScreen(graph: AppGraph, nav: Navigator) {
    val vm = graph.settingsVm
    val state by vm.state.collectAsState()
    val account by graph.auth.currentAccount.collectAsState()
    var tmdbDraft by remember(state.tmdbToken) { mutableStateOf(state.tmdbToken) }
    var langDraft by remember(state.metadataLanguage) { mutableStateOf(state.metadataLanguage) }
    var savedBanner by remember { mutableStateOf<String?>(null) }
    val canScan = state.scanState == ScanState.Idle || state.scanState is ScanState.Error

    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(Modifier.fillMaxSize().widthIn(max = 800.dp)) {
            Row(Modifier.padding(horizontal = 32.dp, vertical = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassCircle(40.dp, onClick = { nav.pop() }, modifier = Modifier.focusRing().handCursor()) {
                    PixelIcon(painterResource(Res.drawable.px_arrow_left), "Back", Modifier.size(22.dp))
                }
                Spacer(Modifier.width(14.dp))
                Text("Settings", style = MaterialTheme.typography.headlineMedium, color = KurumiText)
            }
            LazyColumn(
                contentPadding = PaddingValues(start = 32.dp, end = 32.dp, bottom = 48.dp),
                verticalArrangement = Arrangement.spacedBy(18.dp),
                modifier = Modifier.fillMaxSize(),
            ) {
                item("scan_banner") { ScanStatusBanner(state.scanState, onRetry = vm::scanAll) }

                item("account_card") {
                    SettingsCard("Cloud account") {
                        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            Column {
                                Text("Connected (read-only)", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = KurumiText)
                                Text(account?.email ?: "Signed in with a development token", style = MaterialTheme.typography.labelSmall, color = KurumiTextDim)
                            }
                            VcrKey(
                                "Sign out",
                                onClick = { graph.auth.signOut(); nav.resetToHome() },
                                modifier = Modifier.fillMaxWidth().focusRing().handCursor(),
                                icon = painterResource(Res.drawable.px_logout), primary = false,
                            )
                        }
                    }
                }

                item("folders_card") {
                    Row(
                        Modifier.fillMaxWidth().hardShadow(3.dp, 3.dp).focusRing().glass().handCursor()
                            .clickable { nav.push(Screen.Folders) }.padding(18.dp),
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

                item("sections_card") {
                    SettingsCard("Library folders and sync") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                GradientButton("Quick sync", vm::syncIncremental, Modifier.weight(1f).focusRing().handCursor(), painterResource(Res.drawable.px_cloud), enabled = canScan)
                                VcrKey(
                                    "Re-scan", { if (canScan) vm.scanAll() }, Modifier.weight(1f).focusRing().handCursor(),
                                    painterResource(Res.drawable.px_reload), primary = false,
                                )
                            }
                            VcrKey(
                                "Add folder from Drive", { nav.push(Screen.Folders) }, Modifier.fillMaxWidth().focusRing().handCursor(),
                                painterResource(Res.drawable.px_plus), primary = false,
                            )
                            if (state.sections.isNotEmpty()) {
                                HorizontalDivider(color = KurumiEdge)
                                state.sections.forEach { section ->
                                    SectionRow(section, { vm.scanSection(section.folderId) }, { vm.removeSection(section.folderId) })
                                }
                            }
                        }
                    }
                }

                // SYNC CARD -- the cloud sync status card goes here (wired after DesktopSync lands).
                item("sync_card") { SyncCard(graph, nav) }

                item("metadata_card") {
                    SettingsCard("Metadata (TMDB / AniList)") {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(
                                "Metadata is matched automatically from AniList and public sources. Optionally add a free TMDB Read Token or API Key for multi-language metadata.",
                                style = MaterialTheme.typography.bodySmall, color = KurumiTextDim,
                            )
                            OutlinedTextField(
                                tmdbDraft, { tmdbDraft = it }, Modifier.fillMaxWidth(), label = { Text("TMDB read token or v3 API key") },
                                singleLine = true, visualTransformation = PasswordVisualTransformation(),
                                shape = androidx.compose.foundation.shape.RoundedCornerShape(3.dp), colors = kurumiFieldColors(),
                            )
                            OutlinedTextField(
                                langDraft, { langDraft = it }, Modifier.fillMaxWidth(), label = { Text("Metadata language (e.g. en-US, ja-JP, ka-GE)") },
                                singleLine = true, shape = androidx.compose.foundation.shape.RoundedCornerShape(3.dp), colors = kurumiFieldColors(),
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                GradientButton(
                                    "Save",
                                    { vm.saveTmdbToken(tmdbDraft); vm.saveMetadataLanguage(langDraft); savedBanner = "Saved metadata settings." },
                                    Modifier.focusRing().handCursor(), painterResource(Res.drawable.px_settings_cog),
                                )
                                VcrKey("Match unmatched", vm::retryUnmatchedMetadata, Modifier.focusRing().handCursor(), painterResource(Res.drawable.px_reload), primary = false)
                            }
                            savedBanner?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = KurumiRed) }
                        }
                    }
                }

                item("version") {
                    Text(
                        "Version 1.0.0", style = MaterialTheme.typography.labelSmall, color = KurumiTextDim,
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 24.dp), textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionRow(section: LibrarySection, onRescan: () -> Unit, onRemove: () -> Unit) {
    val scanned = section.lastScannedAt?.let { "Scanned " + SimpleDateFormat("MMM d, HH:mm", Locale.US).format(Date(it)) } ?: "Not scanned yet"
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        PixelIcon(painterResource(if (section.type.defaultEpisodic) Res.drawable.px_tv else Res.drawable.px_video), null, Modifier.size(26.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                if (section.name.equals(section.type.displayName, ignoreCase = true)) section.name else "${section.name} · ${section.type.displayName}",
                style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = KurumiText,
            )
            Text(scanned, style = MaterialTheme.typography.labelSmall, color = KurumiTextDim)
        }
        GlassCircle(36.dp, onRescan, Modifier.focusRing().handCursor()) { PixelIcon(painterResource(Res.drawable.px_reload), "Re-scan section", Modifier.size(18.dp)) }
        Spacer(Modifier.width(8.dp))
        GlassCircle(36.dp, onRemove, Modifier.focusRing().handCursor()) { PixelIcon(painterResource(Res.drawable.px_trash), "Remove section", Modifier.size(18.dp)) }
    }
}

@Composable
private fun SyncCard(graph: AppGraph, nav: Navigator) {
    val sync = graph.sync
    val status by sync.status.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    androidx.compose.runtime.LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(30_000); now = System.currentTimeMillis() } }
    SettingsCard("Sync") {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (val s = status) {
                SyncStatus.Idle -> OsdText("NOT SYNCED YET", KurumiTextDim)
                SyncStatus.Syncing -> OsdText("SYNCING…", KurumiRed)
                is SyncStatus.LastSynced -> {
                    val min = ((now - s.epochMs) / 60_000).coerceAtLeast(0)
                    OsdText(
                        when { min < 1 -> "SYNCED JUST NOW"; min < 60 -> "SYNCED $min MIN AGO"; min < 1440 -> "SYNCED ${min / 60} H AGO"; else -> "SYNCED ${min / 1440} D AGO" },
                        KurumiRed,
                    )
                }
                is SyncStatus.Error -> Text(s.message, style = MaterialTheme.typography.bodySmall, color = KurumiPink)
                SyncStatus.NeedsPermission -> {
                    Text("Sign in again to turn on sync", style = MaterialTheme.typography.bodySmall, color = KurumiText)
                    VcrKey("Sign out and back in", { graph.auth.signOut(); nav.resetToHome() }, Modifier.fillMaxWidth().focusRing().handCursor(), primary = false)
                }
            }
            VcrKey("Sync now", { scope.launch { sync.syncNow() } }, Modifier.fillMaxWidth().focusRing().handCursor(),
                painterResource(Res.drawable.px_cloud), enabled = status != SyncStatus.Syncing)
        }
    }
}
