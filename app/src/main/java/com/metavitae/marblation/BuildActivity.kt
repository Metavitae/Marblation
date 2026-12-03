package com.metavitae.marblation

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.google.ar.core.Anchor
import com.google.ar.core.AugmentedImage
import com.google.ar.core.AugmentedImageDatabase
import com.google.ar.core.Pose
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Coordinates2d
import com.google.ar.core.DepthPoint
import com.google.ar.core.HitResult
import com.google.ar.core.Plane
import com.google.ar.core.Point
import com.google.ar.core.Session
import com.google.ar.core.TrackingState
import com.metavitae.marblation.engine.Marble
import com.metavitae.marblation.engine.Piece
import com.metavitae.marblation.engine.Race
import com.metavitae.marblation.engine.Route
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

/**
 * The 8T: build the bar's own track by pointing at real places (ghost preview + drift check, founder Nov 16),
 * then race ten googly-eyed marbles through it, with the commentators speaking.
 */
class BuildActivity : Activity(), GLSurfaceView.Renderer {
    // ---------- what has been placed ----------
    private class Spot(var placed: Route.Placed, var anchor: Anchor?, val wall: FloatArray?, val offset: FloatArray, var t0: FloatArray, var drifted: Boolean = false) {
        var last = t0.clone(); var lastAt = System.currentTimeMillis(); var why = ""
    }
    private val spots = ArrayList<Spot>()
    private var family: Piece = Piece.START
    private var replacing = -1
    private var yawNudge = 0f; private var heightNudge = 0f; private var scaleNudge = 1f
    private var raceAnywayUntil = 0L
    // a loop (founder, Nov 16): the last piece connects back to the start line, and the race runs laps
    private var loop = false; private var laps = 1; private var loopHinted = false
    private lateinit var loopCycle: CycleButton; private lateinit var kindCycle: CycleButton
    private var nudgeMode = 0
    private lateinit var voiceBtn: TextView
    // mixed or a weight class (founder, Nov 16)
    private var kind = Marble.Kind.MIXED
    private fun hasStart() = spots.any { it.placed.piece == Piece.START }
    // ---------- the place's memory (founder, Nov 16): save a track per bar; next visit, recognise the place ----------
    private var arConfig: Config? = null
    private val markerPose = HashMap<String, Pose>(); private val markerAt = HashMap<String, Long>()
    @Volatile private var pendingLoad: Tracks.Saved? = null
    private var loadStartedAt = 0L
    @Volatile private var loadByStart = false
    @Volatile private var markMode = false
    @Volatile private var captureRequest = false
    private var saving: Pair<String, String>? = null
    private var savingAt = 0L
    private var placeBitmap: android.graphics.Bitmap? = null; private var placeWidth = 0f
    // founder 12-02 route 2: TWO pictures per room; the track's turn comes from the line between them (a small picture alone tilts it)
    private var pic2Bitmap: android.graphics.Bitmap? = null; private var pic2Width = 0f
    @Volatile private var twoPics = false           // this room is remembered by two pictures
    @Volatile private var teachSecond = false       // the second picture is being photographed/learned
    private val steadyAt = HashMap<String, Long>(); private val seenRun = HashMap<String, Int>()
    /** a room frame from two pictures: at picture 1, its x axis level and pointing at picture 2 */
    private fun pairRef(a: Pose, b: Pose): Pose {
        val dx = b.tx() - a.tx(); val dz = b.tz() - a.tz(); val th = kotlin.math.atan2(-dz, dx)
        return Pose(a.translation, floatArrayOf(0f, kotlin.math.sin(th / 2f), 0f, kotlin.math.cos(th / 2f)))
    }
    private fun flat(a: Pose, b: Pose) = kotlin.math.hypot(b.tx() - a.tx(), b.tz() - a.tz())
    private lateinit var saveBtn: TextView; private lateinit var fallbackBtn: TextView
    private lateinit var keepBtn: TextView; private lateinit var removeBtn: TextView; private lateinit var cancelBtn: TextView

    private lateinit var gl: GLSurfaceView
    private lateinit var overlay: Labels
    private lateinit var counter: TextView; private lateinit var bubble: TextView; private lateinit var picked: TextView
    private lateinit var setBtn: TextView; private lateinit var raceBtn: TextView; private lateinit var testBtn: TextView
    private lateinit var tray: LinearLayout; private lateinit var nudges: LinearLayout
    // the two pages of the track screen (founder 12-03, route 3): Build (pieces, Set it, arrows) and Race (kind, laps, Test roll, Race!)
    private lateinit var bottom: LinearLayout; private lateinit var buildBox: LinearLayout; private lateinit var raceBox: LinearLayout
    private lateinit var piecesRow: View; private lateinit var moveRow: LinearLayout; private lateinit var raceInfo: TextView
    private lateinit var buildTab: TextView; private lateinit var raceTab: TextView
    @Volatile private var racePage = false
    private fun setPage(race: Boolean) {
        if (race && replacing >= 0) cancelMove()
        if (race != racePage) { racePage = race; music.tick(); Diary.note(this, "PAGE " + if (race) "Race" else "Build") }
        paintPage()
    }
    /** shows the page's own tray; the Turn/Lift/Size arrows only on Build */
    private fun paintPage() {
        if (!::buildBox.isInitialized) return
        buildBox.visibility = if (racePage) View.GONE else View.VISIBLE
        raceBox.visibility = if (racePage) View.VISIBLE else View.GONE
        if (tray.visibility == View.VISIBLE) nudges.visibility = if (racePage) View.GONE else View.VISIBLE
        // the chosen page: bright white glass and bold; the other one quiet (founder 12-03: two pinks competed with Set it / Race!)
        for ((tab, on) in listOf(buildTab to !racePage, raceTab to racePage)) {
            tab.background = if (on) Look.glass(this, 18f, 0x40FFFFFF, 0xE6FFFFFF.toInt()) else Look.glass(this, 18f)
            tab.alpha = if (on) 1f else 0.7f; tab.paint.isFakeBoldText = on; tab.invalidate()
        }
        refreshCounter(); overlay.postInvalidate()
    }
    private lateinit var results: LinearLayout
    private val familyButtons = HashMap<Piece, MarbleButton>()
    private val ui = Handler(Looper.getMainLooper())

    private var session: Session? = null
    private val stage = Stage()
    private var tex = 0; private var bgProg = 0
    private val quad: FloatBuffer = fb(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); private val uv: FloatBuffer = fb(FloatArray(8))
    private val view = FloatArray(16); private val proj = FloatArray(16); private val uvArr = FloatArray(8)
    private var frames = 0L
    private var w = 1; private var h = 1
    private val camPos = FloatArray(3)
    @Volatile private var aimHit: HitResult? = null
    @Volatile private var aimPlaced: Route.Placed? = null
    @Volatile private var aimWall: FloatArray? = null
    @Volatile private var setRequest = false
    private var searchStart = 0L
    private var route: Route? = null
    private var routeDirty = true
    private var lastRouteBuild = 0L

    // ---------- the room's picture (Beerfly's fix, founder 2026-12-02: "the resolution we had with Beerfly about the anchor image for the rooms") ----------
    // A flat, detailed picture on the room's wall is photographed once when building starts. When the app is left, Google AR
    // loses its map; on return, one steady look at the picture puts the whole track back, kept upright (only its turn comes from
    // the picture). A race keeps running meanwhile (fans and TVs follow it); the track phone shows it again once the picture is seen.
    @Volatile private var roomPic = false            // this room's picture is known (taught now, or from the loaded track)
    @Volatile private var teachStep = false          // the "room's picture" step is on screen
    @Volatile private var teaching = false; private var teachAt = 0L
    @Volatile private var relocating = false; private var relocFrom = 0L
    private var needReloc = false
    @Volatile private var picRef: Pose? = null       // the picture, upright, in Google AR's current map
    private var oldRef: Pose? = null                 // the same, in the map from before the app was left
    @Volatile private var fix: Pose? = null          // old map -> new map, while a race drawn in the old one goes on
    private var picSeen = 0
    private val fixM = FloatArray(16); private val tmpM = FloatArray(16)
    private lateinit var roomBtn: TextView
    private var roomBtnDo: () -> Unit = {}
    // founder 12-02: "adapt to the place's availabilities for markers": its own picture or sign ("place"), or the Marblation card ("card")
    @Volatile private var roomImg = "place"
    @Volatile private var teachImg = "place"
    private var lookDist = 1f                        // how close to stand to see it again, from its size (m)
    /** the picture's pose kept upright: position, and only the turn (yaw) from it (Beerfly, 12-02) */
    private fun upright(p: Pose): Pose { val xa = p.xAxis; val yaw = kotlin.math.atan2(-xa[2], xa[0]); return Pose(p.translation, floatArrayOf(0f, kotlin.math.sin(yaw / 2f), 0f, kotlin.math.cos(yaw / 2f))) }
    private fun showRoomBtn(text: String?, f: () -> Unit = {}) = ui.post { roomBtnDo = f; if (text == null) roomBtn.visibility = View.GONE else { roomBtn.text = text; roomBtn.visibility = View.VISIBLE } }
    private fun distText(d: Float) = if (d < 1f) "%.0f cm".format(d * 100) else "%.1f m".format(d)
    private fun roomThing() = if (twoPics) (if (es) "las dos imágenes del cuarto" else "the room's two pictures") else if (roomImg == "card") (if (es) "la tarjeta de Marblation" else "the Marblation card") else (if (es) "la imagen del cuarto" else "the room's picture")

