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
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        // opened from the app icon while a track is still open: straight back to it, no opening, no second screen (founder 12-02)
        if (b == null && intent?.action == Intent.ACTION_MAIN && BuildActivity.open() != null) {
            Diary.note(this, "app icon: back to the open track")
            startActivity(Intent(this, BuildActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_NEW_TASK)); finish(); overridePendingTransition(0, 0); return
        }
        render()
        // the Kithe opening plays at every open of the app (founder); one tap skips it
        if (b == null) { startActivity(Intent(this, IntroActivity::class.java)); overridePendingTransition(0, 0) }
    }
    override fun onResume() { super.onResume(); render() }

    private fun render() {
        val es = Prefs.spanish(this)
        root = FrameLayout(this)
        root.background = Look.ambient(this, 0xFF2A1C2E.toInt(), 0xFF141522.toInt(), 0x667FB8FF, 0x55FF3D7F)
        val m = Look.dpi(this, 16f)
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(m + m / 2, Look.dpi(context, 64f), m + m / 2, m * 2) }
        col.addView(Look.text(this, "KITHE PRESENTS", 12f, false, 0xB3FFFFFF.toInt()).apply { letterSpacing = 0.2f })
        col.addView(Look.text(this, "Marblation", 40f, true, Look.CHROME), lpw(8f))
        col.addView(Look.text(this, if (es) "Diez canicas, tu bar es la pista. Tema: " + Prefs.theme(this).es + "." else "Ten marbles. Your bar is the track. Theme: " + Prefs.theme(this).en + ".", 15f, false, 0xD9FFFFFF.toInt()), lpw(8f))

        val ar = arOk()
        // a track still open (left with Back or Home): going back to it comes first, and a new one is clearly a new one (founder 12-02)
        val open = BuildActivity.open()?.takeIf { it.hasTrack() }
        if (open != null) {
            col.addView(Look.button(this, if (es) "▶ Volver a tu pista" else "▶ Back to your track", main = true) { startActivity(Intent(this, BuildActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)) }, lpw(40f))
            col.addView(Look.button(this, if (es) "Pista nueva (la abierta se pierde si no la guardaste)" else "New track (the open one is lost unless saved)") { startActivity(Intent(this, BuildActivity::class.java)) }.apply { textSize = 14f }, lpw(12f))
        } else
        col.addView(Look.button(this, if (es) "Construir la pista" else "Build the track", main = ar) { if (ar) startActivity(Intent(this, BuildActivity::class.java)) }.apply { alpha = if (ar) 1f else 0.5f }, lpw(40f))
        if (!ar) col.addView(Look.text(this, if (es) "Este teléfono no tiene Google AR: puede ser el teléfono del público." else "This phone has no Google AR: it can be the fan's phone.", 13f, false, Look.WARN), lpw(8f))
        col.addView(Look.button(this, if (es) "Teléfono del público" else "Fan's phone", main = !ar) { startActivity(Intent(this, FanActivity::class.java)) }, lpw(12f))
        val saved = Tracks.all(this)
        if (ar && saved.isNotEmpty()) col.addView(Look.button(this, (if (es) "Pistas guardadas" else "Saved tracks") + " (${saved.size})") {
            // founder 12-03: a track needs a name, or at least its theme and the date ("Room · Track 4" said nothing)
            val items = saved.map { Tracks.label(it, es) + "\n" + "${it.venue} · ${it.pieces.size} " + (if (es) "piezas" else "pieces") + when (it.ref) { "place" -> " · 📸"; "pair" -> " · 📸📸"; "card" -> " · 🃏"; else -> "" } }.toTypedArray()
            // 3. each track its own block, with room between them (founder 12-03: the list ran together)
            val pad = Look.dpi(this, 14f)
            val adapter = object : android.widget.ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
                override fun getView(pos: Int, cv: android.view.View?, parent: android.view.ViewGroup): android.view.View =
                    (super.getView(pos, cv, parent) as android.widget.TextView).apply {
                        val two = items[pos].split("\n", limit = 2)
                        text = android.text.SpannableString(items[pos]).apply {
                            setSpan(android.text.style.StyleSpan(android.graphics.Typeface.BOLD), 0, two[0].length, 0)
                            if (two.size > 1) { setSpan(android.text.style.RelativeSizeSpan(0.85f), two[0].length, items[pos].length, 0); setSpan(android.text.style.ForegroundColorSpan(0xAAFFFFFF.toInt()), two[0].length, items[pos].length, 0) }
                        }
                        setPadding(pad + pad / 2, pad, pad, pad)
                    }
            }
            android.app.AlertDialog.Builder(this).setTitle(if (es) "¿Qué pista?" else "Which track?").setAdapter(adapter) { _, i ->
                startActivity(Intent(this, BuildActivity::class.java).putExtra("venue", saved[i].venue).putExtra("track", saved[i].name)) }.show()
        }, lpw(12f))

        // settings: one button per group, tap again for the next choice (founder 2026-11-16: fewer buttons)
        val themes = com.metavitae.marblation.engine.Theme.values()
        val themeSym = mapOf("PUB" to "🍺", "NEON" to "🕹", "MEXICO" to "🇲🇽", "CANADA" to "🍁", "USA" to "🎆", "FACTORY" to "⚙", "SPACE" to "🚀")
        col.addView(Look.text(this, if (es) "Ajustes · toca para cambiar" else "Settings · tap to change", 13f, true, 0xB3FFFFFF.toInt()), lpw(32f))
        val panel = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Look.glass(this@MainActivity, 24f, 0x22FFFFFF); setPadding(m * 3 / 4, m * 3 / 4, m * 3 / 4, m * 3 / 4) }
        panel.addView(CycleButton(this, if (es) "Tema" else "Theme", themes.map { (themeSym[it.name] ?: "•") to it.title(es) }, Prefs.theme(this).ordinal, Look.HOT) { i -> Prefs.setTheme(this, themes[i]); render(); true },
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        panel.addView(Look.row(this, 10f,
            CycleButton(this, if (es) "Idioma" else "Language", listOf("🗣" to "English", "🗣" to "Español"), if (es) 1 else 0) { i -> Prefs.set(this, "es", i == 1); render(); true },
            CycleButton(this, if (es) "Humor" else "Humour", listOf("😇" to (if (es) "Limpio" else "Clean"), "🌶" to (if (es) "Picante" else "Spicy")), if (Prefs.spicy(this)) 1 else 0) { i -> Prefs.set(this, "spicy", i == 1); true }),
            lpw(10f))
        panel.addView(Look.row(this, 10f,
            CycleButton(this, if (es) "Comentaristas" else "Commentators", listOf("🔊" to (if (es) "Hablan" else "On"), "🔇" to (if (es) "Callados" else "Silent")), if (Prefs.voices(this)) 0 else 1) { i -> Prefs.set(this, "voices", i == 0); true },
            CycleButton(this, if (es) "Música" else "Music", listOf("♫" to (if (es) "Sí" else "On"), "∅" to (if (es) "No" else "Off")), if (Prefs.music(this)) 0 else 1) { i -> Prefs.set(this, "music", i == 0); true }),
            lpw(10f))
        col.addView(panel, lpw(8f))

        col.addView(Look.row(this, 10f,
            Look.button(this, if (es) "Cómo funciona" else "How it works") { Tutorial.show(this, root) }.apply { textSize = 14f },
            Look.button(this, if (es) "▶ Apertura" else "▶ Opening") { startActivity(Intent(this, IntroActivity::class.java)) }.apply { textSize = 14f },
            Look.button(this, "Lab") { startActivity(Intent(this, LabActivity::class.java)) }.apply { textSize = 14f }), lpw(24f))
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
