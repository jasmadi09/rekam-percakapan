package id.confie.rekam

import org.junit.Assert.assertEquals
import org.junit.Test

class LogicTest {
    @Test fun splitsLongSegments() {
        assertEquals(listOf(0f to 28f, 28f to 56f, 56f to 60f), splitRange(0f, 60f))
        assertEquals(listOf(1f to 5f), splitRange(1f, 5f))
        assertEquals(emptyList<Pair<Float, Float>>(), splitRange(3f, 3f))
    }

    @Test fun mergesSameSpeakerAndDropsBlank() {
        val turns = listOf(
            Turn(1, 5f, 7f, "dua"), Turn(0, 0f, 2f, "halo"), Turn(0, 2f, 4f, "apa kabar"), Turn(1, 8f, 9f, " "),
        )
        assertEquals(listOf(Turn(0, 0f, 4f, "halo apa kabar"), Turn(1, 5f, 7f, "dua")), mergeTurns(turns))
    }

    @Test fun namesFollowFirstAppearance() {
        val turns = listOf(Turn(3, 0f, 1f, "a"), Turn(1, 1f, 2f, "b"), Turn(2, 2f, 3f, "c"))
        assertEquals(listOf(3, 1, 2), speakersInOrder(turns))
        assertEquals(mapOf(3 to "Budi", 1 to "Ani", 2 to "Pembicara 3"), defaultNames(listOf(3, 1, 2), listOf("Budi", "Ani")))
    }

    @Test fun sameNameJoinsClusters() {
        val turns = listOf(Turn(0, 0f, 1f, "a"), Turn(2, 1f, 2f, "b"), Turn(1, 2f, 3f, "c"))
        val named = namedTurns(turns, mapOf(0 to "Budi", 2 to "budi", 1 to "Ani"))
        assertEquals(listOf("Budi", "Ani"), named.map { it.first })
        assertEquals("a b", named[0].second.text)
    }

    @Test fun rolesAndCounts() {
        val setup = listOf("Budi", "Ani", "Citra")
        assertEquals("Host", roleFor(Mode.PODCAST, "budi", setup))
        assertEquals("Narasumber 2", roleFor(Mode.PODCAST, "Citra", setup))
        assertEquals("Narasumber", roleFor(Mode.WAWANCARA, "Ani", setup))
        assertEquals("", roleFor(Mode.MEETING, "Budi", setup))
        assertEquals(2, speakerCount(Mode.WAWANCARA, emptyList()))
        assertEquals(3, speakerCount(Mode.PODCAST, setup))
        assertEquals(-1, speakerCount(Mode.MEETING, listOf("Budi")))
        assertEquals("01:02:03", fmtTime(3723.9f))
    }
}
