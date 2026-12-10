package com.esmohamed609.personalfinance

import android.app.Application
import com.esmohamed609.personalfinance.recurring.RecurringWork
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class FinanceApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        // Receipts replaced in an edit, or picked in a form that was then discarded, are removed on
        // the next start, never while an Undo could still bring their expense back.
        applicationScope.launch { runCatching { container.pruneReceipts() } }
        // Records recurring income and expenses that came due while the app was closed, and keeps
        // the periodic background job registered.
        RecurringWork.start(this)
    }
}
