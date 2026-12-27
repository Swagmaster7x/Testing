package com.personal.tilesurge.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import android.view.WindowInsets
import kotlin.math.abs

/**
 * The one view of the app. It owns the current [Scene], runs the game clock at a steady
 * 60 ticks a second whatever the screen's refresh rate, and passes touches on.
 *
 * A game in progress is drawn on every refresh, not just on every tick: on a 90 or 120 Hz screen the frames that fall
 * between two ticks show things part-way ([Ui.ahead]), and a tile being dragged is drawn under the finger as it is now.
 */
@SuppressLint("ViewConstructor")
class GameView(context: Context, firstScene: ((App) -> Scene)? = null) : View(context) {

    val app = App(context, this)
    /** The very first time, the game opens on its lessons. */
    var scene: Scene = firstScene?.invoke(app)
        ?: if (app.prefs.lessonsDone) TitleScene(app) else PlayScene(app, Setup.Lesson(1))
        private set

    /** Told whenever the screen changes, so the activity can decide who handles Back. */
    var onSceneChanged: ((Scene) -> Unit)? = null

    private val insets = Rect()
    private val safe = RectF()
    private val exclusion = listOf(Rect())

    private var running = false
    private var lastNanos = 0L
    private var owedNanos = 0L

    private val frame = object : Choreographer.FrameCallback {
        override fun doFrame(now: Long) {
            if (!running) return
            if (lastNanos != 0L) {
                val passed = maxOf(1L, now - lastNanos)
                // On a screen that refreshes at very nearly the game's own rate, or twice or three times it, play
                // exactly one tick every frame, or every second or third. Otherwise the small mismatch would drop
                // or double a tick every few seconds.
                val frames = ((TICK_NANOS + passed / 2) / passed).coerceIn(1L, 4L)
                val even = TICK_NANOS / frames
                owedNanos += if (abs(passed - even) < even * 3 / 100) even + 1 else minOf(passed, MAX_CATCH_UP)
            }
            lastNanos = now
            var steps = 0
            while (owedNanos >= TICK_NANOS && steps < MAX_STEPS) {
                tick()
                owedNanos -= TICK_NANOS
                steps++
            }
            if (steps == MAX_STEPS) owedNanos = 0
            val smooth = scene.smooth
            app.ui.ahead = if (smooth) (owedNanos.toFloat() / TICK_NANOS).coerceIn(0f, 1f) else 0f
            if (steps > 0) syncAwake()
            if (steps > 0 || smooth) invalidate()
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    init {
        isHapticFeedbackEnabled = true
        isSoundEffectsEnabled = false
        contentDescription = "Tile Surge"
        syncRate()
    }

    /** Frames of the short fade left after a change of screen. */
    private var veil = 0

    private fun tick() {
        app.ui.clock++
        if (veil > 0) veil--
        scene.tick()
    }

    /** Asks screens that can vary their rate for all they have while a game is on, and for sixty on the menus. */
    private fun syncRate() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val rate = if (scene.smooth) REQUESTED_FRAME_RATE_CATEGORY_HIGH else 60f
        if (requestedFrameRate != rate) requestedFrameRate = rate
    }

    /** The screen is kept awake only while a game is actually running. */
    private fun syncAwake() {
        val awake = scene.keepScreenOn
        if (keepScreenOn != awake) keepScreenOn = awake
        syncRate()
    }

    fun show(next: Scene) {
        scene = next
        veil = VEIL
        app.sound.play(if (next is PlayScene && next.setup is Setup.Boss) Tune.BOSS else Tune.MAIN)
        relayout()
        syncAwake()
        onSceneChanged?.invoke(next)
        invalidate()
    }

    /** Starts the clock. Called when the app comes to the front. */
    fun resume() {
        if (running) return
        running = true
        app.sound.setMusicPlaying(true)
        lastNanos = 0L
        owedNanos = 0L
        Choreographer.getInstance().postFrameCallback(frame)
    }

    /** Stops the clock. Called when the app leaves the front. */
    fun pause() {
        running = false
        app.sound.setMusicPlaying(false)
        Choreographer.getInstance().removeFrameCallback(frame)
        scene.onInterrupted()
        syncAwake()
        invalidate()
    }

    /** The app is still in front but something covered it (the notification shade, a dialog). */
    fun interrupted() {
        scene.onInterrupted()
        syncAwake()
        invalidate()
    }

    fun back(): Boolean = scene.onBack()

    /** Runs the clock by hand. For tests. */
    fun step(ticks: Int) {
        app.ui.ahead = 0f
        repeat(ticks) { tick() }
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        relayout()
    }

    @Suppress("DEPRECATION")
    override fun onApplyWindowInsets(wi: WindowInsets): WindowInsets {
        // Keep clear of the camera cut-out, and of the system bars whenever they are showing.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val i = wi.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout())
            insets.set(i.left, i.top, i.right, i.bottom)
        } else {
            insets.set(wi.systemWindowInsetLeft, wi.systemWindowInsetTop, wi.systemWindowInsetRight, wi.systemWindowInsetBottom)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                wi.displayCutout?.let {
                    insets.left = maxOf(insets.left, it.safeInsetLeft)
                    insets.top = maxOf(insets.top, it.safeInsetTop)
                    insets.right = maxOf(insets.right, it.safeInsetRight)
                    insets.bottom = maxOf(insets.bottom, it.safeInsetBottom)
                }
            }
        }
        relayout()
        return wi
    }

    private fun relayout() {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        safe.set(insets.left.toFloat(), insets.top.toFloat(), w - insets.right, h - insets.bottom)
        if (safe.width() < w * 0.5f || safe.height() < h * 0.5f) safe.set(0f, 0f, w, h)
        // One unit is 1/360 of the width on a phone; on short or wide windows the height sets it instead.
        app.ui.unit = minOf(safe.width() / 360f, safe.height() / 640f)
        scene.resize(w, h, safe)
        // The whole view is play area: do not let an edge swipe meant for a tile go Back instead.
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            exclusion[0].set(0, 0, width, height)
            systemGestureExclusionRects = exclusion
        }
    }

    override fun onDraw(canvas: Canvas) {
        scene.draw(canvas)
        if (veil > 0) canvas.drawColor(Palette.withAlpha(0xFF0C0A20.toInt(), 0.9f * veil / VEIL))
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        // Moves are normally held back and handed over once a frame. In a game they are wanted as they happen.
        if (event.actionMasked == MotionEvent.ACTION_DOWN && scene.smooth) requestUnbufferedDispatch(event)
        val handled = scene.onTouch(event)
        if (!running) invalidate()
        return handled
    }

    private companion object {
        const val TICK_NANOS = 1_000_000_000L / 60
        const val MAX_STEPS = 5
        const val VEIL = 9
        const val MAX_CATCH_UP = 100_000_000L
    }
}
