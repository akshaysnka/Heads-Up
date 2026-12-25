package com.headsup.app.core

/** Finds which words changed between two versions of an announcement. */
object TextDiff {
    enum class Change { SAME, ADDED, REMOVED }
    data class Piece(val text: String, val change: Change)

    /** Comparing word by word costs old x new. Past this, the changed stretch is shown as one block. */
    private const val MAX_WORK = 250_000
    private val token = Regex("""\S+\s*""")
    private val space = Regex("""\s+""")

    /** Spacing alone is not an edit. */
    fun same(a: String, b: String) = a.trim().replace(space, " ") == b.trim().replace(space, " ")

    fun compare(old: String, new: String): List<Piece> {
        val a = token.findAll(old).map { it.value }.toList()
        val b = token.findAll(new).map { it.value }.toList()
        val ka = a.map { it.trimEnd() }
        val kb = b.map { it.trimEnd() }
        var head = 0
        while (head < a.size && head < b.size && ka[head] == kb[head]) head++
        var tail = 0
        while (tail < a.size - head && tail < b.size - head && ka[a.size - 1 - tail] == kb[b.size - 1 - tail]) tail++

        val out = ArrayList<Piece>()
        fun add(text: String, change: Change) {
            val last = out.lastOrNull()
            // The last word of a text has no space after it, but something may now follow it.
            val gap = if (last != null && !last.text.last().isWhitespace()) " " else ""
            if (last?.change == change) out[out.lastIndex] = Piece(last.text + gap + text, change)
            else {
                if (gap.isNotEmpty()) out[out.lastIndex] = Piece(last!!.text + gap, last.change)
                out += Piece(text, change)
            }
        }
        for (i in 0 until head) add(b[i], Change.SAME)
        val n = a.size - head - tail
        val m = b.size - head - tail
        if (n.toLong() * m > MAX_WORK) {
            for (i in 0 until n) add(a[head + i], Change.REMOVED)
            for (j in 0 until m) add(b[head + j], Change.ADDED)
        } else {
            // Longest run of words both versions share, counted from the end.
            val common = Array(n + 1) { IntArray(m + 1) }
            for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
                common[i][j] = if (ka[head + i] == kb[head + j]) common[i + 1][j + 1] + 1 else maxOf(common[i + 1][j], common[i][j + 1])
            }
            var i = 0
            var j = 0
            while (i < n || j < m) when {
                i < n && j < m && ka[head + i] == kb[head + j] -> { add(b[head + j], Change.SAME); i++; j++ }
                i < n && (j == m || common[i + 1][j] >= common[i][j + 1]) -> add(a[head + i++], Change.REMOVED)
                else -> add(b[head + j++], Change.ADDED)
            }
        }
        for (k in b.size - tail until b.size) add(b[k], Change.SAME)
        return out
    }

    /** The new text around the first change, short enough for a notification. */
    fun excerpt(old: String, new: String, before: Int = 5): String {
        val pieces = compare(old, new)
        val first = pieces.indexOfFirst { it.change == Change.ADDED }
        if (first < 0) {
            val gone = pieces.firstOrNull { it.change == Change.REMOVED } ?: return new.trim().replace(space, " ")
            return "Removed: ${gone.text.trim().replace(space, " ")}"
        }
        val lead = pieces.take(first).filter { it.change != Change.REMOVED }.joinToString("") { it.text }.trim().split(space).filter { it.isNotEmpty() }
        val rest = pieces.drop(first).filter { it.change != Change.REMOVED }.joinToString("") { it.text }.trim().replace(space, " ")
        return (if (lead.size > before) "…" else "") + (lead.takeLast(before) + rest).joinToString(" ")
    }
}
