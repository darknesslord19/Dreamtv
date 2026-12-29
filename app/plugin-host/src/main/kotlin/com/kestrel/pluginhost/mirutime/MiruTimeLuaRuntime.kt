// SPDX-License-Identifier: GPL-3.0-or-later
package com.kestrel.pluginhost.mirutime

import com.kestrel.core.network.KestrelHeaderSanitizer
import com.kestrel.domain.model.MediaSummary
import com.kestrel.domain.model.MediaType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.luaj.vm2.Globals
import org.luaj.vm2.LuaTable
import org.luaj.vm2.LuaValue
import org.luaj.vm2.lib.OneArgFunction
import org.luaj.vm2.lib.ThreeArgFunction
import org.luaj.vm2.lib.TwoArgFunction
import org.luaj.vm2.lib.jse.JsePlatform
import java.io.File
import java.net.URI

/**
 * Pure-JVM sandboxed LuaJ 5.2 runtime bridge for MiruTime v2 `.lua` extensions
 * (AllHentai, Bookhamster, etc.). Exposes real:
 * - `http.get(url, headers)` / `http.post(url, body, headers)`
 * - `html.parse(str)` / `html.select(html, css)` / `html.selectFirst(html, css)` /
 *   `html.text(html, css)` / `html.ownText(html, css)` / `html.attr(html, css, attrName)` / `html.html(html, css)`
 * - `json.decode(str)`
 * - `regex.match(text, pattern)` / `regex.findAll(text, pattern)`
 * - `url.resolve(base, relative)`
 * Strips `os`, `io`, `luajava`, and `package` globals so third-party scripts stay sandboxed.
 */
