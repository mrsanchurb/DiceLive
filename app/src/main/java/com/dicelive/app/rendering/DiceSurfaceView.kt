package com.dicelive.app.rendering

import android.content.Context
import android.opengl.GLSurfaceView
import android.os.SystemClock
import android.view.GestureDetector
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.ViewConfiguration
import com.dicelive.app.model.RollChargeState
import com.dicelive.app.physics.DicePhysicsWorld
import kotlin.math.hypot

/**
 * OpenGL ES 2.0 surface hosting [DiceGLRenderer] with:
 * - Single tap: normal roll (Level 1)
 * - Press & hold: charges throw force across 5 levels (1/3s per level), releases to roll
 * - Swipe / fling: throws dice along the swipe direction at Strong power (Level 3)
 * - Double tap: reset & center dice
 */
class DiceSurfaceView(
    context: Context,
    physicsWorld: DicePhysicsWorld
) : GLSurfaceView(context) {

    private val renderer: DiceGLRenderer = DiceGLRenderer(physicsWorld)
    private val density: Float = context.resources.displayMetrics.density
    private val touchSlop: Float = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val minSwipeDistancePx: Float = 44f * density
    private val minSwipeVelocityPxPerSec: Float = 420f * density

    var onTapTray: (() -> Unit)? = null
    var onDoubleTapTray: (() -> Unit)? = null
    var onSwipeTray: ((dirX: Float, dirZ: Float) -> Unit)? = null
    var onChargeUpdate: ((holdDurationMs: Long) -> Unit)? = null
    var onChargeRelease: ((holdDurationMs: Long) -> Unit)? = null
    var onChargeCancel: (() -> Unit)? = null

    private var isPressing: Boolean = false
    private var isCharging: Boolean = false
    private var suppressHoldUntilUp: Boolean = false
    private var pressStartMs: Long = 0L
    private var downX: Float = 0f
    private var downY: Float = 0f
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

            override fun onFling(
                e1: MotionEvent?,
                e2: MotionEvent,
                velocityX: Float,
                velocityY: Float
            ): Boolean {
                if (isCharging) return false
                val startEvent = e1 ?: return false
                val dx = e2.x - startEvent.x
                val dy = e2.y - startEvent.y
                val distance = hypot(dx, dy)
                val speed = hypot(velocityX, velocityY)

                if (distance < minSwipeDistancePx || speed < minSwipeVelocityPxPerSec) {
                    return false
                }

                suppressHoldUntilUp = true
                cancelChargeInternal(notifyListener = true)
                performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                // Screen +X -> world +X; screen +Y (down) -> world +Z (toward viewer), -Y (up) -> -Z (away)
                onSwipeTray?.invoke(dx / distance, dy / distance)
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
                // Fire a subtle haptic pulse as each 1/3-second level threshold is reached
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
                downX = event.x
                downY = event.y
                removeCallbacks(holdTickRunnable)
                postDelayed(holdTickRunnable, RollChargeState.HOLD_ACTIVATION_MS)
                return gestureDetector.onTouchEvent(event)
            }

            MotionEvent.ACTION_MOVE -> {
                if (isCharging) {
                    // While charging, ignore slight thumb drift so charging never aborts accidentally
                    return true
                }
                // If user starts swiping before hold activates, cancel hold timer so swipe stays crisp
                if (hypot(event.x - downX, event.y - downY) > touchSlop * 1.8f) {
                    suppressHoldUntilUp = true
                    removeCallbacks(holdTickRunnable)
                }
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
                if (isCharging) return true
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
