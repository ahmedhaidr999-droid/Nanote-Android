package com.nanote.core.translate

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Online translation engines — port of the web app's translate.ts + gtranslate.ts
 * public endpoints (both send access-control-allow-origin: * and work from apps).
 */
object TranslateEngines {

    data class Result(
        val translation: String,
        val detected: String? = null,
        val via: String,
    )

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun decodeEntities(s: String): String {
        if ('&' !in s) return s
        return s
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
    }

    /** Split text into sentence-ish chunks capped at [cap] chars, max [maxChunks]. */
    fun splitForChunks(text: String, cap: Int, maxChunks: Int): List<String> {
        if (text.length <= cap) return listOf(text)
        val parts = text.replace(Regex("([.!?؟。])"), "$1\u0001").split("\u0001")
        val chunks = ArrayList<String>()
        var cur = StringBuilder()
        for (part in parts) {
            val p = part.trim()
            if (p.isEmpty()) continue
            if (cur.isNotEmpty() && (cur.length + p.length + 1) > cap) {
                chunks.add(cur.toString().trim())
                cur = StringBuilder()
                if (chunks.size == maxChunks) return chunks
            }
            if (p.length > cap) {
                // hard-split very long sentence on spaces
                var rest = p
                while (rest.length > cap) {
                    var cut = rest.lastIndexOf(' ', cap)
                    if (cut <= 0) cut = cap
                    chunks.add(rest.substring(0, cut).trim())
                    if (chunks.size == maxChunks) return chunks
                    rest = rest.substring(cut).trim()
                }
                cur.append(' ').append(rest)
            } else {
                if (cur.isNotEmpty()) cur.append(' ')
                cur.append(p)
            }
        }
        if (cur.isNotBlank()) chunks.add(cur.toString().trim())
        return chunks.take(maxChunks)
    }

    /**
     * MyMemory public endpoint (web: 450 chars/chunk, max 3 chunks).
     * Rejects embedded warnings, quota-finished responses, and invalid pairs.
     */
    suspend fun translateViaMyMemory(text: String, target: String): Result? =
        withContext(Dispatchers.IO) {
            val chunks = splitForChunks(text, cap = 450, maxChunks = 3)
            val out = ArrayList<String>()
            for (chunk in chunks) {
                val url = "https://api.mymemory.translated.net/get?q=${enc(chunk)}&langpair=Autodetect|$target".toHttpUrl()
                val req = Request.Builder().url(url).header("User-Agent", "Nanote/2.0").build()
                try {
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use
                        val body = resp.body?.string() ?: return@use
                        val root = json.parseToJsonElement(body).jsonObject
                        val rd = root["responseData"]?.jsonObject
                        val t = rd?.get("translatedText")?.jsonPrimitive?.content ?: return@use
                        val lower = t.lowercase()
                        if (lower.contains("mymemory warning") ||
                            lower.contains("query length limit") ||
                            lower.contains("invalid source") ||
                            lower.contains("invalid target") ||
                            lower.contains("quotafinished")
                        ) return@withContext null
                        out.add(decodeEntities(t))
                    }
                } catch (e: Exception) {
                    return@withContext null
                }
            }
            if (out.isEmpty()) null
            else Result(out.joinToString(" "), via = "mymemory")
        }

    /**
     * Google public endpoints (web: 800 chars/chunk, max 3 chunks ≈ 2400 chars).
     * Chain: clients5 translate_a/t → translate.googleapis single → MyMemory.
     */
    suspend fun translateViaGoogle(text: String, target: String): Result? =
        withContext(Dispatchers.IO) {
            val chunks = splitForChunks(text, cap = 800, maxChunks = 3)
            val out = ArrayList<String>()
            var detected: String? = null
            for (chunk in chunks) {
                val r = googleChunkDict(chunk, target)
                    ?: googleChunkGtx(chunk, target)?.also { if (detected == null) detected = it.second }
                    ?: (translateViaMyMemory(chunk, target))?.let { return@withContext Result(it.translation, detected, "mymemory") }
                if (r == null) return@withContext null
                out.add(r.first)
                if (r.second != null && detected == null) detected = r.second
            }
            if (out.isEmpty()) null else Result(out.joinToString(" "), detected, "google")
        }

    private fun googleChunkDict(chunk: String, target: String): Pair<String, String?>? {
        val url = "https://clients5.google.com/translate_a/t?client=dict-chrome-ex&sl=auto&tl=$target&q=${enc(chunk)}".toHttpUrl()
        return try {
            client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val root = json.parseToJsonElement(body)
                val rows = root.jsonArray
                val first = rows.firstOrNull() ?: return@use null
                if (first.jsonArray.size > 0 && first.jsonArray[0].jsonPrimitive.isString) {
                    // shape: [["trans","src"], ...] or ["trans"]
                    val trans = StringBuilder()
                    var det: String? = null
                    if (rows.size > 0 && rows[0].jsonArray.size > 1) {
                        // multi-row: one per sentence, concat col 0, detect from col 1
                        for (row in rows) {
                            val arr = row.jsonArray
                            trans.append(arr[0].jsonPrimitive.content)
                            if (det == null && arr.size > 1) det = arr[1].jsonPrimitive.content
                        }
                    } else {
                        trans.append(first.jsonArray[0].jsonPrimitive.content)
                    }
                    Pair(trans.toString(), det)
                } else null
            }
        } catch (e: Exception) { null }
    }

    private fun googleChunkGtx(chunk: String, target: String): Pair<String, String?>? {
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$target&dt=t&q=${enc(chunk)}".toHttpUrl()
        return try {
            client.newCall(Request.Builder().url(url).build()).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val root = json.parseToJsonElement(body)
                val outer = root.jsonArray
                val sentences = outer.getOrNull(0)?.jsonArray ?: return@use null
                val sb = StringBuilder()
                for (s in sentences) {
                    val pair = s.jsonArray
                    if (pair.isNotEmpty()) sb.append(pair[0].jsonPrimitive.content)
                }
                val det = outer.getOrNull(2)?.jsonPrimitive?.content
                if (sb.isEmpty()) null else Pair(sb.toString(), det)
            }
        } catch (e: Exception) { null }
    }

    /** Full online chain (web order): engine preference first, other engine fallback. */
    suspend fun translateOnline(text: String, target: String, engine: com.nanote.core.model.TranslateEngine): Result? {
        return if (engine == com.nanote.core.model.TranslateEngine.GOOGLE) {
            translateViaGoogle(text, target) ?: translateViaMyMemory(text, target)
        } else {
            translateViaMyMemory(text, target) ?: translateViaGoogle(text, target)
        }
    }
}
