package com.metavitae.marblation

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.Bundle
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.WebView

/**
 * The Kithe opening (CC's design, Log "Kithe openings compared, presentation improved", section 2; founder said yes
 * 2026-11-16): about 10 s of three.js 3D in assets/intro/intro.html. Plays at every open of the app, on both phones;
 * one tap skips it (0.3 s fade of picture and sound). Replay from Home. Its sounds are real glockenspiel clinks
 * (VSCO-2-CE, CC0) played here through SoundPool. Phone on silent/vibrate = no sound; Android "Remove animations" =
 * the still logo for a moment.
 */
class IntroActivity : Activity() {
    private var web: WebView? = null
    private lateinit var pool: SoundPool
    private val streams = ArrayList<Int>()
    private var clinks = IntArray(0)
    /** The opening tune's instruments (founder 2026-11-16: "there's no music"): real recordings, each with its pitch. */
    private val inst = HashMap<String, List<Pair<Int, Float>>>()
    private val hits = HashMap<String, Int>()
    private fun raw(n: String) = pool.load(this, resources.getIdentifier(n, "raw", packageName), 1)
    @Volatile private var finished = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        pool = SoundPool.Builder().setMaxStreams(16).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        clinks = intArrayOf(pool.load(this, R.raw.clink_c6, 1), pool.load(this, R.raw.clink_g6, 1), pool.load(this, R.raw.clink_c7, 1))
        val tune = Prefs.music(this)   // Music off on Home = the opening keeps only its clinks
        if (tune) {
            inst["trumpet"] = listOf("m_trumpet_a3" to 57.04f, "m_trumpet_c4" to 60.16f, "m_trumpet_ds4" to 62.97f, "m_trumpet_g4" to 67.08f, "m_trumpet_as4" to 69.93f, "m_trumpet_d5" to 74.02f, "m_trumpet_f5" to 77.04f).map { raw(it.first) to it.second }
            inst["piano"] = listOf("m_piano_cs3" to 49.01f, "m_piano_cs4" to 61.01f, "m_piano_cs5" to 73.12f).map { raw(it.first) to it.second }
            inst["upbass"] = listOf("m_upbass_e1" to 27.91f, "m_upbass_as1" to 34.02f, "m_upbass_c2" to 36.08f, "m_upbass_e2" to 39.97f).map { raw(it.first) to it.second }
            inst["harp"] = listOf("m_harp_a2" to 45.0f, "m_harp_g3" to 55.0f, "m_harp_g4" to 67.08f, "m_harp_g5" to 79.08f).map { raw(it.first) to it.second }
            inst["strings"] = listOf("m_strings_g3" to 55.0f, "m_strings_d4" to 61.9f, "m_strings_a4" to 69.04f, "m_strings_e5" to 75.97f).map { raw(it.first) to it.second }
            for ((k, n) in listOf("kick" to "m_kick_1", "snare" to "m_snare_1", "tamb" to "m_tambourine_1", "shaker" to "m_shaker_1", "roll" to "m_roll_1", "crash" to "m_crash_1", "triangle" to "bell_triangle")) hits[k] = raw(n)
        }
        val calm = Settings.Global.getFloat(contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        val mute = getSystemService(AudioManager::class.java).ringerMode != AudioManager.RINGER_MODE_NORMAL
        val w = WebView(this)
        w.setBackgroundColor(Color.parseColor("#050608"))
        w.settings.javaScriptEnabled = true
        w.settings.allowFileAccess = true
        w.settings.mediaPlaybackRequiresUserGesture = false
        w.addJavascriptInterface(object {
            /** rate 0.5..2 on the C6 clink (the others are picked when closer in pitch). */
            @JavascriptInterface fun clink(rate: Float, vol: Float) {
                val (id, r) = when { rate >= 1.9f -> clinks[2] to rate / 2f; rate >= 1.4f -> clinks[1] to rate / 1.5f; else -> clinks[0] to rate }
                val s = pool.play(id, vol, vol, 1, 0, r.coerceIn(0.5f, 2f)); if (s != 0) synchronized(streams) { streams += s }
            }
            /** One note of the opening tune: an instrument at a MIDI pitch, or a drum/hit (midi ignored). */
            @JavascriptInterface fun note(name: String, midi: Int, vol: Float) {
                if (finished) return
                val hit = hits[name]
                val s = if (hit != null) pool.play(hit, vol, vol, 1, 0, 1f) else {
                    val set = inst[name] ?: return
                    val (id, base) = set.minByOrNull { kotlin.math.abs(it.second - midi) } ?: return
                    pool.play(id, vol, vol, 1, 0, Math.pow(2.0, (midi - base) / 12.0).toFloat().coerceIn(0.5f, 2f))
                }
                if (s != 0) synchronized(streams) { streams += s }
            }
            /** Tap to skip: the sound fades with the picture (0.3 s). */
            @JavascriptInterface fun skip() {
                Thread { for (k in 5 downTo 0) { val v = k / 5f; synchronized(streams) { for (s in streams) pool.setVolume(s, v, v) }; try { Thread.sleep(60) } catch (_: Exception) {} } }.start()
            }
            @JavascriptInterface fun stats(json: String) { Diary.note(this@IntroActivity, "OPENING $json") }
            @JavascriptInterface fun done() { runOnUiThread { close() } }
        }, "Kithe")
        web = w
        setContentView(w)
        w.loadUrl("file:///android_asset/intro/intro.html?es=${if (Prefs.spanish(this)) 1 else 0}&mute=${if (mute) 1 else 0}&calm=${if (calm) 1 else 0}")
    }

    private fun close() {
        if (finished) return
        finished = true
        finish(); overridePendingTransition(0, android.R.anim.fade_out)
    }
    override fun onPause() { super.onPause(); if (isFinishing) web?.let { it.loadUrl("about:blank") } }
    // the last chord rings out for a moment after the picture fades (a skip has already faded the sound)
    override fun onDestroy() { web?.destroy(); web = null; val p = pool; android.os.Handler(mainLooper).postDelayed({ p.release() }, 1500); super.onDestroy() }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { close() }
}
