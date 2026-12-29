package io.github.nikarmo.automessages

import android.app.Application
import io.github.nikarmo.automessages.data.Car
import io.github.nikarmo.automessages.data.Journal
import io.github.nikarmo.automessages.data.Settings

class App : Application() {
    override fun onCreate() {
        super.onCreate()
        Settings.init(this)
        Journal.init(this)
        Car.init(this)
    }
}
