package com.dicelive.app.rendering

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import com.dicelive.app.model.RollChargeState
import com.dicelive.app.physics.DicePhysicsWorld

/**
 * OpenGL ES 2.0 surface hosting [DiceGLRenderer] with:
 * - Single tap: normal roll (Level 1)
 * - Press & hold (up to 5s): charges throw force across 5 levels, releases to roll
 * - Double tap: reset & center dice
 */
class DiceSurfaceView(
    context: Context,
    physicsWorld: DicePhysicsWorld
) : GLSurfaceView(context) {

    private val renderer: DiceGLRenderer = DiceGLRenderer(physicsWorld)

    var onTapTray: (() -> Unit)? = null
    var onDoubleTapTray: (() -> Unit)? = null
    var onChargeUpdate: ((holdDurationMs: Long) -> Unit)? = null
    var onChargeRelease: ((holdDurationMs: Long) -> Unit)? = null
    var onChargeCancel: (() -> Unit)? = null

    private var isPressing: Boolean = false
    private var isCharging: Boolean = false
    private var suppressHoldUntilUp: Boolean = false
    private var pressStartMs: Long = 0L
    private var lastHapticBucket: Int = -1

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onDown(e: MotionEvent): Boolean = true

            override fun onSingleTapConfirmed(e: MotionEvent): Boolean {
                if (!isCharging) {
                    performClick()
                    onTapTray?.invoke()
                }
                return true
            }

            override fun onDoubleTap(e: MotionEvent): Boolean {
                suppressHoldUntilUp = true
                cancelChargeInternal(notifyListener = true)
                onDoubleTapTray?.invoke()
                return true
            }
        }
    )

    private val holdTickRunnable = object : Runnable {
        override fun run() {
            if (!isPressing || suppressHoldUntilUp) return

            val elapsedMs = (SystemClock.uptimeMillis() - pressStartMs)
                .coerceIn(0L, RollChargeState.MAX_HOLD_DURATION_MS)

            if (!isCharging) {
                isCharging = true
                lastHapticBucket = 0
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
            } else {
                // Fire a subtle haptic pulse as each 0.5-second level threshold is reached
                val bucket = (elapsedMs / RollChargeState.LEVEL_STEP_DURATION_MS).toInt()
                if (bucket > lastHapticBucket) {
                    lastHapticBucket = bucket
                    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                }
            }

            onChargeUpdate?.invoke(elapsedMs)

            if (isPressing && elapsedMs < RollChargeState.MAX_HOLD_DURATION_MS) {
                postOnAnimation(this)
            }
        }
    }

    init {
        setEGLContextClientVersion(2)
        setEGLConfigChooser(8, 8, 8, 8, 16, 0)
        preserveEGLContextOnPause = true
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    override fun onResume() {
        super.onResume()
        renderer.resetFrameClock()
    }

    override fun onPause() {
        cancelChargeInternal(notifyListener = true)
        super.onPause()
    }

    override fun onDetachedFromWindow() {
        cancelChargeInternal(notifyListener = false)
        super.onDetachedFromWindow()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isPressing = true
                isCharging = false
                suppressHoldUntilUp = false
                lastHapticBucket = -1
                pressStartMs = SystemClock.uptimeMillis()
                removeCallbacks(holdTickRunnable)
                postDelayed(holdTickRunnable, RollChargeState.HOLD_ACTIVATION_MS)
                return gestureDetector.onTouchEvent(event)
            }

            MotionEvent.ACTION_UP -> {
                isPressing = false
                removeCallbacks(holdTickRunnable)

                if (isCharging) {
                    val finalHoldMs = (SystemClock.uptimeMillis() - pressStartMs)
                        .coerceIn(0L, RollChargeState.MAX_HOLD_DURATION_MS)
                    isCharging = false
                    lastHapticBucket = -1
                    // Reset gesture detector cleanly so release doesn't also trigger single-tap
                    val cancelEvent = MotionEvent.obtain(event).apply {
                        action = MotionEvent.ACTION_CANCEL
                    }
                    gestureDetector.onTouchEvent(cancelEvent)
                    cancelEvent.recycle()

                    onChargeRelease?.invoke(finalHoldMs)
                    return true
                }

                suppressHoldUntilUp = false
                return gestureDetector.onTouchEvent(event)
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelChargeInternal(notifyListener = true)
                return gestureDetector.onTouchEvent(event)
            }

            else -> {
                if (isCharging) {
                    // While holding to charge, ignore slight thumb drift so charging never aborts accidentally
                    return true
                }
                return gestureDetector.onTouchEvent(event)
            }
        }
    }

    private fun cancelChargeInternal(notifyListener: Boolean) {
        val wasCharging = isCharging
        isPressing = false
        isCharging = false
        lastHapticBucket = -1
        removeCallbacks(holdTickRunnable)
        if (wasCharging && notifyListener) {
            onChargeCancel?.invoke()
        }
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
