package com.metavitae.marblation

import android.opengl.GLES20
import android.opengl.Matrix
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** A ready-to-draw mesh: x, y, z, nx, ny, nz per vertex, triangles. */
class Solid(data: FloatArray) {
    val count = data.size / 6
    val buf: FloatBuffer = ByteBuffer.allocateDirect(maxOf(1, data.size) * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(data); position(0) }
}

/** Builds meshes in code: every shape here is original, nothing downloaded. Metres. */
class Builder {
    private val d = ArrayList<Float>(4096)

    fun tri(a: FloatArray, b: FloatArray, c: FloatArray) {
        val ux = b[0] - a[0]; val uy = b[1] - a[1]; val uz = b[2] - a[2]
        val vx = c[0] - a[0]; val vy = c[1] - a[1]; val vz = c[2] - a[2]
        var nx = uy * vz - uz * vy; var ny = uz * vx - ux * vz; var nz = ux * vy - uy * vx
        val l = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-9f); nx /= l; ny /= l; nz /= l
        for (p in arrayOf(a, b, c)) { d.add(p[0]); d.add(p[1]); d.add(p[2]); d.add(nx); d.add(ny); d.add(nz) }
    }
    fun quad(a: FloatArray, b: FloatArray, c: FloatArray, e: FloatArray) { tri(a, b, c); tri(a, c, e) }
    fun build() = Solid(d.toFloatArray())
    val empty get() = d.isEmpty()

    fun box(cx: Float, cy: Float, cz: Float, sx: Float, sy: Float, sz: Float) {
        val x0 = cx - sx / 2; val x1 = cx + sx / 2; val y0 = cy - sy / 2; val y1 = cy + sy / 2; val z0 = cz - sz / 2; val z1 = cz + sz / 2
        fun p(x: Float, y: Float, z: Float) = floatArrayOf(x, y, z)
        quad(p(x0, y1, z0), p(x0, y1, z1), p(x1, y1, z1), p(x1, y1, z0))
        quad(p(x0, y0, z0), p(x1, y0, z0), p(x1, y0, z1), p(x0, y0, z1))
        quad(p(x0, y0, z1), p(x1, y0, z1), p(x1, y1, z1), p(x0, y1, z1))
        quad(p(x0, y0, z0), p(x0, y1, z0), p(x1, y1, z0), p(x1, y0, z0))
        quad(p(x1, y0, z0), p(x1, y1, z0), p(x1, y1, z1), p(x1, y0, z1))
        quad(p(x0, y0, z0), p(x0, y0, z1), p(x0, y1, z1), p(x0, y1, z0))
    }

    /** A cone or cylinder along y, centred at (cx, cz): radius r0 at y0, r1 at y1. */
    fun tube(r0: Float, r1: Float, y0: Float, y1: Float, n: Int = 16, cx: Float = 0f, cz: Float = 0f, caps: Boolean = true) {
        for (i in 0 until n) {
            val a = 2 * PI.toFloat() * i / n; val b = 2 * PI.toFloat() * (i + 1) / n
            val p0 = floatArrayOf(cx + r0 * cos(a), y0, cz + r0 * sin(a)); val p1 = floatArrayOf(cx + r0 * cos(b), y0, cz + r0 * sin(b))
            val q0 = floatArrayOf(cx + r1 * cos(a), y1, cz + r1 * sin(a)); val q1 = floatArrayOf(cx + r1 * cos(b), y1, cz + r1 * sin(b))
            tri(p0, q0, q1); tri(p0, q1, p1)
            if (caps) { tri(floatArrayOf(cx, y1, cz), q1, q0); tri(floatArrayOf(cx, y0, cz), p0, p1) }
        }
    }

    /** A cylinder between two points (rails, pipes, posts). */
    fun rod(a: FloatArray, b: FloatArray, r: Float, n: Int = 6) {
        val ax = floatArrayOf(b[0] - a[0], b[1] - a[1], b[2] - a[2])
        val l = sqrt(ax[0] * ax[0] + ax[1] * ax[1] + ax[2] * ax[2]); if (l < 1e-6f) return
        for (k in 0..2) ax[k] /= l
        val up = if (kotlin.math.abs(ax[1]) < 0.9f) floatArrayOf(0f, 1f, 0f) else floatArrayOf(1f, 0f, 0f)
        val u = cross(ax, up).let { norm(it) }; val v = cross(ax, u)
        for (i in 0 until n) {
            val t0 = 2 * PI.toFloat() * i / n; val t1 = 2 * PI.toFloat() * (i + 1) / n
            fun ring(c: FloatArray, t: Float) = floatArrayOf(c[0] + r * (cos(t) * u[0] + sin(t) * v[0]), c[1] + r * (cos(t) * u[1] + sin(t) * v[1]), c[2] + r * (cos(t) * u[2] + sin(t) * v[2]))
            quad(ring(a, t0), ring(b, t0), ring(b, t1), ring(a, t1))
        }
    }

    /** A round ball (an icosphere, 80 triangles), stretched by sy (an egg when sy > 1). */
    fun ball(r: Float, cx: Float = 0f, cy: Float = 0f, cz: Float = 0f, sy: Float = 1f) {
        val t = (1f + sqrt(5f)) / 2f
        val v = arrayOf(
            floatArrayOf(-1f, t, 0f), floatArrayOf(1f, t, 0f), floatArrayOf(-1f, -t, 0f), floatArrayOf(1f, -t, 0f),
            floatArrayOf(0f, -1f, t), floatArrayOf(0f, 1f, t), floatArrayOf(0f, -1f, -t), floatArrayOf(0f, 1f, -t),
            floatArrayOf(t, 0f, -1f), floatArrayOf(t, 0f, 1f), floatArrayOf(-t, 0f, -1f), floatArrayOf(-t, 0f, 1f))
        val f = intArrayOf(0, 11, 5, 0, 5, 1, 0, 1, 7, 0, 7, 10, 0, 10, 11, 1, 5, 9, 5, 11, 4, 11, 10, 2, 10, 7, 6, 7, 1, 8,
            3, 9, 4, 3, 4, 2, 3, 2, 6, 3, 6, 8, 3, 8, 9, 4, 9, 5, 2, 4, 11, 6, 2, 10, 8, 6, 7, 9, 8, 1)
        fun mid(a: FloatArray, b: FloatArray) = norm(floatArrayOf((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, (a[2] + b[2]) / 2))
        fun out(p: FloatArray) = floatArrayOf(cx + p[0] * r, cy + p[1] * r * sy, cz + p[2] * r)
        var i = 0
        while (i < f.size) {
            val a = norm(v[f[i]]); val b = norm(v[f[i + 1]]); val c = norm(v[f[i + 2]])
            val ab = mid(a, b); val bc = mid(b, c); val ca = mid(c, a)
            for (t3 in arrayOf(arrayOf(a, ab, ca), arrayOf(b, bc, ab), arrayOf(c, ca, bc), arrayOf(ab, bc, ca))) tri(out(t3[0]), out(t3[1]), out(t3[2]))
            i += 3
        }
    }

    /** A ring lying flat (around y). */
    fun torus(big: Float, small: Float, n: Int = 20, m: Int = 6, cy: Float = 0f) {
        fun p(i: Int, j: Int): FloatArray {
            val a = 2 * PI.toFloat() * i / n; val b = 2 * PI.toFloat() * j / m
            val rr = big + small * cos(b)
            return floatArrayOf(rr * cos(a), cy + small * sin(b), rr * sin(a))
        }
        for (i in 0 until n) for (j in 0 until m) quad(p(i, j), p(i, j + 1), p(i + 1, j + 1), p(i + 1, j))
    }

    /** A flat ribbon following a path, half-width w, raised by dy (floors of connectors, water curtains). */
    fun ribbon(px: FloatArray, py: FloatArray, pz: FloatArray, from: Int, to: Int, w: Float, dy: Float = 0f) {
        for (k in from until to) {
            val a = side(px, pz, k); val b = side(px, pz, k + 1)
            val a0 = floatArrayOf(px[k] - a[0] * w, py[k] + dy, pz[k] - a[1] * w); val a1 = floatArrayOf(px[k] + a[0] * w, py[k] + dy, pz[k] + a[1] * w)
            val b0 = floatArrayOf(px[k + 1] - b[0] * w, py[k + 1] + dy, pz[k + 1] - b[1] * w); val b1 = floatArrayOf(px[k + 1] + b[0] * w, py[k + 1] + dy, pz[k + 1] + b[1] * w)
            quad(a0, b0, b1, a1); quad(a0, a1, b1, b0)
        }
    }

    /** A ribbon whose half-width follows the run's own width at each point (route.wd / 2). */
    fun ribbonW(px: FloatArray, py: FloatArray, pz: FloatArray, from: Int, to: Int, wd: FloatArray, dy: Float = 0f) {
        for (k in from until to) {
            val a = side(px, pz, k); val b = side(px, pz, k + 1); val wa = wd[k] / 2; val wb = wd[k + 1] / 2
            val a0 = floatArrayOf(px[k] - a[0] * wa, py[k] + dy, pz[k] - a[1] * wa); val a1 = floatArrayOf(px[k] + a[0] * wa, py[k] + dy, pz[k] + a[1] * wa)
            val b0 = floatArrayOf(px[k + 1] - b[0] * wb, py[k + 1] + dy, pz[k + 1] - b[1] * wb); val b1 = floatArrayOf(px[k + 1] + b[0] * wb, py[k + 1] + dy, pz[k + 1] + b[1] * wb)
            quad(a0, b0, b1, a1); quad(a0, a1, b1, b0)
        }
    }
    /** Two rails at the run's own width at each point. */
    fun railsW(px: FloatArray, py: FloatArray, pz: FloatArray, from: Int, to: Int, wd: FloatArray, r: Float, dy: Float) {
        var k = from
        while (k < to) {
            val n = minOf(to, k + 2)
            val a = side(px, pz, k); val b = side(px, pz, n)
            for (sgn in intArrayOf(-1, 1)) rod(floatArrayOf(px[k] + sgn * a[0] * wd[k] / 2, py[k] + dy, pz[k] + sgn * a[1] * wd[k] / 2), floatArrayOf(px[n] + sgn * b[0] * wd[n] / 2, py[n] + dy, pz[n] + sgn * b[1] * wd[n] / 2), r, 5)
            k = n
        }
    }

    /** Two rails along a path at the designed half-width (the connector's sides; the width never changes). */
    fun rails(px: FloatArray, py: FloatArray, pz: FloatArray, from: Int, to: Int, w: Float, r: Float, dy: Float) {
        var k = from
        while (k < to) {
            val n = minOf(to, k + 2)
            val a = side(px, pz, k); val b = side(px, pz, n)
            for (sgn in intArrayOf(-1, 1)) rod(floatArrayOf(px[k] + sgn * a[0] * w, py[k] + dy, pz[k] + sgn * a[1] * w), floatArrayOf(px[n] + sgn * b[0] * w, py[n] + dy, pz[n] + sgn * b[1] * w), r, 5)
            k = n
        }
    }

    companion object {
        fun cross(a: FloatArray, b: FloatArray) = floatArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
        fun norm(a: FloatArray): FloatArray { val l = sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]).coerceAtLeast(1e-9f); return floatArrayOf(a[0] / l, a[1] / l, a[2] / l) }
        /** The sideways direction (x, z) of a path at point k. */
        fun side(px: FloatArray, pz: FloatArray, k: Int): FloatArray {
            val i = minOf(k, px.size - 2).coerceAtLeast(0); val j = i + 1
            var dx = px[j] - px[i]; var dz = pz[j] - pz[i]
            val l = sqrt(dx * dx + dz * dz)
            if (l < 1e-5f) return floatArrayOf(1f, 0f)
            dx /= l; dz /= l
            return floatArrayOf(-dz, dx)
        }
    }
}

/** The one lit shader everything uses: a colour, a glow, and see-through for ghosts. */
class Shade {
    private var prog = 0
    private var uM = 0; private var uMv = 0; private var uC = 0; private var uE = 0; private var uA = 0; private var uSp = 0; private var aP = 0; private var aN = 0
    private val mvp = FloatArray(16); private val mv = FloatArray(16)

    fun init() {
        prog = program(
            "uniform mat4 m; uniform mat4 mv; attribute vec3 p; attribute vec3 n; varying vec3 vn; void main(){ vn=(mv*vec4(n,0.0)).xyz; gl_Position=m*vec4(p,1.0); }",
            "precision mediump float; uniform vec3 c; uniform vec3 em; uniform float a; uniform float sp; varying vec3 vn; void main(){ vec3 N=normalize(vn); float l=abs(dot(N,normalize(vec3(0.3,0.8,0.5)))); float rim=pow(1.0-abs(N.z),2.0); float spec=pow(max(0.0,dot(N,normalize(vec3(0.2,0.6,0.8)))),24.0); float sa=max(a,spec*sp); vec3 col=c*(0.32+0.68*l)*a+em*(0.4+1.2*rim)*a+vec3(spec*sp); gl_FragColor=vec4(col,sa); }")
        uM = GLES20.glGetUniformLocation(prog, "m"); uMv = GLES20.glGetUniformLocation(prog, "mv")
        uC = GLES20.glGetUniformLocation(prog, "c"); uE = GLES20.glGetUniformLocation(prog, "em"); uA = GLES20.glGetUniformLocation(prog, "a"); uSp = GLES20.glGetUniformLocation(prog, "sp")
        aP = GLES20.glGetAttribLocation(prog, "p"); aN = GLES20.glGetAttribLocation(prog, "n")
    }

