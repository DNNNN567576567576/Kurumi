package app.kurumi.desktop.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.kurumi.desktop.*
import app.kurumi.ui.theme.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
internal fun TvPicker(graph: AppGraph, id: String, title: String, videos: List<app.kurumi.core.metadata.CatalogEpisode>) {
    var opened by remember(id) { mutableStateOf(false) }
    val library by remember(graph) { graph.repository.observeLibrary() }.collectAsState(emptyList())
    val owned = library.filter { it.item.isSeries && it.item.title.equals(title,true) }
        .flatMap { it.allEpisodes }.flatMap { ep ->
            (ep.episodeNumber..(ep.endEpisodeNumber ?: ep.episodeNumber)).map { ep.seasonNumber to it }
        }.toSet()
    val catalog = remember(videos,owned) {
        EpisodeCatalog(0,videos.mapNotNull { e ->
            val s = e.season ?: return@mapNotNull null
            val n = e.episode ?: return@mapNotNull null
            TvEpisode(s*100000+n,s,n,e.name ?: e.title.orEmpty(),(s to n) in owned,
                e.released?.let { runCatching { java.time.Instant.parse(it) <= java.time.Instant.now() }.getOrDefault(false) } == true)
        }.distinctBy { it.id }.sortedWith(compareBy({it.season},{it.number})))
    }
    var remote by remember(id) { mutableStateOf<EpisodeCatalog?>(null) }
    var selected by remember(id) { mutableStateOf(emptySet<Int>()) }
    var season by remember(id) { mutableStateOf<Int?>(null) }
    var busy by remember(id) { mutableStateOf(false) }
    var message by remember(id) { mutableStateOf("") }
    var transfers by remember(id) { mutableStateOf(emptyMap<Int,String>()) }
    var searches by remember(id) { mutableStateOf(emptyMap<Int,TvDownloads.SearchStatus>()) }
    val scope = rememberCoroutineScope()
    suspend fun submit(wanted: Set<Int>): Int {
        val current = TvDownloads.catalog(id,title)
        remote = current
        val match = current.episodes.filter { it.season*100000+it.number in wanted }
        check(match.size==wanted.size) { "Could not match every selected episode in Sonarr." }
        return TvDownloads.search(current.series,match.map { it.id }.toSet())
    }
    LaunchedEffect(opened,remote) {
        val current = remote ?: return@LaunchedEffect
        if (!opened) return@LaunchedEffect
        val keys = current.episodes.associate { it.id to it.season*100000+it.number }
        while(true) {
            if(!LocalHelper.Tv.asleep()) {
                try {
                    transfers = TvDownloads.transfers(current.series).filterKeys { it in keys }.mapKeys { keys.getValue(it.key) }
                    searches = TvDownloads.searchStatuses().filterKeys { it in keys }.mapKeys { keys.getValue(it.key) }
                } catch(e:CancellationException){throw e}
                catch(e:Exception){if(!LocalHelper.Tv.asleep()) message=e.message ?: "Could not refresh progress."}
            }
            delay(8000)
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!opened) TextButton(onClick={message="";opened=true}) { Text("Choose episodes to download") }
        else if(catalog.episodes.isEmpty()) Text("Episode list unavailable. Retry the title details.",color=KurumiTextDim)
        if(opened) catalog.let { c ->
            val eligible=c.episodes.filter { it.aired && !it.available && it.id !in transfers && searches[it.id]?.retry != false }.map {it.id}.toSet()
            val wanted=selected.intersect(eligible)
            GradientButton(text="Download selected (${wanted.size})", enabled=wanted.isNotEmpty() && !busy,
                modifier=Modifier.fillMaxWidth(), onClick={
                    busy=true
                    scope.launch {
                        try {
                            val count=submit(wanted)
                            message=if(count==0) "Already downloaded or queued." else "Submitted $count episodes. See each episode for its status."
                            selected=selected-wanted
                        } catch(e: CancellationException){throw e}
                        catch(e:Exception){message=e.message ?: "Search failed."}
                        finally{busy=false}
                    }
                })
            if(message.isNotBlank()) Text(message,color=KurumiTextDim)
            for((number,episodes) in c.episodes.groupBy {it.season}) {
                val ids=episodes.map {it.id}.toSet().intersect(eligible)
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Checkbox(checked=ids.isNotEmpty() && selected.containsAll(ids),enabled=ids.isNotEmpty(),
                        onCheckedChange={selected=if(it) selected+ids else selected-ids})
                    TextButton(onClick={season=if(season==number)null else number}) {
                        val label=if(number==0)"Specials" else "Season $number"
                        Text("$label · ${episodes.size} episodes · ${ids.intersect(selected).size} selected")
                    }
                }
                if(season==number) for(e in episodes) Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(start=24.dp)) {
                    Checkbox(checked=e.id in wanted,enabled=e.id in eligible,onCheckedChange={selected=if(it)selected+e.id else selected-e.id})
                    val status=when {e.available -> " · Downloaded"; e.id in transfers -> " · ${transfers[e.id]}";e.id in searches -> " · ${searches[e.id]?.text}";!e.aired -> " · Unaired";else -> ""}
                    if (e.id in eligible && searches[e.id]?.retry == true) TextButton(enabled=!busy,onClick={
                        busy=true
                        scope.launch {
                            try {
                                submit(setOf(e.id))
                                searches=searches - e.id
                            } catch(e:CancellationException){throw e}
                            catch(e:Exception){message=e.message ?: "Retry failed."}
                            finally{busy=false}
                        }
                    }) { Text("Retry") }
                    Text("E${e.number}  ${e.title}$status",color=KurumiText)
                }
            }
        }
        if(!opened && message.isNotBlank()) Text(message,color=KurumiTextDim)
    }
}
