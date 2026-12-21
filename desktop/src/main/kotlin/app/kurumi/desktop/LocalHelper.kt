package app.kurumi.desktop

import kotlinx.serialization.json.*
import java.io.File
import java.io.RandomAccessFile
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration

internal enum class LocalHelper(val app: String, private val port: Int) {
    Movies("Radarr",7878), Tv("Sonarr",8989);

    private val base get() = "http://127.0.0.1:$port"
    private val dir get() = File(System.getProperty("user.home"), ".kurumi/helpers").apply { mkdirs() }
    private val lease get() = File(dir,"$app.lease")
    private val enabled get() = System.getenv("KURUMI_ON_DEMAND") == "1" &&
        (this != Movies || (System.getenv("KURUMI_RADARR_URL") ?: base).trimEnd('/') in setOf(base,"http://localhost:$port"))
    private val http by lazy { HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build() }

    private fun listening() = runCatching {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1",port),500) }
    }.isSuccess

    fun asleep() = enabled && !listening()

    @Synchronized
    fun requireRunning() {
        if (!enabled) return
        synchronizedLease {
            lease.writeText(System.currentTimeMillis().toString())
            if (!listening()) {
                val launcher = ProcessHandle.current().info().command().orElse("")
                check(File(launcher).name.equals("Kurumi.exe",true)) { "On-demand downloads require the installed desktop app." }
                ProcessBuilder(launcher,"--manage-helper",name).start()
            }
        }
        repeat(100) {
            if (listening()) return
            Thread.sleep(300)
        }
        error("$app could not start. Check its Windows installation.")
    }

    private fun <T> synchronizedLease(block: () -> T): T =
        RandomAccessFile(File(dir,"$app.guard"),"rw").use { file ->
            file.channel.lock().use { block() }
        }

    private fun request(path: String, post: Boolean = false): String {
        val key = System.getenv("KURUMI_${app.uppercase()}_API_KEY")
        val req = HttpRequest.newBuilder(URI.create("$base/api/v3/$path"))
            .timeout(Duration.ofSeconds(8)).header("X-Api-Key",key)
        if(post) req.POST(HttpRequest.BodyPublishers.ofString("{}")).header("Content-Type","application/json")
        val result = http.send(req.build(),HttpResponse.BodyHandlers.ofString())
        check(result.statusCode() in 200..299)
        return result.body()
    }

    /** Runs in a separate, short-lived process so closing the UI cannot interrupt an import. */
    fun supervise() {
        if (!enabled) return
        RandomAccessFile(File(dir,"$app.owner"),"rw").use { owner ->
            val lock = owner.channel.tryLock() ?: return
            lock.use {
                if (listening()) return // Manually launched instance.
                val bin = File(System.getenv("ProgramData"),"$app/bin")
                val exe = File(bin,"$app.Console.exe").takeIf { it.isFile } ?: File(bin,"$app.exe")
                val child = ProcessBuilder(exe.absolutePath,"-nobrowser").directory(exe.parentFile)
                    .redirectOutput(ProcessBuilder.Redirect.DISCARD).redirectError(ProcessBuilder.Redirect.DISCARD).start()
                var idleSamples = 0
                while(child.isAlive) {
                    Thread.sleep(10000)
                    val expired = System.currentTimeMillis() - lease.lastModified() >= 90000
                    if(!expired) { idleSamples=0; continue }
                    val idle = runCatching {
                        val queue = Json.parseToJsonElement(request("queue?pageSize=1")).jsonObject
                        queue.getValue("totalRecords").jsonPrimitive.int == 0 &&
                            Json.parseToJsonElement(request("command")).jsonArray.none {
                                it.jsonObject["status"]?.jsonPrimitive?.content in setOf("started","queued")
                            }
                    }.getOrDefault(false)
                    idleSamples = if(idle) idleSamples+1 else 0
                    if(idleSamples >= 2) synchronizedLease {
                        if(child.isAlive && System.currentTimeMillis()-lease.lastModified() >= 90000) {
                            runCatching {
                                request("system/shutdown",true)
                                // The Windows tray host can remain after its API has finished shutting down.
                                if (!child.waitFor(15,java.util.concurrent.TimeUnit.SECONDS) && !listening()) {
                                    child.destroyForcibly().waitFor()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
