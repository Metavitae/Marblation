package com.metavitae.marblation.engine;

/** One of the ten racers. */
public class Marble {
    public enum Cls {
        LIGHT("Light", "Ligero"), HEAVY("Heavy", "Pesado"), WONKY("Wonkies Funkies", "Chueco");
        public final String en, es;
        Cls(String en, String es) { this.en = en; this.es = es; }
    }

    public final int id;
    public final Cls cls;
    public final String nameEn, nameEs;
    /** A fan's own name for this marble (from the fan's phone), or null. */
    public String fanName;

    public Marble(int id, Cls cls, String nameEn, String nameEs) { this.id = id; this.cls = cls; this.nameEn = nameEn; this.nameEs = nameEs; }

    public String name(boolean es) { return fanName != null ? fanName : (es ? nameEs : nameEn); }

    /** Radius in metres: Lights are small, Heavies big, Wonkies egg-shaped in between. */
    public float radius() { return cls == Cls.LIGHT ? 0.018f : cls == Cls.HEAVY ? 0.026f : 0.022f; }

    /** The pub theme's ten names (Commentary Draft 3 and the Spanish-First Set; position never matters). */
    public static final String[] PUB_EN = {"Cheers", "Last Orders", "Your Round", "Tab", "Chaser", "Shandy", "Cellar", "Snug", "Dregs", "Bitter"};
    public static final String[] PUB_ES = {"Ahorita", "Ya Mero", "Al Rato", "Ya Me Voy", "La del Estribo", "Salud", "Dinero", "Amor", "Tiempo", "La Cuenta"};

    /** A race is mixed (a random split) or one weight class (founder, Nov 16: "in weight classes or random"). */
    public enum Kind { MIXED, LIGHT, HEAVY, WONKY }

    /** Ten marbles of one kind: a mixed race gets a random split with at least 2 of each; a class race, ten of that class. */
    public static Marble[] field(long seed, Kind kind) { return field(seed, kind, Theme.PUB); }
    /** Ten marbles of one kind, named for the theme. */
    public static Marble[] field(long seed, Kind kind, Theme theme) {
        Marble[] base = kind == Kind.MIXED ? field(seed) : null;
        Cls c = kind == Kind.LIGHT ? Cls.LIGHT : kind == Kind.HEAVY ? Cls.HEAVY : Cls.WONKY;
        String[] en = theme.names(false), es = theme.names(true);
        Marble[] m = new Marble[10];
        for (int i = 0; i < 10; i++) m[i] = new Marble(i, base != null ? base[i].cls : c, en[i], es[i]);
        return m;
    }

    /** Ten marbles with a random class split, at least 2 of each (founder, Nov 11), the same for the same seed. */
    public static Marble[] field(long seed) {
        java.util.Random r = new java.util.Random(seed * 31 + 7);
        int a = 2 + r.nextInt(5);              // 2..6 Lights
        int b = 2 + r.nextInt(8 - a - 1);      // Heavies, leaving at least 2 Wonkies
        Cls[] c = new Cls[10];
        for (int i = 0; i < 10; i++) c[i] = i < a ? Cls.LIGHT : i < a + b ? Cls.HEAVY : Cls.WONKY;
        for (int i = 9; i > 0; i--) { int j = r.nextInt(i + 1); Cls t = c[i]; c[i] = c[j]; c[j] = t; }
        Marble[] m = new Marble[10];
        for (int i = 0; i < 10; i++) m[i] = new Marble(i, c[i], PUB_EN[i], PUB_ES[i]);
        return m;
    }
}
