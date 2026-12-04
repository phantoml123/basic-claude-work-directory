package com.scrollrevise.app.ai

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.scrollrevise.app.AppGraph

/**
 * Android tells the app when the model download finishes, even if the app isn't open. Check the file
 * then, so AI marking is ready the next time a card pops up.
 */
class ModelDownloadReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
        val settings = AppGraph.get(context).settings
        val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
        if (id == -1L || id != settings.modelDownloadId) return
        val pending = goAsync()
        val app = context.applicationContext
        // Checking reads the whole model file, so not on the main thread.
        Thread {
            try {
                // (A model, or a model's vision part, which is downloaded straight after it.)
                ModelStore.find(settings.modelDownloadFor)?.let { ModelStore.state(app, settings, it) }
                    ?: ModelStore.state(app, settings, ModelStore.BEST)
            } finally {
                pending.finish()
            }
        }.start()
    }
}
