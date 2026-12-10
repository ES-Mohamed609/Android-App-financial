package com.esmohamed609.personalfinance

import android.app.Application

class FinanceApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}
