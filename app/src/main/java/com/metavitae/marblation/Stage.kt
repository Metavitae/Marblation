package com.metavitae.marblation

import android.opengl.GLES20
import android.opengl.Matrix
import com.metavitae.marblation.engine.Marble
import com.metavitae.marblation.engine.Piece
import com.metavitae.marblation.engine.Race
import com.metavitae.marblation.engine.Route
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Everything 3D: the pub's pieces, the connectors, the ten marbles. Shared by the 8T's AR view and the
 * fan's phone. GL thread only.
 */
class Stage {
    val shade = Shade()
    private val pieceMesh = HashMap<Piece, List<Pair<Solid, FloatArray>>>()
    private lateinit var ball: Solid; private lateinit var egg: Solid
    private lateinit var bubbles: Solid; private lateinit var band: Solid; private lateinit var bandStripe: Solid; private lateinit var dots: Solid
    private lateinit var mug: List<Pair<Solid, FloatArray>>
    private lateinit var chute: List<Pair<Solid, FloatArray>>
    private lateinit var rod: Solid
    private lateinit var gateBar: Solid; private lateinit var startLine: Solid; private lateinit var startDark: Solid
    private lateinit var cork: Solid; private lateinit var dart: List<Pair<Solid, FloatArray>>
    /** The floating things around a route (founder: flying, floating things in each theme, random movements). */
    private class Floater(val kind: Int, val x: Float, val y: Float, val z: Float, val size: Float, val seed: Float)
    private var floaters: List<Floater> = emptyList()
    /** Each connector's stretch of the path (kind, first point, last point), for its own show. */
    private var spans: List<Triple<Route.Seg, Int, Int>> = emptyList()
    private lateinit var flag: Solid; private lateinit var wing: Solid
    private val bunting = arrayOf(Pal.glassRed, Pal.foam, floatArrayOf(0.2f, 0.45f, 0.9f), Pal.beer, Pal.glassGreen)
    // the current route's connector meshes, by kind
    private var conn: List<Triple<Solid, FloatArray, Float>> = emptyList()
    private var builtFor: Route? = null
    private val m = FloatArray(16); private val tmp = FloatArray(16)

