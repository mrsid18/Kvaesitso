package de.mm20.launcher2.semantic

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VectorsTest {
    @Test
    fun normalizesBeforeStoringAsBytes() {
        assertArrayEquals(byteArrayOf(76, -102), quantize(floatArrayOf(3f, -4f)))
        assertArrayEquals(byteArrayOf(127, 0), quantize(floatArrayOf(0.001f, 0f)))
        assertArrayEquals(byteArrayOf(0, 0), quantize(floatArrayOf(0f, 0f)))
    }

    private fun vectors(vararg passages: Pair<Long, FloatArray>): Vectors {
        return Vectors(
            madeWith = "m",
            dimensions = 2,
            passages = LongArray(passages.size) { it + 1L },
            entries = LongArray(passages.size) { passages[it].first },
            bytes = passages.flatMap { quantize(it.second).toList() }.toByteArray(),
        )
    }

    private val index = vectors(
        10L to floatArrayOf(0f, 1f),
        10L to floatArrayOf(1f, 1f),
        20L to floatArrayOf(1f, 0f),
        30L to floatArrayOf(-1f, 0f),
    )

    @Test
    fun returnsTheBestPassageOfEachEntry() {
        val hits = index.closest(quantize(floatArrayOf(1f, 0f)), limit = 5, minimum = Float.NEGATIVE_INFINITY)

        assertEquals(listOf(3L, 2L, 4L), hits.map { it.passage })
        assertEquals(1f, hits[0].score, 0.01f)
        assertEquals(0.707f, hits[1].score, 0.01f)
        assertEquals(-1f, hits[2].score, 0.01f)
    }

    @Test
    fun appliesTheLimitAndTheMinimum() {
        val query = quantize(floatArrayOf(1f, 0f))

        assertEquals(listOf(3L), index.closest(query, limit = 1, minimum = 0f).map { it.passage })
        assertEquals(listOf(3L, 2L), index.closest(query, limit = 5, minimum = 0.5f).map { it.passage })
    }

    @Test
    fun findsNothingInAnEmptyIndex() {
        assertEquals(emptyList<Hit>(), vectors().closest(byteArrayOf(1, 0), limit = 3, minimum = 0f))
    }
}
