package app.kurumi.desktop.auth

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.util.Base64

data class Account(val email: String)

@Serializable
data class AuthData(
    /** "dpapi:<base64>" on Windows, "plain:<token>" otherwise / on DPAPI failure. */
    val refreshToken: String,
    val email: String,
    val accessExpiresAtMs: Long = 0,
)

/** Encrypts/decrypts the refresh token at rest. */
interface SecretProtector {
    fun protect(plain: String): String
    fun unprotect(stored: String): String?
}

/** Windows DPAPI (CurrentUser) through PowerShell; data goes over stdin, never the command line. */
object DpapiProtector : SecretProtector {
    private val isWindows = System.getProperty("os.name").orEmpty().startsWith("Windows", ignoreCase = true)

    private fun run(op: String, input: String): String? = try {
        val script = "Add-Type -AssemblyName System.Security;" +
            "\$b=[Convert]::FromBase64String([Console]::In.ReadToEnd().Trim());" +
            "[Convert]::ToBase64String([Security.Cryptography.ProtectedData]::$op(\$b,\$null,'CurrentUser'))"
        val enc = Base64.getEncoder().encodeToString(script.toByteArray(Charsets.UTF_16LE))
        val p = ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-EncodedCommand", enc).start()
        p.outputStream.use { it.write(input.toByteArray()) }
        val out = p.inputStream.bufferedReader().readText().trim()
        p.errorStream.readBytes()
        if (p.waitFor() == 0 && out.isNotEmpty()) out else null
    } catch (_: Exception) {
        null
    }

    override fun protect(plain: String): String {
        if (isWindows) {
            val b64 = Base64.getEncoder().encodeToString(plain.toByteArray())
            run("Protect", b64)?.let { return "dpapi:$it" }
        }
        return "plain:$plain" // shortcut: plaintext fallback (file is user-restricted), upgrade with native keychain
    }

    override fun unprotect(stored: String): String? = when {
        stored.startsWith("plain:") -> stored.removePrefix("plain:")
        stored.startsWith("dpapi:") -> run("Unprotect", stored.removePrefix("dpapi:"))
            ?.let { String(Base64.getDecoder().decode(it)) }
        else -> null
    }
}

/** ~/.kurumi/auth.json, separate from the library file. */
class AuthStore(
    private val file: File = File(System.getProperty("user.home"), ".kurumi/auth.json"),
    private val protector: SecretProtector = DpapiProtector,
) {
    private val json = Json { ignoreUnknownKeys = true }

    /** Returns the data with the refresh token decrypted, or null if absent/unreadable. */
    @Synchronized
    fun load(): StoredAuth? = try {
        val d = json.decodeFromString<AuthData>(file.readText())
        protector.unprotect(d.refreshToken)?.let { StoredAuth(it, d.email, d.accessExpiresAtMs) }
    } catch (_: Exception) {
        null
    }

    @Synchronized
    fun save(a: StoredAuth) {
        file.parentFile?.mkdirs()
        val data = AuthData(protector.protect(a.refreshToken), a.email, a.accessExpiresAtMs)
        file.writeText(json.encodeToString(AuthData.serializer(), data))
        restrict()
    }

    @Synchronized
    fun clear() {
        file.delete()
    }

    private fun restrict() {
        try {
            // Windows: the file lives in the user's profile (ACL already owner-only); POSIX: chmod 600.
            Files.setPosixFilePermissions(file.toPath(), PosixFilePermissions.fromString("rw-------"))
        } catch (_: Exception) {
        }
    }
}

data class StoredAuth(val refreshToken: String, val email: String, val accessExpiresAtMs: Long = 0)