    /** Draws a mesh with a model matrix, under the camera's view and projection. */
    fun draw(s: Solid?, model: FloatArray, view: FloatArray, proj: FloatArray, c: FloatArray, em: FloatArray = NONE, a: Float = 1f, spec: Float = 0.55f) {
        if (s == null || s.count == 0) return
        GLES20.glUseProgram(prog)
        Matrix.multiplyMM(mv, 0, view, 0, model, 0)
        Matrix.multiplyMM(mvp, 0, proj, 0, mv, 0)
        GLES20.glUniformMatrix4fv(uM, 1, false, mvp, 0); GLES20.glUniformMatrix4fv(uMv, 1, false, mv, 0)
        GLES20.glUniform3f(uC, c[0], c[1], c[2]); GLES20.glUniform3f(uE, em[0], em[1], em[2]); GLES20.glUniform1f(uA, a); GLES20.glUniform1f(uSp, spec)
        s.buf.position(0); GLES20.glVertexAttribPointer(aP, 3, GLES20.GL_FLOAT, false, 24, s.buf)
        s.buf.position(3); GLES20.glVertexAttribPointer(aN, 3, GLES20.GL_FLOAT, false, 24, s.buf)
        GLES20.glEnableVertexAttribArray(aP); GLES20.glEnableVertexAttribArray(aN)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLES, 0, s.count)
        GLES20.glDisableVertexAttribArray(aP); GLES20.glDisableVertexAttribArray(aN)
    }

    companion object {
        val NONE = floatArrayOf(0f, 0f, 0f)
        fun program(vs: String, fs: String): Int {
            fun sh(type: Int, src: String) = GLES20.glCreateShader(type).also { GLES20.glShaderSource(it, src); GLES20.glCompileShader(it) }
            val p = GLES20.glCreateProgram()
            GLES20.glAttachShader(p, sh(GLES20.GL_VERTEX_SHADER, vs)); GLES20.glAttachShader(p, sh(GLES20.GL_FRAGMENT_SHADER, fs))
            GLES20.glLinkProgram(p)
            return p
        }
    }
}

