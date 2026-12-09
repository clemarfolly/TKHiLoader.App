package com.clemarfolly.tkhiloader

import android.app.Application
import com.clemarfolly.tkhiloader.data.LocalLibrary
import com.clemarfolly.tkhiloader.data.ServerRepository
import com.clemarfolly.tkhiloader.data.SettingsRepository

class TkApp : Application() {
    lateinit var settings: SettingsRepository
        private set
    lateinit var servers: ServerRepository
        private set
    lateinit var library: LocalLibrary
        private set

    override fun onCreate() {
        super.onCreate()
        settings = SettingsRepository(this)
        servers = ServerRepository(this)
        library = LocalLibrary(this)
    }
}
