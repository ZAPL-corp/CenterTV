package ru.centertv.app.ui

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.LinearInterpolator
import kotlin.math.cos
import kotlin.math.sin

/**
 * Медленно плавающие закруглённые фигуры Material You на фоне главного меню.
 * Рисуются одним View, чтобы не нагружать слабые ТВ-приставки.
 */
class My3BackgroundView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var progress = 0f

    private val animator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 48_000L
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            progress = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun setActive(active: Boolean) {
        if (active) {
            if (!animator.isStarted) animator.start()
        } else {
            animator.cancel()
            progress = 0f
            invalidate()
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val t = progress * (Math.PI * 2).toFloat()
        val unit = minOf(w, h)

        drawCircle(
            canvas,
            x = w * 0.10f + sin(t) * w * 0.03f,
            y = h * 0.16f + cos(t * 0.8f) * h * 0.03f,
            radius = unit * 0.24f,
            color = 0xFF6750A4.toInt(),
            alpha = 22
        )

        drawRoundedSquare(
            canvas,
            x = w * 0.86f + cos(t * 0.9f) * w * 0.025f,
            y = h * 0.34f + sin(t * 0.7f) * h * 0.03f,
            size = unit * 0.30f,
            rotation = sin(t * 0.6f) * 12f,
            color = 0xFF386A20.toInt(),
            alpha = 18
        )

        drawPill(
            canvas,
            x = w * 0.22f + cos(t * 1.1f) * w * 0.03f,
            y = h * 0.82f + sin(t * 0.8f) * h * 0.025f,
            width = unit * 0.44f,
            height = unit * 0.16f,
            rotation = cos(t * 0.5f) * 8f,
            color = 0xFF006A6A.toInt(),
            alpha = 16
        )

        drawClover(
            canvas,
            x = w * 0.78f + sin(t * 0.85f) * w * 0.03f,
            y = h * 0.80f + cos(t * 0.65f) * h * 0.03f,
            radius = unit * 0.075f,
            color = 0xFFFFB4AB.toInt(),
            alpha = 14
        )

        drawCircle(
            canvas,
            x = w * 0.55f + sin(t * 0.55f) * w * 0.04f,
            y = h * 0.10f + cos(t * 0.9f) * h * 0.03f,
            radius = unit * 0.11f,
            color = 0xFF7D5260.toInt(),
            alpha = 18
        )
    }

    private fun drawCircle(
        canvas: Canvas,
        x: Float,
        y: Float,
        radius: Float,
        color: Int,
        alpha: Int
    ) {
        paint.color = color
        paint.alpha = alpha
        canvas.drawCircle(x, y, radius, paint)
    }

    private fun drawRoundedSquare(
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        rotation: Float,
        color: Int,
        alpha: Int
    ) {
        paint.color = color
        paint.alpha = alpha

        canvas.save()
        canvas.rotate(rotation, x, y)
        rect.set(x - size / 2f, y - size / 2f, x + size / 2f, y + size / 2f)
        canvas.drawRoundRect(rect, size * 0.34f, size * 0.34f, paint)
        canvas.restore()
    }

    private fun drawPill(
        canvas: Canvas,
        x: Float,
        y: Float,
        width: Float,
        height: Float,
        rotation: Float,
        color: Int,
        alpha: Int
    ) {
        paint.color = color
        paint.alpha = alpha

        canvas.save()
        canvas.rotate(rotation, x, y)
        rect.set(x - width / 2f, y - height / 2f, x + width / 2f, y + height / 2f)
        canvas.drawRoundRect(rect, height / 2f, height / 2f, paint)
        canvas.restore()
    }

    private fun drawClover(
        canvas: Canvas,
        x: Float,
        y: Float,
        radius: Float,
        color: Int,
        alpha: Int
    ) {
        paint.color = color
        paint.alpha = alpha

        val offset = radius * 0.72f
        canvas.drawCircle(x - offset, y, radius, paint)
        canvas.drawCircle(x + offset, y, radius, paint)
        canvas.drawCircle(x, y - offset, radius, paint)
        canvas.drawCircle(x, y + offset, radius, paint)
    }

    override fun onDetachedFromWindow() {
        animator.cancel()
        super.onDetachedFromWindow()
    }
}
