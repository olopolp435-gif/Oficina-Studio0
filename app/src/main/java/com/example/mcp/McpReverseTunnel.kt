package com.example.mcp

import android.content.Context
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Runs Cloudflare's official cloudflared Android/ARM64 binary as a Quick Tunnel.
 * The executable is built from the pinned Cloudflare source revision in GitHub Actions
 * and packaged in the APK's arm64-v8a native-library directory.
 */
class McpReverseTunnel(context: Context) {
    private val executable = File(context.applicationInfo.nativeLibraryDir, "libcloudflared.so")

    @Volatile private var process: Process? = null
    private val stopped = AtomicBoolean(false)

    fun run(
        localPort: Int,
        onPublicUrl: (String) -> Unit,
        onStatus: (String) -> Unit
    ) {
        stopped.set(false)
        if (!executable.isFile) {
            throw IllegalStateException("O executável Cloudflare não foi incluído neste APK (arm64-v8a).")
        }
        if (!executable.canExecute() && !executable.setExecutable(true, true)) {
            throw IllegalStateException("Não foi possível habilitar a execução do Cloudflare Tunnel.")
        }

        val child = ProcessBuilder(
            executable.absolutePath,
            "tunnel",
            "--no-autoupdate",
            "--url",
            "http://127.0.0.1:$localPort",
            "--loglevel",
            "info"
        ).redirectErrorStream(true).start()
        process = child
        onStatus("Iniciando Cloudflare Quick Tunnel…")

        val recentLines = ArrayDeque<String>()
        try {
            child.inputStream.bufferedReader(Charsets.UTF_8).use { reader ->
                while (!stopped.get()) {
                    val line = reader.readLine() ?: break
                    recentLines.addLast(line.take(500))
                    while (recentLines.size > 12) recentLines.removeFirst()

                    val publicUrl = PUBLIC_URL.find(line)?.value
                    if (!publicUrl.isNullOrBlank()) {
                        onPublicUrl(publicUrl)
                        onStatus("Cloudflare Quick Tunnel conectado; verificando HTTPS…")
                    } else if (line.contains("Registered tunnel connection", ignoreCase = true)) {
                        onStatus("Conexão Cloudflare estabelecida; aguardando endereço público…")
                    }
                }
            }

            val exitCode = child.waitFor()
            if (!stopped.get()) {
                val details = recentLines.joinToString(" | ").takeLast(1200)
                throw IllegalStateException("Cloudflare Tunnel encerrou (código $exitCode). $details")
            }
        } finally {
            if (process === child) process = null
            runCatching { child.destroy() }
        }
    }

    fun stop() {
        stopped.set(true)
        val running = process
        process = null
        if (running != null) {
            runCatching { running.destroy() }
            if (running.isAlive) runCatching { running.destroyForcibly() }
        }
    }

    companion object {
        private val PUBLIC_URL = Regex("https://[A-Za-z0-9-]+\\.trycloudflare\\.com")
    }
}
