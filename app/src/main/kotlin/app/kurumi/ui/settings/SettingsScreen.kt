package app.kurumi.ui.settings

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.kurumi.R
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaType
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.SettingsViewModel
import app.kurumi.ui.library.ScanStatusBanner
import app.kurumi.ui.library.formatSize
import coil.Coil
import coil.annotation.ExperimentalCoilApi
import org.koin.androidx.compose.koinViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalCoilApi::class)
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
    var cacheBytes by remember { mutableLongStateOf(computeImageCacheBytes(context)) }
    var savedBanner by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(state.scanState) {
        cacheBytes = computeImageCacheBytes(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Settings",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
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

            // 1. Connected Google Drive Account
            item(key = "account_card") {
                SettingsCard(title = "Kurumi & Google Drive") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.kurumi_expr_happy),
                                contentDescription = "Kurumi",
                                filterQuality = FilterQuality.None,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(52.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(10.dp)),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Connected (drive.readonly)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    "Root folder: My Drive / Kurumi",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        OutlinedButton(onClick = onSignOut) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_logout),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Sign Out", fontFamily = FontFamily.Monospace)
                        }
                    }
                }
            }

            // 2. Library Sections & Sync
            item(key = "sections_header") {
                SettingsCard(title = "Library Folders & Sync") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Button(
                            onClick = vm::syncIncremental,
                            enabled = state.scanState == ScanState.Idle || state.scanState is ScanState.Error,
                            modifier = Modifier.weight(1f),
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_cloud),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Quick Sync", fontFamily = FontFamily.Monospace)
                        }
                        OutlinedButton(
                            onClick = vm::scanAll,
                            enabled = state.scanState == ScanState.Idle || state.scanState is ScanState.Error,
                            modifier = Modifier.weight(1f),
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_refresh),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Full Re-scan", fontFamily = FontFamily.Monospace)
                        }
                    }

                    Spacer(Modifier.height(8.dp))

                    OutlinedButton(
                        onClick = onOpenBrowser,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.pixel_plus),
                            contentDescription = null,
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Add / Assign Folder from Drive", fontFamily = FontFamily.Monospace)
                    }

                    if (state.sections.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        HorizontalDivider()
                        Spacer(Modifier.height(8.dp))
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

            // 3. Metadata & TMDB Settings
            item(key = "metadata_card") {
                SettingsCard(title = "Metadata & TMDB / AniList") {
                    Text(
                        "Anime uses AniList and Movies/TV use public fallbacks automatically. Optionally add a free TMDB Read Token or API Key for multi-language metadata.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = tmdbDraft,
                        onValueChange = { tmdbDraft = it },
                        label = { Text("TMDB Read Token or v3 API Key") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = langDraft,
                        onValueChange = { langDraft = it },
                        label = { Text("Metadata Language (e.g. en-US, ja-JP, ka-GE)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = {
                                vm.saveTmdbToken(tmdbDraft)
                                vm.saveMetadataLanguage(langDraft)
                                savedBanner = "Saved metadata settings."
                            },
                        ) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_gear),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Save", fontFamily = FontFamily.Monospace)
                        }
                        OutlinedButton(onClick = vm::retryUnmatchedMetadata) {
                            Image(
                                bitmap = ImageBitmap.imageResource(R.drawable.pixel_refresh),
                                contentDescription = null,
                                filterQuality = FilterQuality.None,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("Match Unmatched", fontFamily = FontFamily.Monospace)
                        }
                    }
                    savedBanner?.let { msg ->
                        Spacer(Modifier.height(4.dp))
                        Text(msg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                    }
                }
            }

            // 4. Image Cache Management
            item(key = "cache_card") {
                SettingsCard(title = "Poster & Image Cache") {
                    Text(
                        "Current disk usage: ${formatSize(cacheBytes)} / ${state.imageCacheLimitMb} MB limit",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(100, 250, 500, 1000).forEach { limitMb ->
                            FilterChip(
                                selected = state.imageCacheLimitMb == limitMb,
                                onClick = { vm.saveImageCacheLimitMb(limitMb) },
                                label = { Text("${limitMb}MB") },
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = {
                            val loader = Coil.imageLoader(context)
                            loader.memoryCache?.clear()
                            loader.diskCache?.clear()
                            context.cacheDir.resolve("image_cache").deleteRecursively()
                            cacheBytes = computeImageCacheBytes(context)
                        },
                    ) {
                        Image(
                            bitmap = ImageBitmap.imageResource(R.drawable.pixel_trash),
                            contentDescription = null,
                            filterQuality = FilterQuality.None,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Clear Image Cache", fontFamily = FontFamily.Monospace)
                    }
                }
            }

            // 4. Kurumi Mascot Footer
            item(key = "mascot_footer") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Image(
                        bitmap = ImageBitmap.imageResource(R.drawable.kurumi_sprite_standing),
                        contentDescription = "Kurumi",
                        filterQuality = FilterQuality.None,
                        modifier = Modifier.size(72.dp),
                    )
                    Spacer(Modifier.height(10.dp))
                    Text(
                        text = "Kurumi · Midnight Violet Streamer",
                        style = MaterialTheme.typography.labelMedium,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = "Pixel Gothic Edition v1.0.0",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = FontFamily.Monospace,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(
    title: String,
    content: @Composable () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Spacer(Modifier.height(10.dp))
            content()
        }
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
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(
            bitmap = ImageBitmap.imageResource(if (section.type.defaultEpisodic) R.drawable.pixel_tv else R.drawable.pixel_cat_head),
            contentDescription = null,
            filterQuality = FilterQuality.None,
            modifier = Modifier.size(24.dp),
        )
        Spacer(Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "${section.name} · ${section.type.displayName}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
            )
            Text(
                text = scannedText,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onRescan) {
            Image(
                bitmap = ImageBitmap.imageResource(R.drawable.pixel_refresh),
                contentDescription = "Re-scan section",
                filterQuality = FilterQuality.None,
                modifier = Modifier.size(18.dp),
            )
        }
        IconButton(onClick = onRemove) {
            Image(
                bitmap = ImageBitmap.imageResource(R.drawable.pixel_trash),
                contentDescription = "Remove section",
                filterQuality = FilterQuality.None,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

private fun computeImageCacheBytes(context: Context): Long {
    val dir = context.cacheDir.resolve("image_cache")
    if (!dir.exists()) return 0L
    return dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}
