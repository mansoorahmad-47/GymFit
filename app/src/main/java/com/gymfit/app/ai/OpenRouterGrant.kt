package com.gymfit.app.ai

import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okio.buffer
import okio.source
import java.io.Closeable
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.concurrent.TimeUnit

/**
 * One browser grant. OpenRouter supports a loopback callback on a random port, so
 * neither a hosted redirect page nor an exported Android code receiver is needed.
 * Bind before opening the browser. Keep the verifier in memory for this attempt only.
 */
internal class OpenRouterGrant : Closeable {
    val verifier = nonce()
    private val state = nonce()
    private val callbackPath = "/gymfit/" + nonce()
    private val listener = ServerSocket(0, 4, InetAddress.getByName("127.0.0.1")).apply { soTimeout = 500 }
    private val authority = "127.0.0.1:" + listener.localPort

    val authorizationUrl = authorize(verifier)
        .addQueryParameter("callback_url", "http://$authority$callbackPath")
        .addQueryParameter("state", state)
        .build()

    /** Called on IO. The accept timeout also lets cancellation close a waiting listener. */
    suspend fun awaitCode(applicationId: String): String {
        while (true) {
            currentCoroutineContext().ensureActive()
            val socket = try {
                listener.accept()
            } catch (_: SocketTimeoutException) {
                continue
            }
            socket.use {
                val code = try {
                    readCallback(it)
                } catch (_: IOException) {
                    // A browser can preconnect, request a favicon, or close a speculative socket.
                    null
                }
                try {
                    reply(it, code != null, applicationId)
                } catch (_: IOException) {
                    // Closing the browser tab after approval should not invalidate the grant.
                }
                if (code != null) {
                    if (code.isEmpty()) throw AiException("Sign-in was cancelled.")
                    return code
                }
            }
        }
    }

    // null = unrelated traffic, empty = denial on the unguessable callback path.
    private fun readCallback(socket: Socket): String? {
        socket.soTimeout = 2000
        val input = socket.source().buffer()
        input.timeout().deadline(2, TimeUnit.SECONDS)
        val request = input.readUtf8LineStrict(4096).split(' ')
        if (request.size != 3 || request[0] != "GET" || !request[1].startsWith("$callbackPath?")) return null
        var host: String? = null
        var left = 16_384L
        while (left > 0) {
            val line = input.readUtf8LineStrict(left)
            if (line.isEmpty()) break
            left -= line.length + 2
            if (line.startsWith("Host:", ignoreCase = true)) {
                if (host != null) return null
                host = line.substringAfter(':').trim()
            }
        }
        if (left <= 0 || host != authority) return null
        val url = ("http://$authority" + request[1]).toHttpUrlOrNull() ?: return null
        if (url.queryParameter("error") != null) return ""
        if (url.queryParameterValues("state").singleOrNull() != state) return null
        return url.queryParameterValues("code").singleOrNull()?.takeIf { it.isNotBlank() }
    }

    private fun reply(socket: Socket, handled: Boolean, applicationId: String) {
        // The deep link only returns focus. No code, verifier or key is in the page or link.
        val html = if (!handled) "" else """
            <!doctype html><html lang="en"><meta charset="utf-8">
            <meta name="viewport" content="width=device-width, initial-scale=1">
            <title>GymFit</title>
            <style>
            body{margin:0;background:#111316;color:#f4f4f1;font:16px system-ui;display:grid;min-height:95vh;place-items:center}
            main{padding:24px;text-align:center}h1{letter-spacing:-.04em}p{color:#a6acb3}
            a{margin:16px 0;display:inline-block;background:#ff6b35;color:#111316;padding:16px 28px;border-radius:16px;font-weight:700;text-decoration:none}
            </style>
            <main><h1>GymFit</h1><p>Check your connection in AI Coach.</p>
            <a href="$applicationId://openrouter/return">Return to GymFit</a>
            <p>You can also close this tab.</p></main></html>
        """.trimIndent()
        val bytes = html.toByteArray()
        val status = if (handled) "200 OK" else "404 Not Found"
        val headers = "HTTP/1.1 $status\r\nContent-Type: text/html; charset=utf-8\r\n" +
            "Content-Length: ${bytes.size}\r\nCache-Control: no-store\r\nReferrer-Policy: no-referrer\r\n" +
            "Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; frame-ancestors 'none'\r\nConnection: close\r\n\r\n"
        socket.getOutputStream().apply { write(headers.toByteArray()); write(bytes); flush() }
    }

    override fun close() = listener.close()

    companion object {
        private val random = SecureRandom()
        fun nonce() = encode(ByteArray(32).also(random::nextBytes))

        // Without a callback, OpenRouter shows a one-time authorization code in the browser.
        fun authorize(verifier: String) = "https://openrouter.ai/auth".toHttpUrl().newBuilder()
            .addQueryParameter("code_challenge", challenge(verifier))
            .addQueryParameter("code_challenge_method", "S256")
            .addQueryParameter("key_label", "GymFit")

        private fun encode(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

        internal fun challenge(verifier: String): String =
            encode(MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII)))
    }
}
