package com.shadowlauncher.data

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

class HttpResult(val code: Int, val body: String)

object Http {
    fun request(
        url: String, method: String = "GET", headers: Map<String, String> = emptyMap(),
        body: String? = null, contentType: String? = null,
    ): HttpResult {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.setRequestProperty("User-Agent", "ShadowLauncher/1.0 (Android)")
            c.setRequestProperty("Accept", "application/json")
            headers.forEach { (k, v) -> c.setRequestProperty(k, v) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", contentType ?: "application/json")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val stream = if (code in 200..399) c.inputStream else c.errorStream
            return HttpResult(code, stream?.bufferedReader()?.use { it.readText() } ?: "")
        } finally {
            c.disconnect()
        }
    }

    fun get(url: String): String {
        val r = request(url)
        if (r.code !in 200..299) throw IOException("HTTP ${r.code} for $url")
        return r.body
    }

    fun form(url: String, fields: Map<String, String>): HttpResult = request(
        url, "POST",
        body = fields.entries.joinToString("&") { "${enc(it.key)}=${enc(it.value)}" },
        contentType = "application/x-www-form-urlencoded",
    )

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")
}
