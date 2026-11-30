package com.muss.app.core.crypto

/**
 * Exact Kotlin port of the 53-bit JavaScript hash (`hh` / `lhash`) and digit normalizer (`norm` / `lnorm`)
 * used in `admin.html`, `app.html`, and `index.html`.
 * Produces identical Firestore document IDs for `"muss-access:<code>"`.
 */
object MussHash {

    fun normalizeCode(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '\u0660'..'\u0669' -> sb.append(('0'.code + (ch.code - '\u0660'.code)).toChar())
                in '\u06F0'..'\u06F9' -> sb.append(('0'.code + (ch.code - '\u06F0'.code)).toChar())
                ' ', '\t', '\n', '\r' -> Unit
                in '\u200B'..'\u200F',
                in '\u202A'..'\u202E',
                in '\u2066'..'\u2069',
                '\uFEFF' -> Unit
                else -> if (!ch.isWhitespace()) sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun hashAccessCode(code: String): String = hh("muss-access:${normalizeCode(code)}")

    fun hh(str: String, seed: Int = 0): String {
        var h1 = (0xDEADBEEFL.toInt()) xor seed
        var h2 = 0x41C6CE57 xor seed
        for (i in str.indices) {
            val ch = str[i].code
            h1 = (h1 xor ch) * 2654435761L.toInt()
            h2 = (h2 xor ch) * 1597334677
        }
        h1 = ((h1 xor (h1 ushr 16)) * 2246822507L.toInt()) xor ((h2 xor (h2 ushr 13)) * 3266489909L.toInt())
        h2 = ((h2 xor (h2 ushr 16)) * 2246822507L.toInt()) xor ((h1 xor (h1 ushr 13)) * 3266489909L.toInt())
        val high21 = h2.toLong() and 0x1FFFFFL
        val low32 = h1.toLong() and 0xFFFFFFFFL
        val combined = high21 * 4294967296L + low32
        return combined.toString(36)
    }
}
