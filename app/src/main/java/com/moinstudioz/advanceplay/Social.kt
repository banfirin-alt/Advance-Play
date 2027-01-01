package com.moinstudioz.advanceplay

import java.io.IOException
import java.util.concurrent.TimeUnit

/** Public Facebook / Instagram videos: reads the video address from the page. Gives up after 20 seconds. */
object Social {
    private val hosts = listOf("facebook.com", "fb.watch", "instagram.com")

    fun matches(u: String): Boolean {
        val h = runCatching { java.net.URI(u).host }.getOrNull()?.lowercase() ?: return false
        return hosts.any { h == it || h.endsWith(".$it") }
    }

    private val patterns = listOf(
        "\"browser_native_hd_url\":\"([^\"]+)\"", "\"playable_url_quality_hd\":\"([^\"]+)\"",
        "\"browser_native_sd_url\":\"([^\"]+)\"", "\"playable_url\":\"([^\"]+)\"",
        "\"video_url\":\"([^\"]+)\"", "property=\"og:video(?::secure_url)?\" content=\"([^\"]+)\""
    ).map { Regex(it) }

    private fun clean(s: String) = s.replace("\\/", "/").replace("\\u0025", "%")
        .replace("\\u0026", "&").replace("&amp;", "&")

    /** Returns (file name without extension, direct video address). */
    fun resolve(url: String): Pair<String, String> {
        val client = Http.client.newBuilder().callTimeout(10, TimeUnit.SECONDS).build()
        val pages = mutableListOf(url)
        if (url.contains("instagram.com")) pages.add(url.substringBefore('?').trimEnd('/') + "/embed/captioned/")
        for (p in pages) {
            val html = try {
                val req = okhttp3.Request.Builder().url(p).header("User-Agent", UA)
                    .header("Accept", "text/html").header("Accept-Language", "en-US,en")
                    .header("Sec-Fetch-Mode", "navigate").build()
                client.newCall(req).execute().use { it.body?.string() ?: "" }
            } catch (e: IOException) { "" }
            for (rx in patterns) {
                val v = rx.find(html)?.groupValues?.get(1)?.let { clean(it) }
                if (v != null && v.startsWith("https://")) {
                    val site = if (url.contains("instagram")) "Instagram" else "Facebook"
                    return "$site ${System.currentTimeMillis() / 1000}" to v
                }
            }
        }
        throw IOException("Could not get this video. It may be private or need a login")
    }
}
