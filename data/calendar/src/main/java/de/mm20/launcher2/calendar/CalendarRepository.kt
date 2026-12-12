package de.mm20.launcher2.calendar

import android.content.Context
import android.util.Log
import de.mm20.launcher2.calendar.providers.AndroidCalendarEvent
import de.mm20.launcher2.calendar.providers.AndroidCalendarProvider
import de.mm20.launcher2.calendar.providers.CalendarList
import de.mm20.launcher2.calendar.providers.CalendarProvider
import de.mm20.launcher2.calendar.providers.PluginCalendarProvider
import de.mm20.launcher2.calendar.providers.TasksCalendarProvider
import de.mm20.launcher2.permissions.PermissionGroup
import de.mm20.launcher2.permissions.PermissionsManager
import de.mm20.launcher2.plugin.PluginRepository
import de.mm20.launcher2.plugin.PluginType
import de.mm20.launcher2.preferences.search.CalendarSearchSettings
import de.mm20.launcher2.search.CalendarEvent
import de.mm20.launcher2.search.SearchableRepository
import de.mm20.launcher2.search.calendar.CalendarListType
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.combineTransform
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import kotlin.time.Duration.Companion.days

interface CalendarRepository : SearchableRepository<CalendarEvent> {
    fun findMany(
        from: Long = System.currentTimeMillis(),
        to: Long = from + 14 * 24 * 60 * 60 * 1000L,
        excludeCalendars: List<String> = emptyList(),
        excludeAllDayEvents: Boolean = false,
    ): Flow<ImmutableList<CalendarEvent>>

    fun getCalendars(providerId: String? = null): Flow<List<CalendarList>>

    suspend fun findAgenda(
        from: Long,
        to: Long,
        localCalendar: Boolean,
        localTasks: Boolean,
        pluginAuthorities: Set<String>,
        excludeCalendars: List<String>,
    ): List<CalendarEvent>
}

fun CalendarEvent.openAgendaEntry(context: Context, calendarPackage: String?): Boolean =
    if (this is AndroidCalendarEvent && calendarPackage != null) {
        launchInCalendar(context, calendarPackage) || launch(context, null)
    } else launch(context, null)

