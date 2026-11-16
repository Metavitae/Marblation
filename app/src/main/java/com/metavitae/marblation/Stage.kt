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
    private fun mexicoLook() = Look3(Pal.brass, Pal.brassGlow, GLASS_MX, floatArrayOf(0.03f, 0.1f, 0.05f), TERRACOTTA, AGUA, MX_PINK, MX_YELLOW, Pal.foam, Pal.wood)
    private fun canadaLook() = Look3(CHROME, floatArrayOf(0.02f, 0.04f, 0.06f), ICE, floatArrayOf(0.04f, 0.07f, 0.1f), CA_RED, SYRUP, CA_RED, Pal.white, Pal.white, Pal.wood)
    private fun usaLook() = Look3(CHROME, floatArrayOf(0.02f, 0.03f, 0.06f), GLASS_US, floatArrayOf(0.03f, 0.05f, 0.12f), US_RED, ROOTBEER, US_RED, FW_GOLD, Pal.foam, Pal.wood)
    private fun factoryLook() = Look3(STEEL, floatArrayOf(0.03f, 0.03f, 0.04f), AMBER, floatArrayOf(0.1f, 0.05f, 0.0f), INK, MOLTEN, HAZARD, MOLTEN, Pal.white, RUST)
    private fun spaceLook() = Look3(CHROME, floatArrayOf(0.02f, 0.04f, 0.08f), SPACE_GLASS, floatArrayOf(0.03f, 0.05f, 0.15f), INK, STARLIGHT, MX_ORANGE, Pal.white, STARLIGHT, SPACE_WHITE)
    private fun neonLook() = Look3(CHROME, floatArrayOf(0f, 0.16f, 0.22f), NEON_GLASS, floatArrayOf(0.22f, 0.04f, 0.28f), INK, NEON_CYAN, NEON_PINK, NEON_PINK, NEON_CYAN, INK)
    /** Glowing colours (neon tubes) and how strongly they glow. */
    private val glowOf = HashMap<FloatArray, FloatArray>()
    fun setTheme(t: com.metavitae.marblation.engine.Theme) {
        theme = t
        L = when (t) { com.metavitae.marblation.engine.Theme.NEON -> neonLook(); com.metavitae.marblation.engine.Theme.MEXICO -> mexicoLook(); com.metavitae.marblation.engine.Theme.CANADA -> canadaLook(); com.metavitae.marblation.engine.Theme.USA -> usaLook(); com.metavitae.marblation.engine.Theme.FACTORY -> factoryLook(); com.metavitae.marblation.engine.Theme.SPACE -> spaceLook(); else -> pubLook() }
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
    private lateinit var leaf: Solid; private lateinit var star: Solid; private lateinit var puck: Solid
    private lateinit var gear: Solid; private lateinit var wrench: Solid; private lateinit var ringFlat: Solid
    private lateinit var hardhat: List<Pair<Solid, FloatArray>>; private lateinit var satellite: List<Pair<Solid, FloatArray>>; private lateinit var astronaut: List<Pair<Solid, FloatArray>>; private lateinit var ufo: List<Pair<Solid, FloatArray>>
    private lateinit var sombrero: List<Pair<Solid, FloatArray>>; private lateinit var maraca: List<Pair<Solid, FloatArray>>; private lateinit var chili: List<Pair<Solid, FloatArray>>
    private lateinit var pinata: List<Pair<Solid, FloatArray>>; private lateinit var balloon: List<Pair<Solid, FloatArray>>; private lateinit var hotdog: List<Pair<Solid, FloatArray>>
    /** A cone from a base circle at a to a tip (spikes, rockets, agave leaves). */
    private fun spike(b: Builder, a: FloatArray, tip: FloatArray, r: Float, n: Int = 8) {
        val ax = Builder.norm(floatArrayOf(tip[0] - a[0], tip[1] - a[1], tip[2] - a[2]))
        val up = if (kotlin.math.abs(ax[1]) < 0.9f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(1f, 0f, 0f)
        val u = Builder.norm(Builder.cross(ax, up)); val v = Builder.cross(ax, u)
        for (i in 0 until n) { val t0 = 2 * PI.toFloat() * i / n; val t1 = 2 * PI.toFloat() * (i + 1) / n
            fun q(t: Float) = floatArrayOf(a[0] + r * (cos(t) * u[0] + sin(t) * v[0]), a[1] + r * (cos(t) * u[1] + sin(t) * v[1]), a[2] + r * (cos(t) * u[2] + sin(t) * v[2]))
            b.tri(q(t0), tip, q(t1)); b.tri(q(t1), a, q(t0)) }
    }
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
    private fun buntingFor(): Array<FloatArray> = when (theme) {
        com.metavitae.marblation.engine.Theme.MEXICO -> arrayOf(MX_PINK, MX_YELLOW, MX_GREEN, MX_BLUE, MX_ORANGE)
        com.metavitae.marblation.engine.Theme.CANADA -> arrayOf(CA_RED, Pal.white)
        com.metavitae.marblation.engine.Theme.USA -> arrayOf(US_RED, Pal.white, US_BLUE)
        else -> bunting }
    private val bunting = arrayOf(Pal.glassRed, Pal.foam, floatArrayOf(0.2f, 0.45f, 0.9f), Pal.beer, Pal.glassGreen)
    // the current route's connector meshes, by kind
    private var conn: List<Triple<Solid, FloatArray, Float>> = emptyList()
    private var builtFor: Route? = null
    private val m = FloatArray(16); private val tmp = FloatArray(16)

    fun init(withCamera: Boolean = false) {
        shade.init(withCamera)

        shade.metals = setOf(Pal.brass, CHROME, BRONZE, STEEL); shade.glasses = setOf(GLASS, Pal.water, NEON_GLASS, GLASS_MX, AMBER, AGUA_GLASS, ICE, SYRUP_GLASS, GLASS_US, ROOTBEER_GLASS, SPACE_GLASS); shade.woods = setOf(Pal.wood, Pal.darkWood, TERRACOTTA)
        for (c in listOf(NEON_PINK, NEON_CYAN, NEON_ORANGE, NEON_GREEN, AURORA_G, AURORA_V, FW_GOLD, FW_RED, FW_BLUE, MOLTEN, STARLIGHT, BEAM)) glowOf[c] = floatArrayOf(c[0] * 0.9f, c[1] * 0.9f, c[2] * 0.9f)
        leaf = Builder().apply { val pts = 22; for (i in 0 until pts) { val a0 = 2 * PI.toFloat() * i / pts; val a1 = 2 * PI.toFloat() * (i + 1) / pts
            fun rr(a: Float) = 0.55f + 0.45f * kotlin.math.abs(sin(a * 5.5f)) * (if (sin(a) < -0.6f) 0.3f else 1f)
            val p0 = floatArrayOf(rr(a0) * cos(a0), rr(a0) * sin(a0) + 0.2f, 0f); val p1 = floatArrayOf(rr(a1) * cos(a1), rr(a1) * sin(a1) + 0.2f, 0f); val o = floatArrayOf(0f, 0.2f, 0f)
            tri(o, p0, p1); tri(o, p1, p0) }; rod(floatArrayOf(0f, -0.6f, 0f), floatArrayOf(0f, 0.1f, 0f), 0.05f, 4) }.build()
        star = Builder().apply { for (i in 0 until 10) { val a0 = PI.toFloat() * i / 5 + PI.toFloat() / 2; val a1 = PI.toFloat() * (i + 1) / 5 + PI.toFloat() / 2
            val r0 = if (i % 2 == 0) 1f else 0.42f; val r1 = if (i % 2 == 0) 0.42f else 1f
            val p0 = floatArrayOf(r0 * cos(a0), r0 * sin(a0), 0f); val p1 = floatArrayOf(r1 * cos(a1), r1 * sin(a1), 0f); val o = floatArrayOf(0f, 0f, 0.15f); val o2 = floatArrayOf(0f, 0f, -0.15f)
            tri(o, p0, p1); tri(o2, p1, p0) } }.build()
        sombrero = listOf(Builder().apply { tube(1.6f, 1.6f, -0.05f, 0.05f, 24); tube(0.7f, 0.35f, 0.05f, 1.0f, 18) }.build() to MX_YELLOW, Builder().apply { tube(0.72f, 0.72f, 0.12f, 0.3f, 18, caps = false) }.build() to MX_RED)
        maraca = listOf(Builder().apply { ball(0.6f, cy = 0.5f, sy = 1.2f) }.build() to MX_ORANGE, Builder().apply { rod(floatArrayOf(0f, -0.9f, 0f), floatArrayOf(0f, 0f, 0f), 0.12f, 6) }.build() to Pal.wood)
        chili = listOf(Builder().apply { ball(0.45f, sy = 2.2f) }.build() to MX_RED, Builder().apply { rod(floatArrayOf(0f, 0.95f, 0f), floatArrayOf(0.15f, 1.3f, 0f), 0.1f, 5) }.build() to MX_GREEN)
        pinata = listOf(Builder().apply { ball(0.7f) }.build() to MX_PINK, Builder().apply { for (k in 0 until 6) { val a = 2 * PI.toFloat() * k / 6; spike(this, floatArrayOf(0.5f * cos(a), 0.5f * sin(a), 0f), floatArrayOf(1.5f * cos(a), 1.5f * sin(a), 0f), 0.25f) } }.build() to MX_YELLOW)
        puck = Builder().apply { tube(1f, 1f, -0.35f, 0.35f, 22) }.build()
        gear = Builder().apply { tube(1f, 1f, -0.25f, 0.25f, 24); for (k in 0 until 12) { val a = 2 * PI.toFloat() * k / 12; box(1.15f * cos(a), 0f, 1.15f * sin(a), 0.3f, 0.5f, 0.3f) } }.build()
        wrench = Builder().apply { box(0f, 0f, 0f, 2.2f, 0.25f, 0.12f); box(1.2f, 0f, 0f, 0.4f, 0.6f, 0.14f); box(-1.2f, 0f, 0f, 0.4f, 0.6f, 0.14f) }.build()
        hardhat = listOf(Builder().apply { ball(0.9f, sy = 0.8f); tube(1.25f, 1.25f, -0.08f, 0.02f, 22) }.build() to HAZARD)
        satellite = listOf(Builder().apply { box(0f, 0f, 0f, 0.7f, 0.7f, 0.9f) }.build() to Pal.brass, Builder().apply { box(-1.3f, 0f, 0f, 1.6f, 0.06f, 0.7f); box(1.3f, 0f, 0f, 1.6f, 0.06f, 0.7f) }.build() to US_BLUE)
        astronaut = listOf(Builder().apply { ball(0.8f, sy = 1.3f); ball(0.55f, cy = 1.3f) }.build() to SPACE_WHITE, Builder().apply { ball(0.38f, cy = 1.32f, cz = 0.25f, sy = 0.8f) }.build() to FW_GOLD)
        ufo = listOf(Builder().apply { ball(1.2f, sy = 0.28f) }.build() to CHROME, Builder().apply { ball(0.55f, cy = 0.25f, sy = 0.8f) }.build() to SPACE_GLASS)
        ringFlat = Builder().apply { torus(1.6f, 0.08f, 28, 6) }.build()
        balloon = listOf(Builder().apply { ball(0.8f, sy = 1.2f) }.build() to US_RED, Builder().apply { rod(floatArrayOf(0f, -0.95f, 0f), floatArrayOf(0.1f, -2.4f, 0f), 0.03f, 4) }.build() to Pal.white)
        hotdog = listOf(Builder().apply { ball(0.45f, sy = 1f); }.build() to floatArrayOf(0.85f, 0.65f, 0.35f), Builder().apply { rod(floatArrayOf(-1.1f, 0.2f, 0f), floatArrayOf(1.1f, 0.2f, 0f), 0.22f, 10) }.build() to floatArrayOf(0.7f, 0.25f, 0.15f))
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
    private fun buildPiece(p: Piece): List<Pair<Solid, FloatArray>> = when (theme) { com.metavitae.marblation.engine.Theme.NEON -> buildNeon(p); com.metavitae.marblation.engine.Theme.PUB -> buildPub(p); else -> buildNational(p) }

    /**
     * The national days (founder, Nov 16): Mexican Independence Day, Canada Day, US Independence Day. The same channel
     * (rails and tinted glass in the day's colours) with each piece's own prop on it. Celebrating, never mocking.
     */
    private fun buildNational(p: Piece): List<Pair<Solid, FloatArray>> {
        val parts = LinkedHashMap<FloatArray, Builder>()
        fun b(c: FloatArray) = parts.getOrPut(c) { Builder() }
        val path = p.path(); val n = path.size
        val px = FloatArray(n) { path[it][0] }; val py = FloatArray(n) { path[it][1] }; val pz = FloatArray(n) { path[it][2] }
        val cw = (if (p == Piece.START) Route.START_W else Route.WIDTH) / 2
        if (p != Piece.PORTAL_IN && p != Piece.PORTAL_OUT) b(L.rail).rails(px, py, pz, 0, n - 1, cw, 0.006f, -0.005f)
        b(L.floor).ribbon(px, py, pz, 0, n - 1, cw, -0.03f)
        val sw = Route.START_W / 2 + 0.05f
        fun bell(c: FloatArray, y: Float) { b(c).tube(0.065f, 0.02f, y - 0.11f, y, 16); b(c).ball(0.015f, cy = y - 0.12f) }
        when (theme) {
            com.metavitae.marblation.engine.Theme.MEXICO -> when (p) {
                Piece.START -> { for (x in floatArrayOf(-sw, sw)) b(TERRACOTTA).rod(floatArrayOf(x, 0f, 0.02f), floatArrayOf(x, 0.5f, 0.02f), 0.012f, 8); b(Pal.white).rod(floatArrayOf(-sw, 0.49f, 0.02f), floatArrayOf(sw, 0.49f, 0.02f), 0.002f, 4)
                    val cs = arrayOf(MX_PINK, MX_YELLOW, MX_GREEN, MX_BLUE, MX_ORANGE); var k = 0; var x = -sw + 0.04f; while (x < sw - 0.02f) { b(cs[k % 5]).box(x, 0.45f, 0.02f, 0.05f, 0.07f, 0.003f); x += 0.065f; k++ } }
                Piece.MOTOR -> { b(TERRACOTTA).tube(0.015f, 0.015f, 0f, 0.6f, 8); b(MX_PINK).ball(0.06f, cy = 0.66f); for (k in 0 until 6) { val a = 2 * PI.toFloat() * k / 6; spike(b(if (k % 2 == 0) MX_YELLOW else MX_GREEN), floatArrayOf(0.04f * cos(a), 0.66f + 0.04f * sin(a), 0f), floatArrayOf(0.13f * cos(a), 0.66f + 0.13f * sin(a), 0f), 0.02f) } }
                Piece.PORTAL_IN -> { b(AMBER).tube(0.07f, 0.07f, 0.02f, 0.22f, 18, cz = -0.18f); b(AMBER).tube(0.07f, 0.025f, 0.22f, 0.28f, 18, cz = -0.18f); b(AMBER).tube(0.025f, 0.025f, 0.28f, 0.34f, 12, cz = -0.18f); b(MX_RED).tube(0.028f, 0.028f, 0.34f, 0.37f, 12, cz = -0.18f); b(TERRACOTTA).box(0f, 0.004f, 0f, 0.24f, 0.008f, 0.24f) }
                Piece.PORTAL_OUT -> { for (k in 0 until 9) { val a = 2 * PI.toFloat() * k / 9; spike(b(MX_GREEN), floatArrayOf(0.03f * cos(a), 0.0f, -0.12f + 0.03f * sin(a)), floatArrayOf(0.22f * cos(a), 0.3f + 0.08f * (k % 3), -0.12f + 0.22f * sin(a)), 0.025f, 6) }; b(TERRACOTTA).tube(0.06f, 0.07f, 0f, 0.04f, 14, cz = -0.12f) }
                Piece.LAUNCHER -> { b(Pal.wood).rod(floatArrayOf(0.12f, 0f, -0.05f), floatArrayOf(0.12f, 0.35f, -0.05f), 0.006f, 5); b(MX_RED).tube(0.03f, 0.03f, 0.3f, 0.48f, 14, cx = 0.12f, cz = -0.05f); spike(b(MX_YELLOW), floatArrayOf(0.12f, 0.48f, -0.05f), floatArrayOf(0.12f, 0.56f, -0.05f), 0.03f) }
                Piece.WATERFALL -> { b(TERRACOTTA).rod(floatArrayOf(0f, 0f, -0.2f), floatArrayOf(0f, 0.42f, -0.2f), 0.012f); b(AGUA_GLASS).tube(0.08f, 0.08f, 0.44f, 0.64f, 20, cz = -0.12f); b(MX_GREEN).tube(0.085f, 0.085f, 0.62f, 0.65f, 20, cz = -0.12f, caps = false); b(GLASS_MX).tube(0.13f, 0.13f, 0f, 0.035f, 18, cz = 0.1f) }
                Piece.ORBIT -> { for (x in floatArrayOf(-0.25f, 0.25f)) for (z in floatArrayOf(-0.25f, 0.25f)) b(MX_RED).rod(floatArrayOf(x, 0f, z), floatArrayOf(x, 0.42f, z), 0.012f, 8)
                    val ropes = arrayOf(MX_GREEN, Pal.white, MX_RED); for ((k, y) in floatArrayOf(0.22f, 0.31f, 0.4f).withIndex()) { val c = ropes[k]; b(c).rod(floatArrayOf(-0.25f, y, -0.25f), floatArrayOf(0.25f, y, -0.25f), 0.004f, 4); b(c).rod(floatArrayOf(-0.25f, y, 0.25f), floatArrayOf(0.25f, y, 0.25f), 0.004f, 4); b(c).rod(floatArrayOf(-0.25f, y, -0.25f), floatArrayOf(-0.25f, y, 0.25f), 0.004f, 4); b(c).rod(floatArrayOf(0.25f, y, -0.25f), floatArrayOf(0.25f, y, 0.25f), 0.004f, 4) }
                    b(MX_BLUE).box(0f, 0.004f, 0f, 0.52f, 0.008f, 0.52f) }
                Piece.MAGIC -> { val cs = arrayOf(MX_RED, MX_BLUE, MX_GREEN); for (k in -1..1) { b(Pal.white).box(k * 0.12f, 0.3f, -0.05f, 0.1f, 0.15f, 0.006f); b(cs[k + 1]).box(k * 0.12f, 0.31f, -0.045f, 0.06f, 0.08f, 0.004f) }; for (sgn in floatArrayOf(-1f, 1f)) b(Pal.wood).rod(floatArrayOf(sgn * 0.2f, 0f, -0.06f), floatArrayOf(sgn * 0.2f, 0.38f, -0.06f), 0.008f) }
                Piece.FINISH -> { for (x in floatArrayOf(-0.13f, 0.13f)) b(TERRACOTTA).rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.44f, 0f), 0.01f, 8); b(MX_GREEN).box(-0.09f, 0.45f, 0f, 0.09f, 0.04f, 0.03f); b(Pal.white).box(0f, 0.45f, 0f, 0.09f, 0.04f, 0.03f); b(MX_RED).box(0.09f, 0.45f, 0f, 0.09f, 0.04f, 0.03f); bell(BRONZE, 0.42f); b(TERRACOTTA).box(0f, 0.01f, 0.02f, 0.3f, 0.02f, 0.56f) }
                else -> {}
            }
            com.metavitae.marblation.engine.Theme.CANADA -> when (p) {
                Piece.START -> { for (x in floatArrayOf(-sw, sw)) { b(Pal.white).rod(floatArrayOf(x, 0f, 0.02f), floatArrayOf(x, 0.42f, 0.02f), 0.012f, 8); leafAt(b(CA_RED), x, 0.5f, 0.02f, 0.07f) }; b(CA_RED).box(0f, 0.42f, 0.02f, sw * 2, 0.03f, 0.02f) }
                Piece.MOTOR -> { for (x in floatArrayOf(-0.22f, 0.22f)) b(CHROME).rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.72f, 0f), 0.012f, 8); b(INK).rod(floatArrayOf(-0.22f, 0.7f, 0f), floatArrayOf(0.22f, 0.7f, 0f), 0.003f, 4)
                    for (k in 0 until 3) { val x = -0.12f + 0.12f * k; b(INK).rod(floatArrayOf(x, 0.7f, 0f), floatArrayOf(x, 0.6f, 0f), 0.003f, 4); b(CA_RED).box(x, 0.59f, 0f, 0.06f, 0.012f, 0.05f); b(CA_RED).box(x, 0.62f, -0.024f, 0.06f, 0.05f, 0.008f) } }
                Piece.PORTAL_IN -> { val z0 = -0.12f; for (x in floatArrayOf(-0.13f, 0.13f)) b(CA_RED).rod(floatArrayOf(x, 0f, z0), floatArrayOf(x, 0.16f, z0), 0.008f, 6); b(CA_RED).rod(floatArrayOf(-0.13f, 0.16f, z0), floatArrayOf(0.13f, 0.16f, z0), 0.008f, 6); b(ICE).box(0f, 0.08f, z0 - 0.08f, 0.26f, 0.16f, 0.004f); b(ICE).box(0f, 0.16f, z0 - 0.04f, 0.26f, 0.004f, 0.08f) }
                Piece.PORTAL_OUT -> { b(SNOW).ball(0.16f, cy = 0.02f, cz = -0.08f, sy = 1.15f); b(SNOW).tube(0.06f, 0.06f, 0.0f, 0.12f, 14, cz = 0.06f) }
                Piece.LAUNCHER -> { b(Pal.wood).rod(floatArrayOf(0.14f, 0.38f, -0.12f), floatArrayOf(0.02f, 0.04f, 0.0f), 0.008f, 6); b(INK).box(-0.03f, 0.03f, 0.01f, 0.09f, 0.03f, 0.015f) }
                Piece.WATERFALL -> { b(Pal.wood).rod(floatArrayOf(0f, 0f, -0.2f), floatArrayOf(0f, 0.42f, -0.2f), 0.012f); b(SYRUP_GLASS).tube(0.08f, 0.07f, 0.44f, 0.64f, 20, cz = -0.12f); b(CA_RED).tube(0.03f, 0.03f, 0.64f, 0.68f, 12, cz = -0.12f); b(ICE).tube(0.13f, 0.13f, 0f, 0.035f, 18, cz = 0.1f) }
                Piece.ORBIT -> { b(CHROME).tube(0.015f, 0.015f, 0f, 0.3f, 8); b(GRANITE).ball(0.1f, cy = 0.34f, sy = 0.5f); b(CA_RED).rod(floatArrayOf(-0.04f, 0.4f, 0f), floatArrayOf(0.05f, 0.4f, 0f), 0.012f, 6); b(INK).tube(0.09f, 0.09f, 0f, 0.025f, 14) }
                Piece.MAGIC -> { for ((k, c) in arrayOf(AURORA_G, AURORA_V, AURORA_G).withIndex()) { val z = -0.12f + k * 0.12f; var a = 0f; while (a < PI.toFloat()) { b(c).box(0.26f * cos(a), 0.32f + 0.12f * sin(a) + 0.03f * k, z, 0.03f, 0.012f, 0.004f); a += 0.08f } } }
                Piece.FINISH -> { for (x in floatArrayOf(-0.13f, 0.13f)) b(CA_RED).rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.44f, 0f), 0.01f, 8); b(Pal.white).box(0f, 0.45f, 0f, 0.3f, 0.04f, 0.03f); leafAt(b(CA_RED), 0f, 0.5f, 0f, 0.05f); bell(CA_RED, 0.42f); b(INK).box(0f, 0.01f, 0.02f, 0.3f, 0.02f, 0.56f) }
                else -> {}
            }
            com.metavitae.marblation.engine.Theme.FACTORY -> when (p) {
                Piece.START -> { for (x in floatArrayOf(-sw, sw)) b(STEEL).rod(floatArrayOf(x, 0f, 0.02f), floatArrayOf(x, 0.48f, 0.02f), 0.016f, 8); var k = 0; var x = -sw; while (x < sw) { b(if (k % 2 == 0) HAZARD else INK).box(x + 0.03f, 0.46f, 0.02f, 0.06f, 0.05f, 0.03f); x += 0.06f; k++ }; for (x2 in floatArrayOf(-sw, sw)) b(STEEL).ball(0.022f, cx = x2, cy = 0.49f, cz = 0.02f) }
                Piece.MOTOR -> { val cy = 0.38f; val rr = 0.28f; val z = -0.3f; for (k in 0 until 18) { val a0 = 2 * PI.toFloat() * k / 18; val a1 = 2 * PI.toFloat() * (k + 1) / 18
                        b(STEEL).rod(floatArrayOf(rr * cos(a0), cy + rr * sin(a0), z - 0.06f), floatArrayOf(rr * cos(a1), cy + rr * sin(a1), z - 0.06f), 0.008f, 5); b(STEEL).rod(floatArrayOf(rr * cos(a0), cy + rr * sin(a0), z + 0.06f), floatArrayOf(rr * cos(a1), cy + rr * sin(a1), z + 0.06f), 0.008f, 5)
                        if (k % 2 == 0) b(STEEL).rod(floatArrayOf(rr * cos(a0), cy + rr * sin(a0), z - 0.06f), floatArrayOf(rr * cos(a0), cy + rr * sin(a0), z + 0.06f), 0.005f, 4) }
                    for (sgn in floatArrayOf(-1f, 1f)) b(INK).rod(floatArrayOf(sgn * 0.2f, 0f, z), floatArrayOf(0f, cy, z), 0.01f, 6)
                    b(RUST).ball(0.05f, cx = 0f, cy = cy - rr + 0.06f, cz = z, sy = 0.8f); b(HAZARD).ball(0.03f, cx = 0.03f, cy = cy - rr + 0.11f, cz = z, sy = 0.6f) }
                Piece.PORTAL_IN -> { for (x in floatArrayOf(-0.13f, 0.13f)) b(STEEL).rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.4f, 0f), 0.015f, 8); b(INK).box(0f, 0.36f, 0f, 0.3f, 0.1f, 0.14f); b(STEEL).rod(floatArrayOf(0f, 0.31f, 0f), floatArrayOf(0f, 0.18f, 0f), 0.025f, 10); b(HAZARD).box(0f, 0.415f, 0.071f, 0.28f, 0.02f, 0.004f) }
                Piece.PORTAL_OUT -> { b(STEEL).box(0f, 0.26f, -0.08f, 0.22f, 0.2f, 0.12f); b(MOLTEN).box(0f, 0.2f, -0.015f, 0.14f, 0.012f, 0.004f); b(GLASS_US).ribbon(px, py, pz, 0, n - 1, cw, -0.01f) }
                Piece.LAUNCHER -> { b(STEEL).rod(floatArrayOf(0f, 0.12f, -0.3f), floatArrayOf(0f, 0.12f, -0.1f), 0.05f, 16); b(CHROME).rod(floatArrayOf(0f, 0.12f, -0.1f), floatArrayOf(0f, 0.12f, -0.02f), 0.02f, 10); b(HAZARD).box(0f, 0.12f, -0.015f, 0.08f, 0.08f, 0.01f) }
                Piece.WATERFALL -> { b(INK).rod(floatArrayOf(0f, 0f, -0.2f), floatArrayOf(0f, 0.42f, -0.2f), 0.014f); b(RUST).tube(0.09f, 0.07f, 0.44f, 0.6f, 18, cz = -0.12f); b(MOLTEN).ball(0.075f, cy = 0.6f, cz = -0.12f, sy = 0.25f); b(INK).tube(0.13f, 0.13f, 0f, 0.035f, 18, cz = 0.1f) }
                Piece.ORBIT -> { val cy = 0.42f; val z = -0.05f; for (k in 0 until 16) { val a0 = 2 * PI.toFloat() * k / 16; val a1 = 2 * PI.toFloat() * (k + 1) / 16; b(STEEL).rod(floatArrayOf(0.22f * cos(a0), cy + 0.22f * sin(a0), -0.3f), floatArrayOf(0.22f * cos(a1), cy + 0.22f * sin(a1), -0.3f), 0.02f, 6); if (k % 4 == 0) b(STEEL).rod(floatArrayOf(0f, cy, -0.3f), floatArrayOf(0.22f * cos(a0), cy + 0.22f * sin(a0), -0.3f), 0.01f, 5) }
                    b(INK).rod(floatArrayOf(0f, 0f, -0.3f), floatArrayOf(0f, cy, -0.3f), 0.014f, 6); b(INK).tube(0.09f, 0.09f, 0f, 0.025f, 14, cz = z) }
                Piece.MAGIC -> { b(STEEL).box(0f, 0.32f, -0.06f, 0.24f, 0.16f, 0.14f); b(STEEL).tube(0.03f, 0.1f, 0.4f, 0.5f, 16, cz = -0.06f, caps = false); b(INK).rod(floatArrayOf(0.12f, 0.33f, -0.06f), floatArrayOf(0.2f, 0.4f, -0.06f), 0.008f, 5); b(HAZARD).ball(0.015f, cx = 0.2f, cy = 0.4f, cz = -0.06f) }
                Piece.FINISH -> { for (x in floatArrayOf(-0.13f, 0.13f)) b(STEEL).rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.44f, 0f), 0.012f, 8); var k = 0; var x = -0.15f; while (x < 0.15f) { b(if (k % 2 == 0) HAZARD else INK).box(x + 0.0185f, 0.45f, 0f, 0.037f, 0.035f, 0.03f); x += 0.037f; k++ }
                    b(Pal.brass).tube(0.02f, 0.02f, 0.47f, 0.58f, 12); b(Pal.brass).tube(0.03f, 0.012f, 0.58f, 0.62f, 12); b(INK).box(0f, 0.01f, 0.02f, 0.3f, 0.02f, 0.56f) }
                else -> {}
            }
            com.metavitae.marblation.engine.Theme.SPACE -> when (p) {
                Piece.START -> { b(INK).box(0f, 0.035f, 0.04f, Route.START_W + 0.1f, 0.03f, 0.4f); for (x in floatArrayOf(-sw - 0.02f, sw + 0.02f)) { b(SPACE_WHITE).rod(floatArrayOf(x, 0f, -0.1f), floatArrayOf(x, 0.55f, -0.1f), 0.015f, 6); for (y in floatArrayOf(0.15f, 0.3f, 0.45f)) b(MX_ORANGE).ball(0.012f, cx = x, cy = y, cz = -0.085f) } }
                Piece.MOTOR -> { b(SPACE_WHITE).tube(0.2f, 0.2f, 0f, 0.62f, 24, caps = false); b(GRANITE).tube(0.21f, 0.21f, 0.6f, 0.66f, 24); for (y in floatArrayOf(0.15f, 0.45f)) b(SPACE_GLASS).tube(0.06f, 0.06f, y, y + 0.08f, 14, cx = 0.2f, caps = true) }
                Piece.PORTAL_IN -> { b(INK).tube(0.14f, 0.14f, 0f, 0.012f, 28); val rings = arrayOf(MX_ORANGE, FW_GOLD, MX_RED); for ((k, r2) in floatArrayOf(0.2f, 0.25f, 0.3f).withIndex()) { var a = 0f; while (a < 2 * PI.toFloat()) { b(rings[k]).ball(0.008f, cx = r2 * cos(a + k), cy = 0.01f, cz = r2 * sin(a + k)); a += 0.25f } } }
                Piece.PORTAL_OUT -> { b(SPACE_WHITE).rod(floatArrayOf(0f, 0f, -0.1f), floatArrayOf(0f, 0.22f, -0.1f), 0.01f, 6); b(STARLIGHT).ball(0.07f, cy = 0.3f, cz = -0.06f) }
                Piece.LAUNCHER -> { b(SPACE_WHITE).tube(0.035f, 0.035f, 0.06f, 0.32f, 16, cx = 0.13f, cz = -0.05f); spike(b(MX_RED), floatArrayOf(0.13f, 0.32f, -0.05f), floatArrayOf(0.13f, 0.42f, -0.05f), 0.035f); for (k in 0 until 3) { val a = 2 * PI.toFloat() * k / 3; b(MX_RED).box(0.13f + 0.04f * cos(a), 0.09f, -0.05f + 0.04f * sin(a), 0.01f, 0.07f, 0.03f) }; spike(b(MX_ORANGE), floatArrayOf(0.13f, 0.06f, -0.05f), floatArrayOf(0.13f, 0f, -0.05f), 0.03f) }
                Piece.WATERFALL -> { b(SPACE_WHITE).rod(floatArrayOf(0f, 0f, -0.2f), floatArrayOf(0f, 0.42f, -0.2f), 0.012f); b(SPACE_GLASS).tube(0.13f, 0.13f, 0.6f, 0.63f, 18, cz = -0.1f); b(STARLIGHT).tube(0.02f, 0.02f, 0.05f, 0.6f, 10, cx = 0.08f, cz = -0.12f); b(STARLIGHT).tube(0.015f, 0.015f, 0.05f, 0.6f, 10, cx = -0.07f, cz = -0.14f) }
                Piece.ORBIT -> { b(SPACE_WHITE).tube(0.012f, 0.012f, 0f, 0.3f, 8); b(GRANITE).ball(0.11f, cy = 0.38f); for (k in 0 until 7) { val a = k * 2.3f; b(INK).ball(0.022f, cx = 0.1f * cos(a), cy = 0.38f + 0.06f * sin(a * 1.7f), cz = 0.1f * sin(a)) } }
                Piece.MAGIC -> { b(CHROME).ball(0.16f, cy = 0.55f, sy = 0.28f); b(SPACE_GLASS).ball(0.07f, cy = 0.6f, sy = 0.8f); b(BEAM).tube(0.05f, 0.18f, 0.05f, 0.5f, 18, caps = false); for (k in 0 until 6) { val a = 2 * PI.toFloat() * k / 6; b(MX_ORANGE).ball(0.01f, cx = 0.15f * cos(a), cy = 0.53f, cz = 0.15f * sin(a)) } }
                Piece.FINISH -> { for (x in floatArrayOf(-0.13f, 0.13f)) b(SPACE_WHITE).rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.44f, 0f), 0.01f, 8); b(STARLIGHT).ball(0.05f, cx = 0.08f, cy = 0.5f); spike(b(SPACE_GLASS), floatArrayOf(0.06f, 0.5f, 0f), floatArrayOf(-0.25f, 0.56f, 0f), 0.05f, 10); b(INK).box(0f, 0.01f, 0.02f, 0.3f, 0.02f, 0.56f) }
                else -> {}
            }
            else -> when (p) {   // USA
                Piece.START -> { for (x in floatArrayOf(-sw, sw)) b(Pal.white).rod(floatArrayOf(x, 0f, 0.02f), floatArrayOf(x, 0.48f, 0.02f), 0.012f, 8)
                    for (k in 0 until 7) b(if (k % 2 == 0) US_RED else Pal.white).box(0.06f, 0.33f + k * 0.022f, 0.02f, sw * 2 - 0.12f, 0.022f, 0.01f)
                    b(US_BLUE).box(-sw + 0.1f, 0.4f, 0.026f, 0.16f, 0.09f, 0.01f); for (i in 0 until 3) for (j in 0 until 2) b(Pal.white).ball(0.007f, cx = -sw + 0.05f + i * 0.05f, cy = 0.38f + j * 0.04f, cz = 0.033f) }
                Piece.MOTOR -> { val cy = 0.4f; val rr = 0.3f; val z = -0.3f; for (k in 0 until 16) { val a0 = 2 * PI.toFloat() * k / 16; val a1 = 2 * PI.toFloat() * (k + 1) / 16
                        b(US_RED).rod(floatArrayOf(rr * cos(a0), cy + rr * sin(a0), z), floatArrayOf(rr * cos(a1), cy + rr * sin(a1), z), 0.006f, 5)
                        if (k % 2 == 0) { b(Pal.white).rod(floatArrayOf(0f, cy, z), floatArrayOf(rr * cos(a0), cy + rr * sin(a0), z), 0.003f, 4); b(US_BLUE).box(rr * cos(a0), cy + rr * sin(a0) - 0.03f, z, 0.04f, 0.035f, 0.035f) } }
                    for (sgn in floatArrayOf(-1f, 1f)) b(Pal.white).rod(floatArrayOf(sgn * 0.2f, 0f, z), floatArrayOf(0f, cy, z), 0.008f, 6) }
                Piece.PORTAL_IN -> { b(Pal.wood).rod(floatArrayOf(0.15f, 0f, -0.12f), floatArrayOf(0.15f, 0.22f, -0.12f), 0.01f, 6); b(US_BLUE).box(0.15f, 0.26f, -0.12f, 0.08f, 0.08f, 0.14f); b(US_RED).box(0.195f, 0.3f, -0.1f, 0.005f, 0.05f, 0.02f); b(INK).box(0f, 0.004f, 0f, 0.24f, 0.008f, 0.24f) }
                Piece.PORTAL_OUT -> { b(US_RED).box(0f, 0.26f, -0.07f, 0.3f, 0.26f, 0.1f); b(Pal.white).rod(floatArrayOf(-0.13f, 0.15f, -0.015f), floatArrayOf(0.13f, 0.37f, -0.015f), 0.008f, 4); b(Pal.white).rod(floatArrayOf(-0.13f, 0.37f, -0.015f), floatArrayOf(0.13f, 0.15f, -0.015f), 0.008f, 4); b(GLASS_US).ribbon(px, py, pz, 0, n - 1, cw, -0.01f) }
                Piece.LAUNCHER -> { b(INK).tube(0.04f, 0.04f, 0f, 0.22f, 14, cx = 0.13f, cz = -0.05f); spike(b(US_RED), floatArrayOf(0.13f, 0.22f, -0.05f), floatArrayOf(0.13f, 0.3f, -0.05f), 0.04f); b(Pal.white).tube(0.041f, 0.041f, 0.08f, 0.12f, 14, cx = 0.13f, cz = -0.05f, caps = false) }
                Piece.WATERFALL -> { b(Pal.wood).rod(floatArrayOf(0f, 0f, -0.2f), floatArrayOf(0f, 0.42f, -0.2f), 0.012f); b(ROOTBEER_GLASS).tube(0.07f, 0.08f, 0.44f, 0.64f, 20, cz = -0.12f); b(Pal.foam).ball(0.075f, cy = 0.65f, cz = -0.12f, sy = 0.6f); b(US_RED).rod(floatArrayOf(0.02f, 0.6f, -0.12f), floatArrayOf(0.06f, 0.76f, -0.1f), 0.006f, 5); b(GLASS_US).tube(0.13f, 0.13f, 0f, 0.035f, 18, cz = 0.1f) }
                Piece.ORBIT -> { b(Pal.white).box(0f, 0.32f, 0f, 0.16f, 0.08f, 0.1f); b(US_RED).box(0f, 0.36f, 0f, 0.16f, 0.01f, 0.1f); b(CHROME).tube(0.008f, 0.008f, 0f, 0.62f, 6); b(US_RED).tube(0.2f, 0f, 0.55f, 0.65f, 16); b(Pal.white).tube(0.12f, 0f, 0.6f, 0.66f, 16); for (x in floatArrayOf(-0.07f, 0.07f)) b(INK).tube(0.025f, 0.025f, 0.26f, 0.3f, 12, cx = x, cz = 0.05f) }
                Piece.MAGIC -> { val cs = arrayOf(FW_RED, FW_GOLD, FW_BLUE); for (k in -1..1) { val x = k * 0.12f; b(INK).rod(floatArrayOf(x, 0f, -0.08f), floatArrayOf(x, 0.32f + 0.05f * (k + 1), -0.08f), 0.004f, 4); for (j in 0 until 10) { val a = 2 * PI.toFloat() * j / 10; b(cs[k + 1]).ball(0.01f, cx = x + 0.06f * cos(a), cy = 0.32f + 0.05f * (k + 1) + 0.06f * sin(a), cz = -0.08f) } } }
                Piece.FINISH -> { for (x in floatArrayOf(-0.13f, 0.13f)) b(Pal.wood).rod(floatArrayOf(x, 0f, 0f), floatArrayOf(x, 0.44f, 0f), 0.012f, 8); b(Pal.wood).box(0f, 0.45f, 0f, 0.32f, 0.05f, 0.05f); bell(BRONZE, 0.42f); b(US_BLUE).box(0f, 0.01f, 0.02f, 0.3f, 0.02f, 0.56f) }
                else -> {}
            }
        }
        return parts.filter { !it.value.empty }.map { it.value.build() to it.key }
    }
    private fun leafAt(b: Builder, x: Float, y: Float, z: Float, sz: Float) {
        val pts = 22; for (i in 0 until pts) { val a0 = 2 * PI.toFloat() * i / pts; val a1 = 2 * PI.toFloat() * (i + 1) / pts
            fun rr(a: Float) = (0.55f + 0.45f * kotlin.math.abs(sin(a * 5.5f)) * (if (sin(a) < -0.6f) 0.3f else 1f)) * sz
            val p0 = floatArrayOf(x + rr(a0) * cos(a0), y + rr(a0) * sin(a0), z); val p1 = floatArrayOf(x + rr(a1) * cos(a1), y + rr(a1) * sin(a1), z); val o = floatArrayOf(x, y, z)
            b.tri(o, p0, p1); b.tri(o, p1, p0) }
    }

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
            if (theme == com.metavitae.marblation.engine.Theme.MEXICO) { when (f.kind) {
                0 -> for ((sol, c) in sombrero) shade.draw(sol, m, view, proj, c, Shade.NONE, spec = 0.2f)
                1 -> for ((sol, c) in maraca) shade.draw(sol, m, view, proj, c, Shade.NONE)
                2 -> { val c = arrayOf(MX_PINK, MX_YELLOW, MX_GREEN, MX_BLUE, MX_ORANGE)[(k.toInt()) % 5]; Matrix.scaleM(m, 0, 1f, 1.3f, 0.06f); shade.draw(cube, m, view, proj, c, Shade.NONE, spec = 0.1f) }
                3 -> for ((sol, c) in chili) shade.draw(sol, m, view, proj, c, Shade.NONE)
                else -> { for ((sol, c) in pinata) shade.draw(sol, m, view, proj, c, Shade.NONE); wings(m, view, proj, t + k, Pal.white) }
            }; continue }
            if (theme == com.metavitae.marblation.engine.Theme.CANADA) { when (f.kind) {
                0, 4 -> { Matrix.scaleM(m, 0, 1.4f, 1.4f, 1.4f); shade.draw(leaf, m, view, proj, if (f.kind == 0) CA_RED else floatArrayOf(0.95f, 0.55f, 0.1f), Shade.NONE, spec = 0.2f) }
                1 -> { Matrix.scaleM(m, 0, 2.2f, 0.4f, 0.6f); shade.draw(ball, m, view, proj, Pal.wood, Shade.NONE, mat = Shade.WOOD) }
                2 -> { Matrix.scaleM(m, 0, 0.8f, 0.8f, 0.8f); shade.draw(puck, m, view, proj, INK, Shade.NONE, spec = 0.4f) }
                else -> { Matrix.scaleM(m, 0, 1f, 0.7f, 1.6f); shade.draw(ball, m, view, proj, SNOW, Shade.NONE); wings(m, view, proj, t + k, SNOW) }
            }; continue }
            if (theme == com.metavitae.marblation.engine.Theme.FACTORY) { when (f.kind) {
                0 -> { Matrix.scaleM(m, 0, 0.9f, 0.9f, 0.9f); shade.draw(gear, m, view, proj, STEEL, Shade.NONE, spec = 1f) }
                1 -> shade.draw(wrench, m, view, proj, STEEL, Shade.NONE, spec = 1f)
                2 -> { Matrix.scaleM(m, 0, 0.5f, 0.5f, 0.5f); shade.draw(puck, m, view, proj, STEEL, Shade.NONE, spec = 1f) }
                3 -> for ((sol, c) in hardhat) shade.draw(sol, m, view, proj, c, Shade.NONE, spec = 0.8f)
                else -> { shade.draw(ball, m, view, proj, MOLTEN, glowOf[MOLTEN]!!, 0.85f) }
            }; continue }
            if (theme == com.metavitae.marblation.engine.Theme.SPACE) { when (f.kind) {
                0 -> { val c = arrayOf(floatArrayOf(0.85f, 0.55f, 0.3f), floatArrayOf(0.35f, 0.55f, 0.95f), floatArrayOf(0.8f, 0.3f, 0.25f))[k.toInt() % 3]; shade.draw(ball, m, view, proj, c, Shade.NONE, spec = 0.4f); shade.draw(ringFlat, m, view, proj, floatArrayOf(0.9f, 0.85f, 0.7f), Shade.NONE, 0.8f) }
                1 -> for ((sol, c) in satellite) shade.draw(sol, m, view, proj, c, Shade.NONE, spec = 1f)
                2 -> for ((sol, c) in astronaut) shade.draw(sol, m, view, proj, c, Shade.NONE, spec = 0.9f)
                3 -> for ((sol, c) in ufo) shade.draw(sol, m, view, proj, c, Shade.NONE, spec = 1.2f)
                else -> shade.draw(star, m, view, proj, STARLIGHT, glowOf[STARLIGHT]!!)
            }; continue }
            if (theme == com.metavitae.marblation.engine.Theme.USA) { when (f.kind) {
                0 -> { val c = arrayOf(US_RED, Pal.white, US_BLUE)[k.toInt() % 3]; shade.draw(star, m, view, proj, c, Shade.NONE, spec = 0.6f) }
                1 -> for ((sol, c) in balloon) shade.draw(sol, m, view, proj, if (c === US_RED && k.toInt() % 2 == 0) US_BLUE else c, Shade.NONE, spec = 1.2f)
                2 -> for ((sol, c) in hotdog) shade.draw(sol, m, view, proj, c, Shade.NONE)
                3 -> { Matrix.scaleM(m, 0, 0.8f, 0.7f, 1.4f); shade.draw(ball, m, view, proj, floatArrayOf(0.35f, 0.22f, 0.12f), Shade.NONE); wings(m, view, proj, t + k, floatArrayOf(0.4f, 0.26f, 0.14f)) }
                else -> { val c = arrayOf(FW_RED, FW_GOLD, FW_BLUE)[k.toInt() % 3]; shade.draw(ball, m, view, proj, c, glowOf[c]!!, 0.8f) }
            }; continue }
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

    /** A pair of flapping wings on whatever is at m. */
    private fun wings(base: FloatArray, view: FloatArray, proj: FloatArray, t: Float, c: FloatArray) {
        val flap = 35f * sin(t * 12f)
        for (sgn in intArrayOf(-1, 1)) { System.arraycopy(base, 0, wm, 0, 16); Matrix.translateM(wm, 0, 0f, 0.3f, 0f); if (sgn < 0) Matrix.scaleM(wm, 0, -1f, 1f, 1f); Matrix.rotateM(wm, 0, flap, 0f, 0f, 1f); shade.draw(wing, wm, view, proj, c, Shade.NONE, 0.95f) }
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
                Route.Seg.RAIL -> if (theme == com.metavitae.marblation.engine.Theme.FACTORY || theme == com.metavitae.marblation.engine.Theme.SPACE) {
                    if (theme == com.metavitae.marblation.engine.Theme.FACTORY) { if (on > 0.02f) for (k in 0 until 40) {
                        // sparks spray off the rails as the bunch grinds past
                        val f0 = (k * 0.618f) % 1f; val p = at(f0); val life = (ph * 1.6f + k * 0.13f) % 1f; val a = k * 2.4f
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + 0.12f * sz * life * cos(a), p[1] + 0.15f * sz * life - 0.3f * sz * life * life, p[2] + 0.12f * sz * life * sin(a)); val z = 0.006f * sz * (1f - life); Matrix.scaleM(m, 0, z, z, z)
                        shade.draw(ball, m, view, proj, MOLTEN, glowOf[MOLTEN]!!, on) } }
                    else for (k in 0 until 50) {
                        // star dust drifting round the rail, brighter while a bunch passes
                        val f0 = (k * 0.618f + t * 0.01f) % 1f; val p = at(f0); val a = t * 0.8f + k * 1.7f
                        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0] + 0.1f * sz * cos(a), p[1] + 0.08f * sz + 0.05f * sz * sin(a * 1.3f), p[2] + 0.1f * sz * sin(a)); val z = (0.004f + 0.006f * on) * sz; Matrix.scaleM(m, 0, z, z, z)
                        shade.draw(ball, m, view, proj, STARLIGHT, glowOf[STARLIGHT]!!, 0.4f + 0.6f * on) }
                } else if (theme == com.metavitae.marblation.engine.Theme.NEON) {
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
                            val bt = buntingFor(); val c = bt[(k + if (side > 0) 2 else 0) % bt.size]
                            shade.draw(if (theme == com.metavitae.marblation.engine.Theme.CANADA && k % 2 == 0) leaf else if (theme == com.metavitae.marblation.engine.Theme.USA && k % 3 == 1) star else flag, m, view, proj, c, floatArrayOf(c[0] * 0.5f * on, c[1] * 0.5f * on, c[2] * 0.5f * on), spec = 0.1f + on)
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
                    if (on > 0.05f && (theme == com.metavitae.marblation.engine.Theme.USA || theme == com.metavitae.marblation.engine.Theme.MEXICO || theme == com.metavitae.marblation.engine.Theme.CANADA)) {
                        val apex = at(0.5f); val boom = (ph * 0.8f) % 1f; val cs = if (theme == com.metavitae.marblation.engine.Theme.CANADA) arrayOf(CA_RED, Pal.white) else arrayOf(FW_RED, FW_GOLD, FW_BLUE)
                        for (j in 0 until 24) { val a = 2 * PI.toFloat() * j / 24; val e2 = (j * 0.37f) % 1f - 0.5f
                            Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, apex[0] + 0.35f * sz * boom * cos(a), apex[1] + 0.4f * sz + 0.35f * sz * boom * sin(a) - 0.15f * boom * boom, apex[2] + 0.2f * sz * boom * e2); val z = 0.008f * sz * (1.2f - boom); Matrix.scaleM(m, 0, z, z, z)
                            val c = cs[j % cs.size]; shade.draw(ball, m, view, proj, c, glowOf[c] ?: floatArrayOf(c[0] * 0.8f, c[1] * 0.8f, c[2] * 0.8f), on * (1.1f - boom)) }
                    }
                    if (on > 0.05f && theme != com.metavitae.marblation.engine.Theme.USA && theme != com.metavitae.marblation.engine.Theme.MEXICO && theme != com.metavitae.marblation.engine.Theme.CANADA) for (k in 0 until 2) {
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
            val rad = mb.radius() * r.marbleScale()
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
                else if (theme == com.metavitae.marblation.engine.Theme.MEXICO) { Matrix.rotateM(m, 0, t * 120f + i * 30f, 0f, 1f, 0f); Matrix.scaleM(m, 0, 1.2f, 1.6f, 0.15f); shade.draw(cube, m, view, proj, Pal.white, Shade.NONE); Matrix.scaleM(m, 0, 0.6f, 0.55f, 1.3f); shade.draw(cube, m, view, proj, col, Shade.NONE) }
                else if (theme == com.metavitae.marblation.engine.Theme.CANADA) { val g = if (i % 2 == 0) AURORA_G else AURORA_V; shade.draw(ball, m, view, proj, g, glowOf[g]!!, 0.9f, spec = 1f) }
                else if (theme == com.metavitae.marblation.engine.Theme.FACTORY) { Matrix.scaleM(m, 0, 1f, 0.8f, 2.2f); shade.draw(ball, m, view, proj, floatArrayOf(0.72f, 0.32f, 0.22f), Shade.NONE, spec = 0.6f) }
                else if (theme == com.metavitae.marblation.engine.Theme.SPACE) { Matrix.scaleM(m, 0, 1.2f, 0.9f, 1.5f); shade.draw(ball, m, view, proj, Pal.white, Shade.NONE); for (j in 0 until 3) { Matrix.setIdentityM(wm, 0); System.arraycopy(m, 0, wm, 0, 16); Matrix.translateM(wm, 0, 0.6f * cos(j * 2.1f), 0.5f, 0.6f * sin(j * 2.1f)); Matrix.scaleM(wm, 0, 0.35f, 0.35f, 0.35f); shade.draw(ball, wm, view, proj, INK, Shade.NONE) } }
                else if (theme == com.metavitae.marblation.engine.Theme.USA) { val c = arrayOf(FW_RED, FW_GOLD, FW_BLUE)[i % 3]; Matrix.rotateM(m, 0, t * 200f + i * 40f, 0f, 0f, 1f); Matrix.scaleM(m, 0, 1.4f, 1.4f, 1.4f); shade.draw(star, m, view, proj, c, glowOf[c]!!) }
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
        Matrix.setIdentityM(m, 0); Matrix.translateM(m, 0, p[0], p[1] - 0.008f, p[2]); val tz = 0.022f * r.marbleScale(); Matrix.scaleM(m, 0, tz, tz, tz)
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
        // the national days
        val BRONZE = floatArrayOf(0.72f, 0.46f, 0.26f)
        val MX_GREEN = floatArrayOf(0.0f, 0.55f, 0.28f); val MX_RED = floatArrayOf(0.8f, 0.08f, 0.18f); val MX_PINK = floatArrayOf(0.95f, 0.3f, 0.6f)
        val MX_YELLOW = floatArrayOf(1f, 0.82f, 0.15f); val MX_BLUE = floatArrayOf(0.15f, 0.45f, 0.9f); val MX_ORANGE = floatArrayOf(1f, 0.5f, 0.1f)
        val TERRACOTTA = floatArrayOf(0.72f, 0.36f, 0.2f); val AGUA = floatArrayOf(0.95f, 0.45f, 0.6f); val AGUA_GLASS = floatArrayOf(0.95f, 0.45f, 0.6f)
        val GLASS_MX = floatArrayOf(0.45f, 0.9f, 0.55f); val AMBER = floatArrayOf(0.9f, 0.6f, 0.2f)
        val CA_RED = floatArrayOf(0.85f, 0.1f, 0.12f); val ICE = floatArrayOf(0.75f, 0.9f, 1f); val SYRUP = floatArrayOf(0.72f, 0.38f, 0.08f); val SYRUP_GLASS = floatArrayOf(0.75f, 0.4f, 0.08f)
        val SNOW = floatArrayOf(0.97f, 0.98f, 1f); val GRANITE = floatArrayOf(0.5f, 0.52f, 0.55f); val AURORA_G = floatArrayOf(0.3f, 1f, 0.6f); val AURORA_V = floatArrayOf(0.62f, 0.4f, 1f)
        val US_RED = floatArrayOf(0.78f, 0.1f, 0.16f); val US_BLUE = floatArrayOf(0.12f, 0.2f, 0.55f); val GLASS_US = floatArrayOf(0.4f, 0.55f, 0.95f)
        val ROOTBEER = floatArrayOf(0.35f, 0.17f, 0.07f); val ROOTBEER_GLASS = floatArrayOf(0.42f, 0.2f, 0.08f)
        val STEEL = floatArrayOf(0.62f, 0.64f, 0.68f); val HAZARD = floatArrayOf(1f, 0.78f, 0.05f); val MOLTEN = floatArrayOf(1f, 0.45f, 0.08f); val RUST = floatArrayOf(0.5f, 0.25f, 0.12f)
        val SPACE_GLASS = floatArrayOf(0.25f, 0.35f, 0.85f); val STARLIGHT = floatArrayOf(0.7f, 0.9f, 1f); val SPACE_WHITE = floatArrayOf(0.92f, 0.93f, 0.95f); val BEAM = floatArrayOf(0.4f, 1f, 0.6f)
        val FW_GOLD = floatArrayOf(1f, 0.8f, 0.3f); val FW_RED = floatArrayOf(1f, 0.25f, 0.3f); val FW_BLUE = floatArrayOf(0.35f, 0.55f, 1f)
        val PORT_IN = floatArrayOf(0.25f, 0.95f, 0.45f)
    }
}
