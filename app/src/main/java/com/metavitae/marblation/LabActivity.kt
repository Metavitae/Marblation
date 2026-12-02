package com.metavitae.marblation

import android.app.Activity
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import com.google.ar.core.ArCoreApk
import com.metavitae.marblation.engine.Tests
import java.util.Locale

/**
 * The Lab (every app gets in-app tests in its own look): the race rules, run on this phone with the app's real code,
 * plus what this phone can do (Google AR, offline voices). Results also go to the diary file.
 */
class LabActivity : Activity() {
    private lateinit var col: LinearLayout
    private var tts: TextToSpeech? = null

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        val m = Look.dpi(this, 16f)
        col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(m + m / 2, Look.dpi(context, 56f), m + m / 2, m * 2) }
        col.addView(Look.text(this, "Lab", 32f, true, Look.CHROME))
        col.addView(Look.text(this, "Race rules and this phone, checked with the app's real code.", 14f, false, 0xCCFFFFFF.toInt()))
        val sv = ScrollView(this).apply { addView(col); background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(0xFF1A1C26.toInt(), 0xFF0B0B0F.toInt())) }
        setContentView(sv)
        // the TV view for the bar's TVs (Nightlife); normally Nightlife opens it on the MC's phone
        col.addView(Look.button(this, if (Prefs.spanish(this)) "📺 Vista para la tele" else "📺 TV view") { startActivity(android.content.Intent(this, WatchActivity::class.java)) }, lp(16f))
        line("Running…", null)
        Thread {
            val res = Tests().run()
            runOnUiThread {
                col.removeViewAt(col.childCount - 1)
                val bad = res.count { !it.ok }
                line(if (bad == 0) "All ${res.size} race checks pass" else "$bad of ${res.size} race checks FAIL", bad == 0, big = true)
                for (r in res) line(r.name + (if (r.detail.isEmpty()) "" else "  ·  " + r.detail), r.ok)
                Diary.note(this, "LAB race checks: " + (if (bad == 0) "all ${res.size} pass" else "$bad FAIL: " + res.filter { !it.ok }.joinToString { it.name }))
                phone()
            }
        }.start()
    }

    private fun phone() {
        col.addView(Look.text(this, "This phone", 18f, true), lp(24f))
        val ar = try { var a = ArCoreApk.getInstance().checkAvailability(this); var n = 0; while (a.isTransient && n < 6) { Thread.sleep(120); a = ArCoreApk.getInstance().checkAvailability(this); n++ }; a } catch (e: Exception) { null }
        val arOk = ar?.isSupported == true
        line("Google AR: " + (ar?.name ?: "unknown") + if (arOk) " (can build the track)" else " (fan's phone only)", arOk)
        Diary.note(this, "LAB Google AR: ${ar?.name}")
        if (arOk) {
            val card = try { val sess = com.google.ar.core.Session(this); try { assets.open("start_card.png").use { com.google.ar.core.AugmentedImageDatabase(sess).addImage("card", android.graphics.BitmapFactory.decodeStream(it), 0.15f) }; "accepted" } finally { sess.close() } } catch (e: Exception) { "refused: ${e.javaClass.simpleName}" }
            line("Start card for Google AR: $card", card == "accepted")
            Diary.note(this, "LAB start card $card")
        }
        tts = TextToSpeech(this) { st ->
            runOnUiThread {
                if (st != TextToSpeech.SUCCESS) { line("Voices: the phone's voice engine did not start", false); return@runOnUiThread }
                val vs = tts?.voices ?: emptySet()
                val en = vs.count { it.locale.language == "en" && !it.isNetworkConnectionRequired }
                val es = vs.count { it.locale.language == "es" && !it.isNetworkConnectionRequired }
                line("Offline English voices: $en", en > 0)
                line("Offline Spanish voices: $es", es > 0)
                val mx = tts?.isLanguageAvailable(Locale("es", "MX")) ?: -2
                line("Mexican Spanish: " + if (mx >= 1) "available" else "not on this phone (another Spanish voice is used)", mx >= 1)
                Diary.note(this, "LAB voices en $en es $es esMX $mx")
            }
        }
    }

    private fun line(s: String, ok: Boolean?, big: Boolean = false) {
        val mark = when (ok) { true -> "✓  "; false -> "✗  "; null -> "" }
        col.addView(Look.text(this, mark + s, if (big) 17f else 13f, big, when (ok) { true -> 0xFF8CF5A8.toInt(); false -> Look.WARN; null -> 0xFFFFFFFF.toInt() }), lp(if (big) 20f else 6f))
    }
    private fun lp(top: Float) = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(this@LabActivity, top) }
    override fun onDestroy() { super.onDestroy(); tts?.shutdown() }
}
