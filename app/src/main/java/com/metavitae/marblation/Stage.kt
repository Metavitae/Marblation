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
    /** The theme being raced (founder): every theme has its own look, connectors and flying things. */
    var theme = com.metavitae.marblation.engine.Theme.PUB; private set
    /** The theme's colours for rails, floors, steps, falls, chutes, sparks and foam. */
    private class Look3(val rail: FloatArray, val railGlow: FloatArray, val floor: FloatArray, val floorEm: FloatArray, val step: FloatArray, val water: FloatArray, val chute: FloatArray, val spark: FloatArray, val foam: FloatArray, val barrel: FloatArray)
    private var L = pubLook()
    private fun pubLook() = Look3(Pal.brass, Pal.brassGlow, GLASS, floatArrayOf(0.1f, 0.05f, 0.02f), Pal.darkWood, Pal.beer, Pal.pink, Pal.beer, Pal.foam, Pal.wood)
    private fun neonLook() = Look3(CHROME, floatArrayOf(0f, 0.16f, 0.22f), NEON_GLASS, floatArrayOf(0.22f, 0.04f, 0.28f), INK, NEON_CYAN, NEON_PINK, NEON_PINK, NEON_CYAN, INK)
    /** Glowing colours (neon tubes) and how strongly they glow. */
    private val glowOf = HashMap<FloatArray, FloatArray>()
    fun setTheme(t: com.metavitae.marblation.engine.Theme) {
        theme = t
        L = if (t == com.metavitae.marblation.engine.Theme.NEON) neonLook() else pubLook()
        for (p in Piece.values()) pieceMesh[p] = buildPiece(p)
        builtFor = null
    }
    private val pieceMesh = HashMap<Piece, List<Pair<Solid, FloatArray>>>()
    private lateinit var ball: Solid; private lateinit var egg: Solid
    private lateinit var bubbles: Solid; private lateinit var band: Solid; private lateinit var bandStripe: Solid; private lateinit var dots: Solid
    private lateinit var mug: List<Pair<Solid, FloatArray>>
    private lateinit var chute: List<Pair<Solid, FloatArray>>
    private lateinit var rod: Solid
    private lateinit var cube: Solid; private lateinit var glowStick: Solid
    private lateinit var cassette: List<Pair<Solid, FloatArray>>; private lateinit var floppy: List<Pair<Solid, FloatArray>>
    private lateinit var gateBar: Solid; private lateinit var startLine: Solid; private lateinit var startDark: Solid
    private lateinit var cork: Solid; private lateinit var dart: List<Pair<Solid, FloatArray>>
    /** The floating things around a route (founder: flying, floating things in each theme, random movements). */
    private class Floater(val kind: Int, val x: Float, val y: Float, val z: Float, val size: Float, val seed: Float) {
        // where it is now and how it drifts: a random wander, gently held near its home (founder: random movements)
        var px = x; var py = y; var pz = z; var vx = 0f; var vy = 0f; var vz = 0f
        var rx = 0f; var ry = 1f; var rz = 0f; var spin = 0f; var spinV = 20f
        // where it is drifting to: a home near some piece or connector, changed at random (founder, Nov 16)
        var hx = x; var hy = y; var hz = z; var nextMove = 0f; var ceiling = false
    }
    private var homes: List<FloatArray> = emptyList()
    /** The whole place the floaters may roam: x0, x1, z0, z1, lowest, highest. */
    private var placeBox = floatArrayOf(0f, 0f, 0f, 0f, 0f, 0f)
    /** The room's ceiling height, if known (Google AR's downward-facing plane, else a guess); the top layer drifts there. */
    var ceilingY = Float.NaN
    private val wander = java.util.Random()
    private var lastFloat = -1f
    private var floaters: List<Floater> = emptyList()
    /** Each connector's stretch of the path (kind, first point, last point), for its own show. */
    private var spans: List<Triple<Route.Seg, Int, Int>> = emptyList()
    private lateinit var flag: Solid; private lateinit var wing: Solid; private lateinit var arrow: Solid
    private val bunting = arrayOf(Pal.glassRed, Pal.foam, floatArrayOf(0.2f, 0.45f, 0.9f), Pal.beer, Pal.glassGreen)
    // the current route's connector meshes, by kind
    private var conn: List<Triple<Solid, FloatArray, Float>> = emptyList()
    private var builtFor: Route? = null
    private val m = FloatArray(16); private val tmp = FloatArray(16)

    fun init(withCamera: Boolean = false) {
        shade.init(withCamera)

        shade.metals = setOf(Pal.brass, CHROME); shade.glasses = setOf(GLASS, Pal.water, NEON_GLASS); shade.woods = setOf(Pal.wood, Pal.darkWood)
        for (c in listOf(NEON_PINK, NEON_CYAN, NEON_ORANGE, NEON_GREEN)) glowOf[c] = floatArrayOf(c[0] * 0.9f, c[1] * 0.9f, c[2] * 0.9f)
        for (p in Piece.values()) pieceMesh[p] = buildPiece(p)
        ball = Builder().apply { ball(1f) }.build()
        // the marbles' look (founder's pick, Nov 16): the class sets the material, the theme sets the paint
        bubbles = Builder().apply { ball(0.16f, 0.3f, 0.2f, 0.1f); ball(0.11f, -0.25f, -0.15f, 0.3f); ball(0.08f, 0.05f, 0.35f, -0.3f); ball(0.06f, -0.1f, -0.4f, -0.2f) }.build()
        band = Builder().apply { torus(0.99f, 0.16f, 24, 6) }.build()
        bandStripe = Builder().apply { torus(1.0f, 0.06f, 24, 4, cy = 0.17f); torus(1.0f, 0.06f, 24, 4, cy = -0.17f) }.build()
        dots = Builder().apply { val g = (1f + sqrt(5f)) / 2f; for (k in 0 until 9) { val y = 1f - 2f * (k + 0.5f) / 9f; val rr = sqrt(1f - y * y); val a = 2f * PI.toFloat() * k / g; ball(0.17f, rr * cos(a) * 0.97f, y * 1.32f * 0.97f, rr * sin(a) * 0.97f, 0.6f) } }.build()
        egg = Builder().apply { ball(1f, sy = 1.32f) }.build()
        rod = Builder().apply { rod(floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 1f, 0f), 1f, 6) }.build()
        cube = Builder().apply { box(0f, 0f, 0f, 1.6f, 1.6f, 1.6f) }.build()
        cassette = listOf(Builder().apply { box(0f, 0f, 0f, 1.6f, 1f, 0.25f) }.build() to INK, Builder().apply { box(0f, 0.12f, 0.13f, 1.3f, 0.5f, 0.02f) }.build() to Pal.white,
            Builder().apply { tube(0.16f, 0.16f, -0.14f, 0.14f, 10, cx = -0.38f); tube(0.16f, 0.16f, -0.14f, 0.14f, 10, cx = 0.38f) }.build() to NEON_PINK)
        floppy = listOf(Builder().apply { box(0f, 0f, 0f, 1.4f, 0.06f, 1.4f) }.build() to floatArrayOf(0.15f, 0.35f, 0.85f), Builder().apply { box(0f, 0.04f, -0.45f, 0.7f, 0.02f, 0.4f) }.build() to CHROME)
        glowStick = Builder().apply { tube(0.12f, 0.12f, -1.1f, 1.1f, 10) }.build()
        // the pub's start line: a chequered line at the barrel's mouth and a brass gate that lifts when the race starts
        val sh = Route.START_W / 2
        gateBar = Builder().apply { rod(floatArrayOf(-sh - 0.02f, 0f, 0f), floatArrayOf(sh + 0.02f, 0f, 0f), 0.009f, 8); ball(0.016f, -sh - 0.02f, 0f, 0f); ball(0.016f, sh + 0.02f, 0f, 0f) }.build()
        startLine = Builder().apply { for (k in -11..11) if (k % 2 == 0) box(k * 0.0236f, 0f, 0f, 0.0236f, 0.004f, 0.03f) }.build()
        startDark = Builder().apply { for (k in -11..11) if (k % 2 != 0) box(k * 0.0236f, 0f, 0f, 0.0236f, 0.004f, 0.03f); for (x in floatArrayOf(-sh - 0.02f, sh + 0.02f)) rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.16f, 0f), 0.007f, 6) }.build()
        cork = Builder().apply { tube(0.8f, 1f, -1f, 1f, 10) }.build()
        // an arrow along +z (entrances green, exits pink): a cone head on a short shaft
        arrow = Builder().apply { rod(floatArrayOf(0f, 0f, -1f), floatArrayOf(0f, 0f, 0.1f), 0.18f, 8); val n = 12
            for (i in 0 until n) { val a = 2 * PI.toFloat() * i / n; val b2 = 2 * PI.toFloat() * (i + 1) / n
                tri(floatArrayOf(0.45f * cos(a), 0.45f * sin(a), 0.1f), floatArrayOf(0f, 0f, 1f), floatArrayOf(0.45f * cos(b2), 0.45f * sin(b2), 0.1f))
                tri(floatArrayOf(0.45f * cos(b2), 0.45f * sin(b2), 0.1f), floatArrayOf(0f, 0f, 0.1f), floatArrayOf(0.45f * cos(a), 0.45f * sin(a), 0.1f)) } }.build()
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
    private fun buildPiece(p: Piece): List<Pair<Solid, FloatArray>> = if (theme == com.metavitae.marblation.engine.Theme.NEON) buildNeon(p) else buildPub(p)

    /**
     * The neon era (catalogue + crazy round): chrome that mirrors the room, magenta and cyan glass, glowing tubes.
     * Player 1 start grid, Lava Lamp Lift, Coin Slot to the Player 2 screen, Bass Drop speaker, Liquid Light Falls,
     * Disco Ball orbit, Instant Photo (the marbles turn into pixels), High Score gate.
     */
    private fun buildNeon(p: Piece): List<Pair<Solid, FloatArray>> {
        val chrome = Builder(); val ink = Builder(); val glass = Builder(); val pink = Builder(); val cyan = Builder(); val orange = Builder(); val white = Builder()
        val path = p.path(); val n = path.size
        val px = FloatArray(n) { path[it][0] }; val py = FloatArray(n) { path[it][1] }; val pz = FloatArray(n) { path[it][2] }
        val cw = (if (p == Piece.START) Route.START_W else Route.WIDTH) / 2
        if (p != Piece.PORTAL_IN && p != Piece.PORTAL_OUT) chrome.rails(px, py, pz, 0, n - 1, cw, 0.006f, -0.005f)
        glass.ribbon(px, py, pz, 0, n - 1, cw, -0.03f)
        // a glowing tube under every channel's edges
        cyan.rails(px, py, pz, 0, n - 1, cw + 0.01f, 0.003f, -0.035f)
        when (p) {
            Piece.START -> { ink.box(0f, 0.04f, 0.04f, Route.START_W + 0.06f, 0.02f, 0.36f); for (k in 0..10) { val x = -cw + Route.START_W * k / 10f; pink.rod(floatArrayOf(x, 0.052f, -0.13f), floatArrayOf(x, 0.052f, 0.2f), 0.003f, 4) }; cyan.box(0f, 0.052f, 0.215f, Route.START_W + 0.06f, 0.004f, 0.01f) }
            Piece.MOTOR -> {
                // a giant lava lamp: chrome base and cap, tinted glass, glowing wax blobs inside
                chrome.tube(0.11f, 0.17f, 0f, 0.08f, 20); chrome.tube(0.17f, 0.09f, 0.62f, 0.72f, 20)
                glass.tube(0.17f, 0.17f, 0.08f, 0.62f, 24, caps = false)
                for ((k, h) in floatArrayOf(0.18f, 0.33f, 0.47f, 0.55f).withIndex()) orange.ball(0.035f + 0.012f * (k % 2), cx = 0.05f * cos(k * 2.1f), cy = h, cz = 0.05f * sin(k * 2.1f), sy = 1.4f)
                chrome.tube(0.015f, 0.015f, 0f, 0.62f, 8)
            }
            Piece.PORTAL_IN -> { chrome.box(0f, 0.09f, 0.05f, 0.26f, 0.18f, 0.1f); ink.box(0f, 0.13f, 0.101f, 0.03f, 0.08f, 0.004f); orange.box(0f, 0.05f, 0.102f, 0.2f, 0.025f, 0.004f) }
            Piece.PORTAL_OUT -> { ink.box(0f, 0.26f, -0.07f, 0.3f, 0.24f, 0.12f); cyan.box(0f, 0.27f, -0.008f, 0.24f, 0.17f, 0.004f); chrome.box(0f, 0.12f, -0.07f, 0.12f, 0.04f, 0.1f); glass.ribbon(px, py, pz, 0, n - 1, cw, -0.01f) }
            Piece.LAUNCHER -> {
                // Bass Drop: a big black speaker box with a chrome cone and a glowing edge
                ink.box(0f, 0.18f, -0.08f, 0.3f, 0.34f, 0.12f)
                chrome.tube(0.11f, 0.04f, 0f, 0.05f, 22, cz = 0f, caps = false)
                ink.ball(0.04f, cy = 0.2f, cz = -0.01f, sy = 0.5f)
                pink.box(0f, 0.355f, -0.02f, 0.3f, 0.01f, 0.01f); pink.box(0f, 0.005f, -0.02f, 0.3f, 0.01f, 0.01f)
            }
            Piece.WATERFALL -> { chrome.rod(floatArrayOf(0f, 0f, -0.2f), floatArrayOf(0f, 0.45f, -0.2f), 0.012f); cyan.rod(floatArrayOf(-0.12f, 0.46f, -0.2f), floatArrayOf(0.12f, 0.46f, -0.2f), 0.012f); pink.rod(floatArrayOf(-0.12f, 0.5f, -0.2f), floatArrayOf(0.12f, 0.5f, -0.2f), 0.008f); glass.tube(0.13f, 0.13f, 0f, 0.035f, 18, cz = 0.1f) }
            Piece.ORBIT -> {
                // the disco ball over an inclined spiral
                chrome.tube(0.02f, 0.02f, 0f, 0.55f, 8); chrome.ball(0.09f, cy = 0.6f)
                ink.tube(0.09f, 0.09f, 0f, 0.025f, 14)
                var kk = 0; while (kk < n) { val q = path[kk]; (if (kk % 12 == 0) pink else cyan).ball(0.01f, cx = q[0] * 1.45f, cy = q[1] + 0.01f, cz = q[2] * 1.45f); kk += 6 }
            }
            Piece.MAGIC -> {
                // Instant Photo: a big instant camera; its flash turns the marbles into pixels
                white.box(0f, 0.36f, -0.05f, 0.3f, 0.18f, 0.14f); ink.tube(0.05f, 0.05f, 0f, 0.02f, 18, cz = 0f)
                for (sgn in floatArrayOf(-1f, 1f)) chrome.rod(floatArrayOf(sgn * 0.16f, 0f, 0f), floatArrayOf(sgn * 0.16f, 0.3f, 0f), 0.008f)
                cyan.box(0.1f, 0.42f, 0.025f, 0.05f, 0.03f, 0.004f); pink.box(-0.08f, 0.36f, 0.025f, 0.08f, 0.01f, 0.004f)
            }
            Piece.FINISH -> {
                for (x in floatArrayOf(-0.13f, 0.13f)) chrome.rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.42f, 0f), 0.01f, 8)
                pink.box(0f, 0.42f, 0f, 0.3f, 0.05f, 0.03f); cyan.box(0f, 0.36f, 0f, 0.26f, 0.012f, 0.02f)
                ink.box(0f, 0.01f, 0.02f, 0.3f, 0.02f, 0.56f)
            }
        }
        val out = ArrayList<Pair<Solid, FloatArray>>()
        if (!ink.empty) out += ink.build() to INK
        if (!chrome.empty) out += chrome.build() to CHROME
        if (!white.empty) out += white.build() to Pal.white
        if (!pink.empty) out += pink.build() to NEON_PINK
        if (!cyan.empty) out += cyan.build() to NEON_CYAN
        if (!orange.empty) out += orange.build() to NEON_ORANGE
        if (!glass.empty) out += glass.build() to NEON_GLASS
        return out
    }

    private fun buildPub(p: Piece): List<Pair<Solid, FloatArray>> {
        val brass = Builder(); val wood = Builder(); val dark = Builder(); val glass = Builder(); val special = Builder()
        var specialC = Pal.beer
        val path = p.path()
        // the marbles' own channel through the piece: brass rails at the designed width
        val n = path.size
        val px = FloatArray(n) { path[it][0] }; val py = FloatArray(n) { path[it][1] }; val pz = FloatArray(n) { path[it][2] }
        val cw = (if (p == Piece.START) Route.START_W else Route.WIDTH) / 2
        if (p != Piece.PORTAL_IN && p != Piece.PORTAL_OUT) brass.rails(px, py, pz, 0, n - 1, cw, 0.006f, -0.005f)
        glass.ribbon(px, py, pz, 0, n - 1, cw, -0.03f)
        when (p) {
            Piece.START -> {
                // the start line (founder, Nov 16): a wide sloping platform with ten lanes, everyone side by side
                val hw = Route.START_W / 2
                dark.box(0f, 0.04f, 0.04f, Route.START_W + 0.06f, 0.02f, 0.36f)
                for (k in 0..10) { val x = -hw + Route.START_W * k / 10f; brass.rod(floatArrayOf(x, 0.11f, -0.13f), floatArrayOf(x, 0.095f, -0.02f), 0.004f, 5) }
                for (x in floatArrayOf(-hw - 0.03f, hw + 0.03f)) brass.rod(floatArrayOf(x, 0.03f, 0.2f), floatArrayOf(x, 0.03f, -0.14f), 0.008f, 6)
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
                // the Lazy Susan, inclined: a tilted spiral round a turned wooden post, brass knobs along its rim
                wood.tube(0.03f, 0.025f, 0f, 0.36f, 10)
                brass.ball(0.03f, cy = 0.37f)
                dark.tube(0.09f, 0.09f, 0f, 0.025f, 14)
                var kk = 0; while (kk < n) { val q = path[kk]; brass.ball(0.012f, cx = q[0] * 1.45f, cy = q[1] + 0.01f, cz = q[2] * 1.45f); kk += 6 }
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
        val rails = Builder(); val floor = Builder(); val steps = Builder(); val water = Builder(); val sparks = Builder(); val chutes = Builder()
        val barrels = Builder(); val barrelBands = Builder(); val froth = Builder()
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
                Route.Seg.BUBBLE -> {
                    // the bubble barrel (founder): a beer barrel at the foot of the climb; the marbles fall in and float
                    // up out of it inside bubbles
                    val bx = r.px[k]; val by = r.py[k]; val bz = r.pz[k]; val rr = 0.13f * r.size
                    barrels.tube(rr * 0.85f, rr, by - rr * 2.2f, by - rr * 1.1f, 16, cx = bx, cz = bz); barrels.tube(rr, rr * 0.85f, by - rr * 1.1f, by, 16, cx = bx, cz = bz)
                    for (yy in floatArrayOf(by - rr * 1.9f, by - rr * 1.1f, by - rr * 0.3f)) barrelBands.tube(rr * 1.03f, rr * 1.03f, yy, yy + rr * 0.12f, 16, cx = bx, cz = bz, caps = false)
                    froth.ball(rr * 0.9f, bx, by + rr * 0.05f, bz, 0.35f)
                }
                Route.Seg.FLIGHT -> { var j = k; while (j <= e) { sparks.ball(0.005f, r.px[j], r.py[j], r.pz[j]); j += 3 } }
                else -> {}
            }
            k = e
        }
        spans = spanList
        // floaters round every piece and every connector (founder): homes at the pieces and along the connectors
        val homes = ArrayList<FloatArray>()
        for (p in r.pieces) homes += floatArrayOf(p.x, p.y, p.z)
        for ((_, a, b) in spanList) { val len = r.ps[b] - r.ps[a]; var d = 0.8f; while (d < len) { homes += r.at(r.ps[a] + d, 0f); d += 1.2f } }
        val rnd = java.util.Random((r.length * 1000).toLong() + r.pieces.size)
        floaters = homes.flatMap { h -> (0 until 2).map { Floater(rnd.nextInt(5), h[0] + (rnd.nextFloat() - 0.5f) * 1.4f * r.size, h[1] + (0.3f + rnd.nextFloat() * 0.8f) * r.size, h[2] + (rnd.nextFloat() - 0.5f) * 1.4f * r.size, (0.7f + rnd.nextFloat() * 0.9f) * r.size, rnd.nextFloat() * 100f) } }.take(90)
        this.homes = homes
        // the ceiling layer (founder: "fill the ceiling with movement"): spread over the whole track's area, high up
        var x0 = 1e9f; var x1 = -1e9f; var z0 = 1e9f; var z1 = -1e9f; var y1 = -1e9f
        for (i in r.px.indices) { x0 = minOf(x0, r.px[i]); x1 = maxOf(x1, r.px[i]); z0 = minOf(z0, r.pz[i]); z1 = maxOf(z1, r.pz[i]); y1 = maxOf(y1, r.py[i]) }
        val cy = if (ceilingY.isNaN()) y1 + 1.2f else ceilingY - 0.3f
        var yLow = 1e9f; for (v in r.py) yLow = minOf(yLow, v)
        placeBox = floatArrayOf(x0 - 1.5f, x1 + 1.5f, z0 - 1.5f, z1 + 1.5f, yLow + 0.1f, cy)
        val area = (x1 - x0 + 2f) * (z1 - z0 + 2f)
        val top = (0 until (area * 1.2f).toInt().coerceIn(16, 60)).map { Floater(rnd.nextInt(5), x0 - 1f + rnd.nextFloat() * (x1 - x0 + 2f), cy - rnd.nextFloat() * 0.35f, z0 - 1f + rnd.nextFloat() * (z1 - z0 + 2f), (1.0f + rnd.nextFloat() * 1.2f) * r.size, rnd.nextFloat() * 100f).also { it.ceiling = true } }
        floaters = floaters + top
        lastFloat = -1f
        conn = listOfNotNull(
            if (!floor.empty) Triple(floor.build(), L.floor, 0.32f) else null,
            if (!steps.empty) Triple(steps.build(), L.step, 1f) else null,
            if (!rails.empty) Triple(rails.build(), L.rail, 1f) else null,
            if (!water.empty) Triple(water.build(), L.water, 0.55f) else null,
            if (!chutes.empty) Triple(chutes.build(), L.chute, 0.8f) else null,
            if (!sparks.empty) Triple(sparks.build(), L.spark, 1f) else null,
            if (!barrels.empty) Triple(barrels.build(), L.barrel, 1f) else null,
            if (!barrelBands.empty) Triple(barrelBands.build(), L.rail, 1f) else null,
            if (!froth.empty) Triple(froth.build(), L.foam, 0.9f) else null)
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
                c === GLASS || c === NEON_GLASS -> shade.draw(s, mm, view, proj, c, if (c === NEON_GLASS) L.floorEm else floatArrayOf(0.1f, 0.05f, 0.02f), 0.35f * alpha)
                else -> shade.draw(s, mm, view, proj, c, glowOf[c] ?: if (c === Pal.brass) Pal.brassGlow else Shade.NONE, alpha)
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
        val fdt = if (lastFloat < 0f) 0f else (t - lastFloat).coerceIn(0f, 0.1f); lastFloat = t
        for (f in floaters) {
            val k = f.seed
            // now and then it picks somewhere new to drift to: another piece or connector (or, up top, another patch of ceiling)
            if (t > f.nextMove) {
                f.nextMove = t + 4f + wander.nextFloat() * 9f
                if (f.ceiling) { f.hx = f.x + (wander.nextFloat() - 0.5f) * 3f; f.hz = f.z + (wander.nextFloat() - 0.5f) * 3f; f.hy = f.y }
                // founder: "across the place, not following the extensions only": half the time it crosses the open room
                // to any spot in the place, the other half to some piece or connector, wherever it is
                else if (wander.nextBoolean() && placeBox[1] > placeBox[0]) { f.hx = placeBox[0] + wander.nextFloat() * (placeBox[1] - placeBox[0]); f.hz = placeBox[2] + wander.nextFloat() * (placeBox[3] - placeBox[2]); f.hy = placeBox[4] + wander.nextFloat() * (placeBox[5] - placeBox[4]) }
                else if (homes.isNotEmpty()) { val h = homes[wander.nextInt(homes.size)]; f.hx = h[0] + (wander.nextFloat() - 0.5f) * 0.8f; f.hy = h[1] + 0.3f + wander.nextFloat() * 0.6f; f.hz = h[2] + (wander.nextFloat() - 0.5f) * 0.8f }
            }
            // a random wander: a little random push each frame, a soft pull toward where it's going, some drag; random turns
            val pull = if (f.ceiling) 0.05f else 0.12f
            f.vx += ((wander.nextFloat() - 0.5f) * 0.9f + (f.hx - f.px) * pull) * fdt; f.vy += ((wander.nextFloat() - 0.5f) * 0.6f + (f.hy - f.py) * 0.3f) * fdt; f.vz += ((wander.nextFloat() - 0.5f) * 0.9f + (f.hz - f.pz) * pull) * fdt
            val sp2 = f.vx * f.vx + f.vz * f.vz; if (sp2 > 0.09f) { val k2 = 0.3f / kotlin.math.sqrt(sp2); f.vx *= k2; f.vz *= k2 }
            val drag = 1f - 0.5f * fdt; f.vx *= drag; f.vy *= drag; f.vz *= drag
            f.px += f.vx * fdt; f.py += f.vy * fdt; f.pz += f.vz * fdt
            f.spinV += (wander.nextFloat() - 0.5f) * 120f * fdt; f.spinV = f.spinV.coerceIn(-60f, 60f); f.spin += f.spinV * fdt
            if (wander.nextFloat() < fdt * 0.3f) { f.rx = wander.nextFloat() - 0.5f; f.ry = wander.nextFloat(); f.rz = wander.nextFloat() - 0.5f }
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, f.px, f.py, f.pz)
            Matrix.rotateM(m, 0, f.spin, f.rx, f.ry + 0.2f, f.rz)
            val sz = 0.06f * f.size
            Matrix.scaleM(m, 0, sz, sz, sz)
            if (theme == com.metavitae.marblation.engine.Theme.NEON) { when (f.kind) {
                0 -> shade.draw(ball, m, view, proj, NEON_CYAN, glowOf[NEON_CYAN]!!, 0.6f, spec = 1.2f)
                1 -> for ((sol, c) in cassette) shade.draw(sol, m, view, proj, c, glowOf[c] ?: Shade.NONE)
                2 -> for ((sol, c) in floppy) shade.draw(sol, m, view, proj, c, Shade.NONE)
                3 -> { val gc = if (k.toInt() % 2 == 0) NEON_GREEN else NEON_PINK; shade.draw(glowStick, m, view, proj, gc, glowOf[gc]!!) }
                else -> { for ((sol, c) in cassette) shade.draw(sol, m, view, proj, c, glowOf[c] ?: Shade.NONE); val flap = 35f * sin((t + k) * 14f); for (sgn in intArrayOf(-1, 1)) { System.arraycopy(m, 0, wm, 0, 16); Matrix.translateM(wm, 0, 0f, 0.4f, 0f); if (sgn < 0) Matrix.scaleM(wm, 0, -1f, 1f, 1f); Matrix.rotateM(wm, 0, flap, 0f, 0f, 1f); shade.draw(wing, wm, view, proj, NEON_CYAN, glowOf[NEON_CYAN]!!, 0.85f) } }
            }; continue }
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
     * Every connector puts on its own show (founder: "more spectacle for each connector"), and it WAKES UP each time a
     * marble passes through it, even the last one (founder, Nov 16); with nobody on it, it rests. Rails: pub bunting
     * that leaps and shines; escalators: steps that run and bubbles that rise; waterfalls: splashing foam; parachute
     * falls: drifting confetti; flights: twinkling sparks and winged beer mugs.
     */
    // per connector: is a bunch's show on, when its last marble left, how far the show has run
    private var occAt = FloatArray(0); private var endAt = FloatArray(0); private var showing = BooleanArray(0); private var phase = FloatArray(0); private var lastShow = -1f
    /** Same bunch if the next marble arrives within this long after the previous one left (founder: 1 second). */
    private val BUNCH_GAP = 1.0f
    fun drawSpectacle(view: FloatArray, proj: FloatArray, t: Float, race: Race? = null, raceT: Float = 0f) {
        val r = builtFor ?: return
        if (occAt.size != spans.size) { occAt = FloatArray(spans.size) { -99f }; endAt = FloatArray(spans.size) { -99f }; showing = BooleanArray(spans.size); phase = FloatArray(spans.size) }
        val dt = if (lastShow < 0f) 0f else (t - lastShow).coerceIn(0f, 0.1f); lastShow = t
        // who is on which connector right now
        val s = race?.takeIf { it.route === r }?.frame(raceT)
        val inside = BooleanArray(spans.size)
        if (s != null) for (v in s) { val idx = r.index(v); for ((n, sp) in spans.withIndex()) if (idx >= sp.second && idx < sp.third) inside[n] = true }
        // bunch by bunch (founder, Nov 16): the first marble of a bunch starts the show from the beginning; the rest of
        // the bunch keeps it going without restarting; it ends when the bunch's last marble has left and nobody new
        // came within a second; the next bunch gets a fresh show
        for (n in spans.indices) {
            if (inside[n]) { if (!showing[n]) { showing[n] = true; phase[n] = 0f }; occAt[n] = t }
            else if (showing[n] && t - occAt[n] > BUNCH_GAP) { showing[n] = false; endAt[n] = t }
        }
        blend(true)
        for ((n, span) in spans.withIndex()) {
            val (sg, a, b) = span
            val len = r.ps[b] - r.ps[a]; if (len < 0.05f) continue
            val on = if (showing[n]) 1f else (1f - (t - endAt[n]) / 0.4f).coerceIn(0f, 1f)
            if (showing[n]) phase[n] += dt
            val ph = phase[n]
            fun at(f: Float): FloatArray { val q = r.ps[a] + len * (((f % 1f) + 1f) % 1f); return r.at(q, 0f) }
            val sz = r.size
            when (sg) {
                Route.Seg.RAIL -> if (theme == com.metavitae.marblation.engine.Theme.NEON) {
                    // light trails: glowing bars over the rail that race along with the bunch and pulse with it
                    val cnt = (len / (0.1f * sz)).toInt().coerceIn(2, 80)
                    for (k in 0 until cnt) {
                        val f0 = k / cnt.toFloat(); val p = at(f0); val wave = 0.5f + 0.5f * sin(ph * 10f - f0 * 18f)
                        val g = (0.12f + 0.88f * on * wave); val c = if (k % 3 == 0) NEON_PINK else NEON_CYAN
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], p[1] + 0.2f * sz, p[2]); Matrix.scaleM(m, 0, 0.012f * sz, 0.004f * sz + 0.01f * sz * g, 0.012f * sz)
                        shade.draw(cube, m, view, proj, c, floatArrayOf(c[0] * g, c[1] * g, c[2] * g), 0.4f + 0.6f * g)
                    }
                } else {
                    val cnt = (len / (0.14f * sz)).toInt().coerceIn(2, 60)
                    for (k in 0 until cnt) {
                        val p = at(k / cnt.toFloat()); val ix = r.index(r.ps[a] + len * k / cnt); val sd = Builder.side(r.px, r.pz, ix); val hw = r.wd[ix] / 2
                        for (side in intArrayOf(-1, 1)) {
                            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + side * sd[0] * hw, p[1] + 0.22f * sz + 0.05f * sz * on * kotlin.math.abs(sin(ph * 9f + k)), p[2] + side * sd[1] * hw)
                            Matrix.rotateM(m, 0, (4f + 34f * on) * sin(t * 2.2f + ph * 6f + k * 0.7f + side), 1f, 0f, 0f)
                            Matrix.scaleM(m, 0, 0.025f * sz, 0.025f * sz, 0.025f * sz)
                            val c = bunting[(k + if (side > 0) 2 else 0) % bunting.size]
                            shade.draw(flag, m, view, proj, c, floatArrayOf(c[0] * 0.5f * on, c[1] * 0.5f * on, c[2] * 0.5f * on), spec = 0.1f + on)
                        }
                    }
                }
                Route.Seg.BUBBLE -> if (on > 0.02f) {
                    for (k in 0 until 26) {
                        val p = at(((ph * 0.25f + k / 26f) % 1f))
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + 0.09f * sz * sin(k * 2.7f + t), p[1], p[2] + 0.09f * sz * cos(k * 1.9f + t)); val bz = (0.01f + 0.012f * ((k * 7) % 5) / 5f) * sz; Matrix.scaleM(m, 0, bz, bz, bz)
                        shade.draw(ball, m, view, proj, Pal.foam, floatArrayOf(0.15f, 0.15f, 0.2f), 0.5f * on, spec = 1.3f)
                    }
                }
                Route.Seg.LIFT -> {
                    val cnt = (len / (0.09f * sz)).toInt().coerceIn(3, 50)
                    for (k in 0 until cnt) {
                        val p = at(k / cnt.toFloat() + ph * 0.35f)
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], p[1] - 0.03f * sz, p[2]); Matrix.scaleM(m, 0, 0.06f * sz, 0.008f * sz, 0.06f * sz)
                        shade.draw(ball, m, view, proj, Pal.brass, floatArrayOf(Pal.brassGlow[0] + 0.3f * on, Pal.brassGlow[1] + 0.2f * on, Pal.brassGlow[2]), spec = 1f)
                        if (on > 0.02f && k % 2 == 0) { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + 0.1f * sz * sin(k * 1.7f), p[1] + ((ph * 0.8f + k * 0.13f) % 0.5f) * sz, p[2] + 0.1f * sz * cos(k * 1.3f)); val bz = 0.014f * sz; Matrix.scaleM(m, 0, bz, bz, bz); shade.draw(ball, m, view, proj, Pal.foam, floatArrayOf(0.2f, 0.2f, 0.2f), 0.6f * on, spec = 1.2f) }
                    }
                }
                Route.Seg.FALLS -> if (on > 0.02f) {
                    for (k in 0 until 28) {
                        val p = at(k / 28f + ph * 1.4f)
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + 0.06f * sz * sin(k * 2.3f), p[1] + 0.02f, p[2] + 0.06f * sz * cos(k * 1.9f)); val dz = 0.012f * sz; Matrix.scaleM(m, 0, dz, dz, dz)
                        shade.draw(ball, m, view, proj, Pal.foam, floatArrayOf(0.25f, 0.2f, 0.1f), 0.85f * on, spec = 1f)
                    }
                    val end = r.at(r.ps[b], 0f)
                    for (k in 0 until 12) { val a2 = k * 0.52f; val up = ((ph * 2.2f + k * 0.37f) % 1f)
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, end[0] + 0.16f * sz * up * cos(a2), end[1] + 0.2f * sz * up * (1 - up) * 4f, end[2] + 0.16f * sz * up * sin(a2)); val dz = 0.011f * sz; Matrix.scaleM(m, 0, dz, dz, dz)
                        shade.draw(ball, m, view, proj, Pal.foam, Shade.NONE, 0.85f * on) }
                }
                Route.Seg.PARACHUTE -> if (on > 0.02f) {
                    for (k in 0 until 22) {
                        val p = at(k / 22f)
                        val fall = (ph * 0.5f + k * 0.11f) % 1f
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + 0.25f * sz * sin(k * 2.1f + t * 0.7f), p[1] + (0.6f - fall * 0.9f) * sz, p[2] + 0.25f * sz * cos(k * 1.4f + t * 0.6f))
                        Matrix.rotateM(m, 0, t * 90f + k * 40f, 1f, 1f, 0f); val cz = 0.02f * sz; Matrix.scaleM(m, 0, cz, cz, cz)
                        shade.draw(flag, m, view, proj, if (k % 3 == 0) Pal.glassGreen else bunting[k % bunting.size], Shade.NONE, on, spec = 0.1f)
                    }
                }
                Route.Seg.FLIGHT -> {
                    for (k in 0 until 16) {
                        val p = at(k / 16f); val tw = (0.15f + 0.85f * on) * (0.5f + 0.5f * sin(t * 6f + k * 1.3f))
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], p[1] + 0.05f * sz, p[2]); val z = (0.005f + 0.012f * tw) * sz; Matrix.scaleM(m, 0, z, z, z)
                        shade.draw(ball, m, view, proj, Pal.beer, floatArrayOf(0.6f * tw, 0.45f * tw, 0.1f * tw), spec = 1.5f)
                    }
                    if (on > 0.05f) for (k in 0 until 2) {
                        val f = (ph * 0.5f + k * 0.5f) % 1f; val p = at(f); val q = at(f + 0.01f)
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], p[1] + 0.18f * sz, p[2])
                        Matrix.rotateM(m, 0, Math.toDegrees(kotlin.math.atan2((q[0] - p[0]).toDouble(), (q[2] - p[2]).toDouble())).toFloat(), 0f, 1f, 0f)
                        val mz = 0.035f * sz; Matrix.scaleM(m, 0, mz, mz, mz)
                        flyingMug(m, view, proj, t + k)
                    }
                }
                else -> {}
            }
        }
    }

    private fun pointAlong(at: FloatArray, dir: FloatArray, size: Float) {
        val l = sqrt(dir[0] * dir[0] + dir[1] * dir[1] + dir[2] * dir[2]).coerceAtLeast(1e-6f)
        val yaw = Math.toDegrees(kotlin.math.atan2(dir[0].toDouble(), dir[2].toDouble())).toFloat()
        val pitch = -Math.toDegrees(kotlin.math.asin((dir[1] / l).toDouble())).toFloat()
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, at[0], at[1], at[2]); Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f); Matrix.rotateM(m, 0, pitch, 1f, 0f, 0f); Matrix.scaleM(m, 0, size, size, size)
    }
    /**
     * While building (founder, Nov 16): every piece shows clearly where the marbles come IN (a green arrow pointing in)
     * and where they go OUT (a pink arrow pointing out), so each connector's two ends are plain to see.
     */
    fun drawPorts(p: Route.Placed, view: FloatArray, proj: FloatArray) {
        blend(true)
        // a two-way piece shows its arrows the way the marbles will run it (founder: one end in, the other out)
        val path = p.path(); if (path.size < 2) return
        val sz = 0.06f * p.size()
        val i0 = p.world(path[0]); val i1 = p.world(path[1]); val din = floatArrayOf(i1[0] - i0[0], i1[1] - i0[1], i1[2] - i0[2])
        val o0 = p.world(path[path.size - 2]); val o1 = p.world(path[path.size - 1]); val dout = floatArrayOf(o1[0] - o0[0], o1[1] - o0[1], o1[2] - o0[2])
        if (p.piece != Piece.START && p.piece != Piece.PORTAL_OUT) {
            val l = sqrt(din[0] * din[0] + din[1] * din[1] + din[2] * din[2]).coerceAtLeast(1e-6f)
            pointAlong(floatArrayOf(i0[0] - din[0] / l * sz * 1.3f, i0[1] + 0.03f * p.size(), i0[2] - din[2] / l * sz * 1.3f), din, sz)
            shade.draw(arrow, m, view, proj, PORT_IN, floatArrayOf(0.1f, 0.5f, 0.2f), 0.95f)
        }
        if (p.piece != Piece.FINISH && p.piece != Piece.PORTAL_IN) {
            pointAlong(floatArrayOf(o1[0], o1[1] + 0.03f * p.size(), o1[2]), dout, sz)
            shade.draw(arrow, m, view, proj, Pal.pink, floatArrayOf(0.5f, 0.08f, 0.2f), 0.95f)
        }
    }
    /** A dotted line from the last piece's exit to the ghost's entrance: how they will connect. */
    fun drawLink(from: Route.Placed, to: Route.Placed, view: FloatArray, proj: FloatArray) {
        blend(true)
        val fp = from.path(); val tp = to.path(); if (fp.size < 2 || tp.size < 2) return
        val e = from.world(fp.last()); val s0 = to.world(tp.first())
        val d = sqrt((s0[0] - e[0]).let { it * it } + (s0[1] - e[1]).let { it * it } + (s0[2] - e[2]).let { it * it })
        val n = (d / 0.08f).toInt().coerceIn(4, 80)
        for (k in 1 until n) {
            val t = k / n.toFloat(); val lift = 4f * t * (1 - t) * minOf(0.25f, d * 0.1f)
            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, e[0] + (s0[0] - e[0]) * t, e[1] + (s0[1] - e[1]) * t + lift, e[2] + (s0[2] - e[2]) * t); Matrix.scaleM(m, 0, 0.008f, 0.008f, 0.008f)
            shade.draw(ball, m, view, proj, Pal.white, floatArrayOf(0.3f, 0.3f, 0.3f), 0.7f)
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
        for ((s, c, a) in conn) shade.draw(s, m, view, proj, c, glowOf[c] ?: if (c === L.floor) L.floorEm else if (c === Pal.brass) Pal.brassGlow else Shade.NONE, if (preview) a * 0.55f else a)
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
                if (theme == com.metavitae.marblation.engine.Theme.NEON) { Matrix.rotateM(m, 0, t * 90f + i * 30f, 0.3f, 1f, 0.2f); shade.draw(cube, m, view, proj, col, floatArrayOf(col[0] * 0.6f, col[1] * 0.6f, col[2] * 0.6f), spec = 0.2f) }
                else for ((sol, c) in mug) shade.draw(sol, m, view, proj, c, Shade.NONE)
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
                Marble.Cls.LIGHT -> { shade.draw(bubbles, m, view, proj, Pal.white, floatArrayOf(0.2f, 0.2f, 0.2f), 0.7f); shade.draw(ball, m, view, proj, col, glow, 0.7f, spec = 1.4f, mat = Shade.GLASS) }
                // Heavy: a brass ball bearing with a painted beer-label band in its colour
                Marble.Cls.HEAVY -> { shade.draw(ball, m, view, proj, L.rail, Shade.NONE, spec = 1.3f, mat = Shade.METAL); shade.draw(band, m, view, proj, col, glow, spec = 0.3f); shade.draw(bandStripe, m, view, proj, Pal.foam, Shade.NONE, spec = 0.2f) }
                // Wonkies Funkies: a painted clay egg, matte, with polka dots
                Marble.Cls.WONKY -> { shade.draw(egg, m, view, proj, col, glow, spec = 0.08f); shade.draw(dots, m, view, proj, Pal.foam, Shade.NONE, spec = 0.05f) }
            }
            if (sg == Route.Seg.BUBBLE) { Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], y, p[2]); val bz = rad * 1.9f; Matrix.scaleM(m, 0, bz, bz, bz); shade.draw(ball, m, view, proj, Pal.foam, floatArrayOf(0.12f, 0.14f, 0.18f), 0.28f, spec = 1.4f) }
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
        // the neon era
        val CHROME = floatArrayOf(0.86f, 0.89f, 0.94f)
        val NEON_GLASS = floatArrayOf(0.85f, 0.35f, 0.95f)
        val NEON_PINK = floatArrayOf(1f, 0.2f, 0.65f)
        val NEON_CYAN = floatArrayOf(0.2f, 0.95f, 1f)
        val NEON_ORANGE = floatArrayOf(1f, 0.55f, 0.1f)
        val NEON_GREEN = floatArrayOf(0.4f, 1f, 0.3f)
        val INK = floatArrayOf(0.05f, 0.05f, 0.07f)
        val PORT_IN = floatArrayOf(0.25f, 0.95f, 0.45f)
    }
}
