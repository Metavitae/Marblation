package com.metavitae.marblation.engine;

/**
 * The themes (founder): old British pub, neon era, metal factory, space, and Mexican, Canadian and US independence
 * days. Every theme has the same families of pieces (so the race rules are the same) but its own names and its own
 * ten marbles. Spanish names are written Spanish-first (never translated); where none exist yet the theme has none.
 */
public enum Theme {
    PUB("Old British pub", "Cantina inglesa"),
    NEON("Neon era", "Años neón"),
    MEXICO("Mexican Independence Day", "Independencia de México"),
    CANADA("Canada Day", "Día de Canadá"),
    USA("US Independence Day", "Independencia de EE. UU.");

    public final String en, es;
    Theme(String en, String es) { this.en = en; this.es = es; }
    public String title(boolean es) { return es ? this.es : en; }

    /** The ten marbles' names (Commentary Draft 3 in English; the Spanish-First Set in Spanish). */
    public String[] names(boolean es) {
        switch (this) {
            case NEON: return es
                ? new String[]{"Pausa", "Adelante", "Rebobinar", "Expulsar", "Fichas", "Maquinita", "Antena", "Control", "Sintonía", "Cinta"}
                : new String[]{"Pause", "Play", "Rewind", "Eject", "Record", "Skip", "Static", "Tracking", "Mixtape", "Loop"};
            // the national days: names are the day's own words, the same in both languages (proper names, not jokes);
            // Spanish commentary for them waits to be written Spanish-first
            case MEXICO: return new String[]{"Cohete", "Piñata", "Mariachi", "Tamal", "Chapulín", "Alebrije", "Charro", "Lotería", "Pozole", "Grito"};
            case CANADA: return new String[]{"Maple", "Moose", "Hockey", "Poutine", "Canoe", "Beaver", "Loonie", "Toque", "Igloo", "Syrup"};
            case USA: return new String[]{"Liberty", "Firecracker", "Hot Dog", "Apple Pie", "Sparkler", "Eagle", "Yankee Doodle", "Cheeseburger", "Fireworks", "Stars"};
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
        if (this == MEXICO) switch (p) {
            case START: return es ? "Arco de papel picado" : "Papel Picado Arch";
            case MOTOR: return es ? "Elevador de piñata" : "Piñata Lift";
            case PORTAL_IN: return es ? "Botella del gusano" : "Mezcal Worm Bottle";
            case PORTAL_OUT: return es ? "Maguey" : "Agave";
            case LAUNCHER: return es ? "Cohete" : "Cohete Rocket";
            case WATERFALL: return es ? "Cascada de agua fresca" : "Agua Fresca Falls";
            case ORBIT: return es ? "Ring de lucha" : "Lucha Ring";
            case MAGIC: return es ? "Lotería" : "Lotería";
            case FINISH: return es ? "Campana del Grito" : "Grito Bell";
        }
        if (this == CANADA) switch (p) {
            case START: return es ? "Puerta de hojas de maple" : "Maple Leaf Gate";
            case MOTOR: return es ? "Telesilla" : "Ski Lift";
            case PORTAL_IN: return es ? "Portería de hockey" : "Hockey Net";
            case PORTAL_OUT: return es ? "Iglú" : "Igloo";
            case LAUNCHER: return es ? "Tiro con palo de hockey" : "Slapshot";
            case WATERFALL: return es ? "Cascada de jarabe de maple" : "Maple Syrup Falls";
            case ORBIT: return es ? "Piedra de curling" : "Curling Stone";
            case MAGIC: return es ? "Aurora boreal" : "Northern Lights";
            case FINISH: return es ? "Campana roja" : "Red Bell";
        }
        if (this == USA) switch (p) {
            case START: return es ? "Puerta de barras y estrellas" : "Stars and Stripes Gate";
            case MOTOR: return es ? "Rueda de la fortuna" : "Ferris Wheel Lift";
            case PORTAL_IN: return es ? "Buzón" : "Mailbox";
            case PORTAL_OUT: return es ? "Puerta del granero" : "Barn Door";
            case LAUNCHER: return es ? "Lanzador de fuegos" : "Firework Launcher";
            case WATERFALL: return es ? "Cascada de root beer" : "Root Beer Float Falls";
            case ORBIT: return es ? "Carrito de hot dogs" : "Hot Dog Cart";
            case MAGIC: return es ? "Fuegos artificiales" : "Fireworks";
            case FINISH: return es ? "Campana de la libertad" : "Freedom Bell";
        }
        return p.title(es);
    }
}
