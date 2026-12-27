package de.mm20.launcher2.semantic

import de.mm20.launcher2.search.Application
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.bind
import org.koin.dsl.module

val semanticModule = module {
    single { AppDescriptions(androidContext()) }
    single<SemanticSource>(named("apps")) { AppSource(androidContext(), get(named<Application>()), get()) }
    single { SemanticSearchServiceImpl(androidContext(), get()) { getAll<SemanticSource>() } } bind SemanticSearchService::class
}
