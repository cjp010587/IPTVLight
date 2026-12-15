package com.example.iptvlight

import android.content.Context
import android.net.Uri
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

data class Channel(val name: String, val url: String, val logo: String?, val group: String)

object M3u {
    private fun cacheFile(ctx: Context) = File(ctx.filesDir, "playlist.m3u")

    /** Baixa (link) ou copia (arquivo) a lista para o cache local. */
    fun fetch(ctx: Context, source: String) {
        val tmp = File(ctx.filesDir, "playlist.tmp")
        val input: InputStream = if (source.startsWith("http", ignoreCase = true)) {
            val c = URL(source).openConnection() as HttpURLConnection
            c.connectTimeout = 15_000
            c.readTimeout = 30_000
            c.instanceFollowRedirects = true
            c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android) IPTVLight/1.0")
            if (c.responseCode !in 200..299) throw IOException("Servidor respondeu HTTP ${c.responseCode}")
            c.inputStream
        } else {
            ctx.contentResolver.openInputStream(Uri.parse(source)) ?: throw IOException("Arquivo inacessível")
        }
        input.use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
        tmp.copyTo(cacheFile(ctx), overwrite = true)
        tmp.delete()
    }

    /** Lê o arquivo linha a linha (baixo consumo de memória). */
    fun parseCache(ctx: Context): List<Channel> {
        val file = cacheFile(ctx)
        val list = ArrayList<Channel>(4096)
        if (!file.exists()) return list
        var name = ""
        var logo: String? = null
        var group = ""
        file.bufferedReader().useLines { lines ->
            for (raw in lines) {
                val l = raw.trim()
                if (l.isEmpty()) continue
                if (l.startsWith("#EXTINF")) {
                    logo = attr(l, "tvg-logo")
                    group = attr(l, "group-title") ?: ""
                    name = l.substringAfterLast(',').trim().ifEmpty { attr(l, "tvg-name") ?: "" }
                } else if (l.startsWith("#")) {
                    continue
                } else {
                    list.add(Channel(name.ifEmpty { "Sem nome" }, l, logo, group.ifEmpty { "Outros" }))
                    name = ""; logo = null; group = ""
                }
            }
        }
        return list
    }

    private fun attr(line: String, key: String): String? {
        val i = line.indexOf("$key=\"")
        if (i < 0) return null
        val s = i + key.length + 2
        val e = line.indexOf('"', s)
        return if (e < 0) null else line.substring(s, e).takeIf { it.isNotBlank() }
    }
}
