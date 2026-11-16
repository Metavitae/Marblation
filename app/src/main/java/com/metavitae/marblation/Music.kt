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
    private val harp: List<Smp>; private val cello: List<Smp>; private val anvil: Int; private val brake: Int; private val timp2: Int
    private val trumpet: List<Smp>; private val trombone: List<Smp>; private val flute: List<Smp>; private val nylon: List<Smp>; private val strings: List<Smp>
    private val ride: Int; private val snare: Int; private val hat: Int; private val clap: Int
    /** Which theme's tune plays (founder: music for each theme). */
    var theme = com.metavitae.marblation.engine.Theme.PUB
    private val tamb: Int; private val claves: IntArray; private val roll: Int; private val crash: Int; private val timp: Int; private val tom: Int
    private val cowbell: Int; private val shaker: Int; private val kick: Int; private val clinks: IntArray; private val triangle: Int; private val belltree: Int

    init {
        accordion = listOf(Smp(load(ctx, "m_accordion_d3"), 50.49f), Smp(load(ctx, "m_accordion_b3"), 59.15f), Smp(load(ctx, "m_accordion_fs4"), 66.17f), Smp(load(ctx, "m_accordion_c5"), 72.06f))
        piano = listOf(Smp(load(ctx, "m_piano_cs3"), 49.01f), Smp(load(ctx, "m_piano_cs4"), 61.01f), Smp(load(ctx, "m_piano_cs5"), 73.12f))
        tuba = listOf(Smp(load(ctx, "m_tuba_a1"), 33.24f), Smp(load(ctx, "m_tuba_ds2"), 38.97f), Smp(load(ctx, "m_tuba_d3"), 49.79f))
        tamb = load(ctx, "m_tambourine_1"); claves = intArrayOf(load(ctx, "m_claves_1"), load(ctx, "m_claves_2"))
        roll = load(ctx, "m_roll_1"); crash = load(ctx, "m_crash_1"); timp = load(ctx, "m_timpani_1"); cowbell = load(ctx, "m_cowbell_1")
        shaker = load(ctx, "m_shaker_1"); kick = load(ctx, "m_kick_1"); tom = load(ctx, "m_tom_1")
        clinks = intArrayOf(load(ctx, "clink_c6"), load(ctx, "clink_g6"), load(ctx, "clink_c7"))
        triangle = load(ctx, "bell_triangle"); belltree = load(ctx, "magic_belltree")
        sax = listOf(Smp(load(ctx, "m_sax_c3"), 48.01f), Smp(load(ctx, "m_sax_e3"), 52.04f), Smp(load(ctx, "m_sax_gs3"), 56.03f), Smp(load(ctx, "m_sax_c4"), 59.96f), Smp(load(ctx, "m_sax_e4"), 63.97f), Smp(load(ctx, "m_sax_gs4"), 68.03f), Smp(load(ctx, "m_sax_c5"), 72.06f))
        upbass = listOf(Smp(load(ctx, "m_upbass_e1"), 27.91f), Smp(load(ctx, "m_upbass_as1"), 34.02f), Smp(load(ctx, "m_upbass_c2"), 36.08f), Smp(load(ctx, "m_upbass_e2"), 39.97f))
        harp = listOf(Smp(load(ctx, "m_harp_a2"), 45.0f), Smp(load(ctx, "m_harp_g3"), 55.0f), Smp(load(ctx, "m_harp_g4"), 67.08f), Smp(load(ctx, "m_harp_g5"), 79.08f))
        cello = listOf(Smp(load(ctx, "m_cello_c2"), 36.01f), Smp(load(ctx, "m_cello_g2"), 42.92f), Smp(load(ctx, "m_cello_d3"), 50.08f), Smp(load(ctx, "m_cello_a3"), 56.95f))
        anvil = load(ctx, "m_anvil_1"); brake = load(ctx, "m_brakedrum_1"); timp2 = load(ctx, "m_timpani_2")
        trumpet = listOf(Smp(load(ctx, "m_trumpet_a3"), 57.04f), Smp(load(ctx, "m_trumpet_c4"), 60.16f), Smp(load(ctx, "m_trumpet_ds4"), 62.97f), Smp(load(ctx, "m_trumpet_g4"), 67.08f), Smp(load(ctx, "m_trumpet_as4"), 69.93f), Smp(load(ctx, "m_trumpet_d5"), 74.02f), Smp(load(ctx, "m_trumpet_f5"), 77.04f))
        trombone = listOf(Smp(load(ctx, "m_trombone_f2"), 41.11f), Smp(load(ctx, "m_trombone_as2"), 46.02f), Smp(load(ctx, "m_trombone_f3"), 53.04f), Smp(load(ctx, "m_trombone_as3"), 58.02f), Smp(load(ctx, "m_trombone_d4"), 62.02f))
        flute = listOf(Smp(load(ctx, "m_flute_a4"), 69.04f), Smp(load(ctx, "m_flute_e5"), 75.97f), Smp(load(ctx, "m_flute_a5"), 81.04f), Smp(load(ctx, "m_flute_c6"), 84.06f))
        nylon = listOf(Smp(load(ctx, "m_nylon_e2"), 40.04f), Smp(load(ctx, "m_nylon_e3"), 52.1f), Smp(load(ctx, "m_nylon_e4"), 63.97f), Smp(load(ctx, "m_nylon_e5"), 75.97f))
        strings = listOf(Smp(load(ctx, "m_strings_g3"), 55.0f), Smp(load(ctx, "m_strings_d4"), 61.9f), Smp(load(ctx, "m_strings_a4"), 69.04f), Smp(load(ctx, "m_strings_e5"), 75.97f))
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

    // ---------- the neon tune: an original bright 80s pop groove in C major, sax over upright bass, piano stabs, drums
    // (founder 2026-11-16: upbeat music only; the old one was in A minor) ----------
    private val nMel = intArrayOf(
        72, -1, 72, 74, 76, -1, 74, 72,  67, -1, 72, -1, 76, 79, -1, -1,
        77, -1, 76, 74, 72, -1, 74, 76,  74, -1, 71, -1, 67, 71, 74, -1,
        76, -1, 76, 77, 79, -1, 76, 72,  76, -1, 72, -1, 69, 72, 76, -1,
        77, 76, 77, 79, 81, -1, 77, -1,  79, -1, 77, 74, 71, -1, 72, -1)
    private val nChord = arrayOf(intArrayOf(55, 60, 64, 67), intArrayOf(55, 60, 64, 67), intArrayOf(57, 60, 65, 69), intArrayOf(55, 59, 62, 67),
        intArrayOf(55, 60, 64, 67), intArrayOf(57, 60, 64, 69), intArrayOf(57, 60, 65, 69), intArrayOf(55, 59, 62, 67))
    private val nBass = intArrayOf(36, 36, 41, 43, 36, 33, 41, 43)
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

    // ---------- Mexican Independence Day: an original son in 6/8, G major, two trumpets in thirds over guitar ----------
    private val mxMel = intArrayOf(
        67, 71, 74, 74, 72, 71,  71, -1, 67, 69, 71, -1,  69, 72, 74, 74, 72, 69,  72, -1, 69, 71, 72, -1,
        74, 72, 71, 69, 71, 72,  74, -1, 76, 78, -1, -1,  79, 78, 76, 74, 71, 69,  67, -1, -1, 67, -1, -1)
    private val mxChord = arrayOf(intArrayOf(55, 59, 62), intArrayOf(55, 59, 62), intArrayOf(50, 54, 57), intArrayOf(50, 54, 57, 60), intArrayOf(50, 54, 57), intArrayOf(50, 54, 57, 60), intArrayOf(55, 59, 62), intArrayOf(55, 59, 62))
    private val mxBass = intArrayOf(43, 43, 38, 38, 38, 38, 43, 43)
    private fun mexicoStep(step: Int, v: Float) {
        val bar = (step / 6) % 8; val e = step % 6
        val m = mxMel[step % 48]; if (m > 0) { note(trumpet, m, 0.5f * v); note(trumpet, m - (if (m % 12 == 7 || m % 12 == 2) 4 else 3), 0.3f * v) }
        if (e == 0 || e == 2 || e == 3 || e == 5) for (c in mxChord[bar]) note(nylon, c, (if (e == 0) 0.22f else 0.15f) * v)
        if (e == 0) note(nylon, mxBass[bar] - 12, 0.6f * v); if (e == 3) note(nylon, mxBass[bar] - 5, 0.5f * v)
        if (excited && (e == 0 || e == 3)) pool.play(claves[0], 0.3f * v, 0.3f * v, 1, 0, 1f)
    }
    // ---------- Canada Day: an original jig in 6/8, D major, flute over strings, guitar and a hand drum ----------
    private val caMel = intArrayOf(
        74, -1, 78, 81, 78, 74,  76, 74, 73, 71, -1, 69,  71, -1, 74, 79, -1, 78,  76, -1, 73, 69, -1, -1,
        74, 76, 78, 81, -1, 83,  81, 78, 74, 76, -1, 78,  79, -1, 76, 73, 74, 76,  74, -1, -1, 74, -1, -1)
    private val caChord = arrayOf(intArrayOf(62, 66, 69), intArrayOf(62, 66, 69), intArrayOf(55, 59, 62), intArrayOf(57, 61, 64), intArrayOf(62, 66, 69), intArrayOf(62, 66, 69), intArrayOf(55, 59, 62), intArrayOf(57, 61, 64))
    private fun canadaStep(step: Int, v: Float) {
        val bar = (step / 6) % 8; val e = step % 6
        val m = caMel[step % 48]; if (m > 0) note(flute, m, 0.5f * v)
        if (e == 0) { for (c in caChord[bar]) note(strings, c, 0.14f * v); note(nylon, caChord[bar][0] - 12, 0.5f * v) }
        if (e == 3) for (c in caChord[bar]) note(nylon, c, 0.16f * v)
        if (e == 0 || e == 3) pool.play(tom, (if (e == 0) 0.4f else 0.25f) * v, (if (e == 0) 0.4f else 0.25f) * v, 1, 0, 1f)
        if (excited && e == 5) pool.play(tamb, 0.3f * v, 0.3f * v, 1, 0, 1f)
    }
    // ---------- US Independence Day: an original march in 2/4, B flat, trumpet, trombone, tuba, snare ----------
    private val usMel = intArrayOf(
        65, 70, 74, 77,  74, -1, 70, -1,  70, 75, 79, 75,  74, -1, -1, -1,  72, 74, 75, 77,  79, -1, 77, -1,  74, 72, 70, 74,  72, -1, -1, -1,
        65, 70, 74, 77,  82, -1, 77, -1,  79, 77, 75, 74,  74, -1, 72, -1,  72, 74, 75, 77,  79, 77, 75, 72,  70, 74, 77, 82,  82, -1, -1, -1)
    private val usRoot = intArrayOf(34, 34, 39, 34, 41, 41, 34, 41, 34, 34, 39, 34, 41, 41, 34, 34)
    private fun usaStep(step: Int, v: Float) {
        val bar = (step / 4) % 16; val e = step % 4; val root = usRoot[bar]
        val m = usMel[step % 64]; if (m > 0) note(trumpet, m, 0.55f * v)
        if (e == 0) note(tuba, root, 0.75f * v); if (e == 2) note(tuba, root + 7, 0.6f * v)
        if (e == 1 || e == 3) { note(trombone, root + 24, 0.22f * v); note(trombone, root + 28, 0.18f * v); note(trombone, root + 31, 0.18f * v) }
        if (e == 1 || e == 3) pool.play(snare, 0.4f * v, 0.4f * v, 1, 0, 1f)
        if (bar == 15 && e >= 2) pool.play(roll, 0.35f * v, 0.35f * v, 1, 0, 1f)
        if ((step % 64 == 0) || (excited && e == 0 && bar % 4 == 0)) pool.play(crash, 0.35f * v, 0.35f * v, 1, 0, 1f)
    }

    // ---------- Metal factory: an original bright work song in D major: anvil, brake drum, tuba riff, trombone
    // (founder 2026-11-16: upbeat only; the old one was in D minor) ----------
    private val fMel = intArrayOf(
        62, -1, 66, -1, 69, -1, 66, 62,  64, 66, -1, 62, -1, -1, 57, -1,  67, -1, 71, -1, 74, -1, 71, 67,  69, -1, -1, 67, 66, -1, 64, -1,
        62, 66, 69, -1, 74, -1, 69, 66,  67, -1, 66, 64, 62, -1, 64, 66,  69, -1, 71, 73, 74, -1, 73, 71,  74, -1, 69, -1, 62, -1, -1, -1)
    private val fRoot = intArrayOf(38, 38, 43, 45, 38, 43, 45, 38)
    private fun factoryStep(step: Int, v: Float) {
        val bar = (step / 8) % 8; val e = step % 8; val root = fRoot[bar]
        val m = fMel[step % 64]; if (m > 0) note(trombone, m, 0.5f * v)
        if (e == 0 || e == 3) note(tuba, root, 0.7f * v); if (e == 4) note(tuba, root + 7, 0.6f * v); if (e == 6) note(tuba, root - 5 + 12, 0.55f * v)
        if (e == 0 || e == 4) pool.play(anvil, 0.42f * v, 0.42f * v, 1, 0, if (e == 0) 1f else 1.12f)
        if (e == 3 || e == 6 || e == 7) pool.play(brake, (if (e == 7) 0.2f else 0.32f) * v, (if (e == 7) 0.2f else 0.32f) * v, 1, 0, 1f)
        if (e == 0) pool.play(kick, 0.55f * v, 0.55f * v, 1, 0, 1f)
        if (excited && (e == 2 || e == 6)) pool.play(snare, 0.35f * v, 0.35f * v, 1, 0, 1f)
    }
    // ---------- Space: an original bright, quick waltz in C major: harp melody over harp arpeggios, string pads,
    // cello on the downbeat, timpani and shaker (founder 2026-11-16: upbeat only; the old one was a slow waltz) ----------
    private val sChord = arrayOf(intArrayOf(48, 52, 55, 60), intArrayOf(43, 47, 50, 55), intArrayOf(45, 48, 52, 57), intArrayOf(41, 45, 48, 53),
        intArrayOf(48, 52, 55, 60), intArrayOf(43, 47, 50, 55), intArrayOf(41, 45, 48, 53), intArrayOf(43, 47, 50, 55))
    private val sMel = intArrayOf(
        72, -1, 76, 79, -1, 76,  74, -1, 71, 67, -1, 71,  72, -1, 76, 81, -1, 79,  77, -1, 76, 74, 72, -1,
        76, -1, 79, 84, -1, 79,  79, 77, 76, 74, -1, 71,  72, 74, 76, 77, -1, 81,  79, -1, -1, 74, -1, -1)
    private fun spaceStep(step: Int, v: Float) {
        val bar = (step / 6) % 8; val e = step % 6; val ch = sChord[bar]
        val m = sMel[step % 48]; if (m > 0) note(harp, m, 0.5f * v)
        note(harp, ch[(e + bar) % 4] + 12, (0.2f - 0.02f * e) * v)
        if (e == 0) { for (c in ch) note(strings, c + 12, 0.1f * v); note(cello, ch[0] - 12, 0.45f * v) }
        if (e == 2 || e == 4) note(cello, ch[2] - 12, 0.22f * v)
        pool.play(shaker, (if (e % 2 == 0) 0.16f else 0.09f) * v, (if (e % 2 == 0) 0.16f else 0.09f) * v, 1, 0, 1f)
        if (e == 0 && (bar % 2 == 0 || excited)) pool.play(timp2, 0.4f * v, 0.4f * v, 1, 0, 1f)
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
                val th = theme; val neon = th == com.metavitae.marblation.engine.Theme.NEON
                // every tune is brisk and bright (founder 2026-11-16: upbeat music only)
                val bpm = when (th) {
                    com.metavitae.marblation.engine.Theme.NEON -> if (excited) 136f else 124f
                    com.metavitae.marblation.engine.Theme.MEXICO -> if (excited) 216f else 196f      // eighths of a lively 6/8
                    com.metavitae.marblation.engine.Theme.CANADA -> if (excited) 240f else 216f      // eighths of a jig
                    com.metavitae.marblation.engine.Theme.USA -> if (excited) 132f else 120f
                    com.metavitae.marblation.engine.Theme.FACTORY -> if (excited) 264f else 240f      // eighths of a 4/4 work song
                    com.metavitae.marblation.engine.Theme.SPACE -> if (excited) 288f else 252f        // eighths of a quick waltz
                    else -> if (excited) 136f else 124f }
                val eighth = (60f / bpm / 2f * 1e9f).toLong()
                val bar = (step / 4) % 16; val beat = step % 4
                val v = volume * duck
                val own: ((Int, Float) -> Unit)? = when (th) { com.metavitae.marblation.engine.Theme.NEON -> this::neonStep; com.metavitae.marblation.engine.Theme.MEXICO -> this::mexicoStep; com.metavitae.marblation.engine.Theme.CANADA -> this::canadaStep; com.metavitae.marblation.engine.Theme.USA -> this::usaStep; com.metavitae.marblation.engine.Theme.FACTORY -> this::factoryStep; com.metavitae.marblation.engine.Theme.SPACE -> this::spaceStep; else -> null }
                if (own != null) { own(step, v); step++; t += eighth; val wn = (t - System.nanoTime()) / 1_000_000; if (wn > 0) try { Thread.sleep(wn) } catch (e: InterruptedException) { break }; continue }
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
