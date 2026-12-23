package com.example

import android.app.Application
import com.example.core.database.MyTimeSalaryDatabase
import com.example.core.notifications.NotificationHelper
import com.example.data.repository.AppRepository
import com.example.data.repository.BackupRepository

class AppContainer(application: Application) {
    val database: MyTimeSalaryDatabase = MyTimeSalaryDatabase.build(application)
    val repository: AppRepository = AppRepository(database)
    val backupRepository: BackupRepository = BackupRepository(application, database)
}

class MyTimeSalaryApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        NotificationHelper.ensureChannel(this)
    }
}
