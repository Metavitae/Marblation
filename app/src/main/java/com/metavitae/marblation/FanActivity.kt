package com.metavitae.marblation

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.metavitae.marblation.engine.Marble
import com.metavitae.marblation.engine.Race
import com.metavitae.marblation.engine.Route
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.cos
import kotlin.math.sin

/**
 * The fan's phone (founder: no betting): pick a marble and name it, then watch the race the 8T built, in 3D, with
 * the commentators. Works on any phone; needs no Google AR. Finds the 8T over the bar's wifi.
 */
class FanActivity : Activity(), GLSurfaceView.Renderer {
    private val ui = Handler(Looper.getMainLooper())
    private lateinit var link: Link
    private lateinit var door: NightlifeDoor
    private lateinit var share: ScreenShare
    private lateinit var status: TextView; private lateinit var bubble: TextView; private lateinit var picker: LinearLayout; private lateinit var place: TextView
    private lateinit var nameBox: EditText
    private lateinit var codeBox: EditText
    private var checking = false
    private var chosen = -1
    private var lastHello = 0L
    private val stage = Stage()
    @Volatile private var race: Race? = null
    @Volatile private var clockAt = 0L; @Volatile private var clockT = 0f
    private var talk: Talk? = null
    private lateinit var music: Music
    private val view = FloatArray(16); private val proj = FloatArray(16)
    private var w = 1; private var h = 1
    private val look = floatArrayOf(0f, 0.8f, 0f); private val eye = floatArrayOf(1f, 1.6f, 1f)
    private val es get() = Prefs.spanish(this)
    private var nextSfx = 0; private var lastClinkMs = 0L
    private var raceTheme = com.metavitae.marblation.engine.Theme.PUB

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        music = Music(this)
        link = Link(this)
        link.onMessage = { p, _ -> ui.post { onLink(p) } }
        door = NightlifeDoor(this, ForNightlife.GAME) { Diary.note(this, it) }.apply { phone = "Fan " + "ABCDEFGHJKLMNPQRSTUVWXYZ".random() + (2..9).random() }
        share = ScreenShare(door)
        val root = FrameLayout(this)
        root.addView(GLSurfaceView(this).apply { setEGLContextClientVersion(2); setEGLConfigChooser(8, 8, 8, 8, 16, 0); setRenderer(this@FanActivity) })
        val m = Look.dpi(this, 16f)
        status = Look.text(this, "", 13f).apply { background = Look.glass(this@FanActivity, 14f); setPadding(Look.dpi(context, 12f), Look.dpi(context, 8f), Look.dpi(context, 12f), Look.dpi(context, 8f)) }
        root.addView(status, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { setMargins(m, Look.dpi(this@FanActivity, 40f), m, 0) })
        place = Look.text(this, "", 15f, true).apply { background = Look.glass(this@FanActivity, 14f); setPadding(Look.dpi(context, 12f), Look.dpi(context, 8f), Look.dpi(context, 12f), Look.dpi(context, 8f)); visibility = View.GONE }
        root.addView(place, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { setMargins(m, Look.dpi(this@FanActivity, 40f), Look.dpi(this@FanActivity, 80f), 0) })
        // the fan's own switch for the commentators (founder 2026-11-16); music and sounds stay
        val voiceBtn = Look.button(this, if (Prefs.voices(this)) "🔊" else "🔇") {}.apply { minHeight = 0; textSize = 15f; setPadding(Look.dpi(context, 14f), Look.dpi(context, 8f), Look.dpi(context, 14f), Look.dpi(context, 8f)) }
        voiceBtn.setOnClickListener { val on = !Prefs.voices(this); Prefs.set(this, "voices", on); voiceBtn.text = if (on) "🔊" else "🔇"; if (!on) { talk?.silenceNow(); music.duck = 1f }
            say(if (on) (if (es) "Comentaristas: hablan" else "Commentators: on") else (if (es) "Comentaristas callados · la música sigue" else "Commentators silent · the music plays on")) }
        root.addView(voiceBtn, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Look.dpi(this, 48f), Gravity.TOP or Gravity.END).apply { setMargins(m, Look.dpi(this@FanActivity, 40f), m, 0) })
        bubble = Look.text(this, "", 14f).apply { background = Look.glass(this@FanActivity, 16f, 0x38FF3D7F, 0x99FF3D7F.toInt()); setPadding(Look.dpi(context, 12f), Look.dpi(context, 10f), Look.dpi(context, 12f), Look.dpi(context, 10f)); visibility = View.GONE }
        root.addView(bubble, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP).apply { setMargins(m, Look.dpi(this@FanActivity, 92f), m, 0) })

        // the picker: ten marbles, pick one, give it a name
        picker = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Look.glass(this@FanActivity, 20f, Look.PANEL, Look.RIM); setPadding(m, m, m, m) }
        picker.addView(Look.text(this, if (es) "Elige tu canica" else "Pick your marble", 20f, true))
        picker.addView(Look.text(this, if (es) "Nada de apuestas: nomás porras." else "No betting. Just cheering.", 13f, false, 0xCCFFFFFF.toInt()))
        val grid = GridLayout(this).apply { columnCount = 2 }
        for (i in 0 until 10) {
            val n = if (es) Marble.PUB_ES[i] else Marble.PUB_EN[i]
            val chip = Look.button(this, n) { choose(i) }.apply { textSize = 14f; minHeight = Look.dpi(context, 44f); tag = i
                setCompoundDrawablesRelativeWithIntrinsicBounds(GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Pal.hex(Pal.marbles[i])); setSize(Look.dpi(context, 14f), Look.dpi(context, 14f)) }, null, null, null)
                compoundDrawablePadding = Look.dpi(context, 8f) }
            grid.addView(chip, GridLayout.LayoutParams(GridLayout.spec(i / 2), GridLayout.spec(i % 2, 1f)).apply { width = 0; setMargins(Look.dpi(this@FanActivity, 4f), Look.dpi(this@FanActivity, 4f), Look.dpi(this@FanActivity, 4f), Look.dpi(this@FanActivity, 4f)) })
        }
        picker.addView(grid, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@FanActivity, 12f) })
        nameBox = EditText(this).apply { hint = if (es) "Ponle nombre (opcional)" else "Give it a name (optional)"; setHintTextColor(0x99FFFFFF.toInt()); setTextColor(0xFFFFFFFF.toInt()); inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS; background = Look.glass(this@FanActivity, 14f); setPadding(m, m / 2 + 4, m, m / 2 + 4); filters = arrayOf(android.text.InputFilter.LengthFilter(18)) }
        picker.addView(nameBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@FanActivity, 12f) })
        // the bar's player code (Nightlife's rules, 12-02), as in Beerfly: optional, empty at home; with it, this phone's
        // screen can take its turn on the bar's TVs. Kept for the bar day (to 06:00), so it is asked once a night.
        picker.addView(Look.text(this, if (es) "¿Noche de bar? El código que da el MC (vacío en casa)" else "Bar night? The code the MC gives you (leave it empty at home)", 13f, false, 0xCCFFFFFF.toInt()),
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@FanActivity, 12f) })
        codeBox = EditText(this).apply { setText(Prefs.barCode(this@FanActivity)); hint = "K7RM"; setSingleLine(); gravity = Gravity.CENTER; textSize = 18f; letterSpacing = 0.3f
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
            filters = arrayOf(android.text.InputFilter.AllCaps(), android.text.InputFilter.LengthFilter(6))
            setHintTextColor(0x55FFFFFF); setTextColor(0xFFFFFFFF.toInt()); background = Look.glass(this@FanActivity, 14f); setPadding(m, m / 2, m, m / 2) }
        picker.addView(codeBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@FanActivity, 6f) })
        picker.addView(Look.button(this, if (es) "Esa es la mía" else "That's mine", main = true) { send() }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@FanActivity, 16f) })
        root.addView(picker, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM).apply { setMargins(m, 0, m, Look.dpi(this@FanActivity, 24f)) })
        setContentView(root)
        ui.post(watchdog)
    }

    private fun choose(i: Int) {
        chosen = i
        for (k in 0 until 10) picker.findViewWithTag<TextView>(k)?.background = if (k == i) Look.glass(this, 18f, 0x40FF3D7F, Look.HOT) else Look.glass(this, 18f)
        music.clink(0.5f)
    }
    private fun send() {
        if (chosen < 0) { say(if (es) "Primero toca una canica." else "Tap a marble first."); return }
        if (checking) return
        val code = codeBox.text.toString().uppercase().replace(" ", "")
        if (code.isNotEmpty() && (code.length != 4 || code.any { it !in Prefs.CODE_CHARS })) {
            codeBox.error = if (es) "4 letras o números, como los dijo el MC" else "4 letters or numbers, as the MC said them"; return
        }
        if (code.isEmpty() || code == Prefs.barCode(this)) { Prefs.setBarCode(this, code); picked(); return }
        // a new code: ask the bar's door if it is tonight's; no door (home, offline, older Nightlife) = accepted as typed
        checking = true; say(if (es) "Revisando el código…" else "Checking the code…")
        Thread { val ok = door.checkCode(code); ui.post { checking = false
            if (ok == false) { Diary.note(this, "CODE $code refused by Nightlife"); codeBox.error = if (es) "Ese no es el código de hoy en este bar" else "That isn't tonight's code at this bar"; say(if (es) "Pídele al MC el código de hoy." else "Ask the MC for tonight's code."); return@post }
            Diary.note(this, "CODE $code " + (if (ok == true) "checked with Nightlife" else "accepted as typed (no door answered)") + ", good until 06:00")
            Prefs.setBarCode(this, code); picked() } }.apply { isDaemon = true; start() }
    }
    private fun picked() {
        val n = nameBox.text.toString().replace(Regex("[|:,;]"), " ").trim()
        link.reply("PICK", "$chosen", n)
        door.phone = n.ifEmpty { if (es) Marble.PUB_ES[chosen] else Marble.PUB_EN[chosen] }   // this phone's name on the TVs' turn list
        say(if (es) "¡Listo! Ahora mira la carrera aquí." else "Done! Now watch the race right here.")
        picker.animate().alpha(0f).translationY(40f).setDuration(220).withEndAction { picker.visibility = View.GONE }.start()
    }

    private fun say(s: String) { bubble.text = s; bubble.visibility = View.VISIBLE; ui.removeCallbacks(hide); ui.postDelayed(hide, 5000) }
    private val hide = Runnable { bubble.visibility = View.GONE }

    private val watchdog = object : Runnable { override fun run() {
        val ago = System.currentTimeMillis() - lastHello
        if (race == null) status.text = if (ago < 5000) (if (es) "Conectado a la pista" else "Connected to the track") else (if (es) "Buscando el teléfono de la pista en este wifi…" else "Looking for the track's phone on this wifi…")
        ui.postDelayed(this, 1000)
    } }

    private fun onLink(p: List<String>) {
        when (p.getOrNull(1)) {
            "HELLO" -> lastHello = System.currentTimeMillis()
            "RACE" -> if (p.size >= 4) {
                val seed = p[2].toLongOrNull() ?: return
                val th = p.getOrNull(8)?.let { k -> runCatching { com.metavitae.marblation.engine.Theme.valueOf(k) }.getOrNull() } ?: com.metavitae.marblation.engine.Theme.PUB
                if (stage.theme != th) stage.setTheme(th); music.theme = th; raceTheme = th
                val field = Marble.field(seed, p.getOrNull(7)?.let { k -> runCatching { Marble.Kind.valueOf(k) }.getOrNull() } ?: Marble.Kind.MIXED, th)
                p.getOrNull(4)?.split(',')?.forEach { kv -> val a = kv.split(':'); val id = a.getOrNull(0)?.toIntOrNull(); if (id != null && id in 0..9 && (a.getOrNull(1) ?: "").isNotEmpty()) field[id].fanName = a[1] }
                val rc = Race(Route(Route.decode(p[3]), p.getOrNull(5) == "1", p.getOrNull(6)?.toIntOrNull() ?: 1), field, seed)
                nextSfx = 0
                race = rc; clockAt = System.currentTimeMillis(); clockT = 0f
                picker.visibility = View.GONE; place.visibility = View.VISIBLE
                status.text = if (es) "¡Arrancan!" else "They're off!"
                talk?.shutdown()
                talk = Talk(this, es, Prefs.spicy(this), raceTheme).also { it.onLine = { who, text -> ui.post { say(who.name + "  " + text); if (Prefs.voices(this)) music.duck = 0.35f; Diary.note(this, "SAY " + (if (Prefs.voices(this)) "" else "(silent) ") + who.name + "  " + text) } }; it.onRitual = { ui.post { music.excited = true; music.drumRoll() } } }
                ui.postDelayed({ race?.let { r -> talk?.start(r, chosen, if (chosen >= 0) r.marbles[chosen].name(es) else "") } }, 400)
                music.excited = false; if (Prefs.music(this)) music.startTune(); music.barrel()
                ui.post(tick)
                // this phone's own screen can go to the bar's TVs, taking turns with the others
                if (Prefs.barCode(this).isNotEmpty()) door.offer(p.getOrNull(9)?.takeIf { it.isNotEmpty() } ?: door.beaconMatch ?: ForNightlife.ownMatch(seed))
            }
            "CLOCK" -> { val t = p.getOrNull(3)?.toFloatOrNull() ?: return; val mine = now(); if (kotlin.math.abs(mine - t) > 0.25f) { clockT = t; clockAt = System.currentTimeMillis() } }
            "DONE" -> {}
        }
    }
    private fun now() = clockT + (System.currentTimeMillis() - clockAt) / 1000f

    private val tick = object : Runnable { override fun run() {
        val r = race ?: return
        val t = now()
        talk?.tick(t)
        if (talk?.speaking != true) music.duck = 1f
        while (nextSfx < r.events.size && r.events[nextSfx].t <= t) { val e = r.events[nextSfx++]; when (e.type) {
            Race.Ev.CLINK -> { val n = System.currentTimeMillis(); if (n - lastClinkMs > 90) { lastClinkMs = n; music.clink((0.15f + e.c / 100f * 0.7f).coerceAtMost(0.85f)) } }
            Race.Ev.LAUNCH -> music.sneeze(); Race.Ev.SPLASH -> music.splash(); Race.Ev.MUGS -> music.magic(); Race.Ev.FINISH -> music.lastOrdersBell(); else -> {} }
            if (e.type == Race.Ev.LEAD_CHANGE && e.a == chosen) door.moment() }   // my marble takes the lead: my screen to the TVs
        val pl = r.placesAt(t)
        val mine = if (chosen >= 0) pl.indexOf(chosen) + 1 else 0
        place.text = (if (mine > 0) (if (es) "Tu canica: $mine°" else "Your marble: ${ord(mine)}") else (if (es) "1° " else "1st ") + r.marbles[pl[0]].name(es))
        if (t < r.duration + 1f) ui.postDelayed(this, 50) else {
            val win = r.order[0]
            status.text = (if (es) "Ganó " else "Winner: ") + r.marbles[win].name(es) + (if (win == chosen) (if (es) " · ¡la tuya!" else " · yours!") else "")
            ui.postDelayed({ music.stopTune() }, 5000)
            door.stopOffer()   // the track's phone shows the end and frees the TVs
        }
    } }
    private fun ord(n: Int) = when (n) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; else -> "${n}th" }

    override fun onResume() { super.onResume(); link.open(); door.open() }
    override fun onPause() { super.onPause(); talk?.stop(); music.stopTune(); door.stopOffer() }
    override fun onDestroy() { super.onDestroy(); link.close(); door.close(); share.close(); talk?.shutdown(); music.release() }

    // ---------- 3D: the race seen by a camera that follows the leading pack (the start of the TV angles) ----------
    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) { GLES20.glClearColor(0.09f, 0.055f, 0.035f, 1f); stage.init() }
    override fun onSurfaceChanged(g: GL10?, width: Int, height: Int) { w = width; h = height; GLES20.glViewport(0, 0, w, h); stage.shade.setEnv(0, null, w, h) }
    override fun onDrawFrame(g: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val r = race ?: return
        val t = now().coerceAtMost(r.duration)
        stage.buildRoute(r.route)
        // follow the middle of the first three, from a slowly turning angle
        val s = r.frame(t); val pl = r.placesAt(t)
        var cx = 0f; var cy = 0f; var cz = 0f
        for (k in 0 until 3) { val p = r.route.at(s[pl[k]], 0f); cx += p[0] / 3; cy += p[1] / 3; cz += p[2] / 3 }
        look[0] += (cx - look[0]) * 0.06f; look[1] += (cy - look[1]) * 0.06f; look[2] += (cz - look[2]) * 0.06f
        val a = t * 0.18f
        val ex = look[0] + 0.85f * cos(a); val ez = look[2] + 0.85f * sin(a); val ey = look[1] + 0.45f
        eye[0] += (ex - eye[0]) * 0.05f; eye[1] += (ey - eye[1]) * 0.05f; eye[2] += (ez - eye[2]) * 0.05f
        Matrix.setLookAtM(view, 0, eye[0], eye[1], eye[2], look[0], look[1], look[2], 0f, 1f, 0f)
        Matrix.perspectiveM(proj, 0, 55f, w / h.toFloat(), 0.03f, 60f)
        stage.gateUp = (t / 0.8f).coerceIn(0f, 1f)
        for (p in r.route.pieces) stage.drawPiece(p, view, proj)
        stage.drawConnectors(view, proj, preview = false)
        stage.drawFloaters(view, proj, System.currentTimeMillis() % 1_000_000L / 1000f); stage.drawSpectacle(view, proj, System.currentTimeMillis() % 1_000_000L / 1000f, r, t)
        stage.drawMarbles(r, t, view, proj, eye, picked = chosen)
        share.after(w, h)
    }
}