    fun init() {
        shade.init()
        for (p in Piece.values()) pieceMesh[p] = buildPiece(p)
        ball = Builder().apply { ball(1f) }.build()
        // the marbles' look (founder's pick, Nov 16): the class sets the material, the theme sets the paint
        bubbles = Builder().apply { ball(0.16f, 0.3f, 0.2f, 0.1f); ball(0.11f, -0.25f, -0.15f, 0.3f); ball(0.08f, 0.05f, 0.35f, -0.3f); ball(0.06f, -0.1f, -0.4f, -0.2f) }.build()
        band = Builder().apply { torus(0.99f, 0.16f, 24, 6) }.build()
        bandStripe = Builder().apply { torus(1.0f, 0.06f, 24, 4, cy = 0.17f); torus(1.0f, 0.06f, 24, 4, cy = -0.17f) }.build()
        dots = Builder().apply { val g = (1f + sqrt(5f)) / 2f; for (k in 0 until 9) { val y = 1f - 2f * (k + 0.5f) / 9f; val rr = sqrt(1f - y * y); val a = 2f * PI.toFloat() * k / g; ball(0.17f, rr * cos(a) * 0.97f, y * 1.32f * 0.97f, rr * sin(a) * 0.97f, 0.6f) } }.build()
        egg = Builder().apply { ball(1f, sy = 1.32f) }.build()
        rod = Builder().apply { rod(floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 1f, 0f), 1f, 6) }.build()
        // the pub's start line: a chequered line at the barrel's mouth and a brass gate that lifts when the race starts
        gateBar = Builder().apply { rod(floatArrayOf(-Route.CLASSIC / 2 - 0.02f, 0f, 0f), floatArrayOf(Route.CLASSIC / 2 + 0.02f, 0f, 0f), 0.009f, 8); ball(0.016f, -Route.CLASSIC / 2 - 0.02f, 0f, 0f); ball(0.016f, Route.CLASSIC / 2 + 0.02f, 0f, 0f) }.build()
        startLine = Builder().apply { for (k in -3..3) if (k % 2 == 0) box(k * 0.023f, 0f, 0f, 0.023f, 0.004f, 0.03f) }.build()
        startDark = Builder().apply { for (k in -3..3) if (k % 2 != 0) box(k * 0.023f, 0f, 0f, 0.023f, 0.004f, 0.03f); for (x in floatArrayOf(-Route.CLASSIC / 2 - 0.02f, Route.CLASSIC / 2 + 0.02f)) rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.16f, 0f), 0.007f, 6) }.build()
        cork = Builder().apply { tube(0.8f, 1f, -1f, 1f, 10) }.build()
        flag = Builder().apply { tri(floatArrayOf(-1f, 0f, 0f), floatArrayOf(1f, 0f, 0f), floatArrayOf(0f, -1.6f, 0f)); tri(floatArrayOf(1f, 0f, 0f), floatArrayOf(-1f, 0f, 0f), floatArrayOf(0f, -1.6f, 0f)) }.build()
        wing = Builder().apply { quad(floatArrayOf(0f, 0f, -0.5f), floatArrayOf(2.2f, 0.3f, -0.7f), floatArrayOf(2.4f, 0.3f, 0.4f), floatArrayOf(0f, 0f, 0.5f)); quad(floatArrayOf(0f, 0f, 0.5f), floatArrayOf(2.4f, 0.3f, 0.4f), floatArrayOf(2.2f, 0.3f, -0.7f), floatArrayOf(0f, 0f, -0.5f)) }.build()
        dart = listOf(Builder().apply { rod(floatArrayOf(0f, 0f, -1.4f), floatArrayOf(0f, 0f, 1.2f), 0.12f, 6); tube(0.0f, 0.18f, 1.2f, 1.2f, 6) }.build() to Pal.brass,
            Builder().apply { quad(floatArrayOf(0f, 0f, -1.4f), floatArrayOf(0f, 0.6f, -2.0f), floatArrayOf(0f, 0.6f, -1.2f), floatArrayOf(0f, 0f, -0.8f)); quad(floatArrayOf(0f, 0f, -1.4f), floatArrayOf(0f, -0.6f, -2.0f), floatArrayOf(0f, -0.6f, -1.2f), floatArrayOf(0f, 0f, -0.8f)) }.build() to Pal.glassRed)
        mug = listOf(
            Builder().apply { tube(0.8f, 0.8f, -0.8f, 0.6f, 12) }.build() to Pal.beer,
            Builder().apply { ball(0.85f, cy = 0.65f, sy = 0.45f) }.build() to Pal.foam,
            Builder().apply { rod(floatArrayOf(0.8f, 0.4f, 0f), floatArrayOf(1.25f, 0.3f, 0f), 0.12f); rod(floatArrayOf(1.25f, 0.3f, 0f), floatArrayOf(1.25f, -0.4f, 0f), 0.12f); rod(floatArrayOf(1.25f, -0.4f, 0f), floatArrayOf(0.8f, -0.5f, 0f), 0.12f) }.build() to Pal.foam)
        chute = listOf(
            Builder().apply { tube(0f, 1.2f, 1.2f, 2.2f, 10, caps = false) }.build() to Pal.pink,
            Builder().apply { for (k in 0 until 4) { val a = PI.toFloat() / 2 * k; rod(floatArrayOf(0f, 0f, 0f), floatArrayOf(1.1f * cos(a), 1.25f, 1.1f * sin(a)), 0.05f, 4) } }.build() to Pal.white)
    }

    // ---------- pieces: the pub's artifacts, each in its own frame (x right, y up, z forward), metres ----------
    private fun buildPiece(p: Piece): List<Pair<Solid, FloatArray>> {
        val brass = Builder(); val wood = Builder(); val dark = Builder(); val glass = Builder(); val special = Builder()
        var specialC = Pal.beer
        val path = p.path()
        // the marbles' own channel through the piece: brass rails at the designed width
        val n = path.size
        val px = FloatArray(n) { path[it][0] }; val py = FloatArray(n) { path[it][1] }; val pz = FloatArray(n) { path[it][2] }
        if (p != Piece.PORTAL_IN && p != Piece.PORTAL_OUT) brass.rails(px, py, pz, 0, n - 1, Route.WIDTH / 2, 0.006f, -0.005f)
        glass.ribbon(px, py, pz, 0, n - 1, Route.WIDTH / 2, -0.03f)
        when (p) {
            Piece.START -> {
                // a barrel lying on its side, the marbles roll out of its mouth
                wood.rod(floatArrayOf(0f, 0.13f, -0.30f), floatArrayOf(0f, 0.13f, -0.06f), 0.11f, 16)
                for (z in floatArrayOf(-0.27f, -0.18f, -0.09f)) brass.rod(floatArrayOf(0f, 0.13f, z), floatArrayOf(0f, 0.13f, z + 0.015f), 0.116f, 16)
                dark.box(0f, 0.01f, -0.18f, 0.2f, 0.02f, 0.26f)
            }
            Piece.FINISH -> {
                for (x in floatArrayOf(-0.13f, 0.13f)) brass.rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.42f, 0f), 0.01f, 8)
                brass.rod(floatArrayOf(-0.14f, 0.42f, 0f), floatArrayOf(0.14f, 0.42f, 0f), 0.012f, 8)
                brass.tube(0.065f, 0.02f, 0.29f, 0.40f, 16)
                brass.ball(0.015f, cy = 0.28f)
                dark.box(0f, 0.01f, 0.02f, 0.3f, 0.02f, 0.56f)
                // a chequered strip at the line
                for (k in -3..3) (if (k % 2 == 0) special else dark).box(k * 0.022f, 0.022f, 0f, 0.022f, 0.004f, 0.04f)
                specialC = Pal.white
            }
            Piece.MOTOR -> {
                // a giant corkscrew: brass screw round a pole, a cork and a T handle on top
                brass.tube(0.015f, 0.015f, 0f, 0.62f, 8)
                wood.tube(0.05f, 0.045f, 0.6f, 0.7f, 14)
                brass.rod(floatArrayOf(-0.16f, 0.72f, 0f), floatArrayOf(0.16f, 0.72f, 0f), 0.014f, 8)
                dark.box(0f, 0.01f, 0f, 0.36f, 0.02f, 0.36f)
            }
            Piece.PORTAL_IN -> {
                // the cellar hatch: a frame on the floor, a black hole and the open trapdoor
                for (s in floatArrayOf(-1f, 1f)) { wood.box(s * 0.13f, 0.015f, 0f, 0.03f, 0.03f, 0.29f); wood.box(0f, 0.015f, s * 0.13f, 0.29f, 0.03f, 0.03f) }
                dark.box(0f, 0.004f, 0f, 0.23f, 0.008f, 0.23f)
                wood.box(0f, 0.13f, 0.15f, 0.25f, 0.24f, 0.02f)
                brass.ball(0.012f, cx = 0f, cy = 0.2f, cz = 0.17f)
                specialC = Pal.black
            }
            Piece.PORTAL_OUT -> {
                // the dumbwaiter hatch: a little cabinet that spits the marbles out with a ding
                wood.box(0f, 0.26f, -0.06f, 0.26f, 0.24f, 0.12f)
                dark.box(0f, 0.26f, 0.0f, 0.18f, 0.16f, 0.01f)
                brass.box(0.15f, 0.26f, 0.06f, 0.01f, 0.16f, 0.12f)
                brass.ball(0.018f, cx = 0f, cy = 0.41f, cz = -0.06f)
                glass.ribbon(px, py, pz, 0, n - 1, Route.WIDTH / 2, -0.01f)
                brass.rails(px, py, pz, 0, n - 1, Route.WIDTH / 2, 0.006f, -0.005f)
            }
            Piece.LAUNCHER -> {
                // The Sneeze: a big nose on a pub plaque
                wood.box(0f, 0.2f, -0.06f, 0.26f, 0.3f, 0.02f)
                special.ball(0.075f, cy = 0.2f, cz = 0.0f, sy = 1.25f)
                special.ball(0.045f, cx = -0.05f, cy = 0.13f, cz = 0.02f); special.ball(0.045f, cx = 0.05f, cy = 0.13f, cz = 0.02f)
                dark.ball(0.016f, cx = -0.025f, cy = 0.115f, cz = 0.06f); dark.ball(0.016f, cx = 0.025f, cy = 0.115f, cz = 0.06f)
                specialC = floatArrayOf(0.95f, 0.66f, 0.55f)
            }
            Piece.WATERFALL -> {
                // Pitcher Falls: a big pitcher pours beer down a chute into a pool
                brass.tube(0.08f, 0.065f, 0.46f, 0.66f, 16)
                brass.rod(floatArrayOf(0.08f, 0.62f, -0.12f), floatArrayOf(0.13f, 0.56f, -0.12f), 0.01f)
                brass.rod(floatArrayOf(0.13f, 0.56f, -0.12f), floatArrayOf(0.08f, 0.5f, -0.12f), 0.01f)
                special.ribbon(floatArrayOf(0f, 0f), floatArrayOf(0.6f, 0.42f), floatArrayOf(-0.06f, -0.1f), 0, 1, 0.03f)
                brass.rod(floatArrayOf(0f, 0f, -0.2f), floatArrayOf(0f, 0.4f, -0.2f), 0.012f)
                glass.tube(0.13f, 0.13f, 0f, 0.035f, 18, cz = 0.1f)
                specialC = Pal.beer
            }
            Piece.ORBIT -> {
                // the Lazy Susan: a turning wooden table top with brass knobs
                wood.tube(0.23f, 0.23f, 0.03f, 0.05f, 24)
                brass.tube(0.02f, 0.02f, 0f, 0.09f, 8)
                for (k in 0 until 8) { val a = 2 * PI.toFloat() * k / 8; brass.ball(0.014f, cx = 0.235f * cos(a), cy = 0.05f, cz = 0.235f * sin(a)) }
                dark.tube(0.08f, 0.08f, 0f, 0.03f, 12)
            }
            Piece.MAGIC -> {
                // Beer Mugs: a painted sign and little mugs on posts; the marbles turn into mugs here
                for (s in floatArrayOf(-1f, 1f)) {
                    brass.rod(floatArrayOf(s * 0.16f, 0f, 0f), floatArrayOf(s * 0.16f, 0.36f, 0f), 0.008f)
                    for (z in floatArrayOf(-0.2f, 0.2f)) { special.tube(0.025f, 0.025f, 0.08f, 0.14f, 10, cx = s * 0.15f, cz = z); glass.ball(0.026f, cx = s * 0.15f, cy = 0.15f, cz = z, sy = 0.5f) }
                }
                wood.box(0f, 0.38f, 0f, 0.36f, 0.08f, 0.02f)
                specialC = Pal.beer
            }
        }
        val out = ArrayList<Pair<Solid, FloatArray>>()
        if (!wood.empty) out += wood.build() to Pal.wood
        if (!dark.empty) out += dark.build() to Pal.darkWood
        if (!brass.empty) out += brass.build() to Pal.brass
        if (!special.empty) out += special.build() to specialC
        if (!glass.empty) out += glass.build() to GLASS
        return out
    }

    /** Builds the connector meshes for a route (once per route change). */
    fun buildRoute(r: Route) {
        if (builtFor === r) return
        builtFor = r
        // floaters: about two per piece, scattered up to 0.7 m round it, the same for the same route
        val rnd = java.util.Random((r.length * 1000).toLong() + r.pieces.size)
        floaters = r.pieces.flatMap { p -> (0 until 3).map { Floater(rnd.nextInt(5), p.x + (rnd.nextFloat() - 0.5f) * 1.8f, p.y + 0.3f + rnd.nextFloat() * 0.9f, p.z + (rnd.nextFloat() - 0.5f) * 1.8f, 0.7f + rnd.nextFloat() * 0.9f, rnd.nextFloat() * 100f) } }
        val rails = Builder(); val floor = Builder(); val steps = Builder(); val water = Builder(); val sparks = Builder(); val chutes = Builder()
        val n = r.px.size
        var k = 0
        val spanList = ArrayList<Triple<Route.Seg, Int, Int>>()
        while (k < n - 1) {
            val sg = r.seg[k + 1]
            var e = k + 1
            while (e < n - 1 && r.seg[e + 1] == sg) e++
            if (sg != Route.Seg.PIECE && sg != Route.Seg.TRANSIT) spanList += Triple(sg, k, e)
            val w = Route.WIDTH / 2
            when (sg) {
                Route.Seg.RAIL -> { rails.railsW(r.px, r.py, r.pz, k, e, r.wd, 0.006f, -0.005f); floor.ribbonW(r.px, r.py, r.pz, k, e, r.wd, -0.03f) }
                Route.Seg.LIFT -> {
                    rails.railsW(r.px, r.py, r.pz, k, e, r.wd, 0.006f, -0.005f); floor.ribbonW(r.px, r.py, r.pz, k, e, r.wd, -0.03f)
                    var j = k; while (j < e) { val sd = Builder.side(r.px, r.pz, j); val hw = r.wd[j] / 2; steps.box(r.px[j], r.py[j] - 0.035f, r.pz[j], 0.03f + kotlin.math.abs(sd[0]) * hw * 1.6f, 0.01f, 0.03f + kotlin.math.abs(sd[1]) * hw * 1.6f); j += 3 }
                }
                Route.Seg.FALLS -> { water.ribbonW(r.px, r.py, r.pz, k, e, r.wd, -0.025f); rails.railsW(r.px, r.py, r.pz, k, e, r.wd, 0.004f, -0.01f) }
                Route.Seg.PARACHUTE -> { var j = k; while (j <= e) { chutes.ball(0.006f, r.px[j], r.py[j] + 0.12f, r.pz[j]); j += 4 } }
                Route.Seg.FLIGHT -> { var j = k; while (j <= e) { sparks.ball(0.005f, r.px[j], r.py[j], r.pz[j]); j += 3 } }
                else -> {}
            }
            k = e
        }
        spans = spanList
        conn = listOfNotNull(
            if (!floor.empty) Triple(floor.build(), GLASS, 0.32f) else null,
            if (!steps.empty) Triple(steps.build(), Pal.darkWood, 1f) else null,
            if (!rails.empty) Triple(rails.build(), Pal.brass, 1f) else null,
            if (!water.empty) Triple(water.build(), Pal.beer, 0.55f) else null,
            if (!chutes.empty) Triple(chutes.build(), Pal.pink, 0.8f) else null,
            if (!sparks.empty) Triple(sparks.build(), Pal.beer, 1f) else null)
    }

    private fun place(p: Route.Placed): FloatArray {
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p.x, p.y, p.z)
        Matrix.rotateM(m, 0, Math.toDegrees(p.yaw.toDouble()).toFloat(), 0f, 1f, 0f)
        Matrix.scaleM(m, 0, p.size(), p.size(), p.size())
        return m
    }

    /** One placed piece. ghost = the see-through preview (founder: our design against the real place); warn = it slipped. */
    fun drawPiece(p: Route.Placed, view: FloatArray, proj: FloatArray, ghost: Boolean = false, warn: Float = 0f, alpha: Float = 1f) {
        blend(true)
        val mm = place(p)
        if (p.piece == Piece.START && !ghost) drawStart(mm.clone(), view, proj, alpha)
        for ((s, c) in pieceMesh[p.piece] ?: return) {
            when {
                ghost -> shade.draw(s, mm, view, proj, Pal.ghost, Pal.ghost, 0.35f)
                warn > 0f -> shade.draw(s, mm, view, proj, c, floatArrayOf(Pal.warn[0] * warn, Pal.warn[1] * warn, Pal.warn[2] * warn), alpha)
                c === GLASS -> shade.draw(s, mm, view, proj, c, floatArrayOf(0.1f, 0.05f, 0.02f), 0.35f * alpha)
                else -> shade.draw(s, mm, view, proj, c, if (c === Pal.brass) Pal.brassGlow else Shade.NONE, alpha)
            }
        }
    }

    /** How far the start gate is lifted (0 = down, 1 = up); set by the race clock. */
    var gateUp = 0f
    private val g2 = FloatArray(16)
    private fun drawStart(base: FloatArray, view: FloatArray, proj: FloatArray, alpha: Float) {
        // the line sits where the barrel's run begins to slope out (local z = 0)
        System.arraycopy(base, 0, g2, 0, 16); Matrix.translateM(g2, 0, 0f, 0.095f, -0.03f)
        shade.draw(startLine, g2, view, proj, Pal.white, floatArrayOf(0.15f, 0.15f, 0.15f), alpha)
        shade.draw(startDark, g2, view, proj, Pal.darkWood, Shade.NONE, alpha)
        Matrix.translateM(g2, 0, 0f, 0.06f + 0.12f * gateUp, 0f)
        shade.draw(gateBar, g2, view, proj, Pal.brass, Pal.brassGlow, alpha, spec = 1f)
    }

    /**
     * The pub's floating things, drifting at random round the track: foam bubbles, corks, little pint glasses, darts.
     * Each wanders on its own slow, never-repeating path and bobs and turns.
     */
    fun drawFloaters(view: FloatArray, proj: FloatArray, t: Float) {
        blend(true)
        for (f in floaters) {
            val k = f.seed
            val x = f.x + 0.18f * sin(t * 0.31f + k) + 0.07f * sin(t * 0.77f + k * 2.3f)
            val y = f.y + 0.10f * sin(t * 0.53f + k * 1.7f) + 0.04f * sin(t * 1.3f + k)
            val z = f.z + 0.18f * cos(t * 0.29f + k * 0.7f) + 0.07f * cos(t * 0.83f + k * 1.1f)
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, x, y, z)
            Matrix.rotateM(m, 0, (t * 23f + k * 40f) % 360f, sin(k), 1f, cos(k))
            val sz = 0.06f * f.size
            Matrix.scaleM(m, 0, sz, sz, sz)
            when (f.kind) {
                0 -> shade.draw(ball, m, view, proj, Pal.foam, floatArrayOf(0.15f, 0.15f, 0.15f), 0.35f, spec = 1.2f)
                1 -> shade.draw(cork, m, view, proj, floatArrayOf(0.72f, 0.52f, 0.32f), Shade.NONE, spec = 0.1f)
                2 -> for ((sol, c) in mug) shade.draw(sol, m, view, proj, c, Shade.NONE)
                3 -> { Matrix.scaleM(m, 0, 1.3f, 1.3f, 1.3f); for ((sol, c) in dart) shade.draw(sol, m, view, proj, c, Shade.NONE) }
                else -> flyingMug(m, view, proj, t + k)
            }
        }
    }

    /** A beer mug with flapping wings (founder: flying things; the pub's flying pig is a flying pint). */
    private val wm = FloatArray(16)
    private fun flyingMug(base: FloatArray, view: FloatArray, proj: FloatArray, t: Float) {
        for ((sol, c) in mug) shade.draw(sol, base, view, proj, c, Shade.NONE)
        val flap = 35f * sin(t * 14f)
        for (sgn in intArrayOf(-1, 1)) {
            System.arraycopy(base, 0, wm, 0, 16); Matrix.translateM(wm, 0, 0f, 0.3f, 0f)
            if (sgn < 0) Matrix.scaleM(wm, 0, -1f, 1f, 1f)
            Matrix.rotateM(wm, 0, flap, 0f, 0f, 1f)
            shade.draw(wing, wm, view, proj, Pal.white, floatArrayOf(0.25f, 0.25f, 0.25f), 0.9f)
        }
    }

    /**
     * Every connector puts on its own show (founder: "more spectacle for each connector"): rails get swaying pub
     * bunting, escalators moving steps and rising bubbles, waterfalls splashing foam, parachute falls drifting
     * confetti, flights twinkling sparks and winged beer mugs flying the arc.
     */
    fun drawSpectacle(view: FloatArray, proj: FloatArray, t: Float) {
        val r = builtFor ?: return
        blend(true)
        for ((sg, a, b) in spans) {
            val len = r.ps[b] - r.ps[a]; if (len < 0.05f) continue
            fun at(f: Float): FloatArray { val s = r.ps[a] + len * (((f % 1f) + 1f) % 1f); return r.at(s, 0f) }
            when (sg) {
                Route.Seg.RAIL -> {
                    val n = (len / 0.14f).toInt().coerceIn(2, 60)
                    for (k in 0 until n) {
                        val p = at(k / n.toFloat()); val sd = Builder.side(r.px, r.pz, r.index(r.ps[a] + len * k / n))
                        val hw = r.wd[r.index(r.ps[a] + len * k / n)] / 2
                        for (side in intArrayOf(-1, 1)) {
                            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + side * sd[0] * hw, p[1] + 0.22f, p[2] + side * sd[1] * hw)
                            Matrix.rotateM(m, 0, 18f * sin(t * 2.2f + k * 0.7f + side), 1f, 0f, 0f)
                            Matrix.scaleM(m, 0, 0.025f, 0.025f, 0.025f)
                            shade.draw(flag, m, view, proj, bunting[(k + if (side > 0) 2 else 0) % bunting.size], Shade.NONE, spec = 0.1f)
                        }
                    }
                }
                Route.Seg.LIFT -> {
                    val n = (len / 0.09f).toInt().coerceIn(3, 50)
                    for (k in 0 until n) {
                        val p = at(k / n.toFloat() + t * 0.12f)
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], p[1] - 0.03f, p[2]); Matrix.scaleM(m, 0, 0.06f, 0.008f, 0.06f)
                        shade.draw(ball, m, view, proj, Pal.brass, Pal.brassGlow, spec = 1f)
                        if (k % 3 == 0) { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + 0.1f * sin(k * 1.7f), p[1] + ((t * 0.25f + k * 0.13f) % 0.5f), p[2] + 0.1f * cos(k * 1.3f)); Matrix.scaleM(m, 0, 0.012f, 0.012f, 0.012f); shade.draw(ball, m, view, proj, Pal.foam, floatArrayOf(0.2f, 0.2f, 0.2f), 0.5f, spec = 1.2f) }
                    }
                }
                Route.Seg.FALLS -> {
                    for (k in 0 until 24) {
                        val p = at(k / 24f + t * 0.9f)
                        val sp = 0.06f * sin(k * 2.3f)
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + sp, p[1] + 0.02f, p[2] + 0.06f * cos(k * 1.9f)); Matrix.scaleM(m, 0, 0.011f, 0.011f, 0.011f)
                        shade.draw(ball, m, view, proj, Pal.foam, floatArrayOf(0.25f, 0.2f, 0.1f), 0.8f, spec = 1f)
                    }
                    val end = r.at(r.ps[b], 0f)
                    for (k in 0 until 8) { val a2 = k * 0.785f; val up = ((t * 1.6f + k * 0.37f) % 1f)
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, end[0] + 0.12f * up * cos(a2), end[1] + 0.15f * up * (1 - up) * 4f, end[2] + 0.12f * up * sin(a2)); Matrix.scaleM(m, 0, 0.01f, 0.01f, 0.01f)
                        shade.draw(ball, m, view, proj, Pal.foam, Shade.NONE, 0.8f) }
                }
                Route.Seg.PARACHUTE -> {
                    for (k in 0 until 18) {
                        val p = at(k / 18f)
                        val fall = (t * 0.15f + k * 0.11f) % 1f
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + 0.25f * sin(k * 2.1f + t * 0.7f), p[1] + 0.6f - fall * 0.9f, p[2] + 0.25f * cos(k * 1.4f + t * 0.6f))
                        Matrix.rotateM(m, 0, t * 90f + k * 40f, 1f, 1f, 0f); Matrix.scaleM(m, 0, 0.018f, 0.018f, 0.018f)
                        shade.draw(flag, m, view, proj, if (k % 3 == 0) Pal.glassGreen else bunting[k % bunting.size], Shade.NONE, spec = 0.1f)
                    }
                }
                Route.Seg.FLIGHT -> {
                    for (k in 0 until 16) {
                        val p = at(k / 16f); val tw = 0.5f + 0.5f * sin(t * 6f + k * 1.3f)
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], p[1] + 0.05f, p[2]); val z = 0.006f + 0.01f * tw; Matrix.scaleM(m, 0, z, z, z)
                        shade.draw(ball, m, view, proj, Pal.beer, floatArrayOf(0.6f * tw, 0.45f * tw, 0.1f * tw), spec = 1.5f)
                    }
                    for (k in 0 until 2) {
                        val f = (t * 0.18f + k * 0.5f) % 1f; val p = at(f); val q = at(f + 0.01f)
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], p[1] + 0.18f, p[2])
                        Matrix.rotateM(m, 0, Math.toDegrees(kotlin.math.atan2((q[0] - p[0]).toDouble(), (q[2] - p[2]).toDouble())).toFloat(), 0f, 1f, 0f)
                        Matrix.scaleM(m, 0, 0.035f, 0.035f, 0.035f)
                        flyingMug(m, view, proj, t + k)
                    }
                }
                else -> {}
            }
        }
    }

    /** A thin brass arm from the wall to a piece that keeps half a metre out. */
    fun drawBracket(wall: FloatArray, p: Route.Placed, view: FloatArray, proj: FloatArray) {
        val dx = p.x - wall[0]; val dy = p.y - wall[1]; val dz = p.z - wall[2]
        val l = sqrt(dx * dx + dy * dy + dz * dz); if (l < 0.01f) return
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, wall[0], wall[1], wall[2])
        // rotate the unit rod (along y) onto the wall-to-piece direction
        val ax = floatArrayOf(dz, 0f, -dx); val al = sqrt(ax[0] * ax[0] + ax[2] * ax[2])
        val ang = Math.toDegrees(kotlin.math.acos((dy / l).toDouble())).toFloat()
        if (al > 1e-5f) Matrix.rotateM(m, 0, ang, ax[0] / al, 0f, ax[2] / al)
        Matrix.scaleM(m, 0, 0.008f, l, 0.008f)
        shade.draw(rod, m, view, proj, Pal.brass, Pal.brassGlow)
    }

    fun drawConnectors(view: FloatArray, proj: FloatArray, preview: Boolean) {
        blend(true)
        Matrix.setIdentityM(m, 0)
        for ((s, c, a) in conn) shade.draw(s, m, view, proj, c, if (c === Pal.brass) Pal.brassGlow else Shade.NONE, if (preview) a * 0.55f else a)
    }

    /**
     * The ten marbles at time t. eye = the camera's position (no eyes any more: founder, Nov 16, they made the marbles look the same;
     * phone comes close they look straight at you (founder's "follow the eyes", turned around).
     */
    fun drawMarbles(race: Race, t: Float, view: FloatArray, proj: FloatArray, eye: FloatArray, picked: Int = -1) {
        blend(true)
        val s = race.frame(t); val ln = race.laneAt(t)
        val r = race.route
        for (i in 0 until Race.N) {
            val idx = minOf(r.index(s[i]) + 1, r.seg.size - 1)
            val sg = r.seg[idx]
            if (sg == Route.Seg.TRANSIT) continue   // inside the walls, between the hatches
            val mb = race.marbles[i]
            val rad = mb.radius()
            val p = r.at(s[i], ln[i])
            val y = p[1] + rad - 0.03f + 0.012f
            val col = Pal.marbles[i]
            val glow = if (i == picked) floatArrayOf(0.35f, 0.3f, 0.05f) else floatArrayOf(col[0] * 0.15f, col[1] * 0.15f, col[2] * 0.15f)
            val asMug = sg == Route.Seg.PIECE && r.pieces[r.owner[idx]].piece.mugs()
            // rolling: a little spin around the travel direction looks alive; Wonkies wobble
            val wobble = if (mb.cls == Marble.Cls.WONKY) sin(t * 9f + i) * 14f else 0f
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], y, p[2])
            if (asMug) {
                Matrix.scaleM(m, 0, rad, rad, rad)
                for ((sol, c) in mug) shade.draw(sol, m, view, proj, c, Shade.NONE)
                continue
            }
            // rolling for real: turn about the sideways axis by the distance travelled
            val q = r.at(s[i] + 0.01f, ln[i]); val dx = q[0] - p[0]; val dz = q[2] - p[2]
            val roll = Math.toDegrees((s[i] / rad).toDouble()).toFloat()
            if (dx * dx + dz * dz > 1e-8f) Matrix.rotateM(m, 0, roll, dz, 0f, -dx)
            Matrix.rotateM(m, 0, wobble, 1f, 0f, 0f)
            Matrix.scaleM(m, 0, rad, rad, rad)
            when (mb.cls) {
                // Light: clear glass tinted like the pub's stained glass, little air bubbles inside
                Marble.Cls.LIGHT -> { shade.draw(bubbles, m, view, proj, Pal.white, floatArrayOf(0.2f, 0.2f, 0.2f), 0.7f); shade.draw(ball, m, view, proj, col, glow, 0.45f, spec = 1.2f) }
                // Heavy: a brass ball bearing with a painted beer-label band in its colour
                Marble.Cls.HEAVY -> { shade.draw(ball, m, view, proj, Pal.brass, Pal.brassGlow, spec = 1.3f); shade.draw(band, m, view, proj, col, glow, spec = 0.3f); shade.draw(bandStripe, m, view, proj, Pal.foam, Shade.NONE, spec = 0.2f) }
                // Wonkies Funkies: a painted clay egg, matte, with polka dots
                Marble.Cls.WONKY -> { shade.draw(egg, m, view, proj, col, glow, spec = 0.08f); shade.draw(dots, m, view, proj, Pal.foam, Shade.NONE, spec = 0.05f) }
            }
            if (sg == Route.Seg.PARACHUTE) { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], y, p[2]); Matrix.scaleM(m, 0, rad, rad, rad); for ((sol, c) in chute) shade.draw(sol, m, view, proj, c, Shade.NONE, 0.9f) }
        }
    }



    /** One ghost marble for the Test roll. */
    fun drawTestMarble(r: Route, s: Float, view: FloatArray, proj: FloatArray, eye: FloatArray, t: Float) {
        blend(true)
        val idx = minOf(r.index(s) + 1, r.seg.size - 1)
        if (r.seg[idx] == Route.Seg.TRANSIT) return
        val p = r.at(s, 0f)
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], p[1] - 0.008f, p[2]); Matrix.scaleM(m, 0, 0.022f, 0.022f, 0.022f)
        shade.draw(ball, m, view, proj, Pal.ghost, Pal.ghost, 0.8f)
    }

    private fun blend(on: Boolean) {
        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        if (on) { GLES20.glEnable(GLES20.GL_BLEND); GLES20.glBlendFunc(GLES20.GL_ONE, GLES20.GL_ONE_MINUS_SRC_ALPHA) } else GLES20.glDisable(GLES20.GL_BLEND)
    }

    companion object {
        /** Painted crystal for the see-through floors (pub: amber stained glass). */
        val GLASS = floatArrayOf(0.95f, 0.75f, 0.45f)
    }
}
