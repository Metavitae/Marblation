package com.metavitae.marblation

import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import com.metavitae.marblation.engine.Marble
import com.metavitae.marblation.engine.Race
import com.metavitae.marblation.engine.Route
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The TV view (Nightlife CC 2026-12-02): the race for the bar's TVs. Never a player, no camera picture, no buttons,
 * landscape, the game's own 3D picture. The camera changes angle by itself (chase, trackside, the whole track from
 * above, and the finish line) every few seconds and on big moments. Every picture also goes to Nightlife's door as
 * the live feed (1280x720, ~10 a second). At the end: our own winners picture for ~10 s, then FREE, so Nightlife moves on.
 *
 * Opened by Nightlife (action com.kithe.nightlife.WATCH, extras bar / code / match) on the MC's phone, or by hand from
 * the Lab on any phone on the bar's wifi. Silent: the bar has its own sound.
 */
class WatchActivity : Activity(), GLSurfaceView.Renderer {
    companion object { const val W = 1280; const val H = 720; const val FRAME_MS = 100L; const val PODIUM_S = 10f }

    private val ui = Handler(Looper.getMainLooper())
    private lateinit var link: Link
    private lateinit var door: NightlifeDoor
    private lateinit var gl: GLSurfaceView
    private lateinit var overlay: View
    private val stage = Stage()
    private val es get() = Prefs.spanish(this)
    private var fromNightlife = false
    private var nlMatch: String? = null

    @Volatile private var race: Race? = null
    @Volatile private var picks: Map<Int, String> = emptyMap()
    @Volatile private var match = ""
    @Volatile private var clockAt = 0L; @Volatile private var clockT = 0f
    private var lastHello = 0L; private var hostRacing = false; private var lastWant = 0L
    private var freed = false

    // camera
    private enum class Cam { CHASE, TRACKSIDE, ABOVE, FINISH }
    @Volatile private var cam = Cam.CHASE
    private var camSince = 0f; private var cut = true; private var nextEv = 0; private var pendingBig = false
    private val eye = floatArrayOf(1f, 1.6f, 1f); private val look = floatArrayOf(0f, 0.8f, 0f)
    private val fixedEye = FloatArray(3); private var fixedS = 0f
    private val view = FloatArray(16); private val proj = FloatArray(16)
    private var bounds = floatArrayOf(0f, 0f, 0f, 1f)   // centre x,y,z and radius of the whole track
    private var boundsFor: Route? = null

