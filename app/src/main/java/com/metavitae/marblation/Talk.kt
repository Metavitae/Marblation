package com.metavitae.marblation

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.metavitae.marblation.engine.Marble
import com.metavitae.marblation.engine.Race
import java.util.Locale
import kotlin.random.Random

/**
 * The three commentators, spoken by the phone's own voices (free, offline). One voice at a time; big moments jump
 * the queue and drop the chatter; nothing says who will win before it happens (the race is shown as it plays).
 */
class Talk(private val ctx: Context, private val es: Boolean, private val spicy: Boolean, theme: com.metavitae.marblation.engine.Theme = com.metavitae.marblation.engine.Theme.PUB) : TextToSpeech.OnInitListener {
    private val tts = TextToSpeech(ctx.applicationContext, this)
    @Volatile var ready = false
    private val voice = HashMap<Lines.Who, Voice?>()
    private val bank = Lines.bank(es, spicy, theme)
    private val mis = Lines.misread(es, spicy, theme)
    private val ui = Handler(Looper.getMainLooper())
    private class Q(val who: Lines.Who, val text: String, val urgent: Boolean, val at: Long)
    private val queue = ArrayList<Q>()
    @Volatile var speaking = false
    private var lastEnd = 0L
    /** Called with each line as it is spoken (shown on screen and kept in the race diary). */
    var onLine: ((Lines.Who, String) -> Unit)? = null
    var voicesFound = ""

