package com.metavitae.marblation

import com.metavitae.marblation.engine.Race
import org.json.JSONArray
import org.json.JSONObject

/**
 * What Marblation tells Nightlife (its game id is "marblation"). Built from the race alone, so the host phone (which
 * sends the RESULT) and the TV view (which sends FREE after its winners picture) always send the same thing.
 *
 * Players = the marbles fans picked (name as the fan typed it, or the marble's own name if they typed none), placed
 * among themselves (1 = the best-placed fan). With no fan picks, the ten marbles themselves are the players.
 */
object ForNightlife {
    const val GAME = "marblation"

    /** "3:Ana,7:" -> {3:"Ana", 7:""} (the RACE message's picks; an empty name is still a pick) */
    fun parsePicks(s: String?): Map<Int, String> {
        val m = LinkedHashMap<Int, String>()
        s?.split(',')?.forEach { kv -> val a = kv.split(':', limit = 2); val id = a.getOrNull(0)?.toIntOrNull(); if (id != null && id in 0..9) m[id] = a.getOrNull(1) ?: "" }
        return m
    }

    fun result(rc: Race, picks: Map<Int, String>, match: String, es: Boolean): JSONObject {
        val players = JSONArray()
        val ids = if (picks.isEmpty()) rc.order.toList() else rc.order.filter { picks.containsKey(it) }
        ids.forEachIndexed { k, id ->
            val typed = picks[id]?.trim().orEmpty()
            players.put(JSONObject().put("name", typed.ifEmpty { rc.marbles[id].name(es) }).put("place", k + 1))
        }
        val win = rc.order[0]
        val wt = rc.finishTime[win]
        val note = (if (es) "Ganó " else "Winner: ") + rc.marbles[win].name(es) + " · %.1f s".format(java.util.Locale.US, wt) +
            (if (picks.isNotEmpty() && !picks.containsKey(win)) (if (es) " (canica sin fan)" else " (nobody's pick)") else "")
        val iso = java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", java.util.Locale.US).format(java.util.Date())
        return JSONObject().put("game", GAME).put("match", match).put("ended", iso).put("players", players).put("note", note)
    }

    fun ownMatch(seed: Long) = "mb-$seed"
}
