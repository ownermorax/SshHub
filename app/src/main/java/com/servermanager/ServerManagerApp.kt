package com.servermanager

import android.app.Application
import com.servermanager.data.ServerRepository

/**
 * Application-класс. Инициализирует глобальный репозиторий.
 */
class ServerManagerApp : Application() {

    lateinit var repository: ServerRepository
        private set

    override fun onCreate() {
        super.onCreate()
        repository = ServerRepository(this)
    }
}