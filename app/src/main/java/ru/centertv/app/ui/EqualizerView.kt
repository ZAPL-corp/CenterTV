package ru.centertv.app.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.util.AttributeSet
import android.view.View
import java.util.Random
import kotlin.math.max
import kotlin.math.sin

class EqualizerView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    var onLevel: ((Float) -> Unit)? = null

    private val bars = 28
    private val levels = FloatArray(bars) { 0.18f }
    private val targets = FloatArray(bars) { 0.28f }
    private val weights = FloatArray(bars) { index ->
        (0.55f + 0.45f * sin(index * 0.75f)).coerceIn(0.42f, 1f)
    }

    private val random = Random()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var running = false

    private val ticker = object : Runnable {
        override fun run() {
            if (!running) return
            var sum = 0f
            for (index in levels.indices) {
                if (random.nextFloat() < 0.32f) {
                    targets[index] = 0.08f + random.nextFloat() * 0.92f
                }
                levels[index] += (targets[index] - levels[index]) * 0.55f
                sum += levels[index]
            }
            onLevel?.invoke((sum / levels.size).coerceIn(0f, 1f))
            invalidate()
            postDelayed(this, 55L)
        }
    }

    init {
        paint.color = Color.WHITE
        paint.alpha = 18
        paint.strokeWidth = 1f
    }

    fun start() {
        if (running) return
        running = true
        post(ticker)
    }

    fun stop() {
        running = false
        removeCallbacks(ticker)
        for (index in levels.indices) {
            levels[index] = 0.08f
            targets[index] = 0.08f
        }
        onLevel?.invoke(0f)
        invalidate()
    }

    override fun onDetachedFromWindow() {
        stop()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val shader = LinearGradient(
            0f,
            0f,
            0f,
            h.toFloat(),
            intArrayOf(Color.parseColor("#89D3FF"), Color.parseColor("#FFFFFF")),
            null,
            Shader.TileMode.CLAMP
        )
        barPaint.shader = shader
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val height = height.toFloat()
        if (height <= 0f || width <= 0) return

        for (step in 1..4) {
            val y = height * step / 5f
            canvas.drawLine(0f, y, width.toFloat(), y, paint)
        }

        val gap = width * 0.012f
        val available = width - gap * (bars + 1)
        val barWidth = max(2f, available / bars)
        val baseline = height - 2f

        for (index in 0 until bars) {
            val level = levels[index].coerceIn(0.03f, 1f)
            val barHeight = height * level * weights[index]
            val left = gap + index * (barWidth + gap)
            rect.set(left, baseline - barHeight, left + barWidth, baseline)
            canvas.drawRoundRect(rect, barWidth * 0.35f, barWidth * 0.35f, barPaint)
        }
    }
}
