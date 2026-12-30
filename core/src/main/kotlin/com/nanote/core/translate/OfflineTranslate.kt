package com.nanote.core.translate

import kotlinx.serialization.Serializable

/**
 * Offline translation engine — port of the web app's offlineTranslate.ts +
 * offlineDict.ts: built-in AR<->EN dictionary with morphology-lite, phrase
 * matching (4-gram→2-gram), punctuation handling, and coverage gating.
 */
object OfflineTranslate {

    data class OfflineResult(
        val translation: String,
        val coverage: Double,
        val via: String, // 'builtin' | 'pack' | 'pack-pivot'
    )

    @Serializable
    data class LangPack(
        val code: String,
        val name: String,
        val nativeName: String,
        val rtl: Boolean = false,
        val entries: Map<String, String>,
        val phrases: Map<String, String>,
        val wordCount: Int,
        val builtAt: Long,
    )

    private val AR_STRIP = Regex("[\u064B-\u0652\u0670\u0640]")
    private val TOKEN_RE = Regex("[\\p{L}\\p{M}\\p{N}]+(?:['’\\-][\\p{L}\\p{M}\\p{N}]+)*|[^\\s\\p{L}\\p{M}\\p{N}]+")

    private val AR_PREFIXES = listOf("", "و", "ف", "ب", "ل", "ك", "ال", "وال", "فال", "بال", "لل")
    private val AR_SUFFIXES = listOf("", "ات", "ون", "ين", "ها", "هم", "هن", "كم", "نا", "ية", "ه", "ك", "ي", "ت")

    private val OPENERS = setOf('(', '[', '{', '«', '“', '‘', '"', '\'', '¿', '¡', '<')

    // ---- dictionaries ----------------------------------------------------
    /** EN → AR (built-in; empty value = drop the word). */
    val enAr: Map<String, String> = OfflineDictData.EN_AR

    /** AR → EN: auto-reverse of EN_AR (first definition wins) + AR_EN_EXTRA overrides. */
    val arEn: Map<String, String> = buildMap {
        for ((k, v) in OfflineDictData.EN_AR) {
            if (v.isNotBlank() && !containsKey(v)) put(v, k)
        }
        putAll(OfflineDictData.AR_EN_EXTRA)
    }

    /** Phrase pairs detected at runtime by script (latin or arabic first). */
    private val phrasesArEn: List<Pair<String, String>> = OfflineDictData.PHRASES.map { (a, b) ->
        val aAr = isArabic(a)
        if (aAr) a to b else b to a
    }

    private fun isArabic(s: String): Boolean = s.any { it in '\u0590'..'\u08FF' }

    // ---- normalization ----------------------------------------------------
    private fun normalize(token: String, toArabic: Boolean): String {
        var t = token
        if (toArabic) {
            t = t.replace(AR_STRIP, "")
        } else {
            t = t.lowercase()
        }
        return t
    }

    private fun stemEnglish(w: String): List<String> {
        val out = ArrayList<String>()
        fun add(s: String) { if (s.isNotEmpty()) out.add(s) }
        // plural / -ies / -es / -s
        if (w.endsWith("ies") && w.length > 4) add(w.dropLast(3) + "y")
        if (w.endsWith("es") && w.length > 3) add(w.dropLast(2))
        if (w.endsWith("s") && w.length > 2) add(w.dropLast(1))
        // past -ed (incl. doubled consonant)
        if (w.endsWith("ed") && w.length > 3) {
            add(w.dropLast(2))
            add(w.dropLast(1)) // stopped → stop
        }
        // gerund -ing (incl. +e)
        if (w.endsWith("ing") && w.length > 4) {
            add(w.dropLast(3))
            add(w.dropLast(3) + "e") // writing → write
        }
        // adverb -ly
        if (w.endsWith("ly") && w.length > 3) add(w.dropLast(2))
        // comparative / superlative
        if (w.endsWith("est") && w.length > 4) add(w.dropLast(3))
        if (w.endsWith("er") && w.length > 3) add(w.dropLast(2))
        return out
    }

    private fun lookupEnglish(map: Map<String, String>, word: String): String? {
        map[word]?.let { return it }
        for (stem in stemEnglish(word)) {
            map[stem]?.let { return it }
        }
        return null
    }

    private fun lookupArabic(map: Map<String, String>, word: String): String? {
        map[word]?.let { return it }
        for (pre in AR_PREFIXES) {
            if (pre.isEmpty()) continue
            if (word.startsWith(pre)) {
                val rest = word.substring(pre.length)
                for (suf in AR_SUFFIXES) {
                    map[rest + suf]?.let { return it }
                }
            }
        }
        return null
    }

