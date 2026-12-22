package com.example.orderreminders.utils

/** Makes "أوجمنتين" match "اوجمنتين", and Arabic digits match Latin ones. */
object ArabicSearch {

    fun normalize(text: String): String = buildString(text.length) {
        for (c in text.trim().lowercase()) {
            when (c) {
                'أ', 'إ', 'آ', 'ٱ' -> append('ا')
                'ى' -> append('ي')
                'ة' -> append('ه')
                'ـ', in '\u064B'..'\u0652' -> Unit
                in '٠'..'٩' -> append('0' + (c - '٠'))
                else -> append(c)
            }
        }
    }

    /** Names starting with the query first, then names that contain it. */
    fun search(names: List<String>, normalized: List<String>, query: String, limit: Int): List<String> {
        val q = normalize(query)
        if (q.isEmpty()) return emptyList()
        val starts = ArrayList<String>()
        val contains = ArrayList<String>()
        for (i in names.indices) {
            val at = normalized[i].indexOf(q)
            if (at == 0) starts += names[i] else if (at > 0 && contains.size < limit) contains += names[i]
            if (starts.size == limit) break
        }
        return (starts + contains).take(limit)
    }
}
