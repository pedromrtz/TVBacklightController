package com.tv.backlight

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.widget.ProgressBar
import android.widget.TextView

class RemoteAccessibilityService : AccessibilityService() {

    private lateinit var windowManager: WindowManager
    private var overlayView: View? = null
    private var enforcementOverlayView: View? = null
    private var streamingPackage: String? = null
    private val handler = Handler(Looper.getMainLooper())
    private val hideRunnable = Runnable { hideOverlay() }

    private var repeatingKey: Int? = null
    private val repeatRunnable = object : Runnable {
        override fun run() {
            repeatingKey?.let {
                handleKey(it)
                handler.postDelayed(this, 100)
            }
        }
    }


    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    Log.d("TVBACKLIGHT", "Screen OFF - System goes to sleep")
                    // 1. Hide the overlay and stop any repeating key action.
                    hideOverlay()
                    hideEnforcementOverlay()
                    streamingPackage = null
                    repeatingKey = null
                    handler.removeCallbacksAndMessages(null)

                    // 2. Stop the main foreground service.
                    val serviceIntent = Intent(context, BacklightService::class.java)
                    context.stopService(serviceIntent)
                }
                Intent.ACTION_SCREEN_ON -> {
                    Log.d("TVBACKLIGHT", "Screen ON - System wakes up")
                    // Restart the backlight service when the screen turns on.
                    val serviceIntent = Intent(context, BacklightService::class.java)
                    // Android 8.0 and later require startForegroundService for this service.
                    context.startForegroundService(serviceIntent)
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        BacklightController.refresh(this)
        Log.d("TVBACKLIGHT", "Accessibility connected")

        // Register the screen-state receiver when the Accessibility service connects.
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        registerReceiver(screenStateReceiver, filter)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null || event.eventType !in WINDOW_EVENTS) return

        val packageName = event.packageName?.toString() ?: return
        when {
            packageName in STREAMING_PACKAGES -> {
                streamingPackage = packageName
                updateEnforcementOverlay()
            }
            packageName == this.packageName || packageName == SYSTEM_UI_PACKAGE -> Unit
            else -> {
                streamingPackage = null
                hideEnforcementOverlay()
            }
        }
    }

    override fun onInterrupt() {}

    override fun onKeyEvent(event: KeyEvent): Boolean {
        Log.d("TVBACKLIGHT", "Key code: ${event.keyCode} action:${event.action}")

        if (event.keyCode == KeyEvent.KEYCODE_CHANNEL_UP || event.keyCode == KeyEvent.KEYCODE_CHANNEL_DOWN) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                if (repeatingKey == null) {
                    repeatingKey = event.keyCode
                    handleKey(event.keyCode)
                    handler.postDelayed(repeatRunnable, 500) // Initial delay before repeat
                }
            } else if (event.action == KeyEvent.ACTION_UP) {
                if (repeatingKey == event.keyCode) {
                    repeatingKey = null
                    handler.removeCallbacks(repeatRunnable)
                }
            }
            return true
        }

        return false
    }

    private fun handleKey(keyCode: Int) {
        when (keyCode) {
            KeyEvent.KEYCODE_CHANNEL_UP -> BacklightController.increase(this)
            KeyEvent.KEYCODE_CHANNEL_DOWN -> BacklightController.decrease(this)
        }
        if (streamingPackage != null) updateEnforcementOverlay()
        showOverlay()
    }

    /**
     * Some video apps request full window brightness. A transparent setting write cannot
     * override their per-window value, so this trusted accessibility window dims their
     * composed image to match the system brightness selected by the user.
     */
    private fun updateEnforcementOverlay() {
        if (streamingPackage == null) return

        val brightness = BacklightController.refresh(this) ?: return
        val opacity = 1f - brightness.toFloat() / MAX_BRIGHTNESS
        if (opacity <= 0f) {
            hideEnforcementOverlay()
            return
        }

        val view = enforcementOverlayView ?: View(this).apply {
            setBackgroundColor(Color.BLACK)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }.also { enforcementOverlayView = it }
        view.alpha = opacity

        if (view.parent == null) {
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                title = "TV Backlight enforcement"
            }
            windowManager.addView(view, params)
        }

        Log.d(
            TAG,
            "Enforcing ${BacklightController.value}% brightness over $streamingPackage"
        )
    }

    private fun hideEnforcementOverlay() {
        enforcementOverlayView?.let { view ->
            if (view.parent != null) windowManager.removeView(view)
            enforcementOverlayView = null
        }
    }

    private fun showOverlay() {
        handler.removeCallbacks(hideRunnable)

        if (overlayView == null) {
            val inflater = LayoutInflater.from(this)
            overlayView = inflater.inflate(R.layout.backlight_overlay, null)

            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = 100
            }
            windowManager.addView(overlayView, params)
        }

        overlayView?.let {
            val progressBar = it.findViewById<ProgressBar>(R.id.backlight_progress)
            val label = it.findViewById<TextView>(R.id.backlight_label)
            val currentVal = BacklightController.value
            progressBar.progress = currentVal
            label.text = "Backlight: $currentVal%"
        }

        handler.postDelayed(hideRunnable, 3000)
    }

    private fun hideOverlay() {
        overlayView?.let {
            windowManager.removeView(it)
            overlayView = null
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        hideOverlay()
        hideEnforcementOverlay()
        handler.removeCallbacksAndMessages(null)

        try {
            unregisterReceiver(screenStateReceiver)
        } catch (e: Exception) {
            Log.e("TVBACKLIGHT", "Receiver not registered", e)
        }
    }

    private companion object {
        const val TAG = "TVBACKLIGHT"
        const val SYSTEM_UI_PACKAGE = "com.android.systemui"
        const val MAX_BRIGHTNESS = 255

        val WINDOW_EVENTS = setOf(
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED
        )

        val STREAMING_PACKAGES = setOf(
            "com.netflix.ninja",
            "com.crunchyroll.crunchyroid",
            "com.disney.disneyplus",
            "com.wbd.stream",
            "com.amazon.amazonvideo.livingroom",
            "com.google.android.youtube.tv",
            "tv.twitch.android.app",
            "com.plexapp.android",
            "com.hulu.plus",
            "com.nathnetwork.xciptv"
        )
    }
}