/** Colours (linear-ish RGB 0..1). Pub theme: brass, dark wood, stained glass. */
object Pal {
    val brass = floatArrayOf(0.85f, 0.64f, 0.28f)
    val brassGlow = floatArrayOf(0.25f, 0.16f, 0.04f)
    val wood = floatArrayOf(0.42f, 0.24f, 0.12f)
    val darkWood = floatArrayOf(0.22f, 0.12f, 0.06f)
    val glassRed = floatArrayOf(0.85f, 0.2f, 0.25f)
    val glassGreen = floatArrayOf(0.2f, 0.65f, 0.35f)
    val beer = floatArrayOf(0.95f, 0.62f, 0.12f)
    val foam = floatArrayOf(0.98f, 0.95f, 0.86f)
    val water = floatArrayOf(0.55f, 0.8f, 0.95f)
    val white = floatArrayOf(1f, 1f, 1f)
    val black = floatArrayOf(0.03f, 0.03f, 0.04f)
    val ghost = floatArrayOf(0.5f, 0.95f, 1f)
    val warn = floatArrayOf(1f, 0.69f, 0.13f)
    val pink = floatArrayOf(1f, 0.24f, 0.5f)
    /** Ten marble colours, easy to tell apart. */
    val marbles = arrayOf(
        floatArrayOf(0.95f, 0.25f, 0.3f), floatArrayOf(0.2f, 0.55f, 1f), floatArrayOf(0.15f, 0.8f, 0.4f), floatArrayOf(1f, 0.78f, 0.15f),
        floatArrayOf(0.7f, 0.35f, 0.95f), floatArrayOf(1f, 0.5f, 0.1f), floatArrayOf(0.1f, 0.85f, 0.85f), floatArrayOf(0.95f, 0.45f, 0.75f),
        floatArrayOf(0.85f, 0.88f, 0.92f), floatArrayOf(0.45f, 0.3f, 0.15f))
    fun hex(c: FloatArray): Int = android.graphics.Color.rgb((c[0] * 255).toInt(), (c[1] * 255).toInt(), (c[2] * 255).toInt())
}
