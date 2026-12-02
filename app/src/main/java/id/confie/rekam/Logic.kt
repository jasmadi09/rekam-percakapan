package id.confie.rekam

// Pure logic, no Android APIs, so it runs in JVM unit tests.

enum class Mode(val label: String) { WAWANCARA("Wawancara"), PODCAST("Podcast"), MEETING("Meeting") }

data class Seg(val start: Float, val end: Float, val speaker: Int)
data class Turn(val speaker: Int, val start: Float, val end: Float, val text: String)

/** Split [start, end) into pieces of at most maxLen seconds: Whisper only sees 30 s at a time. */
fun splitRange(start: Float, end: Float, maxLen: Float = 28f): List<Pair<Float, Float>> {
    val out = mutableListOf<Pair<Float, Float>>()
    var s = start
    while (end - s > 0.01f) {
        val e = minOf(end, s + maxLen)
        out += s to e
        s = e
    }
    return out
}

/** Join consecutive non-empty turns of the same speaker into one paragraph. */
fun mergeTurns(turns: List<Turn>): List<Turn> {
    val out = mutableListOf<Turn>()
    for (t in turns.sortedBy { it.start }) {
        if (t.text.isBlank()) continue
        val last = out.lastOrNull()
        if (last != null && last.speaker == t.speaker) {
            out[out.lastIndex] = last.copy(end = t.end, text = last.text + " " + t.text)
        } else out += t
    }
    return out
}

/** Speaker ids in the order they first speak. */
fun speakersInOrder(turns: List<Turn>): List<Int> = turns.sortedBy { it.start }.map { it.speaker }.distinct()

/** First speaker gets the first name typed at setup (the host), and so on. */
fun defaultNames(order: List<Int>, names: List<String>): Map<Int, String> =
    order.mapIndexed { i, id -> id to (names.getOrNull(i)?.trim()?.takeIf { it.isNotEmpty() } ?: "Pembicara ${i + 1}") }.toMap()

/**
 * Turns labelled with the chosen names. Two clusters given the same name (diarization split one
 * person in two) become one speaker, and their consecutive turns are joined.
 */
fun namedTurns(turns: List<Turn>, names: Map<Int, String>): List<Pair<String, Turn>> {
    val out = mutableListOf<Pair<String, Turn>>()
    for (t in mergeTurns(turns)) {
        val name = names[t.speaker]?.trim()?.takeIf { it.isNotEmpty() } ?: "Pembicara ${t.speaker + 1}"
        val last = out.lastOrNull()
        if (last != null && last.first.equals(name, ignoreCase = true)) {
            out[out.lastIndex] = last.first to last.second.copy(end = t.end, text = last.second.text + " " + t.text)
        } else out += name to t
    }
    return out
}

/** Role comes from where the name sat in the setup list, so it follows the person, not the cluster. */
fun roleFor(mode: Mode, name: String, setupNames: List<String>): String {
    val i = setupNames.indexOfFirst { it.trim().equals(name.trim(), ignoreCase = true) }
    return when {
        mode == Mode.MEETING || i < 0 -> ""
        i == 0 -> "Host"
        mode == Mode.WAWANCARA -> "Narasumber"
        else -> "Narasumber $i"
    }
}

/** Number of speakers to ask the clusterer for; -1 lets it decide. */
fun speakerCount(mode: Mode, names: List<String>): Int = when {
    mode == Mode.WAWANCARA -> 2
    names.size >= 2 -> names.size
    else -> -1
}

fun fmtTime(sec: Float): String {
    val t = sec.toInt().coerceAtLeast(0)
    return "%02d:%02d:%02d".format(t / 3600, t / 60 % 60, t % 60)
}
