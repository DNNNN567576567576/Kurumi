package app.kurumi.desktop.data

import app.kurumi.core.lists.TitleListSnapshot
import app.kurumi.core.lists.TitleListStore
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** Watchlist / Liked (with sync tombstones) in `~/.kurumi/lists.json`. */
class JsonTitleListStore(
    private val file: File = File(System.getProperty("user.home"), ".kurumi/lists.json"),
) : TitleListStore {
    override fun load(): TitleListSnapshot? = file.takeIf { it.exists() }?.readText()?.let(TitleListSnapshot::decode)

    override fun save(snapshot: TitleListSnapshot) {
        file.parentFile?.mkdirs()
        // write-then-rename so a crash mid-write never leaves a truncated list
        val tmp = File(file.path + ".tmp")
        tmp.writeText(snapshot.encode())
        Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }
}
