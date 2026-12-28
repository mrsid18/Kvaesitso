package de.mm20.launcher2.search

interface SearchableDeserializer {
    suspend fun deserialize(serialized: String): SavableSearchable?
}