    // the live picture
    private var lastFrame = 0L
    private val pix: ByteBuffer = ByteBuffer.allocateDirect(W * H * 4).order(ByteOrder.nativeOrder())
    private val busy = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor()
    private val raw = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    private val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_FULLSCREEN)
        fromNightlife = intent?.action == "com.kithe.nightlife.WATCH"
        nlMatch = intent?.getStringExtra("match")?.takeIf { it.isNotEmpty() }
        link = Link(this)
        link.onMessage = { p, _ -> ui.post { onLink(p) } }
        door = NightlifeDoor(this, ForNightlife.GAME) { Diary.note(this, "TV " + it) }
        Diary.note(this, "TV view opened" + (if (fromNightlife) " by Nightlife (bar ${intent.getStringExtra("bar") ?: "?"}, match ${nlMatch ?: "?"})" else " by hand"))

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        // always 16:9 at exactly 1280x720, so what the phone shows is what the TVs get
        gl = GLSurfaceView(this).apply { setEGLContextClientVersion(2); setEGLConfigChooser(8, 8, 8, 8, 16, 0); holder.setFixedSize(W, H); setRenderer(this@WatchActivity) }
        overlay = object : View(this) { override fun onDraw(c: Canvas) { c.save(); c.scale(width / W.toFloat(), height / H.toFloat()); drawOverlay(c); c.restore() } }
        val box = object : FrameLayout(this) {
            override fun onMeasure(wm: Int, hm: Int) {
                val pw = MeasureSpec.getSize(wm); val ph = MeasureSpec.getSize(hm)
                val (w, h) = if (pw * 9 > ph * 16) (ph * 16 / 9) to ph else pw to (pw * 9 / 16)
                super.onMeasure(MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(h, MeasureSpec.EXACTLY))
            }
        }
        box.addView(gl); box.addView(overlay)
        root.addView(box, FrameLayout.LayoutParams(FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        setContentView(root)
        root.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
        ui.post(tick)
    }

    override fun onResume() { super.onResume(); gl.onResume(); link.open(); door.open() }
    override fun onPause() { super.onPause(); gl.onPause() }
    override fun onDestroy() { super.onDestroy(); ui.removeCallbacksAndMessages(null); link.close(); door.close(); worker.shutdownNow() }

    private fun onLink(p: List<String>) {
        when (p.getOrNull(1)) {
            "HELLO" -> {
                lastHello = System.currentTimeMillis(); hostRacing = p.getOrNull(2) == "RACE"
                // opened mid-race: ask the track's phone for the race we missed
                if (hostRacing && race == null && lastHello - lastWant > 1500) { lastWant = lastHello; link.reply("WANT") }
            }
            "RACE" -> if (p.size >= 4) {
                val seed = p[2].toLongOrNull() ?: return
                if (race?.seed == seed) return
                val th = p.getOrNull(8)?.let { k -> runCatching { com.metavitae.marblation.engine.Theme.valueOf(k) }.getOrNull() } ?: com.metavitae.marblation.engine.Theme.PUB
                val field = Marble.field(seed, p.getOrNull(7)?.let { k -> runCatching { Marble.Kind.valueOf(k) }.getOrNull() } ?: Marble.Kind.MIXED, th)
                val pk = ForNightlife.parsePicks(p.getOrNull(4))
                for ((id, n) in pk) if (n.isNotEmpty()) field[id].fanName = n
                val rc = Race(Route(Route.decode(p[3]), p.getOrNull(5) == "1", p.getOrNull(6)?.toIntOrNull() ?: 1), field, seed)
                gl.queueEvent { if (stage.theme != th) stage.setTheme(th) }
                picks = pk
                match = nlMatch ?: p.getOrNull(9)?.takeIf { it.isNotEmpty() } ?: door.beaconMatch ?: ForNightlife.ownMatch(seed)
                clockAt = System.currentTimeMillis(); clockT = 0f
                nextEv = 0; cam = Cam.CHASE; camSince = 0f; cut = true; freed = false
                race = rc
                door.feedStart()
                Diary.note(this, "TV race seed $seed, match $match, ${rc.route.pieces.size} pieces, %.0f s".format(rc.duration))
            }
            "CLOCK" -> { if (p.getOrNull(2)?.toLongOrNull() != race?.seed) return; val t = p.getOrNull(3)?.toFloatOrNull() ?: return; if (kotlin.math.abs(now() - t) > 0.25f) { clockT = t; clockAt = System.currentTimeMillis() } }
        }
    }
    private fun now() = clockT + (System.currentTimeMillis() - clockAt) / 1000f

    /** 10 a second: the overlay redraws, and the end of the race is watched for */
    private val tick = object : Runnable { override fun run() {
        overlay.invalidate()
        val r = race
        if (r != null && !freed && now() > r.duration + PODIUM_S) {
            freed = true
            val res = ForNightlife.result(r, picks, match, es)
            door.send("/free", org.json.JSONObject().put("match", match).put("result", res).toString())
            Diary.note(this@WatchActivity, "TV winners picture done, FREE sent for $match")
            ui.postDelayed({ door.feedStop(); if (fromNightlife) finish() }, 1500)
        }
        ui.postDelayed(this, FRAME_MS)
    } }

    // ---------------------------------------------------------------- camera: which angle, and where it is
    private val big = setOf(Race.Ev.LEAD_CHANGE, Race.Ev.LAUNCH, Race.Ev.SPLASH, Race.Ev.PORTAL_OUT, Race.Ev.MUGS, Race.Ev.LAST_COMEBACK, Race.Ev.LAST_STRETCH, Race.Ev.PHOTO_FINISH)

    private fun chooseCam(r: Race, t: Float, lead: Float) {
        while (nextEv < r.events.size && r.events[nextEv].t <= t) { if (r.events[nextEv].type in big) pendingBig = true; nextEv++ }
        val winT = r.finishTime[r.order[0]].takeIf { it > 0f } ?: r.duration
        val want = when {
            t > winT - 3.5f -> Cam.FINISH                                              // the finish line, from the line
            pendingBig && t - camSince > 2.5f -> if (cam == Cam.TRACKSIDE) Cam.CHASE else Cam.TRACKSIDE
            t - camSince > 6f -> when (cam) { Cam.CHASE -> Cam.TRACKSIDE; Cam.TRACKSIDE -> Cam.ABOVE; else -> Cam.CHASE }
            cam == Cam.TRACKSIDE && lead > fixedS + 0.4f -> Cam.TRACKSIDE            // the pack has passed the camera: move it on
            else -> cam
        }
        if (pendingBig && t - camSince > 2.5f) pendingBig = false
        if (want != cam || (want == Cam.TRACKSIDE && lead > fixedS + 0.4f)) {
            cam = want; camSince = t; cut = true
            if (want == Cam.TRACKSIDE) placeTrackside(r.route, lead)
            if (want == Cam.FINISH) placeFinish(r.route)
        }
    }

    private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
    private fun flat(v: FloatArray): FloatArray { val l = sqrt(v[0] * v[0] + v[2] * v[2]).coerceAtLeast(1e-4f); return floatArrayOf(v[0] / l, 0f, v[2] / l) }

    /** a camera beside the track a little ahead of the leader, low, the marbles coming at it */
    private fun placeTrackside(rt: Route, lead: Float) {
        fixedS = lead + 1.0f
        val p = rt.at(fixedS, 0f); val d = flat(sub(rt.at(fixedS + 0.1f, 0f), rt.at(fixedS - 0.1f, 0f)))
        val side = if ((fixedS * 7).toInt() % 2 == 0) 1f else -1f
        fixedEye[0] = p[0] + d[2] * 0.32f * side + d[0] * 0.15f; fixedEye[1] = p[1] + 0.09f; fixedEye[2] = p[2] - d[0] * 0.32f * side + d[2] * 0.15f
    }
    /** just past the finish, looking back at the marbles coming in */
    private fun placeFinish(rt: Route) {
        val s = rt.finishS
        val p = rt.at(s, 0f); val d = flat(sub(rt.at(s, 0f), rt.at(s - 0.3f, 0f)))
        fixedS = s
        fixedEye[0] = p[0] + d[0] * 0.45f + d[2] * 0.12f; fixedEye[1] = p[1] + 0.16f; fixedEye[2] = p[2] + d[2] * 0.45f - d[0] * 0.12f
    }
    private fun trackBounds(rt: Route) {
        if (boundsFor === rt) return
        boundsFor = rt
        var x0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var y1 = -Float.MAX_VALUE; var z0 = Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
        val n = 60; val len = rt.finishS.coerceAtLeast(0.5f)
        for (i in 0..n) { val p = rt.at(len * i / n, 0f); x0 = minOf(x0, p[0]); x1 = maxOf(x1, p[0]); y0 = minOf(y0, p[1]); y1 = maxOf(y1, p[1]); z0 = minOf(z0, p[2]); z1 = maxOf(z1, p[2]) }
        val r = maxOf(x1 - x0, z1 - z0, y1 - y0) / 2f
        bounds = floatArrayOf((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2, r.coerceAtLeast(0.4f))
    }

    // ---------------------------------------------------------------- drawing
    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) { GLES20.glClearColor(0.09f, 0.055f, 0.035f, 1f); stage.init() }
    override fun onSurfaceChanged(g: GL10?, width: Int, height: Int) { GLES20.glViewport(0, 0, width, height); stage.shade.setEnv(0, null, width, height) }

    override fun onDrawFrame(g: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val r = race ?: return
        val t = now().coerceAtMost(r.duration)
        stage.buildRoute(r.route); trackBounds(r.route)
        val s = r.frame(t); val pl = r.placesAt(t)
        val lead = s[pl[0]]
        chooseCam(r, now(), lead)
        // the middle of the first three
        var cx = 0f; var cy = 0f; var cz = 0f
        for (k in 0 until 3) { val p = r.route.at(s[pl[k]], 0f); cx += p[0] / 3; cy += p[1] / 3; cz += p[2] / 3 }
        val leader = r.route.at(lead, 0f)
        val (tx, ty) = when (if (now() > r.duration) Cam.ABOVE else cam) {
            Cam.CHASE -> { val a = t * 0.18f; floatArrayOf(cx + 0.85f * cos(a), cy + 0.45f, cz + 0.85f * sin(a)) to floatArrayOf(cx, cy, cz) }
            Cam.TRACKSIDE -> fixedEye.copyOf() to leader
            Cam.FINISH -> fixedEye.copyOf() to floatArrayOf(leader[0] * 0.7f + cx * 0.3f, leader[1] * 0.7f + cy * 0.3f, leader[2] * 0.7f + cz * 0.3f)
            Cam.ABOVE -> { val a = t * 0.07f; val d = bounds[3] * 1.25f; floatArrayOf(bounds[0] + d * cos(a), bounds[1] + d * 0.9f + 0.2f, bounds[2] + d * sin(a)) to floatArrayOf(bounds[0], bounds[1], bounds[2]) }
        }
        val k = if (cut) 1f else 0.08f; val kl = if (cut) 1f else 0.12f
        for (i in 0..2) { eye[i] += (tx[i] - eye[i]) * k; look[i] += (ty[i] - look[i]) * kl }
        cut = false
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], look[0], look[1], look[2], 0f, 1f, 0f)
        Matrix.perspectiveM(proj, 0, if (cam == Cam.TRACKSIDE) 48f else 55f, W / H.toFloat(), 0.02f, 80f)
        stage.gateUp = (t / 0.8f).coerceIn(0f, 1f)
        for (p in r.route.pieces) stage.drawPiece(p, view, proj)
        stage.drawConnectors(view, proj, preview = false)
        val wall = System.currentTimeMillis() % 1_000_000L / 1000f
        stage.drawFloaters(view, proj, wall); stage.drawSpectacle(view, proj, wall, r, t)
        stage.drawMarbles(r, t, view, proj, eye, picked = -1)
        capture()
    }

    /** ~10 a second: read the 1280x720 picture, put the overlay on it, JPEG, hand it to Nightlife's door (newest wins) */
    private fun capture() {
        val nowMs = System.currentTimeMillis()
        if (nowMs - lastFrame < FRAME_MS || freed || !door.found || busy.get()) return
        lastFrame = nowMs
        busy.set(true)
        pix.rewind()
        GLES20.glReadPixels(0, 0, W, H, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pix)
        worker.execute {
            try {
                pix.rewind(); raw.copyPixelsFromBuffer(pix)
                val c = Canvas(out)
                c.save(); c.scale(1f, -1f, 0f, H / 2f); c.drawBitmap(raw, 0f, 0f, null); c.restore()   // GL rows are bottom-up
                drawOverlay(c)
                val o = ByteArrayOutputStream(120_000); out.compress(Bitmap.CompressFormat.JPEG, 72, o)
                door.frame(o.toByteArray())
            } catch (_: Exception) { } finally { busy.set(false) }
        }
    }

    // ---------------------------------------------------------------- the words on the picture (same on the phone and the TVs)
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8C1A1C26.toInt() }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = 0xCC5CE1E6.toInt() }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; textSize = 30f; typeface = Typeface.DEFAULT_BOLD }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xDDFFFFFF.toInt(); textSize = 22f; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.15f }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun card(c: Canvas, r: RectF) { c.drawRoundRect(r, 22f, 22f, glass); c.drawRoundRect(r, 22f, 22f, rim) }
    private fun marbleDot(c: Canvas, x: Float, y: Float, id: Int, rad: Float) { dot.color = Pal.hex(Pal.marbles[id]); c.drawCircle(x, y, rad, dot) }

    @Synchronized private fun drawOverlay(c: Canvas) {
        val r = race
        if (r == null) {
            val msg = if (System.currentTimeMillis() - lastHello < 5000) (if (es) "La siguiente carrera ya casi arranca…" else "The next race is about to start…") else (if (es) "Buscando la pista en este wifi…" else "Looking for the track on this wifi…")
            txt.textSize = 40f; val w = txt.measureText(msg)
            card(c, RectF(W / 2f - w / 2 - 36, H / 2f - 50, W / 2f + w / 2 + 36, H / 2f + 40)); c.drawText(msg, W / 2f - w / 2, H / 2f + 12, txt)
            c.drawText("MARBLATION", 36f, 58f, small)
            return
        }
        val t = now()
        if (t <= r.duration) {
            val pl = r.placesAt(t.coerceAtMost(r.duration))
            c.drawText("MARBLATION", 36f, 50f, small)
            txt.textSize = 30f
            card(c, RectF(28f, 64f, 470f, 64f + 3 * 46f + 20f))
            for (k in 0 until 3) {
                val id = pl[k]; val y = 64f + 46f * (k + 1)
                c.drawText("${k + 1}", 52f, y, txt); marbleDot(c, 98f, y - 10f, id, 13f)
                c.drawText(r.marbles[id].name(es).take(18), 124f, y, txt)
            }
            val clock = "%.0f s".format(t); small.textSize = 26f; val cw = small.measureText(clock)
            c.drawText(clock, W - 36f - cw, 50f, small); small.textSize = 22f
        } else {
            // our own winners picture, ~10 s (then FREE)
            card(c, RectF(W / 2f - 380, 110f, W / 2f + 380, H - 90f))
            val win = r.order[0]
            small.textSize = 26f; val head = if (es) "GANADORA" else "WINNER"; c.drawText(head, W / 2f - small.measureText(head) / 2, 170f, small); small.textSize = 22f
            marbleDot(c, W / 2f, 240f, win, 38f)
            txt.textSize = 56f; val wn = r.marbles[win].name(es); c.drawText(wn, W / 2f - txt.measureText(wn) / 2, 335f, txt)
            txt.textSize = 32f
            for (k in 1 until 3) {
                val id = r.order[k]; val y = 335f + 70f * k
                val line = "${k + 1}.  " + r.marbles[id].name(es)
                val lw = txt.measureText(line); marbleDot(c, W / 2f - lw / 2 - 26, y - 11, id, 13f); c.drawText(line, W / 2f - lw / 2, y, txt)
            }
            val fans = picks.keys.filter { it in r.order.take(3) }
            if (fans.isNotEmpty()) { small.textSize = 22f; val f = if (es) "¡Canicas del público en el podio!" else "Fans' marbles on the podium!"; c.drawText(f, W / 2f - small.measureText(f) / 2, H - 120f, small) }
        }
    }
}
