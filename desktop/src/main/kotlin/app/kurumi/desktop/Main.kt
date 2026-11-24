package app.kurumi.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.awt.SwingPanel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import app.kurumi.core.auth.AuthRequiredException
import app.kurumi.core.auth.TokenProvider
import app.kurumi.core.drive.DriveApi
import app.kurumi.core.drive.DriveCallExecutor
import app.kurumi.core.metadata.AniListClient
import app.kurumi.core.metadata.MetadataService
import app.kurumi.core.metadata.PublicFallbackClient
import app.kurumi.core.metadata.TmdbClient
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.repository.LibraryRepository
import app.kurumi.core.repository.ScanState
import app.kurumi.core.ui.DetailsUiState
import app.kurumi.core.ui.LibraryViewModel
import app.kurumi.core.ui.SettingsViewModel
import app.kurumi.desktop.data.JsonLibraryLocalDataSource
import app.kurumi.desktop.player.DesktopVlcPlayerController
import app.kurumi.desktop.player.LocalDriveStreamProxy
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.util.Locale

private val KurumiDarkScheme = darkColorScheme(
    primary = Color(0xFFE040FB),
    onPrimary = Color(0xFF12071F),
    secondary = Color(0xFFF48FB1),
    background = Color(0xFF0E0918),
    surface = Color(0xFF140D22),
    surfaceVariant = Color(0xFF1A112B),
)

private enum class DesktopTab {
    HOME,
    LIBRARY,
    SETTINGS,
    PLAYER,
}

fun main() = application {
    val localStore = remember { JsonLibraryLocalDataSource() }
    val tokenProvider = remember {
        object : TokenProvider {
            override suspend fun accessToken(forceRefresh: Boolean): String {
                val tok = localStore.accessTokenFlow.value.ifBlank {
                    System.getenv("KURUMI_DRIVE_TOKEN").orEmpty()
                }
                if (tok.isBlank()) throw AuthRequiredException("Add a Google Drive OAuth access token in Settings.")
                return tok
            }
        }
    }
    val httpClient = remember { HttpClient(OkHttp) }
    val driveExecutor = remember { DriveCallExecutor(tokenProvider) }
    val driveApi = remember { DriveApi(httpClient, driveExecutor) }
    val tmdbClient = remember {
        TmdbClient(
            engineClient = httpClient,
            tokenProvider = { localStore.tmdbToken.value },
            languageProvider = { localStore.metadataLanguage.value },
        )
    }
    val metadataService = remember {
        MetadataService(
            tmdb = tmdbClient,
            anilist = AniListClient(httpClient),
            fallback = PublicFallbackClient(httpClient),
        )
    }
    val repository = remember {
        LibraryRepository(
            drive = driveApi,
            local = localStore,
            metadata = metadataService,
            defaultRootFolderName = localStore.rootFolderName,
            scanHints = app.kurumi.core.repository.ScanHints(java.io.File(System.getProperty("user.home"), ".kurumi/drive-index")),
        )
    }
    val streamProxy = remember { LocalDriveStreamProxy(tokenProvider) }
    val playerController = remember { DesktopVlcPlayerController(streamProxy, repository) }
    val libraryVm = remember { LibraryViewModel(repository) }
    val settingsVm = remember { SettingsViewModel(repository, localStore) }

    DisposableEffect(Unit) {
        onDispose {
            playerController.close()
            streamProxy.close()
            httpClient.close()
        }
    }

    Window(
        onCloseRequest = ::exitApplication,
        title = "Kurumi Desktop — Google Drive Media Center",
        state = rememberWindowState(width = 1280.dp, height = 800.dp),
    ) {
        MaterialTheme(colorScheme = KurumiDarkScheme) {
            KurumiDesktopApp(
                localStore = localStore,
                libraryVm = libraryVm,
                settingsVm = settingsVm,
                playerController = playerController,
            )
        }
    }
}

