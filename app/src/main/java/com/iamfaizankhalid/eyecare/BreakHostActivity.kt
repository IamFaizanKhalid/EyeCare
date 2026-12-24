package com.iamfaizankhalid.eyecare

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import java.lang.ref.WeakReference

/**
 * Full-screen host for the break screen. Running the break UI inside a focused Activity is the
 * only reliable way to hide the system status bar (above which app overlays cannot draw) on
 * Samsung/One UI and modern Android. Started from the service thanks to the overlay permission.
 */
class BreakHostActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_FULLSCREEN or
                WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        setContentView(pendingView ?: FrameLayout(this).apply { setBackgroundColor(Color.BLACK) })
        pendingView = null
        current = WeakReference(this)
        hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        hideSystemBars()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            hideSystemBars()
        } else {
            // The notification shade grabbed focus via a top-edge swipe. ShadeGuardService
            // (accessibility) collapses it; keep re-asserting fullscreen in the meantime.
            ShadeGuardService.requestDismiss()
            for (delay in longArrayOf(0L, 100L, 250L, 450L, 700L, 1000L)) {
                window.decorView.postDelayed({ hideSystemBars() }, delay)
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // The break screen cannot be dismissed with Back.
    }

    override fun onDestroy() {
        if (current?.get() === this) current = null
        super.onDestroy()
    }

    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.setDecorFitsSystemWindows(false)
            window.insetsController?.apply {
                systemBarsBehavior =
                    WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                hide(
                    WindowInsets.Type.statusBars() or
                        WindowInsets.Type.navigationBars() or
                        WindowInsets.Type.systemBars(),
                )
            }
        }
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility =
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
    }

    companion object {
        private var current: WeakReference<BreakHostActivity>? = null
        private var pendingView: View? = null

        fun isShowing(): Boolean {
            val activity = current?.get()
            return activity != null && !activity.isFinishing
        }

        /** Starts or updates the host with [view]. Returns false if the activity could not start. */
        fun show(context: Context, view: View): Boolean {
            val existing = current?.get()
            if (existing != null && !existing.isFinishing) {
                existing.setContentView(view)
                existing.hideSystemBars()
                return true
            }
            pendingView = view
            val launched = runCatching {
                context.startActivity(
                    Intent(context, BreakHostActivity::class.java).addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_NO_ANIMATION or
                            Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                            Intent.FLAG_ACTIVITY_NO_USER_ACTION,
                    ),
                )
            }.isSuccess
            if (!launched) pendingView = null
            return launched
        }

        fun replaceContent(view: View) {
            val activity = current?.get()
            if (activity != null && !activity.isFinishing) activity.setContentView(view)
            else pendingView = view
        }

        fun dismiss() {
            pendingView = null
            val activity = current?.get() ?: return
            current = null
            runCatching { activity.finishAndRemoveTask() }
        }
    }
}
