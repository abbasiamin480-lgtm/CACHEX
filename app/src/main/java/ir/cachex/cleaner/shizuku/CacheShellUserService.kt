package ir.cachex.cleaner.shizuku

import android.os.Process
import androidx.annotation.Keep
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Runs inside Shizuku's privileged process (ADB shell UID 2000 or root UID 0).
 * Never executes `pm clear` without `--cache-only`.
 */
@Keep
class CacheShellUserService @Keep constructor() : ICacheShellService.Stub() {

    @Volatile
    private var lastError: String = ""

    @Volatile
    private var cachedSupportsCacheOnly: Boolean? = null

    override fun destroy() {
        exitProcess(0)
    }

    override fun getShellUid(): Int = Process.myUid()

    override fun getLastError(): String = lastError

    override fun supportsCacheOnly(): Boolean {
        cachedSupportsCacheOnly?.let { return it }
        val pmHelp = runShell(listOf("pm", "help"), timeoutSeconds = 5)
        val supported = pmHelp.output.contains("--cache-only", ignoreCase = true) ||
            runShell(listOf("cmd", "package", "help"), timeoutSeconds = 5)
                .output.contains("--cache-only", ignoreCase = true)
        cachedSupportsCacheOnly = supported
        return supported
    }

    override fun clearAppCache(packageName: String?): Int {
        if (packageName.isNullOrBlank() || !PACKAGE_NAME_REGEX.matches(packageName)) {
            lastError = "نام بسته نامعتبر است."
            return -2
        }

        // Strict safeguard: never run `pm clear` if `--cache-only` is unsupported.
        if (!supportsCacheOnly()) {
            lastError = "دستور pm clear --cache-only روی این نسخه اندروید پشتیبانی نمی‌شود."
            return -3
        }

        val result = runShell(listOf("pm", "clear", "--cache-only", packageName), timeoutSeconds = 12)
        if (result.exitCode != 0 && !result.output.contains("Success", ignoreCase = true)) {
            lastError = result.output.ifBlank { "خطا در اجرای دستور پاک‌سازی (کد ${result.exitCode})" }
            return if (result.exitCode == 0) -1 else result.exitCode
        }

        lastError = ""
        return 0
    }

    override fun trimCaches(desiredFreeBytes: Long): Int {
        val safeTarget = desiredFreeBytes.coerceAtLeast(1L)
        val result = runShell(listOf("pm", "trim-caches", safeTarget.toString()), timeoutSeconds = 20)
        if (result.exitCode != 0) {
            lastError = result.output.ifBlank { "خطا در اجرای pm trim-caches (کد ${result.exitCode})" }
        } else {
            lastError = ""
        }
        return result.exitCode
    }

    private data class ShellOutput(val exitCode: Int, val output: String)

    private fun runShell(command: List<String>, timeoutSeconds: Long): ShellOutput {
        return try {
            val process = ProcessBuilder(command)
                .redirectErrorStream(true)
                .start()

            val sb = StringBuilder()
            BufferedReader(InputStreamReader(process.inputStream)).use { reader ->
                var line: String?
                while (reader.readLine().also { line = it } != null) {
                    sb.append(line).append('\n')
                }
            }

            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                process.destroyForcibly()
                ShellOutput(-4, "Command timed out")
            } else {
                ShellOutput(process.exitValue(), sb.toString().trim())
            }
        } catch (t: Throwable) {
            ShellOutput(-1, t.message ?: t.javaClass.simpleName)
        }
    }

    companion object {
        private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z0-9_]+(\\.[a-zA-Z0-9_]+)+$")
    }
}
