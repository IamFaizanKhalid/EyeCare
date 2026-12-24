package com.iamfaizankhalid.eyecare

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Handles the Later and Skip buttons on the update-ready notification. */
class UpdateActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val version = intent.getStringExtra(UpdateManager.EXTRA_VERSION) ?: return
        when (intent.action) {
            UpdateManager.ACTION_UPDATE_LATER -> UpdateManager.postponeUpdate(context, version)
            UpdateManager.ACTION_UPDATE_SKIP -> UpdateManager.skipVersion(context, version)
        }
    }
}
