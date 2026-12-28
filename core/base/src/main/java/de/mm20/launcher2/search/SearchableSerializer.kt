package de.mm20.launcher2.search

interface SearchableSerializer {
    fun serialize(searchable: SavableSearchable): String?
    val typePrefix: String
}
