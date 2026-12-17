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
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.DisplayMetrics
import android.view.Gravity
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
            val (w, h) = if (Build.VERSION.SDK_INT >= 30) {
                val r = wm.maximumWindowMetrics.bounds
                r.width() to r.height()
            } else {
                val m = DisplayMetrics()
                @Suppress("DEPRECATION")
                wm.defaultDisplay.getRealMetrics(m)
                m.widthPixels to m.heightPixels
            }
            val lp = WindowManager.LayoutParams(
                w, h,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                PixelFormat.TRANSLUCENT
            )
            lp.gravity = Gravity.TOP or Gravity.START
            lp.x = 0
            lp.y = 0
            lp.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= 30)
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            else WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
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
    private fun glowPaint(width: Float, blur: Float): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = width
        if (blur > 0f) maskFilter = BlurMaskFilter(blur, BlurMaskFilter.Blur.NORMAL)
    }

    private val outerPaint = glowPaint(120f, 70f)   // bahut door tak phailti roshni
    private val midPaint = glowPaint(46f, 22f)      // tez glow
    private val corePaint = glowPaint(14f, 0f)      // screen ke kinare par sharp neon line
    private var sweep: SweepGradient? = null
    private val matrix = Matrix()
    private val rect = RectF()
    private var angle = 0f

    private val anim = ValueAnimator.ofFloat(0f, 360f).apply {
        duration = 3000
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
        outerPaint.shader = sg
        midPaint.shader = sg
        corePaint.shader = sg
        rect.set(0f, 0f, w.toFloat(), h.toFloat())
    }

    override fun onDraw(canvas: Canvas) {
        val sg = sweep ?: return
        matrix.setRotate(angle, width / 2f, height / 2f)
        sg.setLocalMatrix(matrix)
        canvas.drawRoundRect(rect, 70f, 70f, outerPaint)
        canvas.drawRoundRect(rect, 70f, 70f, midPaint)
        canvas.drawRoundRect(rect, 70f, 70f, corePaint)
    }
}
