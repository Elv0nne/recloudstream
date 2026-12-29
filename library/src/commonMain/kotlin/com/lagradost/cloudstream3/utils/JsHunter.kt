package com.lagradost.cloudstream3.utils

import com.lagradost.cloudstream3.mvvm.logError

private const val HUNTER_ALPHABET =
    "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ+/"

// author: https://github.com/daarkdemon
class JsHunter(private val hunterJS: String) {

    /**
     * Detects whether the javascript is H.U.N.T.E.R coded.
     *
     * @return true if it's H.U.N.T.E.R coded.
     */
    fun detect(): Boolean {
        val regex = Regex("eval\\(function\\(h,u,n,t,e,r\\)")
        return regex.containsMatchIn(hunterJS)
    }

    /**
     * Unpack the javascript
     *
     * @return the javascript unhunt or null.
     */
    fun dehunt(): String? {
        try {
            val regex = Regex("""(?s)\}\("([^"]+)",[^,]+,\s*"([^"]+)",\s*(\d+),\s*(\d+)""")
            val match = regex.find(hunterJS)
            if (match != null && match.groupValues.size == 5) {
                val h = match.groupValues[1]
                val n = match.groupValues[2]
                val t = match.groupValues[3].toInt()
                val e = match.groupValues[4].toInt()
                if (e <= 0 || e >= n.length || e > HUNTER_ALPHABET.length) return null
                return hunter(h, n, t, e)
            }
        } catch (e: Exception) {
            logError(e)
        }
        return null
    }

    private fun duf(d: String, e: Int, f: Int = 10): Int {
        if (e <= 0 || e > HUNTER_ALPHABET.length || f <= 0) return 0
        var j = 0L
        var multiplier = 1L
        for (idxPos in d.length - 1 downTo 0) {
            val digit = HUNTER_ALPHABET.indexOf(d[idxPos])
            if (digit in 0 until e) {
                j += digit * multiplier
            }
            multiplier *= e
        }
        return j.toInt()
    }

    private fun hunter(h: String, n: String, t: Int, e: Int): String {
        val delimiter = n[e]
        val charToDigit = HashMap<Char, Char>(e)
        for (j in 0 until e) {
            charToDigit[n[j]] = HUNTER_ALPHABET[j]
        }
        val result = StringBuilder()
        var i = 0
        while (i < h.length) {
            val s = StringBuilder()
            while (i < h.length && h[i] != delimiter) {
                val ch = h[i]
                s.append(charToDigit[ch] ?: ch)
                i++
            }
            if (i < h.length && h[i] == delimiter) {
                if (s.isNotEmpty()) {
                    result.append((duf(s.toString(), e) - t).toChar())
                }
                i++
            }
        }
        return result.toString()
    }
}
