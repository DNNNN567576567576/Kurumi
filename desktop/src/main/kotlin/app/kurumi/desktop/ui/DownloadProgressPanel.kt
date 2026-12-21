package app.kurumi.desktop.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kurumi.desktop.AppGraph
import app.kurumi.desktop.MovieDownloads
import app.kurumi.desktop.MovieProgress
import app.kurumi.desktop.player.PlayRequest
import app.kurumi.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private fun bytes(n: Long): String = if (n >= 1_000_000_000)
    String.format(Locale.ROOT, "%.2f GB", n / 1e9)
else String.format(Locale.ROOT, "%.1f MB", n / 1e6)

@Composable
internal fun DownloadProgressPanel(graph: AppGraph, nav: Navigator, imdbId: String? = null) {
    if (imdbId == null && !MovieDownloads.configured) return
    var rows by remember { mutableStateOf(emptyList<MovieProgress>()) }
    var offline by remember { mutableStateOf(false) }
    var feedback by remember(imdbId) { mutableStateOf<String?>(null) }
    var requestPending by remember(imdbId) { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val library by remember(graph) { graph.repository.observeLibrary() }.collectAsState(emptyList())
    LaunchedEffect(revision) {
        if (!MovieDownloads.configured) return@LaunchedEffect
        while (true) {
            try {
                rows = MovieDownloads.progress()
                offline = false
            } catch (e: CancellationException) { throw e }
            catch (_: Exception) { offline = true }
            delay(if (rows.isEmpty()) 10000 else 3000)
        }
    }
    fun file(row: MovieProgress) = library.firstOrNull {
        val m = it.item
        !m.isSeries && m.driveFileId != null && (m.tmdbId == row.tmdbId ||
            (row.year != null && row.year == m.year && m.title.equals(row.title, ignoreCase = true)))
    }?.item
    val visible = rows.filter { if (imdbId == null) !it.imported || file(it) == null else it.imdbId == imdbId }
    val waitingForDrive = visible.any { it.imported && file(it) == null }
    LaunchedEffect(waitingForDrive) {
        while (waitingForDrive) {
            graph.repository.syncIncremental()
            delay(60000)
        }
    }
    if (imdbId == null && visible.isEmpty() && !offline) return
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (imdbId == null) Text("Downloads", style = MaterialTheme.typography.titleMedium, color = KurumiText)
        if (offline) Text("Progress unavailable · reconnecting to Radarr…", color = KurumiTextDim)
        for (row in visible) {
            val item = file(row)
            if (imdbId == null) Text(row.title, color = KurumiText)
            if (item != null && row.imported) {
                TextButton(onClick = { nav.push(Screen.Player(PlayRequest(item.id, item.driveFileId!!, item.title))) }) {
                    Text("Ready to watch · Play")
                }
            } else {
                Text(row.label, color = KurumiTextDim)
                val total = row.total
                val left = row.left
                if (total != null && total > 0 && left != null && !row.imported) {
                    val remaining = left.coerceIn(0, total)
                    val done = total - remaining
                    val fraction = done.toDouble() / total
                    LinearProgressIndicator(progress = { fraction.toFloat() }, modifier = Modifier.fillMaxWidth(), color = KurumiRed)
                    Text("${(fraction * 100).toInt()}% · ${bytes(done)} of ${bytes(total)} · ${bytes(remaining)} left", color = KurumiText)
                    Text(row.eta?.let { "Time left: $it" } ?: "Time left: estimating…", color = KurumiTextDim)
                }
            }
        }
        if (imdbId != null && visible.none { it.active }) {
            GradientButton(text = if (requestPending) "Requesting…" else if (visible.isEmpty()) "Download" else "Search again",
                enabled = !requestPending, modifier = Modifier.fillMaxWidth(), onClick = {
                    requestPending = true
                    scope.launch {
                        try {
                            feedback = MovieDownloads.queue(imdbId)
                            revision++
                        } catch (e: CancellationException) { throw e }
                        catch (e: Exception) { feedback = e.message }
                        finally { requestPending = false }
                    }
                })
            feedback?.let { Text(it, color = KurumiTextDim) }
        }
    }
}
