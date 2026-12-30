package uz.darkmora.app

import android.app.Application
import uz.darkmora.app.crash.DarkmoraCrashReporter
import uz.darkmora.app.data.AppSettings
import uz.darkmora.app.data.WatchProgress

class DarkmoraApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        DarkmoraCrashReporter.install(this)
        AppSettings.init(this)
        WatchProgress.init(this)
    }
}
