package com.metavitae.marblation

import android.app.Activity
import android.content.Intent
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.google.ar.core.ArCoreApk

/** Home: build the track (phones with Google AR), be the fan's phone (any phone), settings, the Lab. */
class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    override fun onCreate(b: Bundle?) { super.onCreate(b); render() }
    override fun onResume() { super.onResume(); render() }

    private fun render() {
        val es = Prefs.spanish(this)
        root = FrameLayout(this)
        root.background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF3A2416.toInt(), 0xFF24160D.toInt(), 0xFF140C07.toInt()))
        val m = Look.dpi(this, 16f)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(m + m / 2, Look.dpi(context, 64f), m + m / 2, m * 2) }
        col.addView(Look.text(this, "KITHE PRESENTS", 12f, false, 0xB3FFFFFF.toInt()).apply { letterSpacing = 0.2f })
        col.addView(Look.text(this, "Marblation", 40f, true, Look.CHROME), lpw(8f))
        col.addView(Look.text(this, if (es) "Diez canicas, tu bar es la pista. Tema: " + Prefs.theme(this).es + "." else "Ten marbles. Your bar is the track. Theme: " + Prefs.theme(this).en + ".", 15f, false, 0xD9FFFFFF.toInt()), lpw(8f))

        val ar = arOk()
        col.addView(Look.button(this, if (es) "Construir la pista" else "Build the track", main = ar) { if (ar) startActivity(Intent(this, BuildActivity::class.java)) }.apply { alpha = if (ar) 1f else 0.5f }, lpw(40f))
        if (!ar) col.addView(Look.text(this, if (es) "Este teléfono no tiene Google AR: puede ser el teléfono del público." else "This phone has no Google AR: it can be the fan's phone.", 13f, false, Look.WARN), lpw(8f))
        col.addView(Look.button(this, if (es) "Teléfono del público" else "Fan's phone", main = !ar) { startActivity(Intent(this, FanActivity::class.java)) }, lpw(12f))
        val saved = Tracks.all(this)
        if (ar && saved.isNotEmpty()) col.addView(Look.button(this, (if (es) "Pistas guardadas" else "Saved tracks") + " (${saved.size})") {
            val items = saved.map { "${it.venue} · ${it.name} · ${it.pieces.size} " + (if (es) "piezas" else "pieces") + when (it.ref) { "place" -> " · 📸"; "card" -> " · 🃏"; else -> "" } }.toTypedArray()
            android.app.AlertDialog.Builder(this).setTitle(if (es) "¿Qué pista?" else "Which track?").setItems(items) { _, i ->
                startActivity(Intent(this, BuildActivity::class.java).putExtra("venue", saved[i].venue).putExtra("track", saved[i].name)) }.show()
        }, lpw(12f))

        col.addView(Look.text(this, if (es) "Tema" else "Theme", 13f, true, 0xB3FFFFFF.toInt()), lpw(32f))
        // two themes per row, so long names (the national days) stay readable
        for (pair in com.metavitae.marblation.engine.Theme.values().toList().chunked(2))
            col.addView(Look.row(this, 12f, *pair.map { th -> toggle(th.title(es), Prefs.theme(this) == th) { Prefs.setTheme(this, th); render() } }.toTypedArray()), lpw(8f))
        col.addView(Look.text(this, if (es) "Comentarios" else "Commentary", 13f, true, 0xB3FFFFFF.toInt()), lpw(24f))
        col.addView(Look.row(this, 12f,
            toggle("English", !es) { Prefs.set(this, "es", false); render() },
            toggle("Español", es) { Prefs.set(this, "es", true); render() }), lpw(8f))
        col.addView(Look.row(this, 12f,
            toggle(if (es) "Limpio" else "Clean", !Prefs.spicy(this)) { Prefs.set(this, "spicy", false); render() },
            toggle(if (es) "Picante" else "Spicy", Prefs.spicy(this)) { Prefs.set(this, "spicy", true); render() }), lpw(12f))
        col.addView(Look.row(this, 12f,
            toggle(if (es) "Música sí" else "Music on", Prefs.music(this)) { Prefs.set(this, "music", true); render() },
            toggle(if (es) "Sin música" else "Music off", !Prefs.music(this)) { Prefs.set(this, "music", false); render() }), lpw(12f))

        col.addView(Look.row(this, 12f,
            Look.button(this, if (es) "Cómo funciona" else "How it works") { Tutorial.show(this, root) },
            Look.button(this, "Lab") { startActivity(Intent(this, LabActivity::class.java)) }), lpw(32f))
        col.addView(Look.text(this, "v${BuildConfig.VERSION_NAME} · " + (if (es) "versión uno" else "version one"), 11f, false, 0x80FFFFFF.toInt()), lpw(24f))
        root.addView(ScrollView(this).apply { addView(col) })
        setContentView(root)
    }

    private fun toggle(s: String, on: Boolean, f: () -> Unit): TextView = Look.button(this, s, false, f).apply {
        background = if (on) Look.glass(this@MainActivity, 18f, 0x40FF3D7F, Look.HOT) else Look.glass(this@MainActivity, 18f)
        minHeight = Look.dpi(context, 46f)
    }
    private fun lpw(top: Float) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@MainActivity, top) }

    private fun arOk(): Boolean = try {
        var a = ArCoreApk.getInstance().checkAvailability(this)
        var n = 0
        while (a.isTransient && n < 6) { Thread.sleep(120); a = ArCoreApk.getInstance().checkAvailability(this); n++ }
        a.isSupported
    } catch (e: Exception) { false }
}