internal class CalendarRepositoryImpl(
    private val context: Context,
    private val permissionsManager: PermissionsManager,
    private val pluginRepository: PluginRepository,
    private val settings: CalendarSearchSettings,
) : CalendarRepository {

    override fun search(query: String, allowNetwork: Boolean): Flow<ImmutableList<CalendarEvent>> {
        if (query.isBlank() || query.length < 2) {
            return flow {
                emit(persistentListOf())
            }
        }

        val hasCalendarPermission = permissionsManager.hasPermission(PermissionGroup.Calendar)
        val hasTasksPermission = permissionsManager.hasPermission(PermissionGroup.Tasks)
        val providerIds = settings.providers
        val excludedCalendars = settings.excludedCalendars

        return combineTransform(
            hasCalendarPermission,
            hasTasksPermission,
            providerIds,
            excludedCalendars
        ) { calPerm, taskPerm, providerIds, excludedCalendars ->
            val providers = providerIds.mapNotNull {
                when (it) {
                    "local" -> if (calPerm) AndroidCalendarProvider(context) else null
                    "tasks.org" -> if (taskPerm) TasksCalendarProvider(context) else null
                    else -> PluginCalendarProvider(context, it)
                }
            }

            val now = System.currentTimeMillis()
            emitAll(
                queryCalendarEvents(
                    query = query,
                    excludeAllDayEvents = false,
                    excludeCalendars = excludedCalendars.toList(),
                    providers = providers,
                    intervalStart = now,
                    intervalEnd = now + 730.days.inWholeMilliseconds,
                    allowNetwork = allowNetwork,
                )
            )
        }
    }

    override fun findMany(
        from: Long,
        to: Long,
        excludeCalendars: List<String>,
        excludeAllDayEvents: Boolean,
    ): Flow<ImmutableList<CalendarEvent>> {
        val hasCalendarPermission = permissionsManager.hasPermission(PermissionGroup.Calendar)
        val hasTasksPermission = permissionsManager.hasPermission(PermissionGroup.Tasks)
        val plugins = pluginRepository.findMany(
            type = PluginType.Calendar,
            enabled = true,
        )
        return combineTransform(hasCalendarPermission, hasTasksPermission, plugins) { calPerm, taskPerm, plugins ->
            val providers = buildList {
                if (calPerm) add(AndroidCalendarProvider(context)) else null
                if (taskPerm) add(TasksCalendarProvider(context)) else null
                addAll(
                    plugins.map {
                        PluginCalendarProvider(context, it.authority)
                    }
                )
            }

            emitAll(
                queryCalendarEvents(
                    query = null,
                    intervalStart = from,
                    intervalEnd = to,
                    excludeAllDayEvents = excludeAllDayEvents,
                    excludeCalendars = excludeCalendars,
                    providers = providers,
                    allowNetwork = false,
                ).debounce(500)
            )
        }
    }

    override suspend fun findAgenda(
        from: Long,
        to: Long,
        localCalendar: Boolean,
        localTasks: Boolean,
        pluginAuthorities: Set<String>,
        excludeCalendars: List<String>,
    ): List<CalendarEvent> = coroutineScope {
        val providers = buildList {
            if (localCalendar && permissionsManager.checkPermissionOnce(PermissionGroup.Calendar)) add(AndroidCalendarProvider(context))
            if (localTasks && permissionsManager.checkPermissionOnce(PermissionGroup.Tasks)) add(TasksCalendarProvider(context))
            pluginAuthorities.forEach { add(PluginCalendarProvider(context, it)) }
        }
        providers.map { provider ->
            async {
                val excluded = excludeCalendars.forProvider(provider)
                try {
                    when (provider) {
                        is TasksCalendarProvider -> provider.findDueTasks(to, excluded)
                        is AndroidCalendarProvider -> provider.findAgenda(from, to, excluded.filter { it.toLongOrNull() != null })
                        is PluginCalendarProvider -> {
                            val lists = provider.getCalendarLists()
                            val hasTasks = lists.isEmpty() || lists.any { CalendarListType.Tasks in it.types }
                            provider.search(null, if (hasTasks) 0L else from, to, excluded, false, false)
                                .filter { it.isTask || it.endTime >= from }
                        }
                        else -> emptyList()
                    }
                } catch (e: SecurityException) {
                    Log.w("CalendarRepository", "Lost access to ${provider.namespace}", e)
                    emptyList()
                } catch (e: IllegalArgumentException) {
                    Log.w("CalendarRepository", "Unavailable calendar ${provider.namespace}", e)
                    emptyList()
                }
            }
        }.awaitAll().flatten()
    }

    private fun List<String>.forProvider(provider: CalendarProvider): List<String> = mapNotNull {
        // Plugin calendar IDs may contain ':' themselves, only split once.
        val (namespace, id) = it.split(":", limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        if (namespace == provider.namespace) id else null
    }

    private fun queryCalendarEvents(
        query: String?,
        intervalStart: Long,
        intervalEnd: Long,
        excludeAllDayEvents: Boolean = false,
        excludeCalendars: List<String> = emptyList(),
        allowNetwork: Boolean = false,
        providers: List<CalendarProvider>,
    ): Flow<ImmutableList<CalendarEvent>> = flow {
        supervisorScope {
            val result = MutableStateFlow(persistentListOf<CalendarEvent>())

            for (provider in providers) {
                launch {
                    val r = provider.search(
                        query,
                        from = intervalStart,
                        to = intervalEnd,
                        excludedCalendars = excludeCalendars.forProvider(provider),
                        excludeAllDayEvents = excludeAllDayEvents,
                        allowNetwork = allowNetwork,
                    )
                    result.update {
                        (it + r).toPersistentList()
                    }
                }
            }
            emitAll(result)
        }
    }

    override fun getCalendars(providerId: String?): Flow<List<CalendarList>> {
        val hasCalendarPermission = permissionsManager.hasPermission(PermissionGroup.Calendar)
        val hasTaskPermission = permissionsManager.hasPermission(PermissionGroup.Tasks)

        val providers: Flow<List<CalendarProvider>> = if (providerId != null) {
            when (providerId) {
                "local" -> hasCalendarPermission.map {
                    if (it) listOf(
                        AndroidCalendarProvider(
                            context
                        )
                    ) else emptyList()
                }

                "tasks.org" -> hasTaskPermission.map { if (it) listOf(TasksCalendarProvider(context)) else emptyList() }
                else -> pluginRepository.get(providerId).map {
                    if (it?.enabled == true) listOf(
                        PluginCalendarProvider(
                            context,
                            providerId
                        )
                    ) else emptyList()
                }
            }
        } else {
            val plugins = pluginRepository.findMany(
                type = PluginType.Calendar,
                enabled = true,
            )
            combine(
                hasCalendarPermission,
                hasTaskPermission,
                plugins
            ) { calPerm, tasksPerm, plugins ->
                buildList {
                    if (calPerm) add(AndroidCalendarProvider(context))
                    if (tasksPerm) add(TasksCalendarProvider(context))
                    addAll(plugins.map { PluginCalendarProvider(context, it.authority) })
                }
            }
        }

        return providers.transform { providers ->
            supervisorScope {
                val result = MutableStateFlow(emptyList<CalendarList>())
                for (provider in providers) {
                    launch {
                        val r = provider.getCalendarLists()
                        result.update { it + r }
                    }
                }
                emitAll(result)
            }
        }


    }
}
