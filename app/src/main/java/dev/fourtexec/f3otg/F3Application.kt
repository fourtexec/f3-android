package dev.fourtexec.f3otg

import android.app.Application
import dev.fourtexec.f3otg.data.HistoryRepository

class F3Application : Application() {
    lateinit var history: HistoryRepository
        private set

    override fun onCreate() {
        super.onCreate()
        history = HistoryRepository(this)
    }
}
