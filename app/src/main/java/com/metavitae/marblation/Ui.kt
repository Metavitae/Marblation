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
    /** The commentators can be silenced (founder 2026-11-16): off = no voices; music and sounds stay. Each phone keeps its own. */
    fun voices(c: Context) = p(c).getBoolean("voices", true)
    fun tutorialSeen(c: Context) = p(c).getBoolean("tut", false)
    fun cycleHintSeen(c: Context) = p(c).getBoolean("cyclehint", false)
    fun introSeenVersion(c: Context) = p(c).getInt("introv", 0)
    fun set(c: Context, key: String, v: Boolean) = p(c).edit().putBoolean(key, v).apply()
    // ---- the bar's player code (Nightlife's rules, 12-02): 4 characters, good for ONE bar day, 06:00 to 06:00 by the phone's clock
    const val CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    fun barDay() = java.time.LocalDateTime.now().minusHours(6).toLocalDate().toString()
    /** today's code, or "" if none was entered this bar day (a code never outlives its bar day, no network needed) */
    fun barCode(c: Context) = if (p(c).getString("codeDay", "") == barDay()) p(c).getString("code", "") ?: "" else ""
    fun setBarCode(c: Context, code: String) = p(c).edit().putString("code", code).putString("codeDay", barDay()).apply()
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
    /** Every button and chip wears the Settings-tile glass (founder 2026-11-16: "the Settings part where the buttons
     *  are grey, like transparent, is what I would like to see in the rest"): see-through light grey, thin cyan edge. */
    const val GLASS = 0x2EFFFFFF
    const val EDGE = 0x8C7FF3FF.toInt()
    /** Big cards (tutorial, results, picker) need to stay readable over the camera: the same grey glass, thicker. */
    const val PANEL = 0xB3383B47.toInt()
    const val RIM = 0x47FFFFFF
    const val HOT = 0xFFFF3D7F.toInt()
    const val GHOST = 0xFF7FF3FF.toInt()
    const val WARN = 0xFFFFB020.toInt()
    const val CHROME = 0xFFE9EEF3.toInt()

    fun dp(c: Context, v: Float) = (v * c.resources.displayMetrics.density)
    fun dpi(c: Context, v: Float) = dp(c, v).toInt()

    /**
     * Spatial glass (founder's photo, 2026-11-16): a frosted panel faked without blur (the POCO fell to 22 fps with
     * blur): the fill is a soft diagonal gradient, lighter where the light hits, with a thin bright edge on top of it.
     */
    fun glass(c: Context, radius: Float = 16f, fill: Int = GLASS, edge: Int = EDGE): android.graphics.drawable.Drawable {
        val r = dp(c, radius)
        val body = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(lift(fill, 0.22f), fill, shade(fill))).apply { cornerRadius = r }
        if (edge == 0) return body
        val rim = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0, 0)).apply { cornerRadius = r; setStroke(dpi(c, 1f), edge) }
        // the specular line: a brighter top edge, as if the panel catches the room's light
        val shine = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x30FFFFFF, 0x00FFFFFF, 0x00FFFFFF)).apply { cornerRadius = r }
        return android.graphics.drawable.LayerDrawable(arrayOf(body, shine, rim))
    }
    private fun lift(col: Int, k: Float): Int {
        val a = Color.alpha(col); fun m(v: Int) = (v + (255 - v) * k).toInt()
        return Color.argb(minOf(255, a + 0x14), m(Color.red(col)), m(Color.green(col)), m(Color.blue(col)))
    }
    private fun shade(col: Int): Int = Color.argb(Color.alpha(col), (Color.red(col) * 0.8f).toInt(), (Color.green(col) * 0.8f).toInt(), (Color.blue(col) * 0.85f).toInt())

    /** The soft ambient background behind Home: deep gradient + a few large soft light pools (radial, no blur). */
    fun ambient(c: Context, top: Int, mid: Int, glowA: Int, glowB: Int): android.graphics.drawable.Drawable = object : android.graphics.drawable.Drawable() {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG)
        override fun draw(cv: Canvas) {
            val b = bounds; val w = b.width().toFloat(); val h = b.height().toFloat()
            p.shader = android.graphics.LinearGradient(0f, 0f, 0f, h, intArrayOf(top, mid, 0xFF06070B.toInt()), null, Shader.TileMode.CLAMP); cv.drawRect(b, p)
            p.shader = RadialGradient(w * 0.85f, h * 0.18f, w * 0.75f, intArrayOf(glowA, 0), null, Shader.TileMode.CLAMP); cv.drawRect(b, p)
            p.shader = RadialGradient(w * 0.1f, h * 0.62f, w * 0.8f, intArrayOf(glowB, 0), null, Shader.TileMode.CLAMP); cv.drawRect(b, p)
            p.shader = null
        }
        override fun setAlpha(a: Int) {}
        override fun setColorFilter(cf: android.graphics.ColorFilter?) {}
        @Deprecated("Deprecated in Java") override fun getOpacity() = android.graphics.PixelFormat.OPAQUE
    }

    fun text(c: Context, s: String, size: Float = 15f, bold: Boolean = false, color: Int = Color.WHITE) = TextView(c).apply {
        text = s; textSize = size; setTextColor(color); typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        setShadowLayer(4f, 0f, 1f, 0x99000000.toInt())
    }

    /** A real button: a glass shape, or the hot pink for the main action. Gentle press feedback. */
    fun button(c: Context, s: String, main: Boolean = false, onTap: () -> Unit) = TextView(c).apply {
        text = s; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        background = if (main) glass(c, 18f, 0x4DFF3D7F, 0xD9FF3D7F.toInt()) else glass(c, 18f)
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

/**
 * Fewer buttons (founder 2026-11-16: "by clicking several times it gives us the selection for each related choice"):
 * one button per group; each tap steps to the next choice. It shows the current choice (one symbol, one word) and dots
 * for how many choices there are and which one is current. A calm hint the first time.
 */
class CycleButton(c: Context, private val group: String, private val choices: List<Pair<String, String>>, start: Int,
                  private val accent: Int = Look.GHOST, private val onPick: (Int) -> Boolean) : TextView(c) {
    var index = start.coerceIn(0, choices.size - 1); private set
    init {
        textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); gravity = Gravity.CENTER
        setShadowLayer(4f, 0f, 1f, 0x99000000.toInt())
        val ph = Look.dpi(c, 8f); setPadding(Look.dpi(c, 10f), ph, Look.dpi(c, 10f), ph)
        minHeight = Look.dpi(c, 56f)
        setOnTouchListener { v, e ->
            when (e.action) {
                MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(90).start()
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start()
            }
            false
        }
        setOnClickListener {
            val n = (index + 1) % choices.size
            if (onPick(n)) { index = n; paint(); hintOnce() }
        }
        paint()
    }
    /** Set from outside (no callback), e.g. when the track's loop changes elsewhere. */
    fun show(i: Int) { index = i.coerceIn(0, choices.size - 1); paint() }
    private fun paint() {
        val (sym, word) = choices[index]
        val dots = choices.indices.joinToString(" ") { if (it == index) "●" else "○" }
        val head = if (group.isEmpty()) "" else group + "\n"
        val all = "$head$sym $word\n$dots"
        val sp = android.text.SpannableString(all)
        if (head.isNotEmpty()) { sp.setSpan(android.text.style.RelativeSizeSpan(0.72f), 0, head.length, 0); sp.setSpan(android.text.style.ForegroundColorSpan(0xB3FFFFFF.toInt()), 0, head.length, 0); sp.setSpan(android.text.style.StyleSpan(Typeface.NORMAL), 0, head.length, 0) }
        val d0 = all.length - dots.length
        sp.setSpan(android.text.style.RelativeSizeSpan(0.6f), d0, all.length, 0); sp.setSpan(android.text.style.ForegroundColorSpan(accent), d0, all.length, 0)
        text = sp
        contentDescription = "$group: $word"
        background = Look.glass(context, 18f, 0x2EFFFFFF, (accent and 0x00FFFFFF) or 0x8C000000.toInt())
    }
    private fun hintOnce() {
        if (Prefs.cycleHintSeen(context)) return
        Prefs.set(context, "cyclehint", true)
        android.widget.Toast.makeText(context, if (Prefs.spanish(context)) "Toca otra vez para la siguiente opción" else "Tap again for the next choice", android.widget.Toast.LENGTH_SHORT).show()
    }
}

