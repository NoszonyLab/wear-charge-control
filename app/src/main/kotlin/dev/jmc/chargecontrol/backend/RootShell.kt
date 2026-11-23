package dev.jmc.chargecontrol.backend

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext

/** Runs shell scripts through `su`, one process per call. */
object RootShell {
    /** First line every script prints, so a denied `su` is told apart from a failed script. */
    const val ROOT_MARKER = "@@charge-control:uid "

    sealed interface Outcome {
        data class Done(val exitCode: Int, val stdout: String, val stderr: String) : Outcome
        data object NoRoot : Outcome
    }

    suspend fun run(script: String, timeoutSeconds: Long = 15): Outcome = withContext(Dispatchers.IO) {
        val process = try {
            ProcessBuilder("su").start()
        } catch (_: IOException) {
            return@withContext Outcome.NoRoot
        }
        coroutineScope {
            val stdout = async { process.inputStream.bufferedReader().readText() }
            val stderr = async { process.errorStream.bufferedReader().readText() }
            try {
                process.outputStream.bufferedWriter().use {
                    it.write("echo \"$ROOT_MARKER\$(id -u)\"\n")
                    it.write(script)
                    it.write("\nexit 0\n")
                }
            } catch (_: IOException) {
                // su exited before reading its input (request denied).
            }
            if (!process.waitFor(timeoutSeconds, TimeUnit.SECONDS)) {
                process.destroyForcibly()
            }
            val out = stdout.await()
            val err = stderr.await()
            if (out.lineSequence().firstOrNull() != "${ROOT_MARKER}0") Outcome.NoRoot
            else Outcome.Done(process.exitValue(), out.substringAfter('\n'), err)
        }
    }
}