    // ---- one clean panel over the camera; everything else hides until it closes (founder 12-02: "Screen over screens. No logic of events.")
    private lateinit var panel: LinearLayout; private lateinit var panelTitle: TextView; private lateinit var panelSub: TextView; private lateinit var panelBtns: LinearLayout
    private var hiddenViews: List<View> = emptyList()
    private lateinit var topRow: LinearLayout
    /** while photographing the room's picture: only the square, 📸 and "Other choice" (founder 12-02: "Screen over screens") */
    private fun stepFocus(on: Boolean) = ui.post {
        for (v in listOf<View>(tray, nudges, topRow, counter)) v.visibility = if (on) View.GONE else View.VISIBLE
        snapBtn.visibility = if (on) View.VISIBLE else View.GONE
        if (!on) paintPage()
    }
    private lateinit var snapBtn: TextView
    private fun showPanel(title: String, sub: String, vararg btns: Pair<String, () -> Unit>) = ui.post {
        if (panel.visibility != View.VISIBLE) { hiddenViews = listOf<View>(tray, nudges, results, fallbackBtn, roomBtn, bubble, topRow, counter, overlay, snapBtn).filter { it.visibility == View.VISIBLE }; for (v in hiddenViews) v.visibility = View.GONE }
        panelTitle.text = title; panelSub.text = sub; panelBtns.removeAllViews()
        for ((k, bt) in btns.withIndex()) panelBtns.addView(Look.button(this, bt.first, main = k == 0) { bt.second() }.apply { textSize = 15f },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@BuildActivity, 10f) })
        panel.visibility = View.VISIBLE
    }
    private fun closePanel(restore: Boolean = true) = ui.post { panel.visibility = View.GONE; if (restore) for (v in hiddenViews) if (v !== bubble) v.visibility = View.VISIBLE; hiddenViews = emptyList(); paintPage() }

    /** Step 1 of a new track: what this place has to remember the room by */
    private fun teachRoom() {
        teachStep = true; teaching = false; teachSecond = false; twoPics = false; pic2Bitmap = null; markMode = false; setBtn.text = "Set it"; showRoomBtn(null); stepFocus(false); overlay.postInvalidate()
        Diary.note(this, "ROOM step shown")
        showPanel(if (es) "Paso 1 · cómo recordar este cuarto" else "Step 1 · how to remember this room",
            if (es) "Si sales de la app, el teléfono pierde el cuarto. Elige lo que tiene este lugar: con una mirada, la pista regresa." else "If you leave the app, the phone loses the room. Pick what this place has: one look at it brings the track back.",
            (if (es) "🖼 Un cuadro, póster o letrero" else "🖼 A picture, poster or sign") to { closePanel(); roomChoicePhoto = true; photoStep() },
            (if (es) "🃏 La tarjeta de Marblation, fija en un lugar" else "🃏 The Marblation card, fixed in place") to { closePanel(); roomChoicePhoto = false; cardStep() },
            (if (es) "No hay nada: saltar" else "Nothing here: skip") to { closePanel(); teachStep = false; Diary.note(this, "ROOM skipped"); say(if (es) "WALT  Sin imagen: si sales de la app, se pierde la pista. Empieza con la línea de salida." else "WALT  No picture: leaving the app loses the track. Start with the start line.") })
    }
    private fun photoStep() {
        teachImg = "place"; markMode = true; stepFocus(true); ui.post { snapBtn.text = if (es) "📸 Recordar la imagen 1" else "📸 Remember picture 1" }
        say(if (es) "WALT  Llena el cuadro con algo plano y con detalle (cuadro, póster, menú, letrero) y toca 📸." else "WALT  Fill the square with something flat and detailed (a painting, poster, menu, sign) and tap 📸.")
        showRoomBtn(if (es) "← Otra opción" else "← Other choice") { teachRoom() }
        overlay.postInvalidate(); Diary.note(this, "ROOM photo chosen")
    }
    private fun cardStep() {
        teachImg = "card"; teaching = true; teachAt = System.currentTimeMillis(); picSeen = 0; stepFocus(true); snapBtn.post { snapBtn.visibility = View.GONE }
        say(if (es) "WALT  Apunta a la tarjeta de Marblation un momento, sin moverte, hasta que diga recordada." else "WALT  Point at the Marblation card a moment, holding still, until it says remembered.")
        showRoomBtn(if (es) "← Otra opción" else "← Other choice") { teachRoom() }
        Diary.note(this, "ROOM card chosen")
    }

    // founder 12-02: after coming back pieces jumped one by one (fresh map, anchors moving apart while it settles). For 20 s the
    // room's pictures hold the whole track instead (rigidly, no anchors), then normal anchors take over.
    private var settleUntil = 0L; private var settleRels: List<Pose> = emptyList(); private var settleWalls: List<FloatArray?> = emptyList(); private var settleLast = 0L
    private fun roomRefNow(): Pose? {
        val now = System.currentTimeMillis()
        fun fresh(k: String) = now - (markerAt[k] ?: 0L) < 300
        return if (twoPics) { val a = markerPose["place"]; val b = markerPose["place2"]; if (a != null && b != null && (fresh("place") || fresh("place2"))) pairRef(a, b) else null }
        else if (roomPic) markerPose[roomImg]?.takeIf { fresh(roomImg) }?.let { upright(it) } else null
    }
    /** GL thread */
    private fun startSettle() {
        val r = picRef ?: return; val inv = r.inverse()
        settleRels = spots.map { sp -> val p = sp.placed; inv.compose(Tracks.pieceToPose(p.x, p.y, p.z, p.yaw)) }
        settleWalls = spots.map { sp -> sp.wall?.let { inv.transformPoint(it) } }
        for (sp in spots) { sp.anchor?.detach(); sp.anchor = null; sp.drifted = false }
        settleUntil = System.currentTimeMillis() + 20000
        Diary.note(this, "ROOM pictures hold the track for 20 s while Google AR settles")
    }
    /** GL thread, every frame */
    private fun settleTick() {
        if (settleUntil == 0L) return
        val now = System.currentTimeMillis(); val s = session ?: return
        if (spots.size != settleRels.size || now > settleUntil) {   // done (or the track was changed): normal anchors from here
            settleUntil = 0L
            for (sp in spots) if (sp.anchor == null) { val p = sp.placed
                sp.anchor = try { s.createAnchor(Pose(floatArrayOf(p.x, p.y, p.z), floatArrayOf(0f, 0f, 0f, 1f))) } catch (e: Exception) { null }
                sp.offset[0] = 0f; sp.offset[1] = 0f; sp.offset[2] = 0f; sp.t0 = floatArrayOf(p.x, p.y, p.z); sp.last = sp.t0.clone(); sp.drifted = false }
            Diary.note(this, "ROOM settled: normal anchors again"); return
        }
        if (now - settleLast < 400) return
        val r = roomRefNow() ?: return; settleLast = now
        var moved = 0f
        for ((i, sp) in spots.withIndex()) {
            val np = r.compose(settleRels[i]); val p = sp.placed
            moved = maxOf(moved, kotlin.math.abs(np.tx() - p.x) + kotlin.math.abs(np.ty() - p.y) + kotlin.math.abs(np.tz() - p.z))
        }
        if (moved < 0.03f) return
        for ((i, sp) in spots.withIndex()) {
            val np = r.compose(settleRels[i]); val p = sp.placed
            p.x = np.tx(); p.y = np.ty(); p.z = np.tz(); p.yaw = Tracks.yawOf(np)
            settleWalls[i]?.let { w -> val q = r.transformPoint(w); sp.wall?.let { it[0] = q[0]; it[1] = q[1]; it[2] = q[2] } }
        }
        picRef = r; routeDirty = true
    }

    /** GL thread: the track (old map) moves into Google AR's new map, new anchors; the race view stops needing [fix] */
    private fun bake(t: Pose) {
        val s = session ?: return
        for (sp in spots) {
            val p = sp.placed
            val np = t.compose(Tracks.pieceToPose(p.x, p.y, p.z, p.yaw))
            p.x = np.tx(); p.y = np.ty(); p.z = np.tz(); p.yaw = Tracks.yawOf(np)
            sp.wall?.let { w -> val q = t.transformPoint(w); w[0] = q[0]; w[1] = q[1]; w[2] = q[2] }
            sp.anchor?.detach()
            sp.anchor = try { s.createAnchor(Pose(floatArrayOf(p.x, p.y, p.z), floatArrayOf(0f, 0f, 0f, 1f))) } catch (e: Exception) { null }
            sp.offset[0] = 0f; sp.offset[1] = 0f; sp.offset[2] = 0f
            sp.t0 = floatArrayOf(p.x, p.y, p.z); sp.last = sp.t0.clone(); sp.drifted = false
        }
        fix = null; routeDirty = true
        Diary.note(this, "ROOM track moved into the new map (${spots.size} pieces)")
        if (picRef != null) startSettle()
        ui.post { refreshCounter() }
    }

    private var roomChoicePhoto = false
    @Volatile private var halfSaid = false
    /** second picture not available: the room is remembered by picture 1 alone (as before) */
    private fun oneOnly() {
        teachSecond = false; teaching = false; markMode = false; teachStep = false; roomPic = true; roomImg = "place"; twoPics = false
        markerPose["place"]?.let { picRef = upright(it) }
        Diary.note(this, "ROOM only one picture here")
        showRoomBtn(null); stepFocus(false)
        ui.post { setBtn.text = "Set it"; overlay.postInvalidate(); say(if (es) "WALT  Con una sola imagen la pista puede volver un poco movida. Ahora, la línea de salida." else "WALT  With one picture the track may come back a little off. Now, the start line.") }
    }
    private fun welcomeBack(half: Boolean = false) {
        val sub = if (twoPics) (if (half) (if (es) "¡Una ✓! Ahora mira la otra imagen." else "One ✓! Now look at the other picture.")
            else (if (es) "Mira las dos imágenes del cuarto, una y luego la otra. La pista vuelve en su lugar." else "Look at both of the room's pictures, one then the other. The track comes back in place."))
            else (if (es) "Mira ${roomThing()} desde unos ${distText(lookDist)}. La pista regresa en cuanto el teléfono la vea." else "Look at ${roomThing()} from about ${distText(lookDist)}. The track comes back as soon as the phone sees it.")
        showPanel(if (es) "¡Bienvenido de vuelta!" else "Welcome back!", sub,
            (if (es) "¿No la encuentras? Deja la pista como está" else "Can't find it? Keep the track as it is") to {
                relocating = false; closePanel(); Diary.note(this, "FIND gave up after %.0f s: track kept as it was".format((System.currentTimeMillis() - relocFrom) / 1000f))
            })
    }
    /** GL thread: both pictures seen steadily after coming back */
    private fun relocatedPair(a: Pose, b: Pose) {
        val nr = pairRef(a, b); val or = oldRef ?: run { relocating = false; return }
        fix = nr.compose(or.inverse()).let { t -> fix?.let { t.compose(it) } ?: t }
        picRef = nr; relocating = false
        for (sp in spots) { sp.anchor?.detach(); sp.anchor = null; sp.drifted = false }
        Diary.note(this, "ROOM back from both pictures in %.1f s (mode $mode)".format((System.currentTimeMillis() - relocFrom) / 1000f))
        closePanel()
        ui.post { say(if (es) "CHUY  ¡Ahí está el cuarto! La pista volvió." else "CHUY  There's the room! The track is back.") }
    }

    /** GL thread: the picture is seen steadily after coming back */
    private fun relocated(seen: Pose) {
        val nr = upright(seen); val or = oldRef ?: run { relocating = false; return }
        fix = nr.compose(or.inverse()).let { t -> fix?.let { t.compose(it) } ?: t }
        picRef = nr; relocating = false
        for (sp in spots) { sp.anchor?.detach(); sp.anchor = null; sp.drifted = false }
        Diary.note(this, "ROOM back from the picture in %.1f s (mode $mode)".format((System.currentTimeMillis() - relocFrom) / 1000f))
        closePanel()
        ui.post { say(if (es) "CHUY  ¡Ahí está el cuarto! La pista volvió." else "CHUY  There's the room! The track is back.") }
    }

    // ---------- the place's memory ----------
    /** The images Google AR looks for: the printed start card, and this place's own marker photo if there is one. */
    private fun images(s: Session): AugmentedImageDatabase {
        val db = AugmentedImageDatabase(s)
        try { assets.open("start_card.png").use { db.addImage("card", android.graphics.BitmapFactory.decodeStream(it), 0.15f) } } catch (e: Exception) { Diary.note(this, "CARD image refused: $e") }
        placeBitmap?.let { b -> try { db.addImage("place", b, placeWidth) } catch (e: Exception) { Diary.note(this, "PLACE marker refused: $e") } }
        pic2Bitmap?.let { b -> try { db.addImage("place2", b, pic2Width) } catch (e: Exception) { Diary.note(this, "PLACE 2 marker refused: $e") } }
        return db
    }
    private fun reloadImages() { val s = session ?: return; val c = arConfig ?: return; gl.queueEvent { try { s.pause(); c.augmentedImageDatabase = images(s); s.configure(c); s.resume() } catch (e: Exception) { Diary.note(this, "IMAGES reload failed: $e") } } }

    private fun startLoad(t: Tracks.Saved) {
        pendingLoad = t; loadStartedAt = System.currentTimeMillis(); loadByStart = false
        if (t.ref == "place" || t.ref == "pair") { val f = Tracks.markerFile(this, t.venue, t.name); if (f.exists()) { placeBitmap = android.graphics.BitmapFactory.decodeFile(f.path); placeWidth = t.markerWidth } }
        if (t.ref == "pair") { val f = Tracks.markerFile2(this, t.venue, t.name); if (f.exists()) { pic2Bitmap = android.graphics.BitmapFactory.decodeFile(f.path); pic2Width = t.markerWidth2 } }
        Diary.note(this, "LOAD ${t.venue} / ${t.name}: ${t.pieces.size} pieces, by ${t.ref}")
        ui.postDelayed({
            when (t.ref) {
                "place" -> say(if (es) "WALT  Apunta a la marca del lugar que fotografiaste en ${t.venue}." else "WALT  Point at the place's mark you photographed at ${t.venue}.")
                "card" -> say(if (es) "WALT  Apunta a la tarjeta de Marblation." else "WALT  Point at the Marblation start card.")
                "pair" -> say(if (es) "WALT  Mira las dos imágenes del cuarto que fotografiaste en ${t.venue}, una y luego la otra." else "WALT  Look at the room's two pictures you photographed at ${t.venue}, one then the other.")
                else -> say(if (es) "WALT  Apunta adonde estaba la línea de salida y toca Set it." else "WALT  Point where the start line was and tap Set it.")
            }
            if (t.ref != "start") fallbackBtn.visibility = View.VISIBLE else choose(Piece.START)
        }, 800)
    }

    /** Where a saved piece goes, given the reference's pose in the room now. */
    private fun ghostOf(t: Tracks.Saved, r: Tracks.Rel, ref: Pose): Route.Placed {
        val w = ref.compose(Tracks.arrayPose(r.pose))
        return Route.Placed(r.piece, w.tx(), w.ty(), w.tz(), Tracks.yawOf(w), r.onWall, t.size)
    }
    /** Laying it from the barrel: the reference that puts the saved barrel where the ghost barrel is now. */
    private fun startRefFrom(t: Tracks.Saved, a: Route.Placed): Pose {
        val startRel = t.pieces.firstOrNull { it.piece == Piece.START }?.let { Tracks.arrayPose(it.pose) } ?: Pose.IDENTITY
        return Tracks.pieceToPose(a.x, a.y, a.z, a.yaw).compose(startRel.inverse())
    }

    /** Puts the whole saved track back in the room (GL thread). */
    private fun placeAll(t: Tracks.Saved, ref: Pose) {
        val s = session ?: return
        for (sp in spots) sp.anchor?.detach()
        spots.clear()
        for (r in t.pieces) {
            val pl = ghostOf(t, r, ref)
            val anchor = try { s.createAnchor(Pose(floatArrayOf(pl.x, pl.y, pl.z), floatArrayOf(0f, 0f, 0f, 1f))) } catch (e: Exception) { null }
            val wall = r.wall?.let { ref.transformPoint(it) }
            spots.add(Spot(pl, anchor, wall, floatArrayOf(0f, 0f, 0f), floatArrayOf(pl.x, pl.y, pl.z)))
        }
        pendingLoad = null; loadByStart = false; replacing = -1
        loop = t.loop; laps = t.laps; scaleNudge = t.size; routeDirty = true
        Diary.note(this, "LOADED ${t.venue} / ${t.name}: ${t.pieces.size} pieces back, by ${t.ref}")
        ui.post { fallbackBtn.visibility = View.GONE; paintLaps(); choose(nextFamily()); refreshCounter(); music.set(); say(if (es) "CHUY  ¡Volvió la pista de ${t.venue}! ¿Corremos?" else "CHUY  The ${t.venue} track is back! Shall we race?") }
    }

    private fun askSave() {
        if (spots.isEmpty()) { say(if (es) "WALT  Todavía no hay pista que guardar." else "WALT  There's no track to save yet."); return }
        val box = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(Look.dpi(context, 20f), Look.dpi(context, 8f), Look.dpi(context, 20f), 0) }
        val venue = android.widget.EditText(this).apply { hint = if (es) "Lugar (bar o restaurante)" else "Place (bar or restaurant)"; setText(Prefs.lastVenue(this@BuildActivity)) }
        val name = android.widget.EditText(this).apply { hint = if (es) "Nombre de la pista" else "Track name"; setText(Tracks.defaultName(this@BuildActivity, Prefs.lastVenue(this@BuildActivity), theme, es)); setSelectAllOnFocus(true) }
        box.addView(venue); box.addView(name)
        android.app.AlertDialog.Builder(this)
            .setTitle(if (es) "Guardar esta pista" else "Save this track")
            .setMessage(if (es) "Para encontrarla la próxima vez, toma una foto de algo plano y especial del lugar: un póster, una pared con dibujos, un letrero, un menú. (Una lámpara o una botella no sirven: no son planas.)" else "To find it next time, take a photo of something flat and special here: a poster, a patterned wall, a sign, a menu board. (A lamp or a bottle won't do: they aren't flat.)")
            .setView(box)
            .apply {
                if (roomPic && (roomImg == "card" || placeBitmap != null)) setPositiveButton(if (es) "💾 Con " + roomThing() else "💾 With " + roomThing()) { _, _ -> saveWithRoomPic(venue.text.toString().trim().ifEmpty { "Bar" }, name.text.toString().trim().ifEmpty { "Track" }) }
                else setPositiveButton(if (es) "📸 Foto de una marca" else "📸 Photo of a mark") { _, _ -> beginMark(venue.text.toString().trim().ifEmpty { "Bar" }, name.text.toString().trim().ifEmpty { "Track" }) }
            }
            .setNeutralButton(if (es) "Sin foto" else "No photo") { _, _ -> saveFallback(venue.text.toString().trim().ifEmpty { "Bar" }, name.text.toString().trim().ifEmpty { "Track" }) }
            .setNegativeButton(if (es) "Cancelar" else "Cancel", null)
            .show()
    }
    private var markFor: Pair<String, String>? = null
    /** saving with the room's picture already known: no second photo; it needs one recent look at the picture */
    private var savingRef = "place"
    private fun saveWithRoomPic(v: String, n: String) {
        if (twoPics) {
            savingRef = "pair"
            for ((b, f) in listOf(placeBitmap to Tracks.markerFile(this, v, n), pic2Bitmap to Tracks.markerFile2(this, v, n))) b?.let { bm ->
                try { f.outputStream().use { bm.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } catch (e: Exception) { Diary.note(this, "SAVE picture file failed: $e") } }
            val a = markerPose["place"]; val b = markerPose["place2"]
            if (a != null && b != null && !relocating) saveTrack(v, n, "pair", pairRef(a, b))
            else { saving = v to n; savingAt = System.currentTimeMillis(); say(if (es) "WALT  Mira las dos imágenes del cuarto un momento para guardar." else "WALT  Look at both of the room's pictures a moment to save.") }
            return
        }
        savingRef = roomImg
        if (roomImg == "place") { val b = placeBitmap ?: return
            try { Tracks.markerFile(this, v, n).outputStream().use { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) } } catch (e: Exception) { Diary.note(this, "SAVE picture file failed: $e") } }
        // where the picture was last seen in Google AR's current map is enough (forgotten when the app is left); no second look
        // (test 12-02: asking for one timed out and the track was saved by its start line)
        val pose = markerPose[roomImg]
        if (pose != null && !relocating) saveTrack(v, n, roomImg, pose)
        else { saving = v to n; savingAt = System.currentTimeMillis(); say(if (es) "WALT  Apunta un momento a ${roomThing()} para guardar." else "WALT  Point at ${roomThing()} for a moment to save.") }
    }
    private fun beginMark(v: String, n: String) {
        savingRef = "place"
        // saving from the results card (founder 12-02: "couldn't go beyond that"): the 📸 button lives in the tray, so back to building
        if (mode == Mode.DONE) { results.visibility = View.GONE; mode = Mode.BUILD; tray.visibility = View.VISIBLE }
        racePage = false; paintPage()
        markFor = v to n; markMode = true
        setBtn.text = if (es) "📸 Tomarla" else "📸 Take it"
        say(if (es) "WALT  Llena el cuadro con algo plano y con mucho detalle, a un metro o dos, y toca 📸." else "WALT  Fill the square with something flat and detailed, a metre or two away, and tap 📸.")
        overlay.postInvalidate()
    }
    /** Takes the photo of the place's mark: the middle of the camera picture, with its real width from Google AR. GL thread. */
    private fun capture(frame: com.google.ar.core.Frame, cam: com.google.ar.core.Camera) {
        val (v, n) = markFor ?: (if (teachStep) "" to "" else return)
        try {
            val img = frame.acquireCameraImage()
            val iw = img.width; val ih = img.height
            val y = img.planes[0]; val buf = y.buffer; val rs = y.rowStride
            val side = (minOf(iw, ih) * 0.6f).toInt(); val x0 = (iw - side) / 2; val y0 = (ih - side) / 2
            val px = IntArray(side * side)
            for (r in 0 until side) for (c in 0 until side) { val g = buf.get((y0 + r) * rs + x0 + c).toInt() and 0xff; px[r * side + c] = (0xff shl 24) or (g shl 16) or (g shl 8) or g }
            img.close()
            val bmp = android.graphics.Bitmap.createBitmap(px, side, side, android.graphics.Bitmap.Config.ARGB_8888)
            val hit = frame.hitTest(w / 2f, h * 0.46f).firstOrNull()
            val d = hit?.distance ?: 1.5f
            val fx = cam.imageIntrinsics.focalLength[0]
            val width = (side * d / fx).coerceIn(0.1f, 3f)
            // Google AR refuses a picture without enough detail: say so at once
            try { AugmentedImageDatabase(session!!).addImage("test", bmp, width) } catch (e: Exception) {
                Diary.note(this, "MARK refused (not enough detail): $e")
                ui.post { say(if (es) "WALT  Ese lugar no tiene suficiente detalle. Prueba un póster, un letrero o una pared con dibujos." else "WALT  That spot hasn't enough detail. Try a poster, a sign or a patterned wall.") }
                return
            }
            if (teachStep && teachSecond) {
                pic2Bitmap = bmp; pic2Width = width; teachImg = "place2"
                markMode = false; teaching = true; teachAt = System.currentTimeMillis(); picSeen = 0
                lookDist = maxOf(lookDist, (width * 3.5f).coerceIn(0.4f, 2.5f))
                Diary.note(this, "ROOM picture 2 photographed: %.2f m wide at %.1f m, learning".format(width, d))
                ui.post { snapBtn.visibility = View.GONE; say(if (es) "WALT  Sigue apuntándole un momento, sin moverte…" else "WALT  Keep pointing at it a moment, hold still…") }
                overlay.postInvalidate(); reloadImages(); return
            }
            placeBitmap = bmp; placeWidth = width
            if (teachStep) {
                markMode = false; teaching = true; teachAt = System.currentTimeMillis(); picSeen = 0
                lookDist = (width * 3.5f).coerceIn(0.4f, 2.5f)
                Diary.note(this, "ROOM picture photographed: %.2f m wide at %.1f m, learning (look again from about %.1f m)".format(width, d, lookDist))
                ui.post { say(if (es) "WALT  Sigue apuntándole un momento, sin moverte…" else "WALT  Keep pointing at it a moment, hold still…") }
                overlay.postInvalidate(); reloadImages(); return
            }
            Tracks.markerFile(this, v, n).outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
            markMode = false; markFor = null
            saving = v to n; savingAt = System.currentTimeMillis()
            Diary.note(this, "MARK photo taken for $v / $n: %.2f m wide at %.1f m".format(width, d))
            ui.post { setBtn.text = "Set it"; say(if (es) "WALT  Foto lista. Sigue apuntándole un momento…" else "WALT  Got it. Keep pointing at it for a moment…") }
            reloadImages()
        } catch (e: Exception) { Diary.note(this, "MARK capture failed: $e"); ui.post { say(if (es) "WALT  No pude tomar la foto. Inténtalo otra vez." else "WALT  I couldn't take the photo. Try again.") } }
    }
    /** No photo (or it was never seen again): the card if it's in view, otherwise the barrel. */
    private fun saveFallback(v: String, n: String) {
        val cardAt = markerAt["card"] ?: 0L
        if (System.currentTimeMillis() - cardAt < 60_000) markerPose["card"]?.let { saveTrack(v, n, "card", it); return }
        val st = spots.firstOrNull { it.placed.piece == Piece.START }?.placed
        if (st == null) { ui.post { say(if (es) "WALT  Falta la línea de salida." else "WALT  The start line is missing.") }; return }
        saveTrack(v, n, "start", Tracks.pieceToPose(st.x, st.y, st.z, st.yaw))
    }
    private fun saveTrack(v: String, n: String, ref: String, refPose: Pose) {
        val inv = refPose.inverse()
        val rels = spots.map { sp -> val p = sp.placed
            val f = fix ?: Pose.IDENTITY
            Tracks.Rel(p.piece, Tracks.poseArray(inv.compose(f.compose(Tracks.pieceToPose(p.x, p.y, p.z, p.yaw)))), p.onWall, sp.wall?.let { inv.transformPoint(f.transformPoint(it)) }) }
        Tracks.save(this, Tracks.Saved(v, n, ref, loop, laps, trackSize(), rels, System.currentTimeMillis(), if (ref == "place" || ref == "pair") placeWidth else 0f, theme, if (ref == "pair") pic2Width else 0f))
        Prefs.setVenue(this, v)
        Diary.note(this, "SAVED $v / $n: ${rels.size} pieces, found next time by $ref")
        ui.post { music.set(); say(when (ref) {
            "place" -> if (es) "CHUY  ¡Guardada! La próxima vez en $v, apúntale a esa marca." else "CHUY  Saved! Next time at $v, just point at that mark."
            "pair" -> if (es) "CHUY  ¡Guardada con las dos imágenes! La próxima vez en $v, míralas y vuelve en su lugar." else "CHUY  Saved with both pictures! Next time at $v, look at them and it comes back in place."
            "card" -> if (es) "CHUY  ¡Guardada con la tarjeta! Déjala en su lugar." else "CHUY  Saved with the card! Leave it where it is."
            else -> if (es) "CHUY  Guardada. La próxima vez, apunta adonde estaba la línea de salida." else "CHUY  Saved. Next time, point where the start line was." }) }
    }

    // ---------- the race ----------
    private enum class Mode { BUILD, TEST, RACE, DONE }
    @Volatile private var mode = Mode.BUILD
    private var race: Race? = null
    private var raceT0 = 0L
    private var testS = 0f
    private var talk: Talk? = null
    // Nightlife (the bar's console): sign-ups and the race result go through its door on the bar's wifi
    private lateinit var door: NightlifeDoor
    private lateinit var share: ScreenShare
    /** Marblation's own drawn camera for the TVs, one more view in Nightlife's turns (founder 12-03 "2 and 3") */
    private lateinit var camDoor: NightlifeDoor
    private lateinit var tvCam: TvCam
    /** at the bar the MC starts the race (founder 12-03): waiting for Nightlife's Start, or a race the MC started */
    @Volatile private var waitingMC = false
    @Volatile private var mcRace = false
    private var matchId = ""
    private var raceMsg: Array<String>? = null
    private val joined = HashMap<Int, String>()
    private lateinit var music: Music
    private lateinit var link: Link
    private val fanPicks = HashMap<Int, String>()
    private var nextSfx = 0
    private val es get() = Prefs.spanish(this)
    /** The theme being raced (home screen); a saved track brings its own. */
    private val theme by lazy { Prefs.theme(this) }

    companion object {
        /** the open track screen, if any: opening the app from its icon goes back to it (founder 12-02) */
        @Volatile var live: java.lang.ref.WeakReference<BuildActivity>? = null
        fun open(): BuildActivity? = live?.get()?.takeIf { !it.isFinishing && !it.isDestroyed }
    }

    fun hasTrack() = spots.isNotEmpty()
    /** Back keeps the track: Home shows "Back to your track" (founder 12-02: leaving lost the track; he can't remember Back or Home) */
    @Deprecated("Activity back") override fun onBackPressed() {
        if (spots.isEmpty()) { @Suppress("DEPRECATION") super.onBackPressed(); return }
        Diary.note(this, "BACK with a track: to Home, the track stays open")
        startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        open()?.let { if (it !== this) { Diary.note(this, "an older track screen was closed for the new one"); it.finish() } }
        live = java.lang.ref.WeakReference(this)
        intent.getStringExtra("venue")?.let { v -> Tracks.find(this, v, intent.getStringExtra("track") ?: "")?.let { t -> if (t.theme != Prefs.theme(this)) Prefs.setTheme(this, t.theme) } }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or WindowManager.LayoutParams.FLAG_FULLSCREEN)
        music = Music(this).also { it.theme = theme }
        link = Link(this)
        link.onMessage = { parts, from -> ui.post { onLink(parts, from) } }
        door = NightlifeDoor(this, ForNightlife.GAME) { Diary.note(this, it) }.apply { phone = "Track"; soloWhenOld = true }
        share = ScreenShare(door)
        camDoor = NightlifeDoor(this, ForNightlife.GAME) { Diary.note(this, it) }.apply { phone = "Marblation cam"; source = door }
        tvCam = TvCam(stage, camDoor) { es }
        buildUi()
        val loading = intent.getStringExtra("venue")?.let { v -> Tracks.find(this, v, intent.getStringExtra("track") ?: "")?.also { startLoad(it) } }
        if (loading == null) ui.postDelayed({ if (spots.isEmpty()) teachRoom() }, 900)
        if (checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) requestPermissions(arrayOf(Manifest.permission.CAMERA), 1)
    }

    // ---------- the screen (founder's sketch: camera picture, glass panels, googly-eyed tray) ----------
    private fun buildUi() {
        val root = FrameLayout(this)
        gl = GLSurfaceView(this).apply { preserveEGLContextOnPause = true; setEGLContextClientVersion(2); setEGLConfigChooser(8, 8, 8, 8, 16, 0); setRenderer(this@BuildActivity); renderMode = GLSurfaceView.RENDERMODE_CONTINUOUSLY }
        root.addView(gl)
        overlay = Labels()
        root.addView(overlay)
        val m = Look.dpi(this, 16f)

        counter = Look.text(this, "", 13f).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END; background = Look.glass(this@BuildActivity, 14f); setPadding(Look.dpi(context, 12f), Look.dpi(context, 8f), Look.dpi(context, 12f), Look.dpi(context, 8f)) }
        root.addView(counter, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.START).apply { setMargins(m, Look.dpi(this@BuildActivity, 100f), m, 0) })
        val help = Look.button(this, "?") { Tutorial.show(this, root) }.apply { minHeight = 0; setPadding(Look.dpi(context, 16f), Look.dpi(context, 8f), Look.dpi(context, 16f), Look.dpi(context, 8f)) }
        saveBtn = Look.button(this, if (Prefs.spanish(this)) "💾 Guardar" else "💾 Save") { askSave() }.apply { minHeight = 0; textSize = 14f; setPadding(Look.dpi(context, 14f), Look.dpi(context, 8f), Look.dpi(context, 14f), Look.dpi(context, 8f)) }
        voiceBtn = Look.button(this, if (Prefs.voices(this)) "🔊" else "🔇") { toggleVoices() }.apply { minHeight = 0; textSize = 15f; setPadding(Look.dpi(context, 14f), Look.dpi(context, 8f), Look.dpi(context, 14f), Look.dpi(context, 8f)); contentDescription = "Commentators on or off" }
        topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((k, b) in listOf(voiceBtn, saveBtn, help).withIndex()) topRow.addView(b, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, Look.dpi(this, 48f)).apply { if (k > 0) marginStart = Look.dpi(this@BuildActivity, 8f) })
        root.addView(topRow, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP or Gravity.END).apply { setMargins(m, Look.dpi(this@BuildActivity, 40f), m, 0) })
        fallbackBtn = Look.button(this, if (Prefs.spanish(this)) "Sin marca: ponla desde la salida" else "No mark? Lay it from the start line") { loadByStart = true; fallbackBtn.visibility = View.GONE; choose(Piece.START); say(if (es) "WALT  Apunta adonde estaba la línea de salida y toca Set it." else "WALT  Point where the start line was and tap Set it.") }.apply { textSize = 14f; visibility = View.GONE }
        root.addView(fallbackBtn, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = Look.dpi(this@BuildActivity, 150f) })
        roomBtn = Look.button(this, "") { roomBtnDo() }.apply { textSize = 14f; visibility = View.GONE }
        panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Look.glass(this@BuildActivity, 22f, Look.PANEL, Look.RIM); setPadding(m + m / 2, m + m / 2, m + m / 2, m + m / 2); visibility = View.GONE; isClickable = true }
        panelTitle = Look.text(this, "", 20f, true); panelSub = Look.text(this, "", 14f, false, 0xDDFFFFFF.toInt())
        panelBtns = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        panel.addView(panelTitle); panel.addView(panelSub, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@BuildActivity, 8f) })
        panel.addView(panelBtns, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@BuildActivity, 8f) })
        root.addView(roomBtn, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER_HORIZONTAL or Gravity.TOP).apply { topMargin = Look.dpi(this@BuildActivity, 150f) })

        bubble = Look.text(this, "", 14f).apply {
            background = Look.glass(this@BuildActivity, 16f, 0x38FF3D7F, 0x99FF3D7F.toInt()); setPadding(Look.dpi(context, 12f), Look.dpi(context, 10f), Look.dpi(context, 12f), Look.dpi(context, 10f)); visibility = View.GONE
        }
        root.addView(bubble, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.TOP).apply { setMargins(m, Look.dpi(this@BuildActivity, 146f), m, 0) })

        // nudge: turn the piece, lift it, lower it (founder: nudge it, then tap to set)
        nudges = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        fun nb(s: String, f: () -> Unit) = Look.button(this, s, false, f).apply { minHeight = 0; textSize = 18f; setPadding(Look.dpi(context, 14f), Look.dpi(context, 8f), Look.dpi(context, 14f), Look.dpi(context, 8f)) }
        // fewer buttons (founder 2026-11-16): one button picks what the two arrows do: turn, lift or size (the whole
        // track, from the very first ghost of the start)
        val upBtn = nb("↺") { when (nudgeMode) { 0 -> yawNudge += 0.26f; 1 -> heightNudge += 0.05f; else -> resizeTrack(1.15f) }; Unit }
        val downBtn = nb("↻") { when (nudgeMode) { 0 -> yawNudge -= 0.26f; 1 -> heightNudge -= 0.05f; else -> resizeTrack(1f / 1.15f) }; Unit }
        val modeBtn = CycleButton(this, "", listOf("⟲" to (if (es) "Girar" else "Turn"), "↕" to (if (es) "Altura" else "Lift"), "⤢" to (if (es) "Tamaño" else "Size")), 0) { i ->
            nudgeMode = i
            upBtn.text = arrayOf("↺", "▲", "＋")[i]; downBtn.text = arrayOf("↻", "▼", "－")[i]
            music.tick(); true
        }.apply { textSize = 12f; minHeight = Look.dpi(context, 52f) }
        nudges.addView(modeBtn, LinearLayout.LayoutParams(Look.dpi(this, 68f), ViewGroup.LayoutParams.WRAP_CONTENT))
        nudges.addView(upBtn, LinearLayout.LayoutParams(Look.dpi(this, 68f), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@BuildActivity, 8f) })
        nudges.addView(downBtn, LinearLayout.LayoutParams(Look.dpi(this, 68f), ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@BuildActivity, 8f) })
        // a grabbed piece: keep it where it is, remove it, or stop moving it; these take the pieces' place in the tray
        keepBtn = Look.button(this, if (es) "✓ Dejarla" else "✓ Keep") { keepSelected() }.apply { textSize = 14f }
        removeBtn = Look.button(this, if (es) "✕ Quitarla" else "✕ Remove") { removeSelected() }.apply { textSize = 14f; setTextColor(Look.WARN) }
        cancelBtn = Look.button(this, if (es) "↩ Cancelar" else "↩ Cancel") { cancelMove() }.apply { textSize = 14f }

        // ---- the bottom (founder 12-03, route 3: "so messy" → two pages, Build and Race, with a switch between them).
        // One column from the bottom up: the tabs, the page's own tray, and on Build the Turn/Lift/Size arrows above it.
        // Nothing floats over the middle any more, so nothing can cover anything.
        bottom = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        bottom.addView(nudges, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { gravity = Gravity.END; marginEnd = m; bottomMargin = Look.dpi(this@BuildActivity, 12f) })
        tray = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(m, m / 2, m, Look.dpi(context, 16f)) }
        tray.background = android.graphics.drawable.GradientDrawable(android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0x000A0C12, 0xD00A0C12.toInt()))
        buildBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        raceBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; visibility = View.GONE }
        tray.addView(buildBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        tray.addView(raceBox, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        picked = Look.text(this, "", 13f)
        buildBox.addView(picked)
        val fams = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val order = listOf(Piece.START to 0xFF8A5A2B.toInt(), Piece.MOTOR to 0xFFB87333.toInt(), Piece.PORTAL_IN to 0xFF8A2BE2.toInt(), Piece.LAUNCHER to 0xFFFF4B2B.toInt(),
            Piece.WATERFALL to 0xFF20C7E0.toInt(), Piece.ORBIT to 0xFFF2C230.toInt(), Piece.MAGIC to 0xFFFF5FA2.toInt(), Piece.FINISH to 0xFFC0C6CC.toInt())
        for ((p, col) in order) {
            val mb = MarbleButton(this, p.family(es), col, wonky = p == Piece.MAGIC)
            mb.setOnClickListener {
                // the start line is always set first (founder)
                if (!hasStart() && p != Piece.START && replacing < 0) { choose(Piece.START); say(if (es) "WALT  Primero la línea de salida." else "WALT  The start line goes first."); music.tick() }
                else choose(p)
            }
            familyButtons[p] = mb
            fams.addView(mb, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = Look.dpi(this@BuildActivity, 4f) })
        }
        piecesRow = HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(fams) }
        buildBox.addView(piecesRow, lp(top = 8f))
        moveRow = Look.row(this, 10f, removeBtn, cancelBtn, keepBtn).apply { visibility = View.GONE }
        buildBox.addView(moveRow, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@BuildActivity, 10f) })
        testBtn = Look.button(this, if (es) "Probar" else "Test roll") { testRoll() }
        setBtn = Look.button(this, "Set it", main = true) { setRequest = true }.apply { textSize = 20f }
        raceBtn = Look.button(this, if (es) "¡Arranquen!" else "Race!", main = true) { raceTapped() }.apply { textSize = 20f }
        buildBox.addView(setBtn, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, Look.dpi(this, 60f)).apply { topMargin = Look.dpi(this@BuildActivity, 12f) })
        raceInfo = Look.text(this, "", 13f)
        raceBox.addView(raceInfo)
        // one button for the loop and its laps, one for the kind of race (founder 2026-11-16: fewer buttons)
        loopCycle = CycleButton(this, if (es) "Pista" else "Track", listOf("➝" to (if (es) "Abierta" else "Open"), "🔁" to (if (es) "1 vuelta" else "1 lap"), "🔁" to (if (es) "2 vueltas" else "2 laps"), "🔁" to (if (es) "3 vueltas" else "3 laps")),
            if (loop) laps else 0, 0xFFF2C230.toInt()) { i -> pickLoop(i) }
        val kinds = listOf(Marble.Kind.MIXED to ("🎲" to (if (es) "Mixta" else "Mixed")), Marble.Kind.LIGHT to ("🪶" to (if (es) "Ligeros" else "Lights")), Marble.Kind.HEAVY to ("🪨" to (if (es) "Pesados" else "Heavies")), Marble.Kind.WONKY to ("🥚" to (if (es) "Chuecos" else "Wonkies")))
        kindCycle = CycleButton(this, if (es) "Carrera" else "Race", kinds.map { it.second }, kind.ordinal) { i -> kind = kinds[i].first; music.tick(); Diary.note(this, "RACE KIND ${kind}"); true }
        raceBox.addView(Look.row(this, 10f, kindCycle, loopCycle), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@BuildActivity, 10f) })
        testBtn.minHeight = Look.dpi(this, 60f); raceBtn.minHeight = Look.dpi(this, 60f)
        raceBox.addView(Look.row(this, 12f, testBtn, raceBtn).also { (raceBtn.layoutParams as? LinearLayout.LayoutParams)?.weight = 2f }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@BuildActivity, 12f) })
        // the switch between the two pages, always in the same place at the very bottom
        buildTab = Look.button(this, if (es) "🔨 Construir" else "🔨 Build") { setPage(false) }.apply { textSize = 15f }
        raceTab = Look.button(this, if (es) "🏁 Carrera" else "🏁 Race") { setPage(true) }.apply { textSize = 15f }
        tray.addView(Look.row(this, 10f, buildTab, raceTab), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@BuildActivity, 16f) })
        bottom.addView(tray, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        root.addView(bottom, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM))

        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Look.glass(this@BuildActivity, 20f, Look.PANEL, Look.RIM); setPadding(m, m, m, m); visibility = View.GONE }
        root.addView(results, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply { setMargins(m, 0, m, 0) })

        snapBtn = Look.button(this, if (es) "📸 Recordar esta imagen" else "📸 Remember this picture", main = true) { setRequest = true }.apply { textSize = 18f; visibility = View.GONE }
        root.addView(snapBtn, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = Look.dpi(this@BuildActivity, 72f) })
        // the one clean panel (room step, welcome back) sits over everything
        val pm = Look.dpi(this, 16f)
        root.addView(panel, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply { setMargins(pm, 0, pm, 0) })
        setContentView(root)
        choose(Piece.START)
        paintLaps(); paintKinds()
        paintPage()
        if (!Prefs.tutorialSeen(this)) ui.postDelayed({ Tutorial.show(this, root) }, 600)
    }
    private fun lp(top: Float = 0f) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@BuildActivity, top) }

    private fun choose(p: Piece) {
        if (replacing < 0) family = p
        yawNudge = 0f; heightNudge = 0f; if (replacing < 0) scaleNudge = trackSize()
        val moving = replacing >= 0
        keepBtn.visibility = if (moving && spots.getOrNull(replacing)?.drifted == true) View.VISIBLE else View.GONE
        moveRow.visibility = if (moving) View.VISIBLE else View.GONE; piecesRow.visibility = if (moving) View.GONE else View.VISIBLE
        for ((k, b) in familyButtons) b.on = k == p || (p == Piece.PORTAL_OUT && k == Piece.PORTAL_IN)
        val tip = when (p) {
            Piece.START -> if (es) "Arranque · aquí salen las diez canicas" else "starts the race · the ten marbles roll out here"
            Piece.FINISH -> if (es) "Meta · la campana de la última ronda" else "the finish line · last orders"
            Piece.PORTAL_IN -> if (es) "Portal · primero la escotilla de entrada" else "first point at where it goes in"
            Piece.PORTAL_OUT -> if (es) "Portal · ahora apunta a dónde sale" else "now point at where it comes out"
            Piece.MOTOR -> if (es) "sube a todas · vuelve a juntar al grupo" else "lifts them all · brings the pack together"
            Piece.WATERFALL -> if (es) "junta al grupo · mejor: Pesado" else "merges the pack · best: Heavy"
            else -> (if (es) "mejor: " else "best: ") + (p.best?.let { if (es) it.es else it.en } ?: (if (es) "cualquiera" else "anyone"))
        }
        picked.text = (if (moving) (if (es) "Moviendo la ${replacing + 1} › apunta a su nuevo lugar y toca Set it" else "Moving ${replacing + 1} › point at its new place, tap Set it")
            else "${p.family(es)} › " + theme.piece(p, es) + " · " + tip) + sizeNote()
    }

    /**
     * Resizes the WHOLE track (pinch or ＋ －): every piece and connector takes the start's size. Before the start is
     * set, it sizes the start's ghost, so the size is chosen from the beginning (founder).
     */
    private fun resizeTrack(f: Float, note: Boolean = true) {
        scaleNudge = (trackSize() * f).coerceIn(Route.MIN_SIZE, 4f)
        val si = spots.indexOfFirst { it.placed.piece == Piece.START }
        if (si >= 0) { val o = spots[si].placed; spots[si].placed = Route.Placed(o.piece, o.x, o.y, o.z, o.yaw, o.onWall, scaleNudge); routeDirty = true }
        choose(if (replacing >= 0) spots[replacing].placed.piece else family)
        if (note) Diary.note(this, "SIZE whole track ×%.2f (button)".format(trackSize()))
    }

    /** The whole track's size: the start's (founder: keep the sizes equal, the start defines the rest). */
    private fun trackSize() = spots.firstOrNull { it.placed.piece == Piece.START }?.placed?.scale ?: scaleNudge
    private fun sizeNote() = if (kotlin.math.abs(trackSize() - 1f) > 0.04f) (if (es) "  ·  tamaño de la pista ×%.1f" else "  ·  track size ×%.1f").format(trackSize()) else ""

    /** The next kind of piece nobody has used yet, so a first track gets some variety (founder used only motors at first). */
    /** "Connect to start": the last piece joins back to the start line; tap again to open the track. */
    /** Commentators on/off (founder 2026-11-16), from the build and the race screen. Music and sounds stay. */
    private fun toggleVoices() {
        val on = !Prefs.voices(this); Prefs.set(this, "voices", on)
        voiceBtn.text = if (on) "🔊" else "🔇"
        if (!on) { talk?.silenceNow(); music.duck = 1f }
        say(if (on) (if (es) "WALT  ¡Volvimos al micrófono!" else "WALT  And we're back on the mic!") else (if (es) "Comentaristas callados · la música sigue" else "Commentators silent · the music plays on"))
        Diary.note(this, "VOICES " + if (on) "on" else "off")
    }
    private fun toggleLoop() {
        if (!loop && (!hasStart() || spots.size < 3)) { say(if (es) "WALT  Pon al menos dos piezas después de la salida y luego conéctala." else "WALT  Place at least two pieces after the start, then connect it."); return }
        loop = !loop; routeDirty = true
        Diary.note(this, if (loop) "LOOP on: last piece ${spots.size} ${spots.last().placed.piece} connects to the start, $laps lap(s)" else "LOOP off")
        say(if (loop) (if (es) "CHUY  ¡Ya da la vuelta! ¿Cuántas vueltas?" else "CHUY  It goes all the way round! How many laps?") else (if (es) "WALT  La pista ya no regresa a la salida." else "WALT  The track no longer comes back to the start."))
        music.set(); paintLaps(); refreshCounter()
    }
    private fun paintKinds() { if (::kindCycle.isInitialized) kindCycle.show(kind.ordinal) }
    /** The loop button's next choice: open → 1 lap → 2 → 3 → open. Closing needs two pieces after the start. */
    private fun pickLoop(i: Int): Boolean {
        if (i == 0) { if (loop) toggleLoop(); return true }
        if (!loop) { toggleLoop(); if (!loop) return false }
        laps = i; routeDirty = true; refreshCounter(); music.tick(); Diary.note(this, "LAPS $laps")
        return true
    }
    private fun paintLaps() {
        if (::loopCycle.isInitialized) loopCycle.show(if (loop) laps else 0)
    }

    private fun nextFamily(): Piece {
        val used = spots.map { it.placed.piece }.toSet()
        return listOf(Piece.MOTOR, Piece.LAUNCHER, Piece.WATERFALL, Piece.ORBIT, Piece.MAGIC, Piece.PORTAL_IN).firstOrNull { it !in used }
            ?: if (Piece.FINISH !in used && !loop) Piece.FINISH
            else if (family == Piece.FINISH || family == Piece.START || family == Piece.PORTAL_OUT) Piece.MOTOR else family
    }

    private fun keepSelected() {
        val i = replacing; if (i < 0) return
        spots[i].drifted = false; spots[i].why = ""; spots[i].anchor?.pose?.let { spots[i].t0 = floatArrayOf(it.tx(), it.ty(), it.tz()); spots[i].last = spots[i].t0.clone() }
        Diary.note(this, "KEEP piece ${i + 1} ${spots[i].placed.piece} as it is")
        replacing = -1; choose(nextFamily()); refreshCounter()
    }
    private fun removeSelected() {
        val i = replacing; if (i < 0) return
        Diary.note(this, "REMOVE piece ${i + 1} ${spots[i].placed.piece}")
        spots[i].anchor?.detach(); spots.removeAt(i); replacing = -1; routeDirty = true
        music.tick(); choose(nextFamily()); refreshCounter()
    }
    private fun cancelMove() { replacing = -1; choose(family); refreshCounter() }
    private fun select(i: Int) {
        if (mode != Mode.BUILD || i !in spots.indices) return
        if (racePage) setPage(false)   // tapping a piece always means building
        replacing = i; scaleNudge = trackSize()
        choose(spots[i].placed.piece)
        music.tick()
        say(if (es) "Pieza ${i + 1}: apunta a su nuevo lugar y toca Set it. Pellizca para cambiar el tamaño." else "Piece ${i + 1}: point at its new place and tap Set it. Pinch to change its size.")
        Diary.note(this, "SELECT piece ${i + 1} ${spots[i].placed.piece}" + if (spots[i].drifted) " (blinking: ${spots[i].why})" else "")
    }

    private fun refreshCounter() {
        val r = route
        val len = r?.length ?: 0f
        val slipped = spots.count { it.drifted }
        counter.text = "${spots.size} pieces · route %.1f m".format(len) + (if (slipped > 0) " · $slipped blinking" else "") + (if (fanPicks.isNotEmpty()) " · ${fanPicks.size} fan pick" else "")
        val ready = r?.ready() == true
        if (::loopCycle.isInitialized) loopCycle.alpha = if (loop || (hasStart() && spots.size >= 3)) 1f else 0.55f
        if (loop) counter.text = counter.text.toString() + " · loop · $laps lap" + (if (laps > 1) "s" else "")
        val nowMs = System.currentTimeMillis()
        if (nowMs - (markerAt["place"] ?: 0L) < 3000) counter.text = counter.text.toString() + (if (es) " · marca ✓" else " · mark ✓")
        if (nowMs - (markerAt["card"] ?: 0L) < 3000) counter.text = counter.text.toString() + (if (es) " · tarjeta ✓" else " · card ✓")
        raceBtn.alpha = if (ready) 1f else 0.45f
        if (::raceInfo.isInitialized) raceInfo.text = when {
            spots.isEmpty() -> if (es) "Todavía no hay pista: en 🔨 Construir, pon la línea de salida." else "No track yet: on 🔨 Build, set the start line."
            !ready -> (if (es) "Aún no está lista: " else "Not ready yet: ") + (r?.problems?.firstOrNull() ?: (if (es) "cierra la vuelta o pon la campana." else "close the loop or place the bell."))
            else -> (if (es) "${spots.size} piezas · %.1f m · lista para correr" else "${spots.size} pieces · %.1f m · ready to race").format(len) +
                (if (door.found) (if (es) " · en el bar arranca el MC" else " · at the bar, the MC starts it") else "")
        }
        testBtn.alpha = if ((r?.px?.size ?: 0) > 2) 1f else 0.45f
    }

    private fun say(text: String) {
        if (::panel.isInitialized && panel.visibility == View.VISIBLE) return   // one thing on screen at a time
        bubble.text = text; bubble.visibility = View.VISIBLE
        bubble.alpha = 0f; bubble.translationY = -12f
        bubble.animate().alpha(1f).translationY(0f).setDuration(180).start()
        ui.removeCallbacks(hideBubble); ui.postDelayed(hideBubble, 5200)
    }
    private val hideBubble = Runnable { bubble.animate().alpha(0f).setDuration(250).withEndAction { bubble.visibility = View.GONE }.start() }

    /** Chuy reacts while you place (founder liked it: building is part of the show). */
    private fun remark(p: Route.Placed) {
        val hi = p.y - (spots.firstOrNull()?.placed?.y ?: p.y)
        val en = when {
            p.piece == Piece.START -> "The start line! Ten marbles, one line, zero plan."
            p.piece == Piece.FINISH -> "The bell! Somebody's going to win. Not me."
            p.piece == Piece.PORTAL_IN -> "A hatch in the floor? Where does it go, Walt?"
            p.piece == Piece.PORTAL_OUT -> "And out it comes there? Magic. Or plumbing."
            p.onWall -> "On the wall? Bold."
            hi > 0.8f -> "Up there? Who's going to see it, the bats?"
            hi < -0.6f -> "Down there? Mind the shoes!"
            p.piece == Piece.LAUNCHER -> "A nose. On the wall. Of course."
            p.piece == Piece.MAGIC -> "Beer mugs? Now we're talking."
            else -> "There? Classy."
        }
        val esT = when {
            p.piece == Piece.START -> "¡El barril! Diez canicas, un barril y cero plan."
            p.piece == Piece.FINISH -> "¡La campana! Alguien va a ganar. Yo no."
            p.piece == Piece.PORTAL_IN -> "¿Una escotilla en el piso? ¿A dónde va, Walt?"
            p.piece == Piece.PORTAL_OUT -> "¿Y sale por ahí? Magia. O plomería."
            p.onWall -> "¿En la pared? Valiente."
            hi > 0.8f -> "¿Hasta allá arriba? ¿Quién lo va a ver, los murciélagos?"
            hi < -0.6f -> "¿Allá abajo? ¡Cuidado con los zapatos!"
            p.piece == Piece.LAUNCHER -> "Una nariz. En la pared. Claro."
            p.piece == Piece.MAGIC -> "¿Tarros de cerveza? Así sí."
            else -> "¿Ahí? Qué elegante."
        }
        // Chuy's Spanish jokes are off until they are written Spanish-first (founder: comedy rarely survives translation)
        if (!es) say("CHUY  $en")
    }

    // ---------- Google AR ----------
    override fun onResume() {
        super.onResume()
        if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED && session == null) {
            try {
                if (ArCoreApk.getInstance().requestInstall(this, true) == ArCoreApk.InstallStatus.INSTALL_REQUESTED) return
                session = Session(this).also { s ->
                    val c = Config(s)
                    c.focusMode = Config.FocusMode.AUTO
                    c.planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
                    c.updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
                    c.lightEstimationMode = Config.LightEstimationMode.DISABLED
                    c.instantPlacementMode = Config.InstantPlacementMode.LOCAL_Y_UP
                    if (s.isDepthModeSupported(Config.DepthMode.AUTOMATIC)) c.depthMode = Config.DepthMode.AUTOMATIC
                    arConfig = c
                    c.augmentedImageDatabase = images(s)
                    s.configure(c)
                }
                Diary.note(this, "AR session: depth " + (if (session?.isDepthModeSupported(Config.DepthMode.AUTOMATIC) == true) "supported" else "not supported"))
            } catch (e: Exception) { say("Google AR could not start: ${e.javaClass.simpleName}. This phone may not have it."); Diary.note(this, "AR failed: $e") }
        }
        try { session?.resume() } catch (e: Exception) { }
        if (needReloc && oldRef != null) {
            needReloc = false; relocating = true; relocFrom = System.currentTimeMillis(); picSeen = 0
            Diary.note(this, "FIND the room's picture (back in the app, mode $mode)")
            halfSaid = false; welcomeBack()
        }
        gl.onResume()
        link.open()
        door.open()
        ui.post(hello)
        if (Prefs.music(this) && mode == Mode.RACE) music.startTune()
    }
    override fun onPause() {
        // Google AR loses its map when the app is left: remember where the room's picture was in this one
        if (roomPic && spots.isNotEmpty() && (picRef != null || needReloc || relocating)) { if (!needReloc && !relocating) oldRef = picRef; needReloc = true; relocating = false; Diary.note(this, "app left during $mode: the room's picture will bring the track back") }
        markerPose.clear(); markerAt.clear(); picSeen = 0; picRef = null; steadyAt.clear(); seenRun.clear()
        if (mode == Mode.RACE) race?.let { Diary.note(this, raceReport(it, (System.currentTimeMillis() - raceT0) / 1000f, false)) }; super.onPause(); gl.onPause(); session?.pause(); ui.removeCallbacks(hello); door.stopOffer(); camDoor.stopOffer(); stopWait(false); talk?.stop(); music.stopTune() }
    override fun onDestroy() { if (live?.get() === this) live = null; super.onDestroy(); session?.close(); talk?.shutdown(); music.release(); link.close(); door.close(); share.close(); camDoor.stopOffer(); tvCam.close() }
    override fun onRequestPermissionsResult(rc: Int, p: Array<out String>, r: IntArray) { super.onRequestPermissionsResult(rc, p, r); if (r.firstOrNull() == PackageManager.PERMISSION_GRANTED) recreate() else say("The camera is needed to point at places in the bar.") }

    private val hello = object : Runnable { override fun run() { link.broadcast("HELLO", mode.name); paintRaceBtn(); ui.postDelayed(this, 2000) } }
    /** at the bar Race! becomes "Ready for the MC" (the MC's Start begins it); at home it races at once */
    private fun paintRaceBtn() {
        if (!::raceBtn.isInitialized) return
        val t = if (door.found) (if (es) "Lista · el MC arranca" else "Ready · MC starts it") else (if (es) "¡Arranquen!" else "Race!")
        if (raceBtn.text.toString() != t) { raceBtn.text = t; raceBtn.textSize = if (door.found) 17f else 20f }
    }

    private fun onLink(parts: List<String>, from: java.net.InetAddress) {
        // a TV view (or fan) that opened mid-race asks for the race it missed
        if (parts.getOrNull(1) == "WANT" && mode == Mode.RACE) { raceMsg?.let { m -> link.to(from, *m); race?.let { rc -> link.to(from, "CLOCK", "${rc.seed}", "%.2f".format(java.util.Locale.US, (System.currentTimeMillis() - raceT0) / 1000f)) } }; return }
        if (parts.size >= 4 && parts[1] == "PICK" && (mode == Mode.BUILD || mode == Mode.DONE)) {
            val id = parts[2].toIntOrNull() ?: return
            if (id !in 0..9) return
            val name = parts[3].replace(Regex("[|:,;]"), " ").trim().take(18)
            fanPicks[id] = name
            val shown = name.ifEmpty { if (es) Marble.PUB_ES[id] else Marble.PUB_EN[id] }
            if (joined[id] != shown) { joined[id] = shown; door.join(shown) }
            val base = if (es) Marble.PUB_ES[id] else Marble.PUB_EN[id]
            say(if (es) "WALT  El público eligió a $base" + (if (name.isNotEmpty() && name != base) " y le puso «$name»." else ".") else "WALT  A fan picked $base" + (if (name.isNotEmpty() && name != base) " and named it \"$name\"." else "."))
            music.clink(0.6f)
            refreshCounter()
        }
    }

    override fun onSurfaceCreated(g: GL10?, c: EGLConfig?) {
        tvCam.lostContext()
        GLES20.glClearColor(0f, 0f, 0f, 1f)
        val t = IntArray(1); GLES20.glGenTextures(1, t, 0); tex = t[0]
        GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        bgProg = Shade.program("attribute vec2 p; attribute vec2 t; varying vec2 v; void main(){ v=t; gl_Position=vec4(p,0.0,1.0); }",
            "#extension GL_OES_EGL_image_external : require\nprecision mediump float; varying vec2 v; uniform samplerExternalOES s; void main(){ gl_FragColor=vec4(texture2D(s,v).rgb,1.0); }")
        stage.init(withCamera = true); stage.setTheme(theme)
    }
    override fun onSurfaceChanged(g: GL10?, width: Int, height: Int) { w = width; h = height; GLES20.glViewport(0, 0, w, h); session?.setDisplayGeometry(windowManager.defaultDisplay.rotation, w, h) }

    override fun onDrawFrame(g: GL10?) {
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)
        val s = session ?: return
        try {
            s.setCameraTextureName(tex)
            val frame = s.update()
            if (frame.hasDisplayGeometryChanged()) { quad.position(0); uv.position(0); frame.transformCoordinates2d(Coordinates2d.OPENGL_NORMALIZED_DEVICE_COORDINATES, quad, Coordinates2d.TEXTURE_NORMALIZED, uv) }
            if (frame.timestamp != 0L) drawCamera()
            uv.position(0); uv.get(uvArr); uv.position(0); stage.shade.setEnv(tex, uvArr, w, h)
            val cam = frame.camera
            if (cam.trackingState != TrackingState.TRACKING) { postLabels(emptyList(), lost = true); return }
            fix?.let { t -> if (mode == Mode.BUILD || mode == Mode.TEST) bake(t) }
            cam.getViewMatrix(view, 0); cam.getProjectionMatrix(proj, 0, 0.03f, 60f)
            cam.pose.let { camPos[0] = it.tx(); camPos[1] = it.ty(); camPos[2] = it.tz() }
            // a race laid out in the old map: draw it through [fix] until it can be moved into this one
            fix?.let { t -> t.toMatrix(fixM, 0); Matrix.multiplyMM(tmpM, 0, view, 0, fixM, 0); System.arraycopy(tmpM, 0, view, 0, 16); val c = t.inverse().transformPoint(camPos); camPos[0] = c[0]; camPos[1] = c[1]; camPos[2] = c[2] }

            updateSpots(); settleTick()
            if (frames++ % 30 == 0L) for (pl in s.getAllTrackables(Plane::class.java)) if (pl.trackingState == TrackingState.TRACKING && pl.type == Plane.Type.HORIZONTAL_DOWNWARD_FACING) { val y = pl.centerPose.ty(); if (stage.ceilingY.isNaN() || y > stage.ceilingY) stage.ceilingY = y }
            var placeNow = false
            val watch = if (teaching) teachImg else roomImg
            for (img in frame.getUpdatedTrackables(AugmentedImage::class.java))
                if (img.trackingState == TrackingState.TRACKING && img.trackingMethod == AugmentedImage.TrackingMethod.FULL_TRACKING) { markerPose[img.name] = img.centerPose; markerAt[img.name] = System.currentTimeMillis(); if (img.name == watch) placeNow = true
                    val r = (seenRun[img.name] ?: 0) + 1; seenRun[img.name] = r; if (r >= 10) steadyAt[img.name] = System.currentTimeMillis() }
            for (k in seenRun.keys.toList()) if ((markerAt[k] ?: 0L) < System.currentTimeMillis() - 300) seenRun[k] = 0
            picSeen = if (placeNow) picSeen + 1 else 0
            if (twoPics && relocating) {
                val a = steadyAt["place"] ?: 0L; val b = steadyAt["place2"] ?: 0L
                if (a > relocFrom && b > relocFrom) { val pa = markerPose["place"]; val pb = markerPose["place2"]; if (pa != null && pb != null) relocatedPair(pa, pb) }
                else if ((a > relocFrom) != (b > relocFrom) && !halfSaid) { halfSaid = true; welcomeBack(true) }
            } else if (twoPics && roomPic && !relocating && !teaching) {
                val pa = markerPose["place"]; val pb = markerPose["place2"]; if (pa != null && pb != null) picRef = pairRef(pa, pb)
            }
            if (picSeen >= 12) markerPose[watch]?.let { pp ->
                if (teaching && teachImg == "place" && (markerAt[watch] ?: 0L) > teachAt && placeBitmap != null && teachStep && !teachSecond && roomChoicePhoto) {
                    // picture 1 learned: now picture 2
                    teaching = false; teachSecond = true; markMode = true
                    Diary.note(this, "ROOM picture 1 learned in %.1f s, asking for picture 2".format((System.currentTimeMillis() - teachAt) / 1000f))
                    ui.post { music.set(); snapBtn.text = if (es) "📸 Recordar la imagen 2" else "📸 Remember picture 2"; snapBtn.visibility = View.VISIBLE; overlay.postInvalidate()
                        say(if (es) "CHUY  ¡Imagen 1 ✓! Ahora otra en otro lado del cuarto, a más de un metro de la primera." else "CHUY  Picture 1 ✓! Now another one on a different side of the room, more than a metre from the first.") }
                    showRoomBtn(if (es) "Aquí solo hay una imagen" else "There's only one picture here") { oneOnly() }
                } else if (teaching && teachImg == "place2" && (markerAt[watch] ?: 0L) > teachAt) {
                    val pa = markerPose["place"]
                    if (pa == null || flat(pa, pp) < 1f) {
                        teaching = false; markMode = true; pic2Bitmap = null; reloadImages()
                        Diary.note(this, "ROOM picture 2 too close to picture 1 (%.2f m): asked for another".format(if (pa == null) 0f else flat(pa, pp)))
                        ui.post { snapBtn.visibility = View.VISIBLE; say(if (es) "WALT  Esa está muy cerca de la primera. Elige una a más de un metro." else "WALT  That one is too close to the first. Pick one more than a metre away.") }
                    } else {
                        teaching = false; teachStep = false; teachSecond = false; twoPics = true; roomPic = true; roomImg = "place"; picRef = pairRef(pa, pp)
                        Diary.note(this, "ROOM two pictures learned, %.1f m apart (look again from about %.1f m)".format(flat(pa, pp), lookDist))
                        showRoomBtn(null); stepFocus(false)
                        ui.post { setBtn.text = "Set it"; overlay.postInvalidate(); music.set(); say(if (es) "CHUY  ¡Las dos ✓! Si sales de la app, mira las dos y la pista vuelve en su lugar. Ahora, la línea de salida." else "CHUY  Both ✓! If you leave the app, look at both and the track comes back in place. Now, the start line.") }
                    }
                } else if (teaching && (markerAt[watch] ?: 0L) > teachAt) {
                    teaching = false; teachStep = false; roomPic = true; roomImg = teachImg; picRef = upright(pp); if (roomImg == "card") lookDist = 0.6f
                    Diary.note(this, "ROOM ${roomImg} learned in %.1f s (look again from about %.1f m)".format((System.currentTimeMillis() - teachAt) / 1000f, lookDist))
                    showRoomBtn(null); stepFocus(false)
                    ui.post { setBtn.text = "Set it"; overlay.postInvalidate(); music.set(); say(if (es) "CHUY  ¡Recordada ✓! Para traer la pista de vuelta, mírala a unos ${distText(lookDist)}. Ahora, la línea de salida." else "CHUY  Remembered ✓! To bring the track back, look at it from about ${distText(lookDist)}. Now, the start line.") }
                } else if (relocating && !twoPics && (markerAt[watch] ?: 0L) > relocFrom) relocated(pp)
                else if (roomPic && !relocating && !twoPics) picRef = upright(pp)
                Unit
            }
            if (relocating) {   // the track stays hidden until the picture is seen; a race keeps its own clock meanwhile
                if (mode == Mode.RACE) race?.let { val t = (System.currentTimeMillis() - raceT0) / 1000f; ui.post { raceTick(t) } }
                postLabels(emptyList(), lost = false); return
            }
            if (captureRequest) { captureRequest = false; capture(frame, cam) }
            if (savingRef == "pair") saving?.let { (v, n) -> val a = markerPose["place"]; val b = markerPose["place2"]
                if ((markerAt["place"] ?: 0L) > savingAt && (markerAt["place2"] ?: 0L) > savingAt && a != null && b != null) { saving = null; saveTrack(v, n, "pair", pairRef(a, b)) }
                else if (System.currentTimeMillis() - savingAt > 20000) { saving = null; saveFallback(v, n) } }
            else saving?.let { (v, n) -> val at = markerAt[savingRef] ?: 0L; if (at > savingAt) { saving = null; markerPose[savingRef]?.let { saveTrack(v, n, savingRef, it) } } else if (System.currentTimeMillis() - savingAt > 12000) { saving = null; saveFallback(v, n) }; Unit }
            pendingLoad?.let { pl -> if (!loadByStart && pl.ref == "pair") {
                val a = markerPose["place"]; val b = markerPose["place2"]
                if ((steadyAt["place"] ?: 0L) > loadStartedAt && (steadyAt["place2"] ?: 0L) > loadStartedAt && a != null && b != null) {
                    val r = pairRef(a, b); placeAll(pl, r); roomPic = true; roomImg = "place"; twoPics = true; picRef = r
                    lookDist = (maxOf(pl.markerWidth, pl.markerWidth2) * 3.5f).coerceIn(0.4f, 2.5f); startSettle()
                } } else if (!loadByStart && pl.ref != "start") { val at = markerAt[pl.ref] ?: 0L; if (at > loadStartedAt) markerPose[pl.ref]?.let { placeAll(pl, it); if (pl.ref == "place" || pl.ref == "card") { roomPic = true; roomImg = pl.ref; picRef = upright(it); lookDist = if (pl.ref == "card") 0.6f else (pl.markerWidth * 3.5f).coerceIn(0.4f, 2.5f) } } } }
            if (mode == Mode.BUILD && !racePage) aim(frame, cam)
            if (setRequest) { setRequest = false; val pl = pendingLoad; if (markMode) { captureRequest = true } else if (pl != null && (loadByStart || pl.ref == "start")) aimPlaced?.let { a -> placeAll(pl, startRefFrom(pl, a)) } else setPiece() }
            val now = System.currentTimeMillis()
            if (routeDirty && now - lastRouteBuild > 400) { routeDirty = false; lastRouteBuild = now; rebuildRoute() }

            val r = if (mode == Mode.RACE || mode == Mode.DONE) race?.route else route
            r?.let { stage.buildRoute(it) }
            for (sp in spots) {
                val blink = if (sp.drifted) (0.5f + 0.5f * kotlin.math.sin(now / 160f)) else 0f
                stage.drawPiece(sp.placed, view, proj, warn = blink)
                sp.wall?.let { wl -> stage.drawBracket(wl, sp.placed, view, proj) }
            }
            if (r != null) { stage.drawConnectors(view, proj, preview = mode == Mode.BUILD || mode == Mode.TEST); stage.drawFloaters(view, proj, now / 1000f); stage.drawSpectacle(view, proj, now / 1000f, if (mode == Mode.RACE) race else null, (now - raceT0) / 1000f) }
            stage.gateUp = if (mode == Mode.RACE) ((now - raceT0) / 800f).coerceIn(0f, 1f) else if (mode == Mode.DONE) 1f else 0f
            if (mode == Mode.BUILD && !racePage) {
                for (sp in spots) stage.drawPorts(sp.placed, view, proj)
                val pl = pendingLoad
                if (pl != null && (loadByStart || pl.ref == "start")) aimPlaced?.let { a -> val ref = startRefFrom(pl, a); for (rp in pl.pieces) stage.drawPiece(ghostOf(pl, rp, ref), view, proj, ghost = true) }
                else if (!markMode) aimPlaced?.let { g ->
                    stage.drawPiece(g, view, proj, ghost = true); stage.drawPorts(g, view, proj)
                    if (replacing < 0) spots.lastOrNull()?.let { stage.drawLink(it.placed, g, view, proj) }
                }
            }
            when (mode) {
                Mode.TEST -> route?.let { rt -> testS += 0.5f / 60f; stage.drawTestMarble(rt, testS, view, proj, camPos, now / 1000f); if (testS >= rt.length) ui.post { endTest() } }
                Mode.RACE, Mode.DONE -> race?.let { rc ->
                    val t = if (mode == Mode.DONE) rc.duration else (now - raceT0) / 1000f
                    stage.drawMarbles(rc, t, view, proj, camPos, picked = fanPicks.keys.firstOrNull() ?: -1)
                    if (mode == Mode.RACE) ui.post { raceTick(t) }
                    tvCam.maybeRender(rc, (now - raceT0) / 1000f, w, h) { stage.shade.setEnv(tex, uvArr, w, h) }
                }
                else -> {}
            }
            share.after(w, h)
            postLabels(spots.mapIndexedNotNull { i, sp -> project(sp.placed.x, sp.placed.y + 0.3f * sp.placed.size(), sp.placed.z)?.let { top -> val c = project(sp.placed.x, sp.placed.y + 0.1f * sp.placed.size(), sp.placed.z) ?: top; Label(top[0], top[1], "${i + 1}", sp.drifted, c[0], c[1]) } }, lost = false)
        } catch (e: Exception) { }
    }

    /** The ghost: where the centre dot points, our design against the real place. Walls keep half a metre out. */
    private fun aim(frame: com.google.ar.core.Frame, cam: com.google.ar.core.Camera) {
        val cx = w / 2f; val cy = h * 0.46f
        var hit: HitResult? = frame.hitTest(cx, cy).firstOrNull { r ->
            when (val t = r.trackable) { is Plane -> t.isPoseInPolygon(r.hitPose); is DepthPoint -> true; is Point -> t.orientationMode == Point.OrientationMode.ESTIMATED_SURFACE_NORMAL; else -> false }
        }
        if (hit == null) {
            if (searchStart == 0L) searchStart = System.currentTimeMillis()
            if (System.currentTimeMillis() - searchStart > 3000) hit = frame.hitTestInstantPlacement(cx, cy, 1.2f).firstOrNull()
        } else searchStart = 0L
        aimHit = hit
        if (hit == null) { aimPlaced = null; aimWall = null; return }
        val hp = hit.hitPose
        val p = floatArrayOf(hp.tx(), hp.ty(), hp.tz())
        val n = hp.yAxis
        val wall = abs(n[1]) < 0.5f && hit.trackable !is com.google.ar.core.InstantPlacementPoint
        var pos = p
        if (wall) {
            // the normal must point back into the room, toward the phone
            val toCam = floatArrayOf(camPos[0] - p[0], 0f, camPos[2] - p[2])
            val nn = if (n[0] * toCam[0] + n[2] * toCam[2] < 0) floatArrayOf(-n[0], 0f, -n[2]) else floatArrayOf(n[0], 0f, n[2])
            pos = Route.offWall(p, nn)
            pos[1] -= 0.15f
        }
        // the piece faces away from you, plus the nudges
        val f = cam.displayOrientedPose.zAxis
        val yaw = atan2(-f[0], -f[2]) + yawNudge
        val pc = if (replacing >= 0) spots[replacing].placed.piece else family
        aimPlaced = Route.Placed(pc, pos[0], pos[1] + heightNudge, pos[2], yaw, wall, if (pc == Piece.START) scaleNudge else trackSize()).also { g -> if (replacing < 0) spots.lastOrNull()?.let { Route.orient(Route.exitOf(it.placed), g) } }
        aimWall = if (wall) p else null
    }

    private fun setPiece() {
        val hit = aimHit; val pl = aimPlaced
        if (hit == null || pl == null) { ui.post { say(if (es) "Todavía no encuentro ese lugar. Mueve el teléfono despacio." else "I can't find that spot yet. Move the phone slowly.") }; return }
        val bell = spots.indexOfFirst { it.placed.piece == Piece.FINISH }
        if (pl.piece == Piece.FINISH && bell >= 0 && bell != replacing) {
            Diary.note(this, "FINISH twice: piece ${bell + 1} is already the finish, second one not placed")
            ui.post { say(if (es) "Ya hay una meta: la ${bell + 1}. Tócala para moverla." else "There's already a finish: piece ${bell + 1}. Tap it to move it."); choose(nextFamily()) }
            return
        }
        val anchor = try { hit.createAnchor() } catch (e: Exception) { null } ?: return
        val ap = anchor.pose
        val offset = floatArrayOf(pl.x - ap.tx(), pl.y - ap.ty(), pl.z - ap.tz())
        val sp = Spot(pl, anchor, aimWall?.clone(), offset, floatArrayOf(ap.tx(), ap.ty(), ap.tz()))
        val idx = replacing
        if (idx >= 0) { spots[idx].anchor?.detach(); spots[idx] = sp; replacing = -1 }
        else spots.add(sp)
        routeDirty = true
        val kind = when (hit.trackable) { is Plane -> "plane " + (hit.trackable as Plane).type; is DepthPoint -> "depth"; is Point -> "point"; else -> "instant" }
        Diary.note(this, (if (idx >= 0) "MOVE piece ${idx + 1}" else "SET piece ${spots.size}") + " ${pl.piece} at %.2f %.2f %.2f yaw %.0f size %.1f %s %s".format(pl.x, pl.y, pl.z, Math.toDegrees(pl.yaw.toDouble()), pl.scale, if (pl.onWall) "wall" else "surface", kind))
        ui.post {
            music.set(); remark(pl)
            scaleNudge = trackSize()
            when {
                pl.piece == Piece.PORTAL_IN && idx < 0 -> choose(Piece.PORTAL_OUT)
                idx >= 0 -> choose(family)
                else -> choose(nextFamily())
            }
            if (idx < 0 && !loop && !loopHinted && spots.size >= 4) { loopHinted = true; ui.postDelayed({ say(if (es) "CHUY  ¿Quieres vueltas? En 🏁 Carrera, el botón Pista: abierta, 1, 2 o 3 vueltas." else "CHUY  Want laps? On 🏁 Race, the Track button: open, 1, 2 or 3 laps."); raceTab.animate().scaleX(1.06f).scaleY(1.06f).setDuration(220).withEndAction { raceTab.animate().scaleX(1f).scaleY(1f).setDuration(220).start() }.start() }, 2500) }
            refreshCounter()
        }
    }

    /**
     * Drift check (founder, Nov 16): where each piece should be vs where Google AR holds it now. A piece far away or out
     * of sight is simply not being watched (Google AR pauses it): that is normal, not a slip (lesson from the founder's
     * 60 m track, where piece 9 blinked and blocked everything). Only a sudden jump or a lost anchor counts.
     */
    private var lastSample = 0L
    private fun updateSpots() {
        val now = System.currentTimeMillis()
        // twice a second, every watched piece's move since the last look; when Google AR re-lines up the whole room
        // (founder's 05:20 session: all nine "jumped" ~2.5 m at once) they all move together, and that is not a slip:
        // only a piece that moved differently from the rest blinks
        if (now - lastSample > 500) {
            lastSample = now
            val moves = spots.mapNotNull { sp -> val a = sp.anchor; if (a != null && a.trackingState == TrackingState.TRACKING) { val p = a.pose; sp to floatArrayOf(p.tx() - sp.last[0], p.ty() - sp.last[1], p.tz() - sp.last[2]) } else null }
            fun med(k: Int) = moves.map { it.second[k] }.sorted().let { if (it.size >= 2) it[it.size / 2] else 0f }
            val c = floatArrayOf(med(0), med(1), med(2))
            for ((sp, j) in moves) {
                val own = sqrt((j[0] - c[0]).let { it * it } + (j[1] - c[1]).let { it * it } + (j[2] - c[2]).let { it * it })
                if (own > 0.3f && !sp.drifted) { sp.drifted = true; sp.why = "moved %.2f m on its own".format(own); val i = spots.indexOf(sp); Diary.note(this, "BLINK piece ${i + 1} ${sp.placed.piece}: ${sp.why}"); ui.post { refreshCounter() } }
                sp.anchor?.pose?.let { sp.last = floatArrayOf(it.tx(), it.ty(), it.tz()) }
            }
            val shift = sqrt(c[0] * c[0] + c[1] * c[1] + c[2] * c[2])
            if (shift > 0.25f) Diary.note(this, "ROOM re-lined by Google AR: every piece moved %.2f m together (no blink)".format(shift))
        }
        for ((i, sp) in spots.withIndex()) {
            val a = sp.anchor ?: continue
            if (a.trackingState == TrackingState.STOPPED && !sp.drifted) { sp.drifted = true; sp.why = "anchor lost"; Diary.note(this, "BLINK piece ${i + 1} ${sp.placed.piece}: anchor lost"); ui.post { refreshCounter() } }
            if (a.trackingState == TrackingState.TRACKING && mode == Mode.BUILD && !sp.drifted) {
                val p = a.pose
                val nx = p.tx() + sp.offset[0]; val ny = p.ty() + sp.offset[1]; val nz = p.tz() + sp.offset[2]
                if (abs(nx - sp.placed.x) + abs(ny - sp.placed.y) + abs(nz - sp.placed.z) > 0.01f) {
                    sp.placed = Route.Placed(sp.placed.piece, nx, ny, nz, sp.placed.yaw, sp.placed.onWall, sp.placed.scale).also { it.auto = sp.placed.auto }; routeDirty = true
                }
            }
        }
    }


    private fun rebuildRoute() {
        val list = spots.map { it.placed }
        route = if (list.isEmpty()) null else Route(list, loop, laps)
        ui.post {
            refreshCounter()
            route?.problems?.firstOrNull { it.contains("apart") }?.let { say("WALT  $it") }
        }
    }

    private fun testRoll() {
        val r = route ?: return
        if (r.px.size < 3 || mode != Mode.BUILD) return
        testS = 0f; mode = Mode.TEST; music.clink()
    }
    private fun endTest() { if (mode == Mode.TEST) mode = Mode.BUILD }

    // ---------- the race ----------
    /** Race! at home starts the race; at the bar (Nightlife heard) it tells the console "Marblation is ready" and waits for the MC. */
    private fun raceTapped() {
        if (!door.found) { startRace(); return }
        if (!canRace()) return
        beginWait()
    }

    private fun canRace(): Boolean {
        if (relocating || teachStep) { Diary.note(this, "RACE tapped while ${if (relocating) "finding the room" else "on the room step"}: ignored"); return false }
        val r0 = route ?: return false
        if (!r0.ready()) { say("WALT  " + (r0.problems.firstOrNull() ?: "Place the start line, then close the loop or place the bell.")); return false }
        val blinking = spots.withIndex().filter { it.value.drifted }.map { it.index + 1 }
        if (blinking.isNotEmpty() && System.currentTimeMillis() > raceAnywayUntil) {
            raceAnywayUntil = System.currentTimeMillis() + 5000
            // founder 12-03: "1, 2, 3, 4, 5, 6, 7, 8, 9 is blinking" read like a robot; say it the way a person would
            val which = when { blinking.size == spots.size -> if (es) "Todas las piezas parpadean" else "All the pieces are blinking"
                blinking.size == 1 -> if (es) "La pieza ${blinking[0]} parpadea" else "Piece ${blinking[0]} is blinking"
                else -> if (es) "Las piezas ${blinking.dropLast(1).joinToString()} y ${blinking.last()} parpadean" else "Pieces ${blinking.dropLast(1).joinToString()} and ${blinking.last()} are blinking" }
            say(if (es) "WALT  $which: Google AR perdió su lugar. Toca una en 🔨 Construir para moverla, o toca otra vez para correr así." else "WALT  $which: Google AR lost their spot. Tap one on 🔨 Build to move it, or tap again to race anyway.")
            Diary.note(this, "RACE tapped with blinking pieces $blinking"); return false
        }
        return true
    }

    // ---- at the bar: wait for the MC's Start on Nightlife (founder 12-03: "The games connected to NL should start when the MC says so")
    private var waitThread: Thread? = null
    private fun beginWait() {
        if (waitingMC) return
        waitingMC = true
        Diary.note(this, "NIGHTLIFE waiting for the MC: /ready every 3 s from Track")
        showPanel(if (es) "Esperando al MC" else "Waiting for the MC",
            if (es) "La consola del bar ya dice «Marblation está lista». La carrera arranca cuando el MC toca Start." else "The bar's console now says \"Marblation is ready\". The race starts when the MC taps Start.",
            (if (es) "Cancelar" else "Cancel") to { stopWait(true) })
        val t = Thread {
            var lastReady = 0L
            while (waitingMC) {
                val now = System.currentTimeMillis()
                if (now - lastReady > 3000) { lastReady = now; door.ready(fanPicks.values.filter { it.isNotEmpty() }) }
                val m = door.askMatch()
                if (m != null && m.optString("game") == ForNightlife.GAME && m.optString("match").isNotEmpty()) {
                    val id = m.optString("match"); val label = m.optString("label")
                    ui.post { if (waitingMC) { waitingMC = false; closePanel(); Diary.note(this, "NIGHTLIFE the MC started $id ${label}"); startRace(id) } }
                    break
                }
                Thread.sleep(1000)
            }
        }.apply { isDaemon = true; start() }
        waitThread = t
    }
    private fun stopWait(byPlayer: Boolean) {
        if (!waitingMC) return
        waitingMC = false; waitThread = null
        if (byPlayer) Diary.note(this, "NIGHTLIFE stopped waiting for the MC (Cancel)")
        closePanel()
    }

    /** while a race the MC started runs: if Nightlife's match turns {} or another game, the MC pressed Match over */
    private fun watchMC(id: String) {
        Thread {
            while (mcRace && mode == Mode.RACE) {
                Thread.sleep(1000)
                val m = door.askMatch() ?: continue
                if (m.optString("match") != id && mcRace && mode == Mode.RACE) { ui.post { mcStopped(id) }; break }
            }
        }.apply { isDaemon = true; start() }
    }
    private fun mcStopped(id: String) {
        if (mode != Mode.RACE) return
        Diary.note(this, "NIGHTLIFE the MC ended $id (Match over): race stopped, waiting again")
        mcRace = false; mode = Mode.BUILD; race = null
        talk?.shutdown(); talk = null; music.excited = false; music.stopTune()
        door.stopOffer(); camDoor.stopOffer()
        tray.visibility = View.VISIBLE; setPage(true)
        say(if (es) "WALT  El MC terminó la carrera. Esperamos su próxima señal." else "WALT  The MC ended the race. We wait for the next Start.")
        beginWait()
    }

    private fun startRace(nlMatch: String? = null) {
        if (nlMatch == null && !canRace()) return
        val r0 = route ?: return
        replacing = -1
        val seed = System.currentTimeMillis()
        val placedNow = spots.map { it.placed }
        val rt = Route(placedNow, loop, laps)
        val field = Marble.field(seed, kind, theme)
        for ((id, n) in fanPicks) if (n.isNotEmpty()) field[id].fanName = n
        race = Race(rt, field, seed)
        stage.buildRoute(rt)
        mode = Mode.RACE; nextSfx = 0
        raceT0 = System.currentTimeMillis()
        tray.visibility = View.GONE; nudges.visibility = View.GONE; results.visibility = View.GONE
        talk?.shutdown()
        talk = Talk(this, es, Prefs.spicy(this), theme).also { tk ->
            tk.onLine = { who, text -> ui.post { say(who.name + "  " + text); if (Prefs.voices(this)) music.duck = 0.35f; Diary.note(this, "SAY " + (if (Prefs.voices(this)) "" else "(silent) ") + who.name + "  " + text) } }
            tk.onRitual = { k -> if (k == "last") ui.post { music.excited = true; music.drumRoll() } }
        }
        // the voices need a moment to wake; the race starts right away and the opening line follows
        ui.postDelayed({ race?.let { rc -> talk?.start(rc, fanPicks.keys.firstOrNull() ?: -1, fanPicks.values.firstOrNull() ?: "") } }, 400)
        music.excited = false
        if (Prefs.music(this)) music.startTune()
        music.barrel()
        val picks = fanPicks.entries.joinToString(",") { "${it.key}:${it.value}" }
        matchId = nlMatch ?: door.beaconMatch ?: ForNightlife.ownMatch(seed)
        mcRace = nlMatch != null; if (mcRace) watchMC(matchId)
        val msg = arrayOf("RACE", "$seed", Route.encode(placedNow), picks, if (loop) "1" else "0", "$laps", kind.name, theme.name, matchId)
        raceMsg = msg
        door.offer(matchId)   // this phone's own screen (the real bar + the race) can go to the TVs
        camDoor.offer(matchId)   // and Marblation's own drawn camera, so nobody has to follow the race with the phone
        link.broadcast(*msg)
        Diary.note(this, "RACE seed $seed · ${theme.name.lowercase()} · ${kind.name.lowercase()} · " + (if (loop) "loop $laps lap(s) · " else "") + "${rt.pieces.size} pieces · %.1f m · %.0f s · order ${race!!.order.joinToString(" ")}".format(rt.length, race!!.duration))
    }

    private var lastClock = 0L
    private var lastClinkMs = 0L
    private fun raceTick(t: Float) {
        val rc = race ?: return
        if (mode != Mode.RACE) return
        talk?.tick(t)
        if (talk?.speaking != true) music.duck = 1f
        val now = System.currentTimeMillis()
        if (now - lastClock > 500) { lastClock = now; link.broadcast("CLOCK", "${rc.seed}", "%.2f".format(java.util.Locale.US, t)) }
        while (nextSfx < rc.events.size && rc.events[nextSfx].t <= t) {
            val e = rc.events[nextSfx++]
            when (e.type) {
                Race.Ev.PORTAL_IN -> if (e.a % 3 == 0) music.hatchIn()
                Race.Ev.PORTAL_OUT -> if (e.a % 3 == 0) music.ding()
                Race.Ev.LAUNCH -> music.sneeze()
                Race.Ev.SPLASH -> music.splash()
                Race.Ev.MUGS -> music.magic()
                Race.Ev.TIGHT_PACK -> { music.clink(0.5f); music.clink(0.35f) }
                Race.Ev.CLINK -> { val nowMs = System.currentTimeMillis(); if (nowMs - lastClinkMs > 90) { lastClinkMs = nowMs; music.clink((0.15f + e.c / 100f * 0.7f).coerceAtMost(0.85f)) } }
                Race.Ev.FINISH -> music.lastOrdersBell()
                else -> {}
            }
            if (e.type == Race.Ev.LAST_STRETCH) camDoor.moment()   // the run-in and the finish: the drawn camera follows it by itself
        }
        val places = rc.placesAt(t)
        counter.text = (if (es) "1° " else "1st ") + rc.marbles[places[0]].name(es) + " · " + "%.0f s".format(t)
        if (t >= rc.duration) finishRace(rc)
    }

    private fun finishRace(rc: Race) {
        mode = Mode.DONE
        Diary.note(this, raceReport(rc, rc.duration, true))
        music.excited = false
        ui.postDelayed({ music.stopTune() }, 6000)
        results.removeAllViews()
        results.addView(Look.text(this, if (es) "Resultados" else "Results", 20f, true))
        for (k in 0 until Race.N) {
            val id = rc.order[k]; val mb = rc.marbles[id]
            val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            row.addView(View(this).apply { background = android.graphics.drawable.GradientDrawable().apply { shape = android.graphics.drawable.GradientDrawable.OVAL; setColor(Pal.hex(Pal.marbles[id])) } }, LinearLayout.LayoutParams(Look.dpi(this, 14f), Look.dpi(this, 14f)))
            row.addView(Look.text(this, "  ${k + 1}.  ${mb.name(es)}", 15f, k == 0))
            row.addView(Look.text(this, "  · ${if (es) mb.cls.es else mb.cls.en}" + (if (fanPicks.containsKey(id)) (if (es) " · del público" else " · fan's pick") else ""), 13f, false, 0xCCFFFFFF.toInt()))
            results.addView(row, lp(top = if (k == 0) 12f else 4f))
        }
        val again = Look.button(this, if (es) "Otra carrera" else "Race again", main = true) { results.visibility = View.GONE; mode = Mode.BUILD; tray.visibility = View.VISIBLE; raceTapped() }
        val edit = Look.button(this, if (es) "Cambiar pista" else "Change the track") { results.visibility = View.GONE; mode = Mode.BUILD; tray.visibility = View.VISIBLE; setPage(false) }
        results.addView(Look.row(this, 12f, edit, again), lp(top = 16f))
        results.visibility = View.VISIBLE; results.alpha = 0f; results.scaleX = 0.96f; results.scaleY = 0.96f
        results.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(220).start()
        link.broadcast("DONE", "${rc.seed}")
        // the end result to Nightlife: this phone is the race's host, so it is the one that knows it
        val res = ForNightlife.result(rc, fanPicks, matchId.ifEmpty { ForNightlife.ownMatch(rc.seed) }, es)
        door.send("/result", res.toString(), forMs = 60_000)
        // this phone shows the end (the results card over the bar): after ~10 s, FREE, and the TVs go back to Nightlife
        val m = matchId
        ui.postDelayed({ if (mode == Mode.DONE && race?.seed == rc.seed) { door.send("/free", org.json.JSONObject().put("match", m).put("result", res).toString()); door.stopOffer(); camDoor.stopOffer() } }, 10_000)
        mcRace = false
    }

    /** One diary line: who won, the times, who never reached the line, the big moments (founder: see how races went). */
    private fun raceReport(rc: Race, t: Float, watchedToEnd: Boolean): String {
        fun nm(i: Int) = rc.marbles[i].name(false)
        val c = rc.events.groupingBy { it.type }.eachCount()
        val photo = c.containsKey(Race.Ev.PHOTO_FINISH)
        return (if (watchedToEnd) "RESULT" else "RACE LEFT at %.0f s of %.0f ·".format(t, rc.duration)) +
            " seed ${rc.seed} · winner ${nm(rc.order[0])} (${rc.marbles[rc.order[0]].cls.en}) · " +
            rc.order.withIndex().joinToString(", ") { (k, i) -> "${k + 1}. ${nm(i)} %.1f s".format(rc.finishTime[i]) } +
            " · " + (if (rc.allReached) "all 10 reached the line" else "NOT all reached the line (time ran out)") +
            (if (photo) " · photo finish" else "") +
            " · lead changes ${c[Race.Ev.LEAD_CHANGE] ?: 0}, laps ${c[Race.Ev.LAP] ?: 0}, launches ${c[Race.Ev.LAUNCH] ?: 0}, portals ${c[Race.Ev.PORTAL_IN] ?: 0}, quiet spells ${c[Race.Ev.QUIET] ?: 0}"
    }

    // ---------- the numbered labels and slipped warnings, over the camera ----------
    private class Label(val x: Float, val y: Float, val text: String, val drifted: Boolean, val cx: Float = x, val cy: Float = y)
    @Volatile private var labels: List<Label> = emptyList()
    @Volatile private var lostTracking = false
    private fun postLabels(l: List<Label>, lost: Boolean) { labels = l; lostTracking = lost; overlay.postInvalidate() }
    private fun project(x: Float, y: Float, z: Float): FloatArray? {
        val vp = FloatArray(16); Matrix.multiplyMM(vp, 0, proj, 0, view, 0)
        val v = floatArrayOf(x, y, z, 1f); val o = FloatArray(4); Matrix.multiplyMV(o, 0, vp, 0, v, 0)
        if (o[3] <= 0.01f) return null
        return floatArrayOf((o[0] / o[3] * 0.5f + 0.5f) * w, (1f - (o[1] / o[3] * 0.5f + 0.5f)) * h)
    }

    private inner class Labels : View(this@BuildActivity) {
        private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val tp = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER; isFakeBoldText = true }
        private val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Look.WARN; textSize = Look.dp(this@BuildActivity, 12f); textAlign = Paint.Align.CENTER }
        // pinch to size (founder): the ghost, or the grabbed piece, grows or shrinks and keeps its shape
        private val pinch = android.view.ScaleGestureDetector(this@BuildActivity, object : android.view.ScaleGestureDetector.SimpleOnScaleGestureListener() {
            override fun onScale(d: android.view.ScaleGestureDetector): Boolean { resizeTrack(d.scaleFactor, note = false); return true }
            override fun onScaleEnd(d: android.view.ScaleGestureDetector) { Diary.note(this@BuildActivity, "SIZE whole track ×%.2f".format(trackSize())) }
        })
        init { setOnTouchListener { _, e -> pinch.onTouchEvent(e); if (e.action == MotionEvent.ACTION_UP && !pinch.isInProgress && e.pointerCount == 1) tapLabel(e.x, e.y); true } }
        override fun onDraw(c: Canvas) {
            val r = Look.dp(context, 13f)
            tp.textSize = Look.dp(context, 13f)
            // the aim dot
            if (mode == Mode.BUILD && !racePage) { p.style = Paint.Style.STROKE; p.strokeWidth = Look.dp(context, 2f); p.color = Color.WHITE; c.drawCircle(width / 2f, height * 0.46f, Look.dp(context, 8f), p) }
            if (markMode) { p.style = Paint.Style.STROKE; p.strokeWidth = Look.dp(context, 3f); p.color = Look.GHOST; val sq = minOf(width, height) * 0.6f; c.drawRect(width / 2f - sq / 2, height * 0.46f - sq / 2, width / 2f + sq / 2, height * 0.46f + sq / 2, p) }
            p.style = Paint.Style.FILL
            for (l in labels) {
                val blink = l.drifted && (System.currentTimeMillis() / 400) % 2 == 0L
                p.color = if (l.drifted) Look.WARN else Look.CHROME
                if (blink) { p.alpha = 90; c.drawCircle(l.x, l.y, r * 1.7f, p); p.alpha = 255 }
                c.drawCircle(l.x, l.y, r, p)
                tp.color = 0xFF111111.toInt(); c.drawText(l.text, l.x, l.y + tp.textSize * 0.36f, tp)
                if (l.drifted) c.drawText(if (es) "${l.text} se movió · apúntale otra vez" else "${l.text} slipped · point at me again", l.x, l.y + r * 2.4f, small)
            }
            if (lostTracking) { small.color = Color.WHITE; c.drawText(if (es) "Buscando el lugar… mueve el teléfono despacio" else "Finding the room… move the phone slowly", width / 2f, height * 0.3f, small); small.color = Look.WARN }
            if (labels.any { it.drifted }) postInvalidateDelayed(200)
        }
        /** Tap a piece itself or its number to grab it (founder: he couldn't choose piece 9 and move it). */
        private fun tapLabel(x: Float, y: Float): Boolean {
            if (mode != Mode.BUILD) return false
            val r = Look.dp(context, 48f)
            var best = -1; var bestD = Float.MAX_VALUE
            for ((i, l) in labels.withIndex()) {
                val d = minOf(kotlin.math.hypot(l.x - x, l.y - y), kotlin.math.hypot(l.cx - x, l.cy - y))
                if (d < r && d < bestD) { best = i; bestD = d }
            }
            if (best < 0) return false
            select(labels[best].text.toInt() - 1)
            return true
        }
    }

    private fun drawCamera() {
        GLES20.glDisable(GLES20.GL_DEPTH_TEST); GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glUseProgram(bgProg)
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, tex)
        val pa = GLES20.glGetAttribLocation(bgProg, "p"); val ta = GLES20.glGetAttribLocation(bgProg, "t")
        quad.position(0); uv.position(0)
        GLES20.glVertexAttribPointer(pa, 2, GLES20.GL_FLOAT, false, 0, quad); GLES20.glVertexAttribPointer(ta, 2, GLES20.GL_FLOAT, false, 0, uv)
        GLES20.glEnableVertexAttribArray(pa); GLES20.glEnableVertexAttribArray(ta)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(pa); GLES20.glDisableVertexAttribArray(ta)
    }
    private fun fb(a: FloatArray): FloatBuffer = ByteBuffer.allocateDirect(a.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply { put(a); position(0) }
}

/** A plain-text diary of what happened, in the app's own files folder, so CC can read the results after a test. */
object Diary {
    fun note(c: android.content.Context, s: String) {
        try {
            val d = c.getExternalFilesDir(null) ?: c.filesDir
            File(d, "diary.txt").appendText(java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.US).format(java.util.Date()) + "  " + s + "\n")
        } catch (e: Exception) { }
    }
}
