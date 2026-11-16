package com.metavitae.marblation.engine;

/**
 * The themes (founder): old British pub, neon era, metal factory, space, and Mexican, Canadian and US independence
 * days. Every theme has the same families of pieces (so the race rules are the same) but its own names and its own
 * ten marbles. Spanish names are written Spanish-first (never translated); where none exist yet the theme has none.
 */
public enum Theme {
    PUB("Old British pub", "Cantina inglesa"),
    NEON("Neon era", "Años neón");

    public final String en, es;
    Theme(String en, String es) { this.en = en; this.es = es; }
    public String title(boolean es) { return es ? this.es : en; }

    /** The ten marbles' names (Commentary Draft 3 in English; the Spanish-First Set in Spanish). */
    public String[] names(boolean es) {
        switch (this) {
            case NEON: return es
                ? new String[]{"Pausa", "Adelante", "Rebobinar", "Expulsar", "Fichas", "Maquinita", "Antena", "Control", "Sintonía", "Cinta"}
                : new String[]{"Pause", "Play", "Rewind", "Eject", "Record", "Skip", "Static", "Tracking", "Mixtape", "Loop"};
            default: return es ? Marble.PUB_ES : Marble.PUB_EN;
        }
    }

    /** Each piece's name in this theme. */
    public String piece(Piece p, boolean es) {
        if (this == NEON) {
            switch (p) {
                case START: return es ? "Arranque Jugador 1" : "Player 1 Start";
                case MOTOR: return es ? "Lámpara de lava" : "Lava Lamp Lift";
                case PORTAL_IN: return es ? "Ranura de fichas" : "Coin Slot";
                case PORTAL_OUT: return es ? "Pantalla Jugador 2" : "Player 2 Screen";
                case LAUNCHER: return es ? "Bocina del bajo" : "Bass Drop";
                case WATERFALL: return es ? "Cascada de luz" : "Liquid Light Falls";
                case ORBIT: return es ? "Bola disco" : "Disco Ball Orbit";
                case MAGIC: return es ? "Foto instantánea" : "Instant Photo";
                case FINISH: return es ? "Récord" : "High Score";
            }
        }
        return p.title(es);
    }
}