    // ---- built-in AR <-> EN ---------------------------------------------
    fun offlineTranslate(text: String, toArabic: Boolean): OfflineResult? {
        val map = if (toArabic) enAr else arEn
        val tokens = TOKEN_RE.findAll(text).map { it.value }.toList()
        if (tokens.isEmpty()) return null

        // phrase table (latin → arabic or arabic → latin as needed)
        val phraseTable: List<Pair<List<String>, String>> =
            phrasesArEn.map { (lat, ar) ->
                val key = (if (toArabic) lat else ar).split(Regex("\\s+")).filter { it.isNotBlank() }
                val value = if (toArabic) ar else lat
                key to value
            }.filter { it.first.size in 2..4 }

        var translated = 0
        var eligible = 0
        val out = ArrayList<String>()
        var i = 0
        while (i < tokens.size) {
            val tok = tokens[i]
            if (!isWord(tok)) {
                // punctuation attaches to the previous output unless it's an opener
                if (out.isNotEmpty() && tok.first() !in OPENERS) {
                    out[out.size - 1] = out.last() + tok
                } else {
                    out.add(tok)
                }
                i++
                continue
            }
            eligible++
            // phrase match first (longest: 4-gram → 2-gram)
            var matched = false
            for (n in 4 downTo 2) {
                if (i + n > tokens.size) continue
                val window = (i until i + n).map { tokens[it] }.filter { isWord(it) }
                if (window.size != n) continue
                val normWindow = window.joinToString(" ") { normalize(it, toArabic) }
                val hit = phraseTable.find { it.first.joinToString(" ") == normWindow }
                if (hit != null) {
                    out.add(hit.second)
                    translated += n
                    eligible += n - 1
                    i += n
                    matched = true
                    break
                }
            }
            if (matched) continue

            val norm = normalize(tok, toArabic)
            val t = if (toArabic) lookupEnglish(map, norm) else lookupArabic(map, norm)
            if (t != null) {
                if (t.isNotBlank()) out.add(t)
                translated++
            } else {
                out.add(tok)
            }
            i++
        }

        if (eligible == 0 || translated.toDouble() / eligible < 0.15) return null
        var result = out.joinToString(" ")
        // collapse space before punctuation
        result = result.replace(Regex("\\s+([,.!?؟،؛:;)\\]}»”’\"])"), "$1")

        // first-letter capitalization mirrors the source sentence
        if (!toArabic && text.isNotEmpty() && text[0].isUpperCase() && result.isNotEmpty()) {
            result = result.replaceFirstChar { it.uppercase() }
        }
        return OfflineResult(result, translated.toDouble() / eligible, "builtin")
    }

    /** Pack-pivot translation through English (web translateOffline). */
    fun translateWithPacks(
        text: String,
        target: String,
        packs: List<LangPack>,
    ): OfflineResult? {
        if (target == "ar" || target == "en") {
            val toArabic = target == "ar"
            val direct = offlineTranslate(text, toArabic)
            if (direct != null) return direct
            // pivot: source → EN → target via pack
            val srcIsArabic = text.any { it in '\u0590'..'\u08FF' }
            val toEn = if (srcIsArabic) offlineTranslate(text, false) else OfflineResult(text, 1.0, "builtin")
            if (toEn == null) return null
            val pack = packs.find { it.code == "ar" }
            if (pack != null) return packForward(toEn.translation, pack)
            return null
        }
        val pack = packs.find { it.code == target } ?: return offlineTranslate(text, target == "ar")
        // decide direction by script
        val srcIsArabic = text.any { it in '\u0590'..'\u08FF' }
        return if (srcIsArabic) {
            val toEn = offlineTranslate(text, false) ?: return null
            packForward(toEn.translation, pack)
        } else {
            packForward(text, pack)
        }
    }

    /** EN → pack language with English stem-lite fallback. */
    private fun packForward(englishText: String, pack: LangPack): OfflineResult? {
        val tokens = TOKEN_RE.findAll(englishText).map { it.value }.toList()
        if (tokens.isEmpty()) return null
        var translated = 0
        var eligible = 0
        val out = ArrayList<String>()
        for (tok in tokens) {
            if (!isWord(tok)) {
                if (out.isNotEmpty() && tok.first() !in OPENERS) out[out.size - 1] = out.last() + tok
                else out.add(tok)
                continue
            }
            eligible++
            val norm = tok.lowercase()
            val t = pack.entries[norm]
                ?: stemEnglish(norm).firstNotNullOfOrNull { pack.entries[it] }
                ?: norm // English-keyed packs pass through unknown words
            out.add(t)
            if (t != norm) translated++
        }
        if (eligible == 0) return null
        return OfflineResult(out.joinToString(" "), translated.toDouble() / eligible, "pack")
    }

    private fun isWord(tok: String): Boolean =
        tok.isNotEmpty() && (tok.first().isLetter() || tok.first().isDigit() || tok.first() == '\'')
}
