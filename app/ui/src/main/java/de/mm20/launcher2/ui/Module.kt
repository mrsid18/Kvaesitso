package de.mm20.launcher2.ui

import de.mm20.launcher2.semantic.AppDescriptions
import de.mm20.launcher2.semantic.SemanticSource
import de.mm20.launcher2.ui.launcher.notes.VaultSource
import org.koin.android.ext.koin.androidContext
import org.koin.core.qualifier.named
import org.koin.dsl.module

val uiModule = module {
    single { VaultSource(androidContext()) }
    single<SemanticSource>(named("notes")) { get<VaultSource>() }
    factory { AppDescriptions(androidContext()) }
}
