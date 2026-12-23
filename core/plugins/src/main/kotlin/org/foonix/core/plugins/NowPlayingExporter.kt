package org.foonix.core.plugins

import android.content.Context
import android.content.Intent
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.foonix.core.model.PlaybackState
import org.foonix.core.scripting.TitleFormatter
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.ServerSocket
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

class NowPlayingExporter(
    private val titleFormatter: TitleFormatter = TitleFormatter(),
) {
    private val json = Json { encodeDefaults = true }
    private val latestState = AtomicReference(PlaybackState())
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null

    fun exportToFile(
        state: PlaybackState,
        file: File,
        template: String = "[%artist% - ]%title%",
    ): Result<Unit> = runCatching {
        file.parentFile?.mkdirs()
        val text = state.currentTrack?.let { titleFormatter.format(template, it) }.orEmpty()
        file.writeText(text, Charsets.UTF_8)
    }

    fun sendBroadcast(context: Context, state: PlaybackState) {
        val track = state.currentTrack
        val intent = Intent(ACTION_NOW_PLAYING).apply {
            putExtra("status", state.status.name)
            putExtra("title", track?.title.orEmpty())
            putExtra("artist", track?.artistDisplay.orEmpty())
            putExtra("album", track?.album.orEmpty())
            putExtra("position_ms", state.positionMs)
            putExtra("duration_ms", state.durationMs)
        }
        runCatching { context.sendBroadcast(intent) }
    }

    fun updateState(state: PlaybackState) {
        latestState.set(state)
    }

    fun startHttpServer(port: Int = 8765): Result<Int> = runCatching {
        stopHttpServer()
        val socket = ServerSocket(port)
        serverSocket = socket
        running.set(true)
        thread(name = "foonix-nowplaying-http", isDaemon = true) {
            while (running.get()) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                runCatching {
                    client.use { s ->
                        BufferedReader(InputStreamReader(s.getInputStream())).readLine()
                        val body = json.encodeToString(latestState.get()).toByteArray(Charsets.UTF_8)
                        val headers = buildString {
                            append("HTTP/1.1 200 OK\r\n")
                            append("Content-Type: application/json; charset=utf-8\r\n")
                            append("Access-Control-Allow-Origin: *\r\n")
                            append("Content-Length: ${body.size}\r\n")
                            append("Connection: close\r\n\r\n")
                        }.toByteArray(Charsets.UTF_8)
                        s.getOutputStream().apply {
                            write(headers)
                            write(body)
                            flush()
                        }
                    }
                }
            }
        }
        socket.localPort
    }

    fun stopHttpServer() {
        running.set(false)
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    companion object {
        const val ACTION_NOW_PLAYING = "org.foonix.player.ACTION_NOW_PLAYING"
    }
}
