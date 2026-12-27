package de.mm20.launcher2.semantic

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject
import java.util.concurrent.TimeUnit

private const val NOW = "SemanticIndex"
private const val PERIODIC = "SemanticIndexPeriodic"

private val constraints = Constraints.Builder()
    .setRequiredNetworkType(NetworkType.CONNECTED)
    .setRequiresBatteryNotLow(true)
    .build()

internal class SemanticIndexWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params), KoinComponent {

    private val search: SemanticSearchServiceImpl by inject()

    override suspend fun doWork(): Result {
        // The computer is often asleep, so this is nothing to report
        return when (search.index()) {
            // A wrong key or a missing model doesn't fix itself soon
            null, SemanticError.Unauthorized, SemanticError.ModelNotFound -> Result.success()
            else -> Result.retry()
        }
    }

    companion object {
        /** Replaces a run that is waiting to start or retry. */
        internal fun runNow(context: Context) {
            val request = OneTimeWorkRequestBuilder<SemanticIndexWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(NOW, ExistingWorkPolicy.REPLACE, request)
        }

        internal fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<SemanticIndexWorker>(3, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 5, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
        }

        internal fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(NOW)
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC)
        }
    }
}
