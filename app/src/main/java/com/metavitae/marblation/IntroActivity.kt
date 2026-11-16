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
    @Volatile private var finished = false

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        pool = SoundPool.Builder().setMaxStreams(8).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build()).build()
        clinks = intArrayOf(pool.load(this, R.raw.clink_c6, 1), pool.load(this, R.raw.clink_g6, 1), pool.load(this, R.raw.clink_c7, 1))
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
    override fun onDestroy() { web?.destroy(); web = null; pool.release(); super.onDestroy() }
    @Deprecated("Deprecated in Java") override fun onBackPressed() { close() }
}
