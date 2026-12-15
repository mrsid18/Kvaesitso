package de.mm20.launcher2.searchable

import de.mm20.launcher2.database.SearchableDao
import de.mm20.launcher2.database.entities.SavedSearchableEntity
import de.mm20.launcher2.database.entities.SavedSearchableUpdateContentEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import java.lang.reflect.Proxy

class TouchTest {
    @Test
    fun firstLaunchCounts() = runBlocking {
        val dao = FakeDao()
        dao.touch(item("a"), 0.1)
        assertEquals(1, dao.rows.getValue("a").launchCount)
        assertEquals(0.1, dao.rows.getValue("a").weight, 1e-9)
    }

    @Test
    fun laterLaunchesCountOnceAndLowerTheOthers() = runBlocking {
        val dao = FakeDao()
        dao.touch(item("a"), 0.1)
        dao.touch(item("a"), 0.1)
        dao.touch(item("b"), 0.1)
        assertEquals(2, dao.rows.getValue("a").launchCount)
        assertEquals(0.19 * 0.9, dao.rows.getValue("a").weight, 1e-9)
        assertEquals(1, dao.rows.getValue("b").launchCount)
    }

    private fun item(key: String) = SavedSearchableEntity(key, "app", "", 0, 0, 0, 0.0)

    private val unused = Proxy.newProxyInstance(
        SearchableDao::class.java.classLoader, arrayOf(SearchableDao::class.java),
    ) { _, method, _ -> error("${method.name} is not faked") } as SearchableDao

    /** Does what the queries of [SearchableDao.touch] do. */
    private inner class FakeDao : SearchableDao by unused {
        val rows = mutableMapOf<String, SavedSearchableEntity>()

        private fun change(key: String, block: (SavedSearchableEntity) -> SavedSearchableEntity) {
            rows[key]?.let { rows[key] = block(it) }
        }

        override suspend fun touch(item: SavedSearchableEntity, alpha: Double) =
            super<SearchableDao>.touch(item, alpha)

        override suspend fun insert(searchable: SavedSearchableEntity): Long =
            if (rows.putIfAbsent(searchable.key, searchable) == null) 1 else -1

        override suspend fun update(searchable: SavedSearchableUpdateContentEntity) =
            change(searchable.key) { it.copy(serializedSearchable = searchable.serializedSearchable) }

        override fun incrementLaunchCount(key: String) = change(key) { it.copy(launchCount = it.launchCount + 1) }

        override fun increaseWeightWhere(key: String, alpha: Double) =
            change(key) { it.copy(weight = it.weight + alpha * (1 - it.weight)) }

        override fun reduceWeightExcept(key: String, alpha: Double) =
            rows.keys.filter { it != key }.forEach { other -> change(other) { it.copy(weight = it.weight * (1 - alpha)) } }
    }
}