class MiruTimeLuaRuntime(
    private val okHttpClient: OkHttpClient
) {
    private fun elementToLua(el: Element): LuaTable = LuaTable().apply {
        set("text", LuaValue.valueOf(el.text()))
        set("ownText", LuaValue.valueOf(el.ownText()))
        set("html", LuaValue.valueOf(el.html()))
        set("outerHtml", LuaValue.valueOf(el.outerHtml()))
        set("attr", object : OneArgFunction() {
            override fun call(attrArg: LuaValue): LuaValue {
                val name = attrArg.optjstring("")
                if (name.isBlank()) return LuaValue.valueOf("")
                val raw = el.attr(name)
                return LuaValue.valueOf(raw)
            }
        })
        set("absUrl", object : OneArgFunction() {
            override fun call(attrArg: LuaValue): LuaValue {
                val name = attrArg.optjstring("")
                return LuaValue.valueOf(if (name.isBlank()) "" else el.absUrl(name).ifBlank { el.attr(name) })
            }
        })
        set("select", object : OneArgFunction() {
            override fun call(cssArg: LuaValue): LuaValue {
                val out = LuaTable()
                el.select(cssArg.optjstring("")).forEachIndexed { idx, child ->
                    out.set(idx + 1, elementToLua(child))
                }
                return out
            }
        })
        set("selectFirst", object : OneArgFunction() {
            override fun call(cssArg: LuaValue): LuaValue {
                val found = el.selectFirst(cssArg.optjstring("")) ?: return LuaValue.NIL
                return elementToLua(found)
            }
        })
    }

    private fun jsonToLua(value: Any?): LuaValue = when (value) {
        null, JSONObject.NULL -> LuaValue.NIL
        is Boolean -> LuaValue.valueOf(value)
        is Number -> LuaValue.valueOf(value.toDouble())
        is String -> LuaValue.valueOf(value)
        is JSONArray -> LuaTable().apply {
            for (i in 0 until value.length()) {
                set(i + 1, jsonToLua(value.opt(i)))
            }
        }
        is JSONObject -> LuaTable().apply {
            val keys = value.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                set(k, jsonToLua(value.opt(k)))
            }
        }
        else -> LuaValue.valueOf(value.toString())
    }

    private fun applyHeaders(rb: Request.Builder, headersArg: LuaValue) {
        if (!headersArg.istable()) return
        val tbl = headersArg.checktable()
        for (k in tbl.keys()) {
            val cleanName = KestrelHeaderSanitizer.sanitizeName(k.tojstring())
            val cleanValue = KestrelHeaderSanitizer.sanitizeValue(tbl.get(k).tojstring())
            if (cleanName.isNotEmpty() && cleanValue.isNotEmpty()) {
                runCatching { rb.header(cleanName, cleanValue) }
            }
        }
    }

    private fun newSandboxedGlobals(): Globals {
        val globals = JsePlatform.standardGlobals()
        // Strip dangerous Java reflection / OS / file IO globals.
        globals.set("os", LuaValue.NIL)
        globals.set("io", LuaValue.NIL)
        globals.set("luajava", LuaValue.NIL)
        globals.set("package", LuaValue.NIL)

        val httpTable = LuaTable()
        httpTable.set("get", object : TwoArgFunction() {
            override fun call(urlArg: LuaValue, headersArg: LuaValue): LuaValue {
                val url = urlArg.optjstring("").trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    return LuaValue.valueOf("")
                }
                val rb = Request.Builder()
                    .url(url)
                    .header("User-Agent", KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
                applyHeaders(rb, headersArg)
                return runCatching {
                    okHttpClient.newCall(rb.build()).execute().use { resp ->
                        resp.body?.string().orEmpty()
                    }
                }.map { LuaValue.valueOf(it) }.getOrDefault(LuaValue.valueOf(""))
            }
        })
        httpTable.set("post", object : ThreeArgFunction() {
            override fun call(urlArg: LuaValue, bodyArg: LuaValue, headersArg: LuaValue): LuaValue {
                val url = urlArg.optjstring("").trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) {
                    return LuaValue.valueOf("")
                }
                val rawBody = bodyArg.optjstring("")
                val contentType = if (rawBody.trimStart().startsWith("{") || rawBody.trimStart().startsWith("[")) {
                    "application/json; charset=utf-8"
                } else {
                    "application/x-www-form-urlencoded; charset=utf-8"
                }
                val rb = Request.Builder()
                    .url(url)
                    .header("User-Agent", KestrelHeaderSanitizer.CHROME_DESKTOP_UA)
                    .post(rawBody.toRequestBody(contentType.toMediaType()))
                applyHeaders(rb, headersArg)
                return runCatching {
                    okHttpClient.newCall(rb.build()).execute().use { resp ->
                        resp.body?.string().orEmpty()
                    }
                }.map { LuaValue.valueOf(it) }.getOrDefault(LuaValue.valueOf(""))
            }
        })
        globals.set("http", httpTable)

        val htmlTable = LuaTable()
        htmlTable.set("parse", object : TwoArgFunction() {
            override fun call(htmlArg: LuaValue, baseUrlArg: LuaValue): LuaValue {
                val doc = Jsoup.parse(htmlArg.optjstring(""), baseUrlArg.optjstring(""))
                return elementToLua(doc)
            }
        })
        htmlTable.set("select", object : TwoArgFunction() {
            override fun call(htmlArg: LuaValue, cssArg: LuaValue): LuaValue {
                val out = LuaTable()
                val doc = Jsoup.parse(htmlArg.optjstring(""))
                doc.select(cssArg.optjstring("")).forEachIndexed { idx, el ->
                    out.set(idx + 1, elementToLua(el))
                }
                return out
            }
        })
        htmlTable.set("selectFirst", object : TwoArgFunction() {
            override fun call(htmlArg: LuaValue, cssArg: LuaValue): LuaValue {
                val found = Jsoup.parse(htmlArg.optjstring("")).selectFirst(cssArg.optjstring(""))
                    ?: return LuaValue.NIL
                return elementToLua(found)
            }
        })
        htmlTable.set("text", object : TwoArgFunction() {
            override fun call(htmlArg: LuaValue, cssArg: LuaValue): LuaValue {
                val doc = Jsoup.parse(htmlArg.optjstring(""))
                val css = cssArg.optjstring("")
                return LuaValue.valueOf(if (css.isBlank()) doc.text() else doc.select(css).text())
            }
        })
        htmlTable.set("ownText", object : TwoArgFunction() {
            override fun call(htmlArg: LuaValue, cssArg: LuaValue): LuaValue {
                val doc = Jsoup.parse(htmlArg.optjstring(""))
                val css = cssArg.optjstring("")
                val target = if (css.isBlank()) doc else doc.selectFirst(css)
                return LuaValue.valueOf(target?.ownText().orEmpty())
            }
        })
        htmlTable.set("attr", object : ThreeArgFunction() {
            override fun call(htmlArg: LuaValue, cssArg: LuaValue, attrArg: LuaValue): LuaValue {
                val doc = Jsoup.parse(htmlArg.optjstring(""))
                val css = cssArg.optjstring("")
                val attrName = attrArg.optjstring("")
                if (attrName.isBlank()) return LuaValue.valueOf("")
                val el = if (css.isBlank()) doc.firstElementChild() else doc.selectFirst(css)
                return LuaValue.valueOf(el?.attr(attrName).orEmpty())
            }
        })
        htmlTable.set("html", object : TwoArgFunction() {
            override fun call(htmlArg: LuaValue, cssArg: LuaValue): LuaValue {
                val doc = Jsoup.parse(htmlArg.optjstring(""))
                val css = cssArg.optjstring("")
                return LuaValue.valueOf(if (css.isBlank()) doc.html() else doc.select(css).html())
            }
        })
        globals.set("html", htmlTable)

        val jsonTable = LuaTable()
        jsonTable.set("decode", object : OneArgFunction() {
            override fun call(rawArg: LuaValue): LuaValue {
                val raw = rawArg.optjstring("").trim()
                if (raw.isEmpty()) return LuaValue.NIL
                return runCatching {
                    when {
                        raw.startsWith("[") -> jsonToLua(JSONArray(raw))
                        raw.startsWith("{") -> jsonToLua(JSONObject(raw))
                        else -> LuaValue.valueOf(raw)
                    }
                }.getOrDefault(LuaValue.NIL)
            }
        })
        globals.set("json", jsonTable)

        val regexTable = LuaTable()
        regexTable.set("match", object : TwoArgFunction() {
            override fun call(textArg: LuaValue, patternArg: LuaValue): LuaValue {
                val text = textArg.optjstring("")
                val pattern = patternArg.optjstring("")
                if (pattern.isBlank()) return LuaValue.NIL
                val m = runCatching { Regex(pattern).find(text) }.getOrNull() ?: return LuaValue.NIL
                return LuaValue.valueOf(m.groupValues.getOrElse(1) { m.value })
            }
        })
        regexTable.set("findAll", object : TwoArgFunction() {
            override fun call(textArg: LuaValue, patternArg: LuaValue): LuaValue {
                val text = textArg.optjstring("")
                val pattern = patternArg.optjstring("")
                val out = LuaTable()
                if (pattern.isBlank()) return out
                runCatching { Regex(pattern).findAll(text) }.getOrNull()?.forEachIndexed { idx, m ->
                    out.set(idx + 1, LuaValue.valueOf(m.groupValues.getOrElse(1) { m.value }))
                }
                return out
            }
        })
        globals.set("regex", regexTable)

        val urlTable = LuaTable()
        urlTable.set("resolve", object : TwoArgFunction() {
            override fun call(baseArg: LuaValue, relativeArg: LuaValue): LuaValue {
                val base = baseArg.optjstring("").trim()
                val rel = relativeArg.optjstring("").trim()
                if (rel.startsWith("http://") || rel.startsWith("https://")) return LuaValue.valueOf(rel)
                if (base.isBlank()) return LuaValue.valueOf(rel)
                return runCatching { LuaValue.valueOf(URI(base).resolve(rel).toString()) }
                    .getOrDefault(LuaValue.valueOf(rel))
            }
        })
        globals.set("url", urlTable)
        return globals
    }

    suspend fun loadCatalog(
        luaFile: File,
        sourceId: String,
        sourceName: String,
        mode: String = "popular",
        page: Int = 1,
        query: String = ""
    ): Result<List<MediaSummary>> = withContext(Dispatchers.IO) {
        runCatching {
            if (!luaFile.exists() || luaFile.length() < 8L) {
                throw IllegalStateException("$sourceName .lua script is missing on disk.")
            }
            val code = luaFile.readText(Charsets.UTF_8)
            val globals = newSandboxedGlobals()
            globals.load(code, luaFile.name).call()

            val fnName = when (mode.lowercase()) {
                "search" -> listOf("search", "Search")
                "latest" -> listOf("latest", "getLatest", "Latest")
                else -> listOf("popular", "getPopular", "Popular")
            }.firstOrNull { globals.get(it).isfunction() }
                ?: throw IllegalStateException(
                    "$sourceName uses a MiruTime v2 API entrypoint not yet mapped in LuaJ bridge."
                )

            val fn = globals.get(fnName)
            val rawResult = if (mode.equals("search", ignoreCase = true)) {
                fn.call(LuaValue.valueOf(query), LuaValue.valueOf(page))
            } else {
                fn.call(LuaValue.valueOf(page))
            }
            if (!rawResult.istable()) return@runCatching emptyList()
            val list = mutableListOf<MediaSummary>()
            val tbl = rawResult.checktable()
            for (i in 1..tbl.length()) {
                val item = tbl.get(i)
                if (!item.istable()) continue
                val row = item.checktable()
                val title = row.get("title").optjstring("").ifBlank { row.get("name").optjstring("") }.trim()
                val url = row.get("url").optjstring("").ifBlank { row.get("link").optjstring("") }.trim()
                if (title.isBlank() || url.isBlank()) continue
                val cover = row.get("cover").optjstring("").ifBlank { row.get("thumbnail").optjstring("") }.ifBlank { null }
                list += MediaSummary(
                    id = "$sourceId:$url",
                    providerId = sourceId,
                    providerName = sourceName,
                    title = title,
                    url = url,
                    posterUrl = cover,
                    type = MediaType.OTHER
                )
            }
            list
        }
    }
}
