package com.metavitae.marblation

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import kotlin.math.pow
import kotlin.random.Random

/**
 * Real recorded instruments only (founder: never synth or MIDI): CC0 samples from The Sound Portrait (accordion,
 * upright piano, tuba, tambourine, claves, snare roll, timpani, crash, cowbell, shaker) and VSCO-2-CE (glockenspiel
 * clinks, triangle, bell tree). The pub tune is an original polka in D, played note by note from those samples.
 * Each theme gets its own tune (founder); version one has the pub's.
 */
class Music(ctx: Context) {
    private val pool = SoundPool.Builder().setMaxStreams(14)
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_GAME).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build()).build()
    private class Smp(val id: Int, val midi: Float)
    private fun load(c: Context, name: String): Int = pool.load(c, c.resources.getIdentifier(name, "raw", c.packageName), 1)
    private val accordion: List<Smp>; private val piano: List<Smp>; private val tuba: List<Smp>
    private val sax: List<Smp>; private val upbass: List<Smp>
    private val ride: Int; private val snare: Int; private val hat: Int; private val clap: Int
    /** Which theme's tune plays (founder: music for each theme). */
    var theme = com.metavitae.marblation.engine.Theme.PUB
    private val tamb: Int; private val claves: IntArray; private val roll: Int; private val crash: Int; private val timp: Int
    private val cowbell: Int; private val shaker: Int; private val kick: Int; private val clinks: IntArray; private val triangle: Int; private val belltree: Int

    init {
        accordion = listOf(Smp(load(ctx, "m_accordion_d3"), 50.49f), Smp(load(ctx, "m_accordion_b3"), 59.15f), Smp(load(ctx, "m_accordion_fs4"), 66.17f), Smp(load(ctx, "m_accordion_c5"), 72.06f))
        piano = listOf(Smp(load(ctx, "m_piano_cs3"), 49.01f), Smp(load(ctx, "m_piano_cs4"), 61.01f), Smp(load(ctx, "m_piano_cs5"), 73.12f))
        tuba = listOf(Smp(load(ctx, "m_tuba_a1"), 33.24f), Smp(load(ctx, "m_tuba_ds2"), 38.97f), Smp(load(ctx, "m_tuba_d3"), 49.79f))
        tamb = load(ctx, "m_tambourine_1"); claves = intArrayOf(load(ctx, "m_claves_1"), load(ctx, "m_claves_2"))
        roll = load(ctx, "m_roll_1"); crash = load(ctx, "m_crash_1"); timp = load(ctx, "m_timpani_1"); cowbell = load(ctx, "m_cowbell_1")
        shaker = load(ctx, "m_shaker_1"); kick = load(ctx, "m_kick_1")
        clinks = intArrayOf(load(ctx, "clink_c6"), load(ctx, "clink_g6"), load(ctx, "clink_c7"))
        triangle = load(ctx, "bell_triangle"); belltree = load(ctx, "magic_belltree")
        sax = listOf(Smp(load(ctx, "m_sax_c3"), 48.01f), Smp(load(ctx, "m_sax_e3"), 52.04f), Smp(load(ctx, "m_sax_gs3"), 56.03f), Smp(load(ctx, "m_sax_c4"), 59.96f), Smp(load(ctx, "m_sax_e4"), 63.97f), Smp(load(ctx, "m_sax_gs4"), 68.03f), Smp(load(ctx, "m_sax_c5"), 72.06f))
        upbass = listOf(Smp(load(ctx, "m_upbass_e1"), 27.91f), Smp(load(ctx, "m_upbass_as1"), 34.02f), Smp(load(ctx, "m_upbass_c2"), 36.08f), Smp(load(ctx, "m_upbass_e2"), 39.97f))
        ride = load(ctx, "m_ride_1"); snare = load(ctx, "m_snare_1"); hat = load(ctx, "m_hat_1"); clap = load(ctx, "m_clap_1")
    }

    private fun note(set: List<Smp>, midi: Int, vol: Float) {
        val s = set.minByOrNull { kotlin.math.abs(it.midi - midi) } ?: return
        val rate = 2f.pow((midi - s.midi) / 12f).coerceIn(0.5f, 2f)
        pool.play(s.id, vol, vol, 1, 0, rate)
    }

    // ---------- the pub tune: an original polka in D, 16 bars of 2/4 in eighth notes ----------
    private val melody = intArrayOf(
        66, 69, 74, 69, 71, 69, 66, 64, 67, 71, 74, 71, 69, -1, 66, -1,
        66, 69, 74, 76, 73, 71, 69, 67, 64, 66, 67, 69, 73, -1, 69, -1,
        74, 73, 71, 69, 71, 74, 71, 67, 67, 69, 71, 67, 66, -1, 62, -1,
        64, 66, 67, 69, 71, 73, 74, 76, 74, 69, 66, 69, 74, -1, -1, -1)
    /** One chord per bar: root, third, fifth (MIDI, around middle C). */
    private val chords = arrayOf(
        intArrayOf(62, 66, 69), intArrayOf(62, 66, 69), intArrayOf(59, 62, 67), intArrayOf(62, 66, 69),
        intArrayOf(62, 66, 69), intArrayOf(61, 64, 69), intArrayOf(61, 64, 69), intArrayOf(61, 64, 69),
        intArrayOf(62, 66, 69), intArrayOf(59, 62, 67), intArrayOf(59, 62, 67), intArrayOf(62, 66, 69),
        intArrayOf(61, 64, 69), intArrayOf(61, 64, 69), intArrayOf(62, 66, 69), intArrayOf(62, 66, 69))
    private val bass = intArrayOf(38, 38, 43, 38, 38, 45, 45, 45, 38, 43, 43, 38, 45, 45, 38, 38)

    // ---------- the neon tune: an original 80s groove in A minor, sax over upright bass, piano stabs and drums ----------
    private val nMel = intArrayOf(
        69, -1, 67, 69, 72, -1, 69, -1,  67, -1, 64, -1, 62, 64, -1, -1,
        65, -1, 64, 65, 69, -1, 65, -1,  64, -1, 62, -1, 60, 62, -1, -1,
        60, -1, 62, 64, 65, -1, 69, -1,  71, -1, 69, 67, 67, -1, -1, -1,
        69, 72, 76, -1, 72, -1, 69, -1,  68, -1, 71, -1, 74, -1, -1, -1)
    private val nChord = arrayOf(intArrayOf(57, 60, 64, 67), intArrayOf(57, 60, 64, 67), intArrayOf(50, 53, 57, 60), intArrayOf(50, 53, 57, 60),
        intArrayOf(53, 57, 60, 64), intArrayOf(55, 59, 62, 65), intArrayOf(57, 60, 64, 67), intArrayOf(56, 59, 62, 64))
    private val nBass = intArrayOf(33, 33, 38, 38, 41, 43, 33, 40)
    private fun neonStep(step: Int, v: Float) {
        val bar = (step / 8) % 8; val e = step % 8
        val m = nMel[step % 64]; if (m > 0) note(sax, m, 0.5f * v)
        if (e == 0 || e == 3 || e == 6) note(upbass, nBass[bar] + (if (e == 6) 12 else 0), 0.8f * v)
        if (e == 2 || e == 6) for (c in nChord[bar]) note(piano, c, 0.16f * v)
        if (e == 0 || e == 4) pool.play(kick, 0.6f * v, 0.6f * v, 1, 0, 1f)
        if (e == 2 || e == 6) pool.play(if (excited) clap else snare, 0.45f * v, 0.45f * v, 1, 0, 1f)
        pool.play(hat, (if (e % 2 == 0) 0.22f else 0.12f) * v, (if (e % 2 == 0) 0.22f else 0.12f) * v, 1, 0, 1f)
        if (excited && e == 0) pool.play(ride, 0.3f * v, 0.3f * v, 1, 0, 1f)
    }

    @Volatile private var playing = false
    @Volatile var duck = 1f
    @Volatile var excited = false
    @Volatile var volume = 0.8f
    private var thread: Thread? = null

    fun startTune() {
        if (playing) return
        playing = true
        thread = Thread {
            var step = 0
            var t = System.nanoTime()
            while (playing) {
                val neon = theme == com.metavitae.marblation.engine.Theme.NEON
                val bpm = if (neon) (if (excited) 112f else 100f) else if (excited) 132f else 116f
                val eighth = (60f / bpm / 2f * 1e9f).toLong()
                val bar = (step / 4) % 16; val beat = step % 4
                val v = volume * duck
                if (neon) { neonStep(step, v); step++; t += eighth; val wn = (t - System.nanoTime()) / 1_000_000; if (wn > 0) try { Thread.sleep(wn) } catch (e: InterruptedException) { break }; continue }
                val m = melody[step % 64]
                if (m > 0) note(accordion, m, 0.55f * v)
                if (beat == 0) { note(tuba, bass[bar] - 12, 0.75f * v); pool.play(claves[0], 0.18f * v, 0.18f * v, 1, 0, 1f) }
                if (beat == 2) note(tuba, bass[bar] - 5, 0.6f * v)
                if (beat == 1 || beat == 3) { for (n in chords[bar]) note(piano, n, 0.22f * v); pool.play(tamb, (if (excited) 0.35f else 0.18f) * v, (if (excited) 0.35f else 0.18f) * v, 1, 0, 1f) }
                step++
                t += eighth
                val wait = (t - System.nanoTime()) / 1_000_000
                if (wait > 0) try { Thread.sleep(wait) } catch (e: InterruptedException) { break }
            }
        }.apply { isDaemon = true; start() }
    }
    fun stopTune() { playing = false; thread?.interrupt(); thread = null }

    // ---------- moments ----------
    fun clink(vol: Float = 0.5f) = pool.play(clinks[Random.nextInt(clinks.size)], vol, vol, 2, 0, 0.9f + Random.nextFloat() * 0.25f)
    fun barrel() { for (k in 0 until 4) clink(0.35f); pool.play(kick, 0.6f, 0.6f, 2, 0, 0.8f) }
    fun hatchIn() = pool.play(kick, 0.5f, 0.5f, 2, 0, 1.2f)
    fun ding() = pool.play(triangle, 0.5f, 0.5f, 2, 0, 1.4f)
    fun sneeze() = pool.play(crash, 0.55f, 0.55f, 3, 0, 1.25f)
    fun splash() = pool.play(timp, 0.5f, 0.5f, 2, 0, 1.1f)
    fun magic() = pool.play(belltree, 0.6f, 0.6f, 2, 0, 1f)
    fun drumRoll() = pool.play(roll, 0.7f, 0.7f, 3, 0, 1f)
    fun lastOrdersBell() { for (k in 0 until 3) android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({ pool.play(triangle, 0.8f, 0.8f, 3, 0, 1f) }, k * 380L) }
    fun set() = pool.play(cowbell, 0.4f, 0.4f, 2, 0, 1.3f)
    fun tick() = pool.play(claves[1], 0.3f, 0.3f, 1, 0, 1.3f)
    fun lift() = pool.play(shaker, 0.25f, 0.25f, 1, 0, 0.9f)

    fun release() { stopTune(); pool.release() }
}
