package com.example.ai

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * RemoteControlService:
 * Android AccessibilityService that executes tap / click gestures based on (X, Y) coordinates
 * received from the remote streaming viewer (browser).
 */
class RemoteControlService : AccessibilityService() {

    companion object {
        private const val TAG = "RemoteControlService"

        @Volatile
        private var instance: RemoteControlService? = null

        private val _isServiceConnected = MutableStateFlow(false)
        val isServiceConnected = _isServiceConnected.asStateFlow()

        /**
         * Checks if the Accessibility Service is active and enabled by user.
         */
        fun isRunning(): Boolean = instance != null

        /**
         * Dispatches a tap gesture at coordinate (x, y).
         * Returns true if dispatchGesture was accepted by the system, false otherwise.
         */
        fun dispatchTap(x: Float, y: Float, durationMs: Long = 50L, callback: ((Boolean) -> Unit)? = null): Boolean {
            val service = instance
            if (service == null) {
                Log.w(TAG, "Cannot dispatch tap: RemoteControlService instance is null (Service not enabled in Accessibility Settings)")
                callback?.invoke(false)
                return false
            }

            return service.executeTap(x, y, durationMs, callback)
        }

        /**
         * Dispatches a swipe gesture from (startX, startY) to (endX, endY).
         */
        fun dispatchSwipe(
            startX: Float,
            startY: Float,
            endX: Float,
            endY: Float,
            durationMs: Long = 300L,
            callback: ((Boolean) -> Unit)? = null
        ): Boolean {
            val service = instance
            if (service == null) {
                Log.w(TAG, "Cannot dispatch swipe: RemoteControlService instance is null")
                callback?.invoke(false)
                return false
            }

            return service.executeSwipe(startX, startY, endX, endY, durationMs, callback)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        _isServiceConnected.value = true
        Log.i(TAG, "RemoteControlService connected and ready for remote gestures")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // No-op: We only act as an input executor for remote control
    }

    override fun onInterrupt() {
        Log.w(TAG, "RemoteControlService interrupted")
    }

    override fun onDestroy() {
        super.onDestroy()
        if (instance == this) {
            instance = null
            _isServiceConnected.value = false
        }
        Log.i(TAG, "RemoteControlService destroyed")
    }

    private fun executeTap(x: Float, y: Float, durationMs: Long, callback: ((Boolean) -> Unit)?): Boolean {
        return try {
            val tapPath = Path().apply {
                moveTo(x, y)
            }
            val stroke = GestureDescription.StrokeDescription(tapPath, 0, durationMs.coerceIn(10L, 500L))
            val gesture = GestureDescription.Builder()
                .addStroke(stroke)
                .build()

            val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    super.onCompleted(gestureDescription)
                    Log.d(TAG, "Tap at ($x, $y) completed successfully")
                    callback?.invoke(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    super.onCancelled(gestureDescription)
                    Log.w(TAG, "Tap at ($x, $y) cancelled by system")
                    callback?.invoke(false)
                }
            }, null)

            Log.d(TAG, "dispatchGesture for tap ($x, $y) returned: $dispatched")
            dispatched
        } catch (e: Exception) {
            Log.e(TAG, "Error executing tap gesture at ($x, $y)", e)
            callback?.invoke(false)
            false
        }
    }

    private fun executeSwipe(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        durationMs: Long,
        callback: ((Boolean) -> Unit)?
    ): Boolean {
        return try {
            val swipePath = Path().apply {
                moveTo(startX, startY)
                lineTo(endX, endY)
            }
            val stroke = GestureDescription.StrokeDescription(swipePath, 0, durationMs.coerceIn(50L, 2000L))
            val gesture = GestureDescription.Builder()
                .addStroke(stroke)
                .build()

            val dispatched = dispatchGesture(gesture, object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) {
                    super.onCompleted(gestureDescription)
                    Log.d(TAG, "Swipe from ($startX, $startY) to ($endX, $endY) completed")
                    callback?.invoke(true)
                }

                override fun onCancelled(gestureDescription: GestureDescription?) {
                    super.onCancelled(gestureDescription)
                    Log.w(TAG, "Swipe from ($startX, $startY) to ($endX, $endY) cancelled")
                    callback?.invoke(false)
                }
            }, null)

            dispatched
        } catch (e: Exception) {
            Log.e(TAG, "Error executing swipe gesture", e)
            callback?.invoke(false)
            false
        }
    }
}