@Composable
private fun KurumiDesktopApp(
    localStore: JsonLibraryLocalDataSource,
    libraryVm: LibraryViewModel,
    settingsVm: SettingsViewModel,
    playerController: DesktopVlcPlayerController,
) {
    var currentTab by remember { mutableStateOf(DesktopTab.HOME) }
    val libraryState by libraryVm.state.collectAsState()

    Surface(
        color = MaterialTheme.colorScheme.background,
        modifier = Modifier.fillMaxSize(),
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surface,
                modifier = Modifier.fillMaxHeight(),
            ) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "KURUMI",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                )
                Spacer(Modifier.height(16.dp))
                NavigationRailItem(
                    selected = currentTab == DesktopTab.HOME,
                    onClick = { currentTab = DesktopTab.HOME },
                    icon = { Icon(Icons.Filled.Home, contentDescription = "Home") },
                    label = { Text("Home") },
                )
                NavigationRailItem(
                    selected = currentTab == DesktopTab.LIBRARY,
                    onClick = { currentTab = DesktopTab.LIBRARY },
                    icon = { Icon(Icons.Filled.VideoLibrary, contentDescription = "Library") },
                    label = { Text("Library") },
                )
                NavigationRailItem(
                    selected = currentTab == DesktopTab.SETTINGS,
                    onClick = { currentTab = DesktopTab.SETTINGS },
                    icon = { Icon(Icons.Filled.Settings, contentDescription = "Settings") },
                    label = { Text("Settings") },
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            ) {
                when (currentTab) {
                    DesktopTab.HOME, DesktopTab.LIBRARY -> {
                        DesktopLibraryPane(
                            libraryVm = libraryVm,
                            onPlay = { fileId, title ->
                                playerController.play(fileId, title)
                                currentTab = DesktopTab.PLAYER
                            },
                            onOpenSettings = { currentTab = DesktopTab.SETTINGS },
                        )
                    }
                    DesktopTab.SETTINGS -> {
                        DesktopSettingsPane(
                            localStore = localStore,
                            settingsVm = settingsVm,
                        )
                    }
                    DesktopTab.PLAYER -> {
                        DesktopPlayerPane(
                            controller = playerController,
                            onBack = {
                                playerController.persistProgress()
                                currentTab = DesktopTab.HOME
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopLibraryPane(
    libraryVm: LibraryViewModel,
    onPlay: (String, String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val state by libraryVm.state.collectAsState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Kurumi Media Library (${state.items.size})",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = libraryVm::updateSearchQuery,
                    placeholder = { Text("Search movies, series, genres…") },
                    singleLine = true,
                    modifier = Modifier.width(320.dp),
                )
                Button(onClick = libraryVm::scanAll) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Drive")
                }
            }
        }

        when (val scan = state.scanState) {
            ScanState.Idle -> Unit
            is ScanState.Scanning -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Scanning ${scan.sectionName} (${scan.foldersVisited} folders · ${scan.videosFound} videos)…")
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
            is ScanState.EnrichingMetadata -> {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text("Matching metadata: ${scan.currentTitle} (${scan.completed}/${scan.total})")
                    LinearProgressIndicator(
                        progress = { scan.completed.toFloat() / scan.total.coerceAtLeast(1).toFloat() },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
            is ScanState.Error -> {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(scan.message, modifier = Modifier.weight(1f))
                        OutlinedButton(onClick = onOpenSettings) { Text("Configure Token") }
                    }
                }
            }
        }

        if (state.continueWatching.isNotEmpty()) {
            Text("Continue Watching", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                state.continueWatching.take(4).forEach { cw ->
                    Card(
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                        modifier = Modifier
                            .width(240.dp)
                            .clickable { onPlay(cw.playFileId, cw.playTitle) },
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(cw.item.title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(cw.cardSubtitle, style = MaterialTheme.typography.labelSmall)
                            Spacer(Modifier.height(6.dp))
                            LinearProgressIndicator(
                                progress = { cw.progress.fraction },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                }
            }
        }

        LazyColumn(
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(state.items, key = { it.item.id }) { entry ->
                DesktopMediaRow(
                    entry = entry,
                    onPlay = {
                        val details = DetailsUiState(entry = entry, progressByFileId = state.progressByFileId)
                        val target = details.primaryPlayTarget ?: return@DesktopMediaRow
                        onPlay(target.driveFileId, target.displayTitle)
                    },
                )
            }
        }
    }
}

@Composable
private fun DesktopMediaRow(
    entry: MediaItemWithSeasons,
    onPlay: () -> Unit,
) {
    val item = entry.item
    Card(
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = buildString {
                        append(item.title)
                        item.year?.let { append(" ($it)") }
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = buildString {
                        append(item.type.displayName)
                        if (item.isSeries) append(" · ${entry.seasonCount} seasons · ${entry.episodeCount} episodes")
                        item.rating?.let { append(" · ★ %.1f".format(Locale.US, it)) }
                        if (item.genres.isNotEmpty()) append(" · ${item.genres.take(3).joinToString(", ")}")
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
                item.overview?.let { ov ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = ov,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Spacer(Modifier.width(16.dp))
            Button(onClick = onPlay) {
                Icon(Icons.Filled.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Play")
            }
        }
    }
}

@Composable
private fun DesktopSettingsPane(
    localStore: JsonLibraryLocalDataSource,
    settingsVm: SettingsViewModel,
) {
    val state by settingsVm.state.collectAsState()
    val currentToken by localStore.accessTokenFlow.collectAsState()
    var tokenDraft by remember(currentToken) { mutableStateOf(currentToken) }
    var tmdbDraft by remember(state.tmdbToken) { mutableStateOf(state.tmdbToken) }
    var langDraft by remember(state.metadataLanguage) { mutableStateOf(state.metadataLanguage) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text("Desktop Settings", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)

        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("Google Drive OAuth Access Token (drive.readonly)", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = tokenDraft,
                    onValueChange = { tokenDraft = it },
                    label = { Text("Bearer Access Token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                Text("TMDB Read Token / API Key (Optional)", fontWeight = FontWeight.Bold)
                OutlinedTextField(
                    value = tmdbDraft,
                    onValueChange = { tmdbDraft = it },
                    label = { Text("TMDB Token") },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = langDraft,
                    onValueChange = { langDraft = it },
                    label = { Text("Metadata Language (en-US, ja-JP, ka-GE)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Button(
                        onClick = {
                            localStore.setAccessToken(tokenDraft)
                            settingsVm.saveTmdbToken(tmdbDraft)
                            settingsVm.saveMetadataLanguage(langDraft)
                        },
                    ) {
                        Text("Save Settings")
                    }
                    OutlinedButton(onClick = settingsVm::scanAll) {
                        Text("Full Library Re-scan")
                    }
                }
            }
        }
    }
}

@Composable
private fun DesktopPlayerPane(
    controller: DesktopVlcPlayerController,
    onBack: () -> Unit,
) {
    val state by controller.state.collectAsState()
    val vlcComponent = controller.mediaPlayerComponent

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(
                    text = state.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                )
            }
            OutlinedButton(onClick = controller::openInExternalPlayer) {
                Icon(Icons.Filled.OpenInNew, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Open Stream in External VLC / Browser")
            }
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentAlignment = Alignment.Center,
        ) {
            if (vlcComponent != null) {
                SwingPanel(
                    background = Color.Black,
                    modifier = Modifier.fillMaxSize(),
                    factory = { vlcComponent },
                )
            } else {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        "Local HTTP Range Stream Ready: ${state.streamUrl}",
                        color = Color.White,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        "Install 64-bit VLC on Windows for embedded vlcj canvas playback, or click below to open the authenticated local stream URL.",
                        color = Color(0xFFBDBDBD),
                    )
                    Button(onClick = controller::openInExternalPlayer) {
                        Text("Launch in External Player")
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IconButton(onClick = controller::togglePlayPause) {
                Icon(
                    if (state.isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = "Play/Pause",
                    tint = Color.White,
                )
            }
            val dur = state.durationMs.coerceAtLeast(1L).toFloat()
            val pos = state.positionMs.coerceIn(0L, state.durationMs.coerceAtLeast(1L)).toFloat()
            Slider(
                value = pos,
                onValueChange = { controller.seekTo(it.toLong()) },
                valueRange = 0f..dur,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
