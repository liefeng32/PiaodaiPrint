package com.piaodai.print

import android.app.Application
import com.piaodai.print.print.PrintQueue
import com.piaodai.print.ui.Fonts

class PiaodaiApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Fonts.init(this)
        // Construct the queue early so its foreground-service/notification channel and
        // Bluetooth manager are ready before the first UI frame.
        PrintQueue.get(this)
    }
}
