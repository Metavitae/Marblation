package com.metavitae.marblation

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.cos
import kotlin.math.sin

/** Settings kept on the phone. */
object Prefs {
    private fun p(c: Context) = c.getSharedPreferences("marblation", Context.MODE_PRIVATE)
    fun spanish(c: Context) = p(c).getBoolean("es", false)
    fun spicy(c: Context) = p(c).getBoolean("spicy", false)
    fun music(c: Context) = p(c).getBoolean("music", true)
    fun tutorialSeen(c: Context) = p(c).getBoolean("tut", false)
    fun set(c: Context, key: String, v: Boolean) = p(c).edit().putBoolean(key, v).apply()
    fun theme(c: Context) = runCatching { com.metavitae.marblation.engine.Theme.valueOf(p(c).getString("theme", "PUB") ?: "PUB") }.getOrDefault(com.metavitae.marblation.engine.Theme.PUB)
    fun setTheme(c: Context, t: com.metavitae.marblation.engine.Theme) = p(c).edit().putString("theme", t.name).apply()
    fun lastVenue(c: Context) = p(c).getString("venue", "") ?: ""
    fun setVenue(c: Context, v: String) = p(c).edit().putString("venue", v).apply()
}

/**
 * The look (founder's sketch, Nov 16): the camera picture fills the screen, everything else sits on clear tinted
 * glass. No blur effects (the POCO slowed down with blur before). 16 dp margins; 8 dp inside a group, 16 dp between.
 */
object Look {
    const val GLASS = 0x611A1C26
    const val EDGE = 0x47FFFFFF
    const val HOT = 0xFFFF3D7F.toInt()
    const val GHOST = 0xFF7FF3FF.toInt()
    const val WARN = 0xFFFFB020.toInt()
    const val CHROME = 0xFFE9EEF3.toInt()

    fun dp(c: Context, v: Float) = (v * c.resources.displayMetrics.density)
    fun dpi(c: Context, v: Float) = dp(c, v).toInt()

    fun glass(c: Context, radius: Float = 16f, fill: Int = GLASS, edge: Int = EDGE) = GradientDrawable().apply {
        cornerRadius = dp(c, radius); setColor(fill); setStroke(dpi(c, 1f), edge)
    }

    fun text(c: Context, s: String, size: Float = 15f, bold: Boolean = false, color: Int = Color.WHITE) = TextView(c).apply {
        text = s; textSize = size; setTextColor(color); typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setShadowLayer(4f, 0f, 1f, 0x99000000.toInt())
    }

    /** A real button: a glass shape, or the hot pink for the main action. Gentle press feedback. */
    fun button(c: Context, s: String, main: Boolean = false, onTap: () -> Unit) = TextView(c).apply {
        text = s; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        background = if (main) glass(c, 18f, HOT, 0) else glass(c, 18f)
        val ph = dpi(c, 14f); setPadding(dpi(c, 18f), ph, dpi(c, 18f), ph)
        minHeight = dpi(c, 52f)
        setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
        setOnClickListener { onTap() }
    }

    fun row(c: Context, gap: Float = 12f, vararg views: View) = LinearLayout(c).apply {
        orientation = LinearLayout.HORIZONTAL
        views.forEachIndexed { i, v -> addView(v, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (i > 0) marginStart = dpi(c, gap) }) }
    }
}

/** A family button: a glossy marble with googly eyes that wander (founder's sketch), its name under it. */
class MarbleButton(c: Context, val label: String, private val color: Int, private val wonky: Boolean = false) : View(c) {
    var on = false; set(v) { field = v; invalidate() }
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textP = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textAlign = Paint.Align.CENTER; textSize = Look.dp(c, 11f); setShadowLayer(3f, 0f, 1f, 0x99000000.toInt()) }
    private var t = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1000f).apply { duration = 1_000_000; repeatCount = ValueAnimator.INFINITE; addUpdateListener { t = it.animatedValue as Float; invalidate() } }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(Look.dpi(context, 62f), Look.dpi(context, 76f))
    override fun onDraw(cv: Canvas) {
        val cx = width / 2f; val r = Look.dp(context, 23f); val cy = r + Look.dp(context, 5f)
        if (on) { paint.style = Paint.Style.STROKE; paint.strokeWidth = Look.dp(context, 3f); paint.color = Look.GHOST; cv.drawCircle(cx, cy, r + Look.dp(context, 4f), paint) }
        paint.style = Paint.Style.FILL
        paint.shader = RadialGradient(cx - r * 0.35f, cy - r * 0.4f, r * 1.4f, intArrayOf(Color.WHITE, color, darker(color)), floatArrayOf(0f, 0.35f, 1f), Shader.TileMode.CLAMP)
        cv.drawCircle(cx, cy, r, paint); paint.shader = null
        val wob = t * 1.3f + label.hashCode() % 7
        for (k in 0..1) {
            val er = r * (if (wonky && k == 0) 0.36f else 0.28f)
            val ex = cx + (if (k == 0) -1 else 1) * r * 0.36f; val ey = cy - r * 0.12f
            paint.color = Color.WHITE; cv.drawCircle(ex, ey, er, paint)
            paint.color = 0xFF111111.toInt(); cv.drawCircle(ex + cos(wob + k) * er * 0.35f, ey + sin(wob * 1.3f + k) * er * 0.35f, er * 0.48f, paint)
        }
        textP.isFakeBoldText = on
        cv.drawText(label, cx, height - Look.dp(context, 4f), textP)
    }
    private fun darker(c: Int) = Color.rgb((Color.red(c) * 0.45f).toInt(), (Color.green(c) * 0.45f).toInt(), (Color.blue(c) * 0.45f).toInt())
}
