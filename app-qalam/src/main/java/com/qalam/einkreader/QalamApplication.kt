package com.qalam.einkreader

import android.app.Application
import com.qalam.einkreader.data.PreferencesStore
import com.qalam.einkreader.data.QalamDatabase
import com.qalam.einkreader.data.QalamRepository
import com.qalam.einkreader.worker.DailySyncWorker

class QalamApplication : Application() {

    lateinit var database: QalamDatabase
        private set
    lateinit var preferences: PreferencesStore
        private set
    lateinit var repository: QalamRepository
        private set

    override fun onCreate() {
        super.onCreate()
        database = QalamDatabase(this)
        preferences = PreferencesStore(this)
        repository = QalamRepository(this, database, preferences)
        val settings = preferences.loadSettings()
        DailySyncWorker.schedule(this, settings.backgroundSyncEnabled)
    }
}
