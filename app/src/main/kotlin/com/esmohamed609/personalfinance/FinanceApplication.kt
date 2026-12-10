package com.esmohamed609.personalfinance

import android.app.Application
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
    }
}
