package app.kurumi.desktop

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.*
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

/** Radarr persists the job and imports completed movies into the configured Drive folder. */
internal object MovieDownloads {
    private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()

    private fun request(path: String, body: JsonObject? = null): JsonElement {
        val key = System.getenv("KURUMI_RADARR_API_KEY")?.trim().orEmpty()
        check(key.isNotEmpty()) { "Set KURUMI_RADARR_API_KEY and restart Kurumi. See Movie downloads in SETUP.md." }
        val base = (System.getenv("KURUMI_RADARR_URL") ?: "http://localhost:7878").trimEnd('/')

        val builder = HttpRequest.newBuilder(URI.create("$base/api/v3/$path"))
            .timeout(Duration.ofSeconds(30)).header("X-Api-Key", key)
        if (body != null) builder.header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
        val response = try {
            client.send(builder.build(), HttpResponse.BodyHandlers.ofString())
        } catch (e: java.io.IOException) {
            error("Couldn’t reach Radarr. Check its address and that it is running.")
        }
        check(response.statusCode() in 200..299) { "Radarr returned HTTP ${response.statusCode()}. Check its configuration and activity." }
        return Json.parseToJsonElement(response.body())
    }

    val configured get() = !System.getenv("KURUMI_RADARR_API_KEY").isNullOrBlank()

    suspend fun progress(): List<MovieProgress> = withContext(Dispatchers.IO) {
        if (LocalHelper.Movies.asleep()) return@withContext emptyList()
        val movies = request("movie").jsonArray
        if (movies.isEmpty()) return@withContext emptyList()
        val queue = buildList {
            var page = 1
            do {
                val result = request("queue?page=${page++}&pageSize=100").jsonObject
                val records = result.getValue("records").jsonArray
                addAll(records.map { it.jsonObject })
            } while (records.isNotEmpty() && size < result.getValue("totalRecords").jsonPrimitive.int)
        }
        val searching = request("command").jsonArray.map { it.jsonObject }
            .filter { it["status"]?.jsonPrimitive?.content in setOf("queued", "started") }
            .flatMap { it["body"]?.jsonObject?.get("movieIds")?.jsonArray.orEmpty() }
            .mapNotNull { it.jsonPrimitive.intOrNull }.toSet()
        movies.map { movie ->
            val m = movie.jsonObject
            val id = m.getValue("id").jsonPrimitive.int
            val q = queue.firstOrNull { it["movieId"]?.jsonPrimitive?.intOrNull == id }
            val imported = m["hasFile"]?.jsonPrimitive?.booleanOrNull == true
            val status = q?.get("status")?.jsonPrimitive?.content.orEmpty()
            val warning = q?.get("statusMessages")?.jsonArray?.flatMap {
                it.jsonObject["messages"]?.jsonArray.orEmpty().map { msg -> msg.jsonPrimitive.content }
            }?.joinToString(" · ").orEmpty()
            val label = when {
                warning.isNotBlank() -> warning
                imported -> "Imported · checking Google Drive"
                q != null -> when (status.lowercase()) {
                    "completed" -> "Download complete · waiting for import"
                    "downloading" -> "Downloading"
                    else -> status.replaceFirstChar { it.uppercase() }.ifBlank { "Queued" }
                }
                id in searching -> "Searching for a release…"
                else -> "Waiting for a matching release"
            }
            MovieProgress(m["imdbId"]?.jsonPrimitive?.content.orEmpty(), m.getValue("title").jsonPrimitive.content,
                m.getValue("tmdbId").jsonPrimitive.int, m["year"]?.jsonPrimitive?.intOrNull,
                label, imported, q != null || id in searching || imported,
                q?.get("size")?.jsonPrimitive?.longOrNull, q?.get("sizeleft")?.jsonPrimitive?.longOrNull,
                q?.get("timeleft")?.jsonPrimitive?.contentOrNull)
        }
    }
    suspend fun queue(imdbId: String): String = withContext(Dispatchers.IO) {
        LocalHelper.Movies.requireRunning()
        require(imdbId.matches(Regex("tt[0-9]+")))
        val movie = request("movie/lookup?term=imdb%3A$imdbId").jsonArray
            .map { it.jsonObject }.firstOrNull { it["imdbId"]?.jsonPrimitive?.content == imdbId }
            ?: error("Radarr couldn’t match this IMDb movie.")
        val tmdbId = movie.getValue("tmdbId").jsonPrimitive.int
        val existing = request("movie?tmdbId=$tmdbId").jsonArray.map { it.jsonObject }
            .firstOrNull { it["tmdbId"]?.jsonPrimitive?.intOrNull == tmdbId }
        if (existing != null) {
            if (existing["hasFile"]?.jsonPrimitive?.booleanOrNull == true)
                return@withContext "Movie imported. Checking the Drive library."
            val movieId = existing.getValue("id").jsonPrimitive.int
            if (request("queue/details?movieId=$movieId").jsonArray.isNotEmpty())
                return@withContext "Already queued."
            request("command", buildJsonObject {
                put("name", "MoviesSearch")
                putJsonArray("movieIds") { add(movieId) }
            })
        } else {
            val roots = request("rootfolder").jsonArray.map { it.jsonObject.getValue("path").jsonPrimitive.content }
            val root = System.getenv("KURUMI_RADARR_ROOT") ?: roots.singleOrNull()
            check(root != null && root in roots) { "Set KURUMI_RADARR_ROOT to your Drive movie root configured in Radarr." }
            val profiles = request("qualityprofile").jsonArray.map { it.jsonObject }
            val name = System.getenv("KURUMI_RADARR_PROFILE")
            val profile = if (name == null) profiles.singleOrNull() else profiles.find { it["name"]?.jsonPrimitive?.content == name }
            check(profile != null) { "Set KURUMI_RADARR_PROFILE to a quality profile name from Radarr and restart Kurumi." }
            request("movie", buildJsonObject {
                movie.forEach { (key, value) -> put(key, value) }
                put("qualityProfileId", profile.getValue("id"))
                put("rootFolderPath", root)
                put("monitored", true)
                putJsonObject("addOptions") { put("searchForMovie", true) }
            })
        }
        "Searching for a release…"
    }
}

internal data class MovieProgress(val imdbId: String, val title: String, val tmdbId: Int, val year: Int?,
    val label: String, val imported: Boolean, val active: Boolean, val total: Long?, val left: Long?, val eta: String?)
