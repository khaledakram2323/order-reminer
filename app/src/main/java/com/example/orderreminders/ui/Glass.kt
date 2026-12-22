package com.example.orderreminders.ui

import android.app.ActivityManager
import android.content.Context
import android.graphics.Canvas
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Outline
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RenderNode
import android.graphics.Shader
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.AttributeSet
import android.view.View
import android.view.ViewTreeObserver
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.annotation.ColorRes
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import androidx.core.content.withStyledAttributes
import com.example.orderreminders.R

/** A translucent sheet of glass: lit from the top, with a bright upper edge that fades downwards. */
class GlassDrawable(
    context: Context,
    private val radius: Float,
    @ColorRes top: Int = R.color.glass_top,
    @ColorRes bottom: Int = R.color.glass_bottom
) : Drawable() {

    private val fillColors = intArrayOf(ContextCompat.getColor(context, top), ContextCompat.getColor(context, bottom))
    private val edgeColors = intArrayOf(
        ContextCompat.getColor(context, R.color.glass_edge_top), ContextCompat.getColor(context, R.color.glass_edge_bottom)
    )
    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = context.resources.displayMetrics.density
    }
    private val box = RectF()

    override fun onBoundsChange(bounds: Rect) {
        val inset = edge.strokeWidth / 2
        box.set(bounds)
        box.inset(inset, inset)
        fun gradient(colors: IntArray) = LinearGradient(
            box.left, box.top, box.left + box.width() * 0.3f, box.bottom, colors, null, Shader.TileMode.CLAMP
        )
        fill.shader = gradient(fillColors)
        edge.shader = gradient(edgeColors)
    }

    override fun draw(canvas: Canvas) {
        canvas.drawRoundRect(box, radius, radius, fill)
        canvas.drawRoundRect(box, radius, radius, edge)
    }

    override fun getOutline(outline: Outline) = outline.setRoundRect(bounds, radius)
    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(filter: ColorFilter?) = Unit

    @Deprecated("Deprecated in Java")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

/** A LinearLayout drawn as a glass card. */
class GlassLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : LinearLayout(context, attrs) {
    init {
        var radius = 24 * resources.displayMetrics.density
        context.withStyledAttributes(attrs, R.styleable.GlassLayout) {
            radius = getDimension(R.styleable.GlassLayout_glassRadius, radius)
        }
        background = GlassDrawable(context, radius)
        clipToOutline = true
    }
}

/** The soft coloured light behind the glass. Without it glass would just look grey. */
class AuroraView @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) : View(context, attrs) {
    private val paints = mutableListOf<Paint>()

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        if (w == 0 || h == 0) return
        fun color(@ColorRes id: Int) = ContextCompat.getColor(context, id)
        fun paint(shader: Shader) = Paint(Paint.DITHER_FLAG).also { it.shader = shader }
        fun glow(x: Float, y: Float, size: Float, @ColorRes id: Int): Paint {
            val c = color(id)
            return paint(RadialGradient(w * x, h * y, w * size, c, c and 0x00FFFFFF, Shader.TileMode.CLAMP))
        }
        paints.clear()
        paints += paint(LinearGradient(0f, 0f, 0f, h.toFloat(), color(R.color.sky_top), color(R.color.sky_bottom), Shader.TileMode.CLAMP))
        paints += glow(0.95f, 0.06f, 0.85f, R.color.glow_cyan)
        paints += glow(0.0f, 0.42f, 0.75f, R.color.glow_teal)
        paints += glow(0.9f, 0.86f, 0.9f, R.color.glow_blue)
    }

    override fun onDraw(canvas: Canvas) = paints.forEach { canvas.drawPaint(it) }
}

/**
 * Floating glass that really blurs what scrolls under it, on Android 12 and newer. Older or
 * low-memory phones get a nearly solid surface, which costs nothing to draw.
 */
class BackdropBlurLayout @JvmOverloads constructor(context: Context, attrs: AttributeSet? = null) :
    FrameLayout(context, attrs), ViewTreeObserver.OnPreDrawListener {

    /** The view whose picture is blurred. Must not contain this layout. */
    var backdrop: View? = null

    private val blurs = canBlur(context)
    private val node = if (blurs && Build.VERSION.SDK_INT >= 31) blurNode() else null
    private val glass = GlassDrawable(
        context, 30 * resources.displayMetrics.density,
        if (blurs) R.color.glass_over_blur else R.color.glass_solid,
        if (blurs) R.color.glass_over_blur else R.color.glass_solid
    )

    init {
        setWillNotDraw(false)
        clipToOutline = true
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) =
                outline.setRoundRect(0, 0, view.width, view.height, 30 * resources.displayMetrics.density)
        }
    }

    @RequiresApi(31)
    private fun blurNode() = RenderNode("backdrop").apply {
        val radius = 20 * resources.displayMetrics.density
        setRenderEffect(RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (node != null) viewTreeObserver.addOnPreDrawListener(this)
    }

    override fun onDetachedFromWindow() {
        viewTreeObserver.removeOnPreDrawListener(this)
        super.onDetachedFromWindow()
    }

    /** Re-records the backdrop just before each frame; views reuse their own recordings, so it is cheap. */
    override fun onPreDraw(): Boolean {
        val source = backdrop ?: return true
        if (Build.VERSION.SDK_INT < 31 || node == null || !isShown || width == 0) return true
        node.setPosition(0, 0, width, height)
        val canvas = node.beginRecording()
        try {
            canvas.translate(-x, -y)
            source.draw(canvas)
        } finally {
            node.endRecording()
        }
        return true
    }

    override fun onDraw(canvas: Canvas) {
        if (Build.VERSION.SDK_INT >= 31 && node != null && canvas.isHardwareAccelerated && node.hasDisplayList()) {
            canvas.drawRenderNode(node)
        }
        glass.setBounds(0, 0, width, height)
        glass.draw(canvas)
    }

    companion object {
        fun canBlur(context: Context) = Build.VERSION.SDK_INT >= 31 &&
            !(context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isLowRamDevice
    }
}
