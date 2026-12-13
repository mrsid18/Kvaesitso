package de.mm20.launcher2.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import de.mm20.launcher2.calendar.providers.TasksCalendarEvent
import de.mm20.launcher2.search.CalendarEvent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

enum class TasksAccess {
    NotInstalled,

    /** Installed, but too old to be written to from other apps. */
    ReadOnly,
    NeedsPermission,
    Ready,
}

/**
 * Changes tasks in Tasks.org, through the API it has for other apps.
 * https://github.com/tasks/tasks/blob/main/CONTENT_PROVIDER.md
 */
interface TasksEditor {
    fun access(): TasksAccess

    /** Whether [task] is one that [setCompleted] can change. */
    fun canEdit(task: CalendarEvent): Boolean

    /** Creates a task that is due on [due] in the default list. False if that failed. */
    suspend fun create(title: String, due: LocalDate): Boolean

    /**
     * False if that failed. Completing a repeating task moves it to its next date instead, and doing
     * it twice skips one, so this must not be retried.
     */
    suspend fun setCompleted(task: CalendarEvent, completed: Boolean): Boolean
}

internal class TasksEditorImpl(private val context: Context) : TasksEditor {

    override fun access(): TasksAccess {
        val pm = context.packageManager
        if (pm.resolveContentProvider(AUTHORITY, 0)?.packageName != PACKAGE) {
            return if (pm.getLaunchIntentForPackage(PACKAGE) == null) TasksAccess.NotInstalled else TasksAccess.ReadOnly
        }
        val granted = listOf(READ_PERMISSION, WRITE_PERMISSION).all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
        return if (granted) TasksAccess.Ready else TasksAccess.NeedsPermission
    }

    override fun canEdit(task: CalendarEvent): Boolean = task is TasksCalendarEvent && access() == TasksAccess.Ready

    override suspend fun create(title: String, due: LocalDate): Boolean = edit {
        val values = ContentValues().apply {
            put("title", title)
            put("due_date", due.toString()) // a date without a time makes it an all-day task
        }
        context.contentResolver.insert(TASKS_URI, values) != null
    }

    override suspend fun setCompleted(task: CalendarEvent, completed: Boolean): Boolean {
        if (task !is TasksCalendarEvent) return false
        return edit {
            val values = ContentValues().apply {
                put("completed_at", if (completed) System.currentTimeMillis() else 0L)
            }
            context.contentResolver.update(ContentUris.withAppendedId(TASKS_URI, task.id), values, null, null) > 0
        }
    }

    private suspend fun edit(block: () -> Boolean): Boolean = withContext(Dispatchers.IO) {
        if (access() != TasksAccess.Ready) return@withContext false
        try {
            block()
        } catch (e: RuntimeException) {
            false // Permission revoked, a read-only list, or a change of the API, which isn't stable yet
        }
    }

    private companion object {
        const val PACKAGE = "org.tasks"
        const val AUTHORITY = "org.tasks.api"
        const val READ_PERMISSION = "org.tasks.permission.READ_TASKS"
        const val WRITE_PERMISSION = "org.tasks.permission.WRITE_TASKS"
        val TASKS_URI = "content://$AUTHORITY/v0/tasks".toUri()
    }
}
