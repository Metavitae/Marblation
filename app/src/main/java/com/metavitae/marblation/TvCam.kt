package com.metavitae.marblation

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.opengl.GLES20
import android.opengl.Matrix
import com.metavitae.marblation.engine.Race
import com.metavitae.marblation.engine.Route
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Marblation's own camera for the bar's TVs (founder 12-03, "2 and 3": the TV takes turns between the phones AND the
 * game's own drawn camera, so nobody has to follow the race with a phone). It is one more view in Nightlife's
 * turn-taking, named "Marblation cam". The track phone draws it off screen, only while Nightlife has it on air, about 9
 * times a second at 960x540: chase, trackside, the whole track from above, and the finish line (the four angles of the
 * 12-02 TV view, brought back). Nothing is saved. GL thread only, except the JPEG work.
 */
class TvCam(private val stage: Stage, val door: NightlifeDoor, private val es: () -> Boolean) {
    companion object { const val W = 960; const val H = 540; const val FRAME_MS = 110L }
    private enum class Cam { CHASE, TRACKSIDE, ABOVE, FINISH }

    private var fbo = 0; private var colorTex = 0; private var depthRb = 0
    private val pix: ByteBuffer = ByteBuffer.allocateDirect(W * H * 4).order(ByteOrder.nativeOrder())
    private val raw = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    private val out = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
    private val busy = AtomicBoolean(false)
    private val worker = Executors.newSingleThreadExecutor()
    private var lastFrame = 0L

    private val view = FloatArray(16); private val proj = FloatArray(16)
    private val eye = floatArrayOf(1f, 1.6f, 1f); private val look = floatArrayOf(0f, 0.8f, 0f)
    private val fixedEye = FloatArray(3)
    private var fixedS = 0f
    private var cam = Cam.ABOVE; private var camSince = -99f; private var cut = true
    private var nextEv = 0; private var pendingBig = false
    private var forRace: Race? = null
    private var bounds = floatArrayOf(0f, 0f, 0f, 1f)
    private val big = setOf(Race.Ev.LEAD_CHANGE, Race.Ev.LAUNCH, Race.Ev.SPLASH, Race.Ev.PORTAL_OUT, Race.Ev.MUGS, Race.Ev.LAST_COMEBACK, Race.Ev.LAST_STRETCH, Race.Ev.PHOTO_FINISH)

    /** Draws and sends one picture of [r] at race time [t] when it is due and wanted. Leaves the screen's GL state as it found it. */
    fun maybeRender(r: Race, t: Float, screenW: Int, screenH: Int, restoreEnv: () -> Unit) {
        if (!door.onAir) return
        val now = System.currentTimeMillis()
        if (now - lastFrame < FRAME_MS || busy.get()) return
        val dt = if (lastFrame == 0L) 0.1f else ((now - lastFrame) / 1000f).coerceAtMost(0.5f)
        lastFrame = now
        if (forRace !== r) { forRace = r; nextEv = 0; pendingBig = false; cam = Cam.ABOVE; camSince = -99f; cut = true; bounds = trackBounds(r.route) }
        if (fbo == 0 && !makeFbo()) return
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glViewport(0, 0, W, H)
        GLES20.glClearColor(0.09f, 0.055f, 0.035f, 1f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        stage.shade.setEnv(0, null, W, H)
        try { draw(r, t, dt) } catch (_: Exception) { }
        busy.set(true)
        pix.rewind()
        GLES20.glReadPixels(0, 0, W, H, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, pix)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glViewport(0, 0, screenW, screenH)
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        restoreEnv()
        val places = r.placesAt(t.coerceAtMost(r.duration)); val done = t >= r.duration
        val names = (0 until 3).map { r.marbles[places[it]].name(es()) }
        worker.execute {
            try {
                pix.rewind(); raw.copyPixelsFromBuffer(pix)
                val c = Canvas(out)
                c.save(); c.scale(1f, -1f, 0f, H / 2f); c.drawBitmap(raw, 0f, 0f, null); c.restore()   // GL rows are bottom-up
                overlay(c, names, places, done)
                val o = ByteArrayOutputStream(110_000); out.compress(Bitmap.CompressFormat.JPEG, 72, o)
                door.frame(o.toByteArray())
            } catch (_: Exception) { } finally { busy.set(false) }
        }
    }

    // ---- the words on the picture: the name and the top three (the winners when it's over)
    private val glass = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x8C1A1C26.toInt() }
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFFFF.toInt(); textSize = 26f; isFakeBoldText = true }
    private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xCCFFFFFF.toInt(); textSize = 18f; letterSpacing = 0.2f }
    private val dot = Paint(Paint.ANTI_ALIAS_FLAG)
    private fun overlay(c: Canvas, names: List<String>, places: IntArray, done: Boolean) {
        c.drawRoundRect(24f, 20f, 330f, 170f, 18f, 18f, glass)
        c.drawText(if (done) (if (es()) "GANADORAS" else "WINNERS") else "MARBLATION", 44f, 52f, small)
        for (k in 0 until 3) {
            val y = 92f + k * 34f
            dot.color = Pal.hex(Pal.marbles[places[k]]); c.drawCircle(56f, y - 9f, 10f, dot)
            c.drawText("${k + 1}  ${names[k].take(16)}", 76f, y, txt)
        }
    }

    // ---- the camera: which angle, and where it is (from the 12-02 TV view), sized to the track
    private fun draw(r: Race, t0: Float, dt: Float) {
        val t = t0.coerceAtMost(r.duration)
        val sz = (r.route.pieces.firstOrNull()?.scale ?: 1f).coerceIn(0.5f, 4f)
        val s = r.frame(t); val pl = r.placesAt(t)
        val lead = s[pl[0]]
        chooseCam(r, t0, lead, sz)
        var cx = 0f; var cy = 0f; var cz = 0f
        for (k in 0 until 3) { val p = r.route.at(s[pl[k]], 0f); cx += p[0] / 3; cy += p[1] / 3; cz += p[2] / 3 }
        val leader = r.route.at(lead, 0f)
        val c = if (t0 > r.duration + 0.5f) Cam.ABOVE else cam
        val (tx, ty) = when (c) {
            Cam.CHASE -> { val a = t * 0.18f; floatArrayOf(cx + 0.85f * sz * cos(a), cy + 0.45f * sz, cz + 0.85f * sz * sin(a)) to floatArrayOf(cx, cy, cz) }
            Cam.TRACKSIDE -> fixedEye.copyOf() to leader
            Cam.FINISH -> fixedEye.copyOf() to floatArrayOf(leader[0] * 0.7f + cx * 0.3f, leader[1] * 0.7f + cy * 0.3f, leader[2] * 0.7f + cz * 0.3f)
            Cam.ABOVE -> { val a = t * 0.07f; val d = bounds[3] * 1.25f; floatArrayOf(bounds[0] + d * cos(a), bounds[1] + d * 0.9f + 0.2f, bounds[2] + d * sin(a)) to floatArrayOf(bounds[0], bounds[1], bounds[2]) }
        }
        // the same easing as a 60 fps view, for pictures that come about 9 a second
        val k = if (cut) 1f else (1f - Math.pow(0.92, (dt * 60.0)).toFloat()); val kl = if (cut) 1f else (1f - Math.pow(0.88, (dt * 60.0)).toFloat())
        for (i in 0..2) { eye[i] += (tx[i] - eye[i]) * k; look[i] += (ty[i] - look[i]) * kl }
        cut = false
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], look[0], look[1], look[2], 0f, 1f, 0f)
        Matrix.perspectiveM(proj, 0, if (c == Cam.TRACKSIDE) 48f else 55f, W / H.toFloat(), 0.02f, 120f)
        for (p in r.route.pieces) stage.drawPiece(p, view, proj)
        stage.drawConnectors(view, proj, preview = false)
        val wall = System.currentTimeMillis() % 1_000_000L / 1000f
        stage.drawFloaters(view, proj, wall); stage.drawSpectacle(view, proj, wall, r, t)
        stage.drawMarbles(r, t, view, proj, eye, picked = -1)
    }

    private fun chooseCam(r: Race, t: Float, lead: Float, sz: Float) {
        while (nextEv < r.events.size && r.events[nextEv].t <= t) { if (r.events[nextEv].type in big) pendingBig = true; nextEv++ }
        val winT = r.finishTime[r.order[0]].takeIf { it > 0f } ?: r.duration
        val want = when {
            t > winT - 3.5f -> Cam.FINISH
            pendingBig && t - camSince > 2.5f -> if (cam == Cam.TRACKSIDE) Cam.CHASE else Cam.TRACKSIDE
            t - camSince > 6f -> when (cam) { Cam.CHASE -> Cam.TRACKSIDE; Cam.TRACKSIDE -> Cam.ABOVE; else -> Cam.CHASE }
            else -> cam
        }
        if (pendingBig && t - camSince > 2.5f) pendingBig = false
        val passed = cam == Cam.TRACKSIDE && lead > fixedS + 0.4f * sz
        if (want != cam || (want == Cam.TRACKSIDE && passed)) {
            cam = want; camSince = t; cut = true
            if (want == Cam.TRACKSIDE) placeTrackside(r.route, lead, sz)
            if (want == Cam.FINISH) placeFinish(r.route, sz)
        }
    }
    private fun sub(a: FloatArray, b: FloatArray) = floatArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
    private fun flat(v: FloatArray): FloatArray { val l = sqrt(v[0] * v[0] + v[2] * v[2]).coerceAtLeast(1e-4f); return floatArrayOf(v[0] / l, 0f, v[2] / l) }
    private fun placeTrackside(rt: Route, lead: Float, sz: Float) {
        fixedS = lead + 1.0f * sz
        val p = rt.at(fixedS, 0f); val d = flat(sub(rt.at(fixedS + 0.1f, 0f), rt.at(fixedS - 0.1f, 0f)))
        val side = if ((fixedS * 7).toInt() % 2 == 0) 1f else -1f
        fixedEye[0] = p[0] + (d[2] * 0.32f * side + d[0] * 0.15f) * sz; fixedEye[1] = p[1] + 0.09f * sz; fixedEye[2] = p[2] + (-d[0] * 0.32f * side + d[2] * 0.15f) * sz
    }
    private fun placeFinish(rt: Route, sz: Float) {
        val s = rt.finishS
        val p = rt.at(s, 0f); val d = flat(sub(rt.at(s, 0f), rt.at(s - 0.3f, 0f)))
        fixedS = s
        fixedEye[0] = p[0] + (d[0] * 0.45f + d[2] * 0.12f) * sz; fixedEye[1] = p[1] + 0.16f * sz; fixedEye[2] = p[2] + (d[2] * 0.45f - d[0] * 0.12f) * sz
    }
    private fun trackBounds(rt: Route): FloatArray {
        var x0 = Float.MAX_VALUE; var x1 = -Float.MAX_VALUE; var y0 = Float.MAX_VALUE; var y1 = -Float.MAX_VALUE; var z0 = Float.MAX_VALUE; var z1 = -Float.MAX_VALUE
        val n = 60; val len = rt.finishS.coerceAtLeast(0.5f)
        for (i in 0..n) { val p = rt.at(len * i / n, 0f); x0 = minOf(x0, p[0]); x1 = maxOf(x1, p[0]); y0 = minOf(y0, p[1]); y1 = maxOf(y1, p[1]); z0 = minOf(z0, p[2]); z1 = maxOf(z1, p[2]) }
        val r = maxOf(x1 - x0, z1 - z0, y1 - y0) / 2f
        return floatArrayOf((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2, r.coerceAtLeast(0.4f))
    }

    private fun makeFbo(): Boolean {
        val ids = IntArray(1)
        GLES20.glGenTextures(1, ids, 0); colorTex = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTex)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, W, H, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glGenRenderbuffers(1, ids, 0); depthRb = ids[0]
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, depthRb)
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, W, H)
        GLES20.glGenFramebuffers(1, ids, 0); fbo = ids[0]
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fbo)
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, colorTex, 0)
        GLES20.glFramebufferRenderbuffer(GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT, GLES20.GL_RENDERBUFFER, depthRb)
        val ok = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER) == GLES20.GL_FRAMEBUFFER_COMPLETE
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
        if (!ok) { fbo = 0 }
        return ok
    }

    /** the GL context was made again (onSurfaceCreated): the old framebuffer is gone */
    fun lostContext() { fbo = 0; colorTex = 0; depthRb = 0 }
    fun close() { worker.shutdownNow() }
}
