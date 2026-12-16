package ru.centertv.app

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.util.TypedValue
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import kotlin.math.min

/**
 * Полноэкранное интерактивное меню «Итоги года с CenterTV».
 * Управляется пультом: OK — далее, влево/вправо — листать смотрящих.
 */
class YearReviewView(context: Context) : FrameLayout(context) {

    interface Listener {
        fun onClosed()
    }

    var listener: Listener? = null

    private val density = resources.displayMetrics.density
    private fun dp(value: Int): Int = (value * density).toInt()
    private fun dpf(value: Int): Float = value * density

    private val content = FrameLayout(context)

    private var stage = 0
    private var viewerIndex = 0
    private var miniRemote: MiniRemoteView? = null
    private var carouselHost: FrameLayout? = null

    private val viewers = listOf(
        Viewer("Бабушка", 100, "Абсолютная королева просмотра", "👑", crown = true),
        Viewer("Даша", 70, "Особенно по выходным", "📅"),
        Viewer("Саша", 45, "Проверял только обновления", "💻"),
        Viewer("Соня", 15, "Иногда поглядывала на экран", "👁"),
        Viewer("Мамимао", 5, "Почти не смотрела", "☹"),
        Viewer("Настя", 0, "Чтобы в следующем году посмотрела!", "❗"),
        Viewer("Серый", 0, "Чтобы в следующем году посмотрел!", "🐱"),
        Viewer("Кот", -1, "Главный фанат CenterTV", "🐾", golden = true),
        Viewer("Дед Мороз", 0, "Только под Новый год заглянул", "🎄")
    )

    val isShowing: Boolean
        get() = visibility == View.VISIBLE

    init {
        visibility = View.GONE
        isFocusable = true
        setBackgroundColor(Color.parseColor("#F00A0C0F"))

        val bg = ImageView(context).apply {
            setImageResource(R.drawable.year_review_bg)
            scaleType = ImageView.ScaleType.CENTER_CROP
            alpha = 0.55f
        }
        addView(bg, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        val scrim = View(context).apply {
            setBackgroundColor(Color.parseColor("#8C000000"))
        }
        addView(scrim, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))

        addView(content, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
    }

    fun open() {
        if (isShowing) return
        stage = 0
        viewerIndex = 0
        visibility = View.VISIBLE
        alpha = 0f
        requestFocus()
        animate().alpha(1f).setDuration(300L).start()
        showStage(0)
    }

    fun close() {
        if (!isShowing) return
        animate().alpha(0f).setDuration(240L).withEndAction {
            visibility = View.GONE
            content.removeAllViews()
            miniRemote = null
            carouselHost = null
            listener?.onClosed()
        }.start()
    }

    fun handleKey(keyCode: Int): Boolean {
        if (!isShowing) return false
        when (keyCode) {
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER -> onOk()
            KeyEvent.KEYCODE_DPAD_RIGHT -> onRight()
            KeyEvent.KEYCODE_DPAD_LEFT -> onLeft()
            KeyEvent.KEYCODE_BACK -> close()
        }
        return true
    }

    private fun onOk() {
        when (stage) {
            0 -> showStage(1)
            1 -> {
                viewerIndex = 0
                showStage(2)
            }
            2 -> showStage(3)
            else -> close()
        }
    }

    private fun onRight() {
        if (stage == 2 && viewerIndex < viewers.lastIndex) {
            viewerIndex++
            showViewer(1)
        }
    }

    private fun onLeft() {
        if (stage == 2 && viewerIndex > 0) {
            viewerIndex--
            showViewer(-1)
        }
    }

    private fun showStage(newStage: Int) {
        stage = newStage
        content.removeAllViews()
        miniRemote = null
        carouselHost = null

        val view = when (newStage) {
            0 -> buildIntro()
            1 -> buildChannel()
            2 -> buildViewers()
            else -> buildCongrats()
        }
        view.alpha = 0f
        view.translationY = dpf(24)
        view.scaleX = 0.97f
        view.scaleY = 0.97f
        content.addView(view, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        view.animate()
            .alpha(1f)
            .translationY(0f)
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(300L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun buildIntro(): View {
        val col = centeredColumn()
        col.addView(headline(context.getString(R.string.year_review_intro_title), 40))
        col.addView(subText(context.getString(R.string.year_review_intro_hint), 20, top = dp(16)))
        val remote = MiniRemoteView(context)
        remote.setHighlights(ok = true)
        miniRemote = remote
        col.addView(
            remote,
            LinearLayout.LayoutParams(dp(124), dp(192)).apply {
                topMargin = dp(30)
                gravity = Gravity.CENTER_HORIZONTAL
            }
        )
        return wrapCenter(col)
    }

    private fun buildChannel(): View {
        val col = centeredColumn()
        col.addView(headline(context.getString(R.string.year_review_channel_title), 36))

        val card = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_year_viewer_card)
            setPadding(dp(26), dp(20), dp(38), dp(20))
        }
        val logo = ImageView(context).apply {
            setImageResource(R.drawable.logo_1tv)
            scaleType = ImageView.ScaleType.FIT_CENTER
        }
        card.addView(logo, LinearLayout.LayoutParams(dp(190), dp(96)))

        val texts = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(24), 0, 0, 0)
        }
        texts.addView(textView("Первый канал", 34, Color.WHITE, bold = true))
        texts.addView(subText(context.getString(R.string.year_review_channel_note), 18, top = dp(4)))
        card.addView(texts)

        col.addView(
            card,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = dp(28)
                gravity = Gravity.CENTER_HORIZONTAL
            }
        )

