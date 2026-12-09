package com.dicelive.app.rendering

import android.content.Context
import android.opengl.GLSurfaceView
import android.view.MotionEvent
import android.view.ViewConfiguration
import com.dicelive.app.physics.DicePhysicsWorld
import kotlin.math.hypot

/**
 * OpenGL ES 2.0 surface hosting [DiceGLRenderer] with clean tap-to-roll gesture recognition.
 * Ignores drags so accidental swipes do not trigger unwanted rolls.
 */
class DiceSurfaceView(
    context: Context,
    physicsWorld: DicePhysicsWorld
) : GLSurfaceView(context) {

    private val renderer: DiceGLRenderer = DiceGLRenderer(physicsWorld)
    private val touchSlop: Int = ViewConfiguration.get(context).scaledTouchSlop

    private var downX: Float = 0f
    private var downY: Float = 0f
    private var isTapCandidate: Boolean = false

    var onTapTray: (() -> Unit)? = null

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

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                isTapCandidate = true
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (isTapCandidate) {
                    val distance = hypot(event.x - downX, event.y - downY)
                    if (distance > touchSlop) {
                        isTapCandidate = false
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (isTapCandidate) {
                    isTapCandidate = false
                    performClick()
                    onTapTray?.invoke()
                }
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                isTapCandidate = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }
}
