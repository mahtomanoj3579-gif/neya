package com.neya.assistant

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.SweepGradient
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.WindowManager
import android.view.animation.LinearInterpolator

/** Screen ke chaaro taraf animated neon border — kisi bhi app ke upar (SYSTEM_ALERT_WINDOW). */
object GlowOverlay {
    private var view: GlowView? = null
    private val main = Handler(Looper.getMainLooper())

    fun show(ctx: Context) {
        main.post {
            val app = ctx.applicationContext
            if (view != null || !Settings.canDrawOverlays(app)) return@post
            val wm = app.getSystemService(Context.WINDOW_SERVICE) as WindowManager
            val lp = WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                PixelFormat.TRANSLUCENT
            )
            val v = GlowView(app)
            try {
                wm.addView(v, lp)
                view = v
            } catch (e: Exception) { }
        }
    }

    fun hide(ctx: Context) {
        main.post {
            val v = view ?: return@post
            view = null
            try {
                (ctx.applicationContext.getSystemService(Context.WINDOW_SERVICE) as WindowManager).removeView(v)
            } catch (e: Exception) { }
        }
    }
}

class GlowView(ctx: Context) : View(ctx) {
    private val colors = intArrayOf(
        0xFF00E5FF.toInt(), 0xFF7C4DFF.toInt(), 0xFFFF4081.toInt(),
        0xFFFFAB40.toInt(), 0xFF69F0AE.toInt(), 0xFF00E5FF.toInt()
    )
    private val blurPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 40f
        alpha = 210
        maskFilter = BlurMaskFilter(42f, BlurMaskFilter.Blur.NORMAL)
    }
    private val corePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 7f
    }
    private var sweep: SweepGradient? = null
    private val matrix = Matrix()
    private val rect = RectF()
    private var angle = 0f

    private val anim = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 4000
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            angle = it.animatedValue as Float
            invalidate()
        }
    }

    init {
        setLayerType(LAYER_TYPE_SOFTWARE, null)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        anim.start()
    }

    override fun onDetachedFromWindow() {
        anim.cancel()
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val sg = SweepGradient(w / 2f, h / 2f, colors, null)
        sweep = sg
        blurPaint.shader = sg
        corePaint.shader = sg
        rect.set(10f, 10f, w - 10f, h - 10f)
    }

    override fun onDraw(canvas: Canvas) {
        val sg = sweep ?: return
        matrix.setRotate(angle, width / 2f, height / 2f)
        sg.setLocalMatrix(matrix)
        canvas.drawRoundRect(rect, 56f, 56f, blurPaint)
        canvas.drawRoundRect(rect, 56f, 56f, corePaint)
    }
}
