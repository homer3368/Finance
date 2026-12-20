package com.homer3368.finance

import android.app.Application
import com.homer3368.finance.data.AppDatabase
import com.homer3368.finance.data.FinanceRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class App : Application() {

    val repository: FinanceRepository by lazy {
        FinanceRepository(AppDatabase.get(this))
    }

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        instance = this
        appScope.launch { repository.seedDefaultsIfEmpty() }
    }

    companion object {
        lateinit var instance: App
            private set
    }
}
