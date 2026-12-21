package app.kurumi.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.net.URI
import java.net.URLEncoder
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

internal data class TvEpisode(val id: Int, val season: Int, val number: Int, val title: String, val available: Boolean, val aired: Boolean)
internal data class EpisodeCatalog(val series: Int, val episodes: List<TvEpisode>)

internal object TvDownloads {
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
    private fun api(path: String, body: JsonObject? = null): JsonElement {
        val key = System.getenv("KURUMI_SONARR_API_KEY")
        check(!key.isNullOrBlank()) { "Sonarr connection is missing. Restart Kurumi after setup." }
        val req = HttpRequest.newBuilder(URI.create("http://127.0.0.1:8989/api/v3/$path"))
            .timeout(Duration.ofSeconds(120)).header("X-Api-Key", key)
        if (body != null) req.header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(body.toString()))
        val res = client.send(req.build(), HttpResponse.BodyHandlers.ofString())
        check(res.statusCode() in 200..299) { "Sonarr returned HTTP ${res.statusCode()}. Try again." }
        return Json.parseToJsonElement(res.body())
    }
    private fun JsonObject.int(k: String) = getValue(k).jsonPrimitive.int
    private fun JsonObject.text(k: String) = get(k)?.jsonPrimitive?.contentOrNull
    suspend fun catalog(imdb: String, title: String): EpisodeCatalog = withContext(Dispatchers.IO) {
        LocalHelper.Tv.requireRunning()
        fun match(rows: JsonElement) = rows.jsonArray.map { it.jsonObject }.find { it.text("imdbId") == imdb }
        val existing = match(api("series"))
        val series = existing ?: run {
            val candidate = match(api("series/lookup?term=" + URLEncoder.encode(title, Charsets.UTF_8)))
                ?: error("No exact IMDb match in Sonarr.")
            val root = System.getenv("KURUMI_SONARR_ROOT") ?: error("TV folder is missing.")
            val profile = api("qualityprofile").jsonArray.map { it.jsonObject }.first { it.text("name") == "HD - 720p/1080p" }
            api("series", buildJsonObject {
                candidate.forEach { (k,v) -> put(k,v) }
                put("rootFolderPath",root)
                put("qualityProfileId",profile.int("id"))
                put("seasonFolder",true)
                put("monitored",false)
                put("monitorNewItems","none")
                putJsonObject("addOptions") { put("monitor","none"); put("searchForMissingEpisodes",false) }
            }).jsonObject
        }
        val id = series.int("id")
        var rows = api("episode?seriesId=$id").jsonArray
        repeat(12) { if (rows.isEmpty()) { kotlinx.coroutines.delay(1000); rows = api("episode?seriesId=$id").jsonArray } }
        check(rows.isNotEmpty()) { "Episode list is still loading in Sonarr. Try again." }
        EpisodeCatalog(id, rows.map { row ->
            val e = row.jsonObject
            TvEpisode(e.int("id"), e.int("seasonNumber"), e.int("episodeNumber"), e.text("title").orEmpty(),
                e["hasFile"]?.jsonPrimitive?.booleanOrNull == true,
                e.text("airDateUtc")?.let { java.time.Instant.parse(it) <= java.time.Instant.now() } == true)
        }.sortedWith(compareBy({it.season},{it.number})))
    }

    suspend fun search(series: Int, ids: Set<Int>) = withContext(Dispatchers.IO) {
        check(ids.isNotEmpty())
        LocalHelper.Tv.requireRunning()
        val queue = api("queue/details?seriesId=$series").jsonArray.mapNotNull { it.jsonObject["episodeId"]?.jsonPrimitive?.intOrNull }.toSet()
        val wanted = api("episode?seriesId=$series").jsonArray.map { it.jsonObject }.filter {
            it.int("id") in ids && it.int("id") !in queue && it["hasFile"]?.jsonPrimitive?.booleanOrNull != true
        }
        // EpisodeSearch takes explicit episode IDs. Never issue a season or series search.
        if (wanted.isNotEmpty()) api("command", buildJsonObject {
            put("name","EpisodeSearch")
            putJsonArray("episodeIds") { wanted.forEach { add(it.int("id")) } }
        })
        wanted.size
    }
    data class SearchStatus(val text: String, val retry: Boolean)

    suspend fun searchStatuses(): Map<Int, SearchStatus> = withContext(Dispatchers.IO) {
        buildMap {
            val commands = api("command").jsonArray.map { it.jsonObject }
                .filter { it.text("name") == "EpisodeSearch" }.sortedBy { it.int("id") }
            for (command in commands) {
                val status = when (command.text("status")) {
                    "queued", "started" -> SearchStatus("Searching…", false)
                    "completed" -> {
                        val empty = Regex("""\b0 (?:reports?|releases?) downloaded\b""", RegexOption.IGNORE_CASE)
                            .containsMatchIn(command.text("message").orEmpty())
                        SearchStatus(if (empty) "No matching release found" else "Search finished · checking transfer", true)
                    }
                    "failed", "aborted", "cancelled" -> SearchStatus("Search failed", true)
                    else -> continue
                }
                for (episode in command["body"]?.jsonObject?.get("episodeIds")?.jsonArray.orEmpty()) {
                    episode.jsonPrimitive.intOrNull?.let { put(it, status) }
                }
            }
        }
    }
    suspend fun transfers(series: Int): Map<Int,String> = withContext(Dispatchers.IO) {
        api("queue/details?seriesId=$series").jsonArray.map { it.jsonObject }.associate {
            val size = it["size"]?.jsonPrimitive?.longOrNull ?: 0
            val left = it["sizeleft"]?.jsonPrimitive?.longOrNull ?: size
            val amount = if (size > 0) " · ${((1.0-left.toDouble()/size)*100).toInt().coerceIn(0,100)}% · ${left/1_000_000} MB left" else ""
            it.int("episodeId") to (it.text("status").orEmpty() + amount + (it.text("timeleft")?.let { eta -> " · $eta left" } ?: ""))
        }
    }
}
