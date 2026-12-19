package com.voicereminder.app.voice

import android.accessibilityservice.AccessibilityService
import android.os.SystemClock
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

/**
 * Optional user-enabled Accessibility Service allowing a quick double-press
 * of the Volume Down button to trigger offline voice recording even with the screen off.
 */
class VolumeButtonAccessibilityService : AccessibilityService() {

    private var lastVolumeDownAt = 0L

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // Not needed; only hardware key events are inspected.
    }

    override fun onInterrupt() = Unit

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN &&
            event.action == KeyEvent.ACTION_DOWN &&
            event.repeatCount == 0
        ) {
            val now = SystemClock.elapsedRealtime()
            if (now - lastVolumeDownAt in 80L..450L) {
                lastVolumeDownAt = 0L
                OffScreenRecordingService.start(this)
                return true
            }
            lastVolumeDownAt = now
        }
        return super.onKeyEvent(event)
    }
}
