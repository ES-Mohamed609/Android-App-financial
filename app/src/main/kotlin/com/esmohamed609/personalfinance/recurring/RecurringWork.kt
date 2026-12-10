package com.esmohamed609.personalfinance.recurring

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.esmohamed609.personalfinance.FinanceApplication
import kotlinx.coroutines.CancellationException
import java.util.concurrent.TimeUnit

/**
 * Background scheduling of recurring income and expenses.
 *
 * - A periodic job every [PERIOD_HOURS] hours records dates that come due while the app is closed;
 *   WorkManager keeps it across reboots and app updates.
 * - A one-off run on every app start catches up dates missed while the device was off or the job
 *   was deferred, and runs again after a rule is saved or resumed.
 *
 * Both only call [com.esmohamed609.personalfinance.core.domain.recurring.RecurringTransactionProcessor],
 * which is idempotent: running it twice, or at the same time, never records a date twice.
 */
object RecurringWork {
    const val PERIODIC_NAME = "recurring-transactions-periodic"
    const val CATCH_UP_NAME = "recurring-transactions-catch-up"
    const val PERIOD_HOURS = 6L
    private const val TAG = "RecurringWork"

    /** Registers the periodic job (kept if it already exists) and runs a catch-up now. */
    fun start(context: Context) {
        try {
            val workManager = WorkManager.getInstance(context)
            workManager.enqueueUniquePeriodicWork(
                PERIODIC_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                PeriodicWorkRequestBuilder<RecurringTransactionsWorker>(PERIOD_HOURS, TimeUnit.HOURS).build(),
            )
            runNow(context)
        } catch (e: IllegalStateException) {
            // WorkManager isn't initialized (some test environments). The next start tries again.
            Log.w(TAG, "WorkManager unavailable, recurring work not scheduled", e)
        }
    }

    /**
     * Runs the processor soon. A request made while a run is in progress is appended after it, so a
     * rule saved mid-run is still picked up.
     */
    fun runNow(context: Context) {
        try {
            WorkManager.getInstance(context).enqueueUniqueWork(
                CATCH_UP_NAME,
                ExistingWorkPolicy.APPEND_OR_REPLACE,
                OneTimeWorkRequestBuilder<RecurringTransactionsWorker>().build(),
            )
        } catch (e: IllegalStateException) {
            Log.w(TAG, "WorkManager unavailable, catch-up not scheduled", e)
        }
    }
}

/** Records every due recurring date. Retries with backoff when the database fails. */
class RecurringTransactionsWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as FinanceApplication).container
        return try {
            val summary = container.recurringUseCases.processor.runDue()
            if (summary.hasMore) RecurringWork.runNow(applicationContext)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("RecurringWork", "Recurring run failed", e)
            if (runAttemptCount < MAX_ATTEMPTS) Result.retry() else Result.failure()
        }
    }

    private companion object {
        const val MAX_ATTEMPTS = 5
    }
}