    override fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) return
        val loc = if (es) Locale("es", "MX") else Locale.US
        if (tts.setLanguage(loc) < 0 && es) tts.setLanguage(Locale("es", "US"))
        try {
            val lang = if (es) "es" else "en"
            val vs = tts.voices?.filter { it.locale.language == lang && !it.isNetworkConnectionRequired }?.sortedBy { it.name } ?: emptyList()
            // three different voices when the phone has them; otherwise one voice, told apart by pitch and pace
            voice[Lines.Who.WALT] = vs.getOrNull(0); voice[Lines.Who.CHUY] = vs.getOrNull(1) ?: vs.getOrNull(0); voice[Lines.Who.MAC] = vs.getOrNull(2) ?: vs.getOrNull(0)
            voicesFound = "${vs.size} offline ${lang.uppercase()} voices: " + vs.take(3).joinToString { it.name }
        } catch (e: Exception) { voicesFound = "voices: ${e.message}" }
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) { speaking = true }
            override fun onDone(id: String?) { speaking = false; lastEnd = System.currentTimeMillis(); ui.post { next() } }
            @Deprecated("Deprecated in Java") override fun onError(id: String?) { speaking = false; lastEnd = System.currentTimeMillis(); ui.post { next() } }
        })
        ready = true
    }

    private fun say(who: Lines.Who, text: String, urgent: Boolean = false) = ui.post {
        if (!ready) return@post
        if (urgent) { queue.removeAll { !it.urgent }; queue.add(Q(who, text, true, System.currentTimeMillis())) }
        else { if (queue.size > 6) return@post; queue.add(Q(who, text, false, System.currentTimeMillis())) }
        next()
    }
    private fun seq(ls: Array<Lines.L>, urgent: Boolean, fill: (String) -> String = { it }) { ls.forEachIndexed { i, l -> say(l.who, fill(l.text), urgent && i == 0) } }

    private fun next() {
        if (speaking || tts.isSpeaking) return
        val now = System.currentTimeMillis()
        queue.removeAll { it.urgent && now - it.at > 5000 }
        val q = queue.firstOrNull() ?: return
        val gap = if (q.urgent) 150 else 450
        if (now - lastEnd < gap) { ui.postDelayed({ next() }, gap.toLong()); return }
        queue.removeAt(0)
        val v = voice[q.who]
        if (v != null) tts.voice = v
        when (q.who) {
            Lines.Who.WALT -> { tts.setPitch(1.0f); tts.setSpeechRate(1.02f) }
            Lines.Who.CHUY -> { tts.setPitch(1.38f); tts.setSpeechRate(1.14f) }
            Lines.Who.MAC -> { tts.setPitch(0.7f); tts.setSpeechRate(0.88f) }
        }
        // silenced: the line still goes on screen and into the diary, at speaking pace, with no voice and no ducking
        if (!Prefs.voices(ctx)) {
            onLine?.invoke(q.who, q.text)
            lastEnd = now + 55L * q.text.length
            ui.postDelayed({ next() }, 55L * q.text.length + 50)
            return
        }
        speaking = true
        onLine?.invoke(q.who, q.text)
        tts.speak(q.text, TextToSpeech.QUEUE_ADD, Bundle(), "m$now")
    }

    // ---------- the race, as it plays ----------
    private var race: Race? = null
    private var fanPick = -1; private var fanName = ""
    private var nextEvent = 0
    private var shellDone = false
    private var lastBicker = -1

    fun start(r: Race, pick: Int, pickName: String) {
        race = r; fanPick = pick; fanName = pickName; nextEvent = 0; shellDone = false
        queue.clear()
        say(Lines.Who.MAC, bank.opening)
        seq(bank.toast, false)
    }

    fun stop() { ui.post { queue.clear() }; tts.stop() }
    /** Switched off mid-race: stop the voice now; the rest of the lines show as text only. */
    fun silenceNow() { tts.stop(); speaking = false }
    fun shutdown() { tts.stop(); tts.shutdown() }

    private fun nm(id: Int) = race!!.marbles[id].name(es)
    private fun place(n: Int) = if (es) "$n°" else when (n) { 1 -> "first"; 2 -> "second"; 3 -> "third"; else -> "${n}th" }

    private fun fill(t: String, places: IntArray, extra: Map<String, String> = emptyMap()): String {
        var s = t
        s = s.replace("{first}", nm(places[0])).replace("{second}", nm(places[1])).replace("{tenth}", nm(places[9]))
        s = s.replace("{mis_first}", misOf(places[0])).replace("{mis_second}", misOf(places[1])).replace("{mis_tenth}", misOf(places[9]))
        s = s.replace("{fan}", fanName.ifEmpty { if (es) "la del público" else "the fan's marble" })
        for ((k, v) in extra) s = s.replace("{$k}", v)
        return s
    }
    private fun misOf(id: Int) = if (race!!.marbles[id].fanName != null) (if (es) "¿${nm(id)}? ¡Esa es la del público!" else "${nm(id)}? That's the fan's one!") else mis[id]

    /** Called every frame with the race clock; speaks the moments as they happen on screen. */
    fun tick(t: Float) {
        val r = race ?: return
        val places = r.placesAt(t)
        if (!shellDone && t > 3.5f) {
            shellDone = true
            // no misreadings yet in this language for this theme: skip the "Who's on First?" bit
            if (mis.size >= 10) {
                seq(bank.shell, false) { fill(it, places) }
                say(Lines.Who.MAC, fill(bank.shellClose, places))
            }
        }
        while (nextEvent < r.events.size && r.events[nextEvent].t <= t) {
            val e = r.events[nextEvent++]
            val rank = if (e.a >= 0) places.indexOf(e.a) else -1
            when (e.type) {
                Race.Ev.LEAD_CHANGE -> { say(Lines.Who.MAC, fill(bank.lead, places, mapOf("new" to nm(e.a), "old" to nm(e.b))), urgent = true); if (e.a == fanPick) say(Lines.Who.WALT, fill(bank.fanUp, places)) }
                Race.Ev.CLIMB -> if (e.c <= 4) say(Lines.Who.MAC, fill(bank.climb, places, mapOf("name" to nm(e.a), "from" to place(e.b), "to" to place(e.c))))
                Race.Ev.PORTAL_IN -> if (rank in 0..1) seq(bank.portal, true)
                Race.Ev.LAUNCH -> if (rank in 0..2) {
                    if (bank.sneeze.isNotEmpty()) say(Lines.Who.CHUY, bank.sneeze, true)
                    if (r.marbles[e.a].cls == Marble.Cls.LIGHT) seq(bank.gap, false) else say(Lines.Who.CHUY, bank.gap[0].text)
                }
                Race.Ev.SPLASH -> if (r.marbles[e.a].cls == Marble.Cls.HEAVY) seq(bank.heavyFalls, true) else say(Lines.Who.MAC, bank.falls, true)
                Race.Ev.TIGHT_PACK -> say(Lines.Who.MAC, fill(bank.pack, places, mapOf("n" to "${e.a}")))
                Race.Ev.RUNAWAY -> say(Lines.Who.MAC, fill(bank.runaway, places))
                Race.Ev.LAST_COMEBACK -> seq(bank.comeback, true)
                Race.Ev.WONKY_LINE -> seq(bank.wonky, false)
                Race.Ev.MUGS -> seq(bank.mugs, true)
                Race.Ev.LAP -> if (e.b == e.c) { say(Lines.Who.WALT, if (es) "¡Última vuelta!" else "Last lap!", true); bank.lastOrders.lastOrNull()?.let { say(it.who, it.text) }; onRitual?.invoke("last") }
                    else say(Lines.Who.WALT, if (es) "¡Vuelta ${e.b} de ${e.c}! ${nm(e.a)} va al frente." else "Lap ${e.b} of ${e.c}! ${nm(e.a)} leads.", true)
                Race.Ev.LAST_STRETCH -> if (!(r.route.loop && r.route.laps > 1)) { seq(bank.lastOrders, true); onRitual?.invoke("last") }
                Race.Ev.PHOTO_FINISH -> say(Lines.Who.MAC, fill(bank.photo, places, mapOf("a" to nm(e.a), "b" to nm(e.b))), urgent = true)
                Race.Ev.FINISH -> finishLines(r)
                Race.Ev.QUIET -> {
                    if (bank.bicker.isNotEmpty()) { var k = Random.nextInt(bank.bicker.size); if (k == lastBicker) k = (k + 1) % bank.bicker.size; lastBicker = k
                    seq(bank.bicker[k], false) }
                    if (Random.nextFloat() < 0.4f) say(Lines.Who.MAC, fill(bank.last, places))
                }
                else -> {}
            }
        }
    }
    var onRitual: ((String) -> Unit)? = null

    private fun finishLines(r: Race) {
        // said when the winner crosses; the tenth is known only once all have crossed, so wait for the full order
        ui.postDelayed({
            val o = r.order
            say(Lines.Who.MAC, bank.finish.replace("{winner}", nm(o[0])).replace("{tenth}", nm(o[9])), urgent = true)
            say(Lines.Who.MAC, when (r.marbles[o[0]].cls) { Marble.Cls.LIGHT -> bank.winLight; Marble.Cls.HEAVY -> bank.winHeavy; Marble.Cls.WONKY -> bank.winWonky })
            if (o[0] == fanPick) say(Lines.Who.WALT, bank.fanWin.replace("{fan}", fanName.ifEmpty { nm(o[0]) }))
        }, ((r.finishTime[r.order[9]] - r.finishTime[r.order[0]]) * 1000).toLong().coerceIn(0, 6000) + 300)
    }
}
