package com.iamfaizankhalid.eyecare

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityManager
import java.lang.ref.WeakReference

/**
 * Optional accessibility service that collapses the notification shade if it is pulled down
 * during a break. It only reacts to SystemUI window changes while [BreakHostActivity] is showing.
 */
class ShadeGuardService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var attempt = 0
    private val retryDismiss = object : Runnable {
        override fun run() {
            if (!BreakHostActivity.isShowing()) return
            dismissShade()
            attempt++
            if (attempt < RETRY_INTERVALS_MS.size) {
                handler.postDelayed(this, RETRY_INTERVALS_MS[attempt])
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = WeakReference(this)
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = WeakReference(this)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.packageName != SYSTEM_UI) return
        if (!BreakHostActivity.isShowing()) return
        scheduleDismiss()
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        clearInstance()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        clearInstance()
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun scheduleDismiss() {
        handler.removeCallbacks(retryDismiss)
        attempt = 0
        handler.post(retryDismiss)
    }

    private fun dismissShade() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)
        } else {
            performGlobalAction(GLOBAL_ACTION_BACK)
        }
    }

    private fun clearInstance() {
        if (instance?.get() === this) instance = null
        handler.removeCallbacks(retryDismiss)
    }

    companion object {
        private const val SYSTEM_UI = "com.android.systemui"
        private val RETRY_INTERVALS_MS = longArrayOf(0, 80, 150, 250, 350, 450, 500)

        private var instance: WeakReference<ShadeGuardService>? = null

        fun isEnabled(context: Context): Boolean {
            val manager = context.getSystemService(AccessibilityManager::class.java) ?: return false
            val services = manager.getEnabledAccessibilityServiceList(
                AccessibilityServiceInfo.FEEDBACK_ALL_MASK,
            )
            return services.any { info ->
                val serviceInfo = info.resolveInfo?.serviceInfo ?: return@any false
                serviceInfo.packageName == context.packageName &&
                    serviceInfo.name == ShadeGuardService::class.java.name
            }
        }

        /** Called when the break host loses focus, e.g. because the shade just took over. */
        fun requestDismiss() {
            val service = instance?.get() ?: return
            if (!BreakHostActivity.isShowing()) return
            service.scheduleDismiss()
        }
    }
}
