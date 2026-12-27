package de.mm20.launcher2.semantic

import org.koin.dsl.module

val semanticModule = module {
    single<SemanticSearchService> { NoSemanticSearch() }
}
