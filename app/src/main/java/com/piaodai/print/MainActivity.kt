package com.piaodai.print

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import com.piaodai.print.print.PrintKeepAliveService
import com.piaodai.print.ui.PiaodaiApp
import com.piaodai.print.ui.PiaodaiTheme
import com.piaodai.print.ui.PiaodaiViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: PiaodaiViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        consumeQueueIntent(intent)
        setContent {
            PiaodaiTheme {
                PiaodaiApp(viewModel)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeQueueIntent(intent)
    }

    private fun consumeQueueIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.getBooleanExtra(PrintKeepAliveService.EXTRA_OPEN_QUEUE, false)) {
            // Consume the flag so a configuration change or relaunch does not re-open it.
            intent.removeExtra(PrintKeepAliveService.EXTRA_OPEN_QUEUE)
            viewModel.openQueueFromIntent()
        }
    }
}
