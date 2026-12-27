package de.mm20.launcher2.semantic

import kotlin.math.roundToInt
import kotlin.math.sqrt

/** What the components of a vector of length 1 are multiplied by to be stored as bytes. */
private const val SCALE = 127

/** [vector] with length 1, in a byte per component. */
internal fun quantize(vector: FloatArray): ByteArray {
    var squares = 0.0
    for (value in vector) squares += value.toDouble() * value
    val scale = if (squares > 0) SCALE / sqrt(squares) else 0.0
    return ByteArray(vector.size) { (vector[it] * scale).roundToInt().toByte() }
}

/** @property score the cosine similarity */
internal data class Hit(val passage: Long, val score: Float)

/**
 * All vectors of the index, one after the other in [bytes]. The passages of an entry have to be next to
 * each other.
 *
 * @param passages the id of each vector's passage
 * @param entries the id of the entry each of those belongs to
 */
internal class Vectors(
    val madeWith: String?,
    val dimensions: Int,
    private val passages: LongArray,
    private val entries: LongArray,
    private val bytes: ByteArray,
    val size: Int = passages.size,
) {
    /** The best passage of each of the [limit] entries closest to [query]. */
    fun closest(query: ByteArray, limit: Int, minimum: Float, check: () -> Unit = {}): List<Hit> {
        require(query.size == dimensions)
        val hits = ArrayList<Hit>()
        var best = Int.MIN_VALUE
        var bestPassage = 0L
        for (i in 0 until size) {
            if (i % 1024 == 0) check()
            val offset = i * dimensions
            var product = 0
            for (j in 0 until dimensions) product += query[j] * bytes[offset + j]
            if (product > best) {
                best = product
                bestPassage = passages[i]
            }
            if (i == size - 1 || entries[i + 1] != entries[i]) {
                val score = best.toFloat() / (SCALE * SCALE)
                if (score >= minimum) hits += Hit(bestPassage, score)
                best = Int.MIN_VALUE
            }
        }
        hits.sortByDescending { it.score }
        return hits.take(limit)
    }
}