        val remote = MiniRemoteView(context)
        remote.setHighlights(ok = true)
        miniRemote = remote
        col.addView(
            remote,
            LinearLayout.LayoutParams(dp(110), dp(170)).apply {
                topMargin = dp(30)
                gravity = Gravity.CENTER_HORIZONTAL
            }
        )
        return wrapCenter(col)
    }

    private fun buildViewers(): View {
        val root = FrameLayout(context)
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(50), 0, dp(50), 0)
        }
        col.addView(headline(context.getString(R.string.year_review_viewers_title), 32))

        val host = FrameLayout(context)
        carouselHost = host
        col.addView(
            host,
            LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                dp(268)
            ).apply { topMargin = dp(6) }
        )

        val remote = MiniRemoteView(context)
        remote.setHighlights(left = true, right = true)
        miniRemote = remote
        col.addView(
            remote,
            LinearLayout.LayoutParams(dp(104), dp(160)).apply {
                topMargin = dp(4)
                gravity = Gravity.CENTER_HORIZONTAL
            }
        )
        col.addView(subText(context.getString(R.string.year_review_viewers_hint), 16, top = dp(6)))

        root.addView(
            col,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )

        showViewer(0)
        return root
    }

    private fun buildCongrats(): View {
        val root = FrameLayout(context)
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(120), 0, dp(120), 0)
        }
        col.addView(textView("🎄 🎁 ❄", 34, Color.parseColor("#FFD60A"), bold = false).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.2f
        })
        col.addView(
            headline(context.getString(R.string.year_review_congrats_title), 42).apply {
                setPadding(0, dp(18), 0, 0)
            }
        )
        col.addView(
            subText(context.getString(R.string.year_review_congrats_text), 21, top = dp(20)).apply {
                gravity = Gravity.CENTER
            }
        )

        val remote = MiniRemoteView(context)
        remote.setHighlights(ok = true)
        miniRemote = remote
        col.addView(
            remote,
            LinearLayout.LayoutParams(dp(104), dp(160)).apply {
                topMargin = dp(26)
                gravity = Gravity.CENTER_HORIZONTAL
            }
        )
        col.addView(subText(context.getString(R.string.year_review_close_hint), 16, top = dp(8)))

        root.addView(
            col,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        return root
    }

    private fun showViewer(direction: Int) {
        val host = carouselHost ?: return
        host.removeAllViews()

        val screenWidth = resources.displayMetrics.widthPixels
        val cardWidth = min(dpf(600).toInt(), (screenWidth * 0.52f).toInt())
        val miniWidth = min(dp(230), (screenWidth * 0.2f).toInt())

        if (viewerIndex > 0) {
            val left = buildMiniCard(viewers[viewerIndex - 1])
            host.addView(
                left,
                FrameLayout.LayoutParams(
                    miniWidth,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.START or Gravity.CENTER_VERTICAL
                )
            )
            left.alpha = 0f
            left.scaleX = 0.82f
            left.scaleY = 0.82f
            left.animate().alpha(0.4f).scaleX(0.86f).scaleY(0.86f).setDuration(300L).start()
        }

        if (viewerIndex < viewers.lastIndex) {
            val right = buildMiniCard(viewers[viewerIndex + 1])
            host.addView(
                right,
                FrameLayout.LayoutParams(
                    miniWidth,
                    FrameLayout.LayoutParams.WRAP_CONTENT,
                    Gravity.END or Gravity.CENTER_VERTICAL
                )
            )
            right.alpha = 0f
            right.scaleX = 0.82f
            right.scaleY = 0.82f
            right.animate().alpha(0.4f).scaleX(0.86f).scaleY(0.86f).setDuration(300L).start()
        }

        val card = buildFullCard(viewers[viewerIndex], cardWidth)
        host.addView(
            card,
            FrameLayout.LayoutParams(
                cardWidth,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        card.alpha = 0f
        card.translationY = dpf(34)
        card.translationX = dpf(130) * direction
        card.animate()
            .alpha(1f)
            .translationX(0f)
            .translationY(0f)
            .setDuration(340L)
            .setInterpolator(DecelerateInterpolator())
            .start()
    }

    private fun buildFullCard(viewer: Viewer, cardWidth: Int): FrameLayout {
        val card = FrameLayout(context).apply {
            background = ContextCompat.getDrawable(context, R.drawable.bg_year_viewer_card)
        }
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(26), dp(22), dp(26), dp(22))
        }

        val nameRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        if (viewer.crown) {
            nameRow.addView(textView("👑", 32, Color.parseColor("#FFD60A"), bold = false).apply {
                setPadding(0, 0, dp(10), 0)
            })
        }
        nameRow.addView(textView(viewer.name, 36, Color.WHITE, bold = true))
        col.addView(nameRow)

        val noteRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        noteRow.addView(textView(viewer.emoji, 22, Color.WHITE, bold = false).apply {
            setPadding(0, 0, dp(8), 0)
        })
        noteRow.addView(textView(viewer.note, 18, Color.parseColor("#C7D2DC"), bold = false))
        col.addView(noteRow)

        val bar = ReviewBarView(context)
        val barWidth = min(dpf(460).toInt(), cardWidth - dp(56))
        col.addView(
            bar,
            LinearLayout.LayoutParams(barWidth, dp(22)).apply { topMargin = dp(22) }
        )
        bar.animateProgress(viewer.fraction, viewer.golden)

        val percentColor = if (viewer.golden) Color.parseColor("#FFD60A") else Color.WHITE
        col.addView(
            textView(viewer.label, 30, percentColor, bold = true).apply {
                setPadding(0, dp(12), 0, 0)
            }
        )

        card.addView(
            col,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.WRAP_CONTENT
            )
        )
        return card
    }

    private fun buildMiniCard(viewer: Viewer): View {
        val col = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            background = ContextCompat.getDrawable(context, R.drawable.bg_year_viewer_card)
            setPadding(dp(14), dp(12), dp(14), dp(12))
        }
        val name = if (viewer.crown) "${viewer.name} 👑" else viewer.name
        col.addView(textView(name, 19, Color.WHITE, bold = true))

        val bar = ReviewBarView(context)
        col.addView(
            bar,
            LinearLayout.LayoutParams(dpf(170).toInt(), dp(12)).apply { topMargin = dp(10) }
        )
        bar.animateProgress(viewer.fraction, viewer.golden)

        val color = if (viewer.golden) Color.parseColor("#FFD60A") else Color.parseColor("#C7D2DC")
        col.addView(
            textView(viewer.label, 17, color, bold = true).apply {
                setPadding(0, dp(8), 0, 0)
            }
        )
        return col
    }

    private fun centeredColumn(): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
    }

    private fun wrapCenter(child: View): FrameLayout {
        val root = FrameLayout(context)
        root.addView(
            child,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        )
        return root
    }

    private fun headline(text: String, sizeSp: Int): TextView =
        textView(text, sizeSp, Color.WHITE, bold = true).apply {
            gravity = Gravity.CENTER
            letterSpacing = 0.01f
        }

    private fun subText(text: String, sizeSp: Int, top: Int = 0): TextView =
        textView(text, sizeSp, Color.parseColor("#C7D2DC"), bold = false).apply {
            gravity = Gravity.CENTER
            setPadding(0, top, 0, 0)
            setLineSpacing(dpf(4), 1f)
        }

    private fun textView(text: String, sizeSp: Int, color: Int, bold: Boolean): TextView =
        TextView(context).apply {
            setText(text)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sizeSp.toFloat())
            setTextColor(color)
            includeFontPadding = false
            typeface = if (bold) {
                Typeface.create("sans-serif-black", Typeface.NORMAL)
            } else {
                Typeface.create("sans-serif", Typeface.NORMAL)
            }
        }

    private data class Viewer(
        val name: String,
        val percent: Int,
        val note: String,
        val emoji: String,
        val golden: Boolean = false,
        val crown: Boolean = false
    ) {
        val label: String
            get() = if (percent < 0) "∞%" else "$percent%"
        val fraction: Float
            get() = if (percent < 0) 1f else percent / 100f
    }

    /**
     * Полоска-шкала с плавным заполнением. Для «Кота» — золотая со свечением.
     */
    private inner class ReviewBarView(context: Context) : View(context) {
        private var progress = 0f
        private var golden = false
        private var animator: ValueAnimator? = null

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }

        fun animateProgress(target: Float, isGolden: Boolean) {
            golden = isGolden
            animator?.cancel()
            val clamped = target.coerceIn(0f, 1f)
            animator = ValueAnimator.ofFloat(0f, clamped).apply {
                duration = 750L
                interpolator = DecelerateInterpolator()
                addUpdateListener {
                    progress = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val radius = h / 2f
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            paint.color = Color.parseColor("#33FFFFFF")
            canvas.drawRoundRect(0f, 0f, w, h, radius, radius, paint)

            val fillWidth = w * progress
            if (fillWidth > 0f) {
                if (golden) {
                    paint.shader = LinearGradient(
                        0f, 0f, w, 0f,
                        intArrayOf(
                            Color.parseColor("#FFF6C2"),
                            Color.parseColor("#FFD60A"),
                            Color.parseColor("#FFB300")
                        ),
                        null,
                        Shader.TileMode.CLAMP
                    )
                    paint.setShadowLayer(dpf(12), 0f, 0f, Color.parseColor("#CCFFC107"))
                    canvas.drawRoundRect(0f, 0f, fillWidth, h, radius, radius, paint)
                    paint.clearShadowLayer()
                    paint.shader = null
                } else {
                    paint.color = Color.WHITE
                    canvas.drawRoundRect(0f, 0f, fillWidth, h, radius, radius, paint)
                }
            }
        }
    }

    /**
     * Мини-пульт: интерактивная подсказка, какая кнопка сейчас нужна.
     */
    private inner class MiniRemoteView(context: Context) : View(context) {
        private var hlOk = false
        private var hlLeft = false
        private var hlRight = false

        init {
            setLayerType(LAYER_TYPE_SOFTWARE, null)
        }

        fun setHighlights(ok: Boolean = false, left: Boolean = false, right: Boolean = false) {
            hlOk = ok
            hlLeft = left
            hlRight = right
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)

            val body = RectF(dpf(8), 0f, w - dpf(8), h)
            paint.color = Color.parseColor("#23272E")
            canvas.drawRoundRect(body, dpf(18), dpf(18), paint)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = dpf(2)
            paint.color = Color.parseColor("#3D444D")
            canvas.drawRoundRect(body, dpf(18), dpf(18), paint)
            paint.style = Paint.Style.FILL

            val cx = w / 2f
            val cy = h * 0.43f
            val dpadR = w * 0.32f

            paint.color = Color.parseColor("#15181C")
            canvas.drawCircle(cx, cy, dpadR, paint)

            val dim = Color.parseColor("#8A94A0")
            val highlight = Color.parseColor("#FFD60A")

            drawChevron(canvas, cx, cy - dpadR * 0.64f, 0f, dim, paint)
            drawChevron(canvas, cx + dpadR * 0.64f, cy, 90f, if (hlRight) highlight else dim, paint)
            drawChevron(canvas, cx, cy + dpadR * 0.64f, 180f, dim, paint)
            drawChevron(canvas, cx - dpadR * 0.64f, cy, 270f, if (hlLeft) highlight else dim, paint)

            if (hlLeft) {
                paint.color = Color.parseColor("#40FFD60A")
                canvas.drawCircle(cx - dpadR * 0.64f, cy, dpf(13), paint)
            }
            if (hlRight) {
                paint.color = Color.parseColor("#40FFD60A")
                canvas.drawCircle(cx + dpadR * 0.64f, cy, dpf(13), paint)
            }

            val okR = dpadR * 0.4f
            if (hlOk) {
                paint.color = highlight
                paint.setShadowLayer(dpf(14), 0f, 0f, Color.parseColor("#CCFFD60A"))
                canvas.drawCircle(cx, cy, okR, paint)
                paint.clearShadowLayer()
                paint.color = Color.parseColor("#101010")
            } else {
                paint.color = Color.parseColor("#4A525C")
                canvas.drawCircle(cx, cy, okR, paint)
                paint.color = Color.parseColor("#E6E1E5")
            }
            paint.textAlign = Paint.Align.CENTER
            paint.textSize = dpf(11)
            paint.typeface = Typeface.DEFAULT_BOLD
            canvas.drawText("OK", cx, cy + dpf(4), paint)

            paint.typeface = Typeface.DEFAULT
            paint.color = Color.parseColor("#3A4048")
            canvas.drawCircle(w * 0.32f, h * 0.82f, w * 0.09f, paint)
            canvas.drawCircle(w * 0.68f, h * 0.82f, w * 0.09f, paint)
        }

        private fun drawChevron(
            canvas: Canvas,
            cx: Float,
            cy: Float,
            angle: Float,
            color: Int,
            paint: Paint
        ) {
            paint.color = color
            paint.style = Paint.Style.FILL
            val size = dpf(6)
            val path = Path()
            path.moveTo(cx, cy - size)
            path.lineTo(cx + size, cy + size)
            path.lineTo(cx - size, cy + size)
            path.close()
            canvas.save()
            canvas.rotate(angle, cx, cy)
            canvas.drawPath(path, paint)
            canvas.restore()
        }
    }
}
