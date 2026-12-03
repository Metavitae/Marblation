package com.metavitae.marblation

import android.content.Context
import com.google.ar.core.Pose
import com.metavitae.marblation.engine.Piece
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Saved tracks, by place (founder, Nov 16: a different track in each bar or restaurant). Every piece is kept relative
 * to a reference: the printed start card when the phone saw it (route 2, exact), otherwise the start barrel (route 1:
 * point at the barrel's spot and the rest follows).
 */
object Tracks {
    class Rel(val piece: Piece, val pose: FloatArray /* tx ty tz qx qy qz qw */, val onWall: Boolean, val wall: FloatArray?)
    class Saved(val venue: String, val name: String, val ref: String, val loop: Boolean, val laps: Int, val size: Float, val pieces: List<Rel>, val at: Long, val markerWidth: Float = 0f, val theme: com.metavitae.marblation.engine.Theme = com.metavitae.marblation.engine.Theme.PUB, val markerWidth2: Float = 0f)

    private fun dir(c: Context) = File(c.getExternalFilesDir(null) ?: c.filesDir, "tracks").apply { mkdirs() }
    /** The photo of the place's own marker (a poster, a patterned wall...), kept beside the track. */
    fun markerFile(c: Context, venue: String, name: String) = File(dir(c), file(c, venue, name).name.removeSuffix(".json") + ".png")
    /** the room's second picture (ref "pair": the track's turn comes from the line between the two, founder 12-02) */
    fun markerFile2(c: Context, venue: String, name: String) = File(dir(c), file(c, venue, name).name.removeSuffix(".json") + "_2.png")
    private fun file(c: Context, venue: String, name: String) = File(dir(c), (venue + "__" + name).replace(Regex("[^A-Za-z0-9áéíóúñÁÉÍÓÚÑ _-]"), "_") + ".json")

    fun save(c: Context, s: Saved) {
        val o = JSONObject().put("venue", s.venue).put("name", s.name).put("ref", s.ref).put("loop", s.loop).put("laps", s.laps).put("size", s.size.toDouble()).put("at", s.at).put("markerWidth", s.markerWidth.toDouble()).put("theme", s.theme.name).put("markerWidth2", s.markerWidth2.toDouble())
        val arr = JSONArray()
        for (r in s.pieces) {
            val p = JSONObject().put("piece", r.piece.name).put("onWall", r.onWall).put("pose", JSONArray(r.pose.map { it.toDouble() }))
            r.wall?.let { p.put("wall", JSONArray(it.map { v -> v.toDouble() })) }
            arr.put(p)
        }
        o.put("pieces", arr)
        file(c, s.venue, s.name).writeText(o.toString(1))
    }

    fun all(c: Context): List<Saved> = (dir(c).listFiles() ?: emptyArray()).filter { it.name.endsWith(".json") }.mapNotNull { f ->
        try {
            val o = JSONObject(f.readText())
            val arr = o.getJSONArray("pieces")
            val ps = (0 until arr.length()).map { i ->
                val p = arr.getJSONObject(i)
                val pose = p.getJSONArray("pose").let { a -> FloatArray(7) { a.getDouble(it).toFloat() } }
                val wall = if (p.has("wall")) p.getJSONArray("wall").let { a -> FloatArray(3) { a.getDouble(it).toFloat() } } else null
                Rel(Piece.valueOf(p.getString("piece")), pose, p.getBoolean("onWall"), wall)
            }
            Saved(o.getString("venue"), o.getString("name"), o.getString("ref"), o.getBoolean("loop"), o.getInt("laps"), o.getDouble("size").toFloat(), ps, o.getLong("at"), o.optDouble("markerWidth", 0.0).toFloat(), runCatching { com.metavitae.marblation.engine.Theme.valueOf(o.optString("theme", "PUB")) }.getOrDefault(com.metavitae.marblation.engine.Theme.PUB), o.optDouble("markerWidth2", 0.0).toFloat())
        } catch (e: Exception) { null }
    }.sortedWith(compareBy<Saved> { it.venue.lowercase() }.thenByDescending { it.at })

    /** A new track's name (founder 12-03: "named after the selected theme besides the date"): "Canada Day · 3 Dec",
     *  then "Canada Day · 3 Dec (2)" for a second one the same day in the same place. The player can type over it. */
    fun defaultName(c: Context, venue: String, theme: com.metavitae.marblation.engine.Theme, es: Boolean): String {
        val base = theme.title(es) + " · " + dateText(System.currentTimeMillis(), es)
        val taken = all(c).filter { it.venue == venue }.map { it.name }.toSet()
        if (base !in taken) return base
        var k = 2; while ("$base ($k)" in taken) k++
        return "$base ($k)"
    }
    fun dateText(at: Long, es: Boolean): String = java.text.SimpleDateFormat("d MMM", if (es) java.util.Locale("es", "MX") else java.util.Locale.UK).format(java.util.Date(at)).replace(".", "")
    /** How a saved track reads in the list: its name, then its theme and date when the name doesn't already say them. */
    fun label(t: Saved, es: Boolean): String {
        val theme = t.theme.title(es); val date = dateText(t.at, es)
        val extra = listOfNotNull(theme.takeIf { !t.name.contains(it) }, date.takeIf { !t.name.contains(it) })
        return t.name + (if (extra.isEmpty()) "" else " · " + extra.joinToString(" · "))
    }

    fun find(c: Context, venue: String, name: String) = all(c).firstOrNull { it.venue == venue && it.name == name }

    /** A piece's pose in the room: its position, turned about the vertical by its yaw. */
    fun pieceToPose(x: Float, y: Float, z: Float, yaw: Float): Pose = Pose(floatArrayOf(x, y, z), floatArrayOf(0f, kotlin.math.sin(yaw / 2), 0f, kotlin.math.cos(yaw / 2)))
    fun poseArray(p: Pose) = floatArrayOf(p.tx(), p.ty(), p.tz(), p.qx(), p.qy(), p.qz(), p.qw())
    fun arrayPose(a: FloatArray) = Pose(floatArrayOf(a[0], a[1], a[2]), floatArrayOf(a[3], a[4], a[5], a[6]))
    /** The yaw (turn about the vertical) of a pose, from where its forward axis points. */
    fun yawOf(p: Pose): Float { val z = p.zAxis; return kotlin.math.atan2(z[0], z[2]) }
}
