package com.example.sharedrop

import android.app.Application

class ShareDropApp : Application() {
    lateinit var container: ShareDropContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = ShareDropContainer(this)
    }

    override fun onTerminate() {
        super.onTerminate()
        container.release()
    }
}
