package com.example.mocklocation

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator

/**
 * Apple style switch: OFF = safed track, ON = green track.
 * Knob spring animation ke saath slide hota hai, press par thora stretch hota hai.
 *
 * onToggle(want) -> true return karein to switch badal jata hai, false par wahin rehta hai.
 */
class IosSwitch(context: Context) : View(context) {

    var isOn = false
        private set
    var onToggle: ((Boolean) -> Boolean)? = null

    private val d = resources.displayMetrics.density
    private var progress = 0f      // 0 = off, 1 = on (spring ki wajah se thora cross kar sakta hai)
    private var press = 0f         // 0..1 knob stretch
    private var anim: ValueAnimator? = null
    private var pressAnim: ValueAnimator? = null

    private val green = Color.parseColor("#34C759")
    private val offBorder = Color.parseColor("#D1D1D6")
    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeWidth = 1.5f * d
    }
    private val knobPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        setShadowLayer(3f * d, 0f, 1.5f * d, Color.argb(70, 0, 0, 0))
    }
    private val rect = RectF()

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null) // knob shadow ke liye
        isClickable = true
    }

    override fun onMeasure(w: Int, h: Int) =
        setMeasuredDimension((51 * d).toInt(), (31 * d).toInt())

    fun setChecked(on: Boolean, animate: Boolean = true) {
        if (on == isOn && (!animate || progress == if (on) 1f else 0f)) return
        isOn = on
        animateTo(if (on) 1f else 0f, animate)
    }

    private fun animateTo(target: Float, animate: Boolean) {
        anim?.cancel()
        if (!animate) { progress = target; invalidate(); return }
        anim = ValueAnimator.ofFloat(progress, target).apply {
            duration = 380
            interpolator = OvershootInterpolator(1.15f)
            addUpdateListener { progress = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    private fun animatePress(to: Float) {
        pressAnim?.cancel()
        pressAnim = ValueAnimator.ofFloat(press, to).apply {
            duration = 140
            addUpdateListener { press = it.animatedValue as Float; invalidate() }
            start()
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> animatePress(1f)
            MotionEvent.ACTION_UP -> {
                animatePress(0f)
                if (isEnabled) performClick()
            }
            MotionEvent.ACTION_CANCEL -> animatePress(0f)
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        val want = !isOn
        val allowed = onToggle?.invoke(want) ?: true
        performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        if (allowed) setChecked(want, true)
        return true
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        val p = progress.coerceIn(0f, 1f)

        // Track: safed -> green
        trackPaint.color = blend(Color.WHITE, green, p)
        rect.set(1.5f * d, 1.5f * d, w - 1.5f * d, h - 1.5f * d)
        c.drawRoundRect(rect, h / 2, h / 2, trackPaint)
        borderPaint.color = blend(offBorder, green, p)
        c.drawRoundRect(rect, h / 2, h / 2, borderPaint)

        // Knob
        val inset = 3f * d
        val kh = h - inset * 2
        val kw = kh + press * 4f * d
        val minLeft = inset
        val maxLeft = w - inset - kw
        val left = minLeft + (maxLeft - minLeft) * progress
        rect.set(left, inset, left + kw, inset + kh)
        c.drawRoundRect(rect, kh / 2, kh / 2, knobPaint)
    }

    private fun blend(a: Int, b: Int, t: Float): Int {
        fun ch(x: Int, y: Int) = (x + (y - x) * t).toInt().coerceIn(0, 255)
        return Color.rgb(
            ch(Color.red(a), Color.red(b)),
            ch(Color.green(a), Color.green(b)),
            ch(Color.blue(a), Color.blue(b))
        )
    }
}
