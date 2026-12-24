package com.aether.app.tools

import com.aether.app.data.env.LinuxEnvironmentManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

class BgShell(private val linuxEnv: LinuxEnvironmentManager) {
    data class Result(val exitCode: Int, val stdout: String, val stderr: String)

    suspend fun run(command: String, timeoutSeconds: Int = 3600): Result = withContext(Dispatchers.IO) {
        val process = linuxEnv.shellProcessBuilder(command)
            .redirectErrorStream(false)
            .start()

        val stdout = StringBuilder()
        val stderr = StringBuilder()

        val stdoutThread = Thread {
            process.inputStream.bufferedReader().forEachLine { stdout.appendLine(it) }
        }
        val stderrThread = Thread {
            process.errorStream.bufferedReader().forEachLine { stderr.appendLine(it) }
        }
        stdoutThread.start()
        stderrThread.start()

        val finished = process.waitFor(timeoutSeconds.toLong(), TimeUnit.SECONDS)
        if (!finished) {
            process.destroyForcibly()
            stdoutThread.join(1000)
            stderrThread.join(1000)
            return@withContext Result(-1, stdout.toString(), "Timed out after $timeoutSeconds seconds")
        }

        stdoutThread.join()
        stderrThread.join()

        Result(process.exitValue(), stdout.toString(), stderr.toString())
    }
}
