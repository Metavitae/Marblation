package com.metavitae.marblation

import android.app.Activity
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout

/** Opens once after install, and any time from the "?" button (founder's standing rule). Four short cards. */
object Tutorial {
    private val en = listOf(
        "Every bar is its own track" to "Pick a piece from the tray. Point the dot at a real place: a table, a shelf, a wall, a bottle. A see-through ghost shows where it will go.",
        "Nudge, then set it" to "On 🔨 Build, the button above Set it picks what its two arrows do: Turn, Lift or Size (tap it again for the next one). Then tap Set it. Pieces on a wall keep half a metre out, so the marbles run in free air.",
        "Start first, then round and round" to "The start line always goes first. Then add pieces; the connectors build themselves. To finish, go to 🏁 Race and tap the Track button (open, 1, 2 or 3 laps: each tap is the next choice), or end the track with the Last Orders Bell.",
        "Grab, move, size" to "Tap any piece (or its number) to grab it: point at a new place and tap Set it, pinch, or use Size above Set it, to make the whole track bigger or smaller (the start sets the size of everything, so you can size it before you set it), ✓ keeps it, ✕ removes it. A blinking number means Google AR lost it. Then go to 🏁 Race, tap Race! and listen to Walt, Chuy and Old Mac (🔊 at the top silences them).")
    private val es = listOf(
        "Cada bar es su propia pista" to "Elige una pieza de la bandeja. Apunta el punto a un lugar real: una mesa, una repisa, una pared, una botella. Un fantasma transparente muestra dónde quedará.",
        "Acomódala y fíjala" to "En 🔨 Construir, el botón sobre Set it elige qué hacen sus dos flechas: Girar, Altura o Tamaño (tócalo otra vez para el siguiente). Luego toca Set it. Las piezas en la pared quedan a medio metro, para que las canicas corran por el aire.",
        "Primero la salida, luego vueltas" to "La línea de salida siempre va primero. Luego agrega piezas; los conectores se arman solos. Para cerrar, ve a 🏁 Carrera y toca el botón Pista (abierta, 1, 2 o 3 vueltas: cada toque es la siguiente opción), o termina la pista con la Campana de la última ronda.",
        "Toma, mueve, cambia el tamaño" to "Toca cualquier pieza (o su número) para tomarla: apunta a su nuevo lugar y toca Set it, pellizca, o usa Tamaño sobre Set it, para agrandar o achicar toda la pista (la salida marca el tamaño de todo, así que puedes ajustarlo antes de fijarla), ✓ la conserva, ✕ la quita. Un número que parpadea es una pieza que Google AR perdió. Luego ve a 🏁 Carrera, toca ¡Arranquen! y escucha a Walt, Chuy y Don Mac (🔊 arriba los calla).")

    fun show(a: Activity, root: ViewGroup) {
        Prefs.set(a, "tut", true)
        val cards = if (Prefs.spanish(a)) es else en
        val m = Look.dpi(a, 16f)
        val shade = FrameLayout(a).apply { setBackgroundColor(0xB0000000.toInt()); isClickable = true }
        val card = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = Look.glass(a, 22f, Look.PANEL, Look.RIM); setPadding(m + m / 2, m + m / 2, m + m / 2, m) }
        val step = Look.text(a, "", 12f, false, Look.GHOST)
        val title = Look.text(a, "", 21f, true)
        val body = Look.text(a, "", 15f, false, 0xE6FFFFFF.toInt()).apply { setLineSpacing(0f, 1.25f) }
        var i = 0
        lateinit var next: android.widget.TextView
        fun render() {
            step.text = "${i + 1} / ${cards.size}"; title.text = cards[i].first; body.text = cards[i].second
            next.text = if (i == cards.size - 1) (if (Prefs.spanish(a)) "¡A construir!" else "Let's build!") else (if (Prefs.spanish(a)) "Siguiente" else "Next")
            card.alpha = 0f; card.translationY = Look.dp(a, 10f); card.animate().alpha(1f).translationY(0f).setDuration(200).start()
        }
        next = Look.button(a, "", main = true) { if (i < cards.size - 1) { i++; render() } else shade.animate().alpha(0f).setDuration(180).withEndAction { root.removeView(shade) }.start() }
        val skip = Look.button(a, if (Prefs.spanish(a)) "Cerrar" else "Close") { root.removeView(shade) }
        card.addView(step)
        card.addView(title, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(a, 8f) })
        card.addView(body, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(a, 8f) })
        card.addView(Look.row(a, 12f, skip, next), LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = Look.dpi(a, 24f) })
        shade.addView(card, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER).apply { setMargins(m, 0, m, 0) })
        root.addView(shade, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        render()
        shade.visibility = View.VISIBLE
    }
}
