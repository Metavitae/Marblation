package com.metavitae.marblation.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * The pub theme's pieces (version one: one per family, plus the start barrel and the finish bell).
 * Every piece has a fixed size and its own path for the marbles, in its own frame:
 * x = right, y = up, z = forward (metres). The first point is where marbles come in, the last where they leave.
 * Pieces never stretch (founder); only the connectors between them do, and only in length.
 */
public enum Piece {
    START("Start Line", "Start", null, "Línea de salida", "Salida"),
    MOTOR("Corkscrew Lift", "Motor", null, "Elevador sacacorchos", "Motor"),
    PORTAL_IN("Cellar Hatch", "Portal", Marble.Cls.HEAVY, "Escotilla del sótano", "Portal"),
    PORTAL_OUT("Dumbwaiter Hatch", "Portal", Marble.Cls.HEAVY, "Montaplatos", "Portal"),
    LAUNCHER("The Sneeze", "Launcher", Marble.Cls.LIGHT, "El Estornudo", "Lanzador"),
    WATERFALL("Pitcher Falls", "Waterfall", Marble.Cls.HEAVY, "Cascada de la jarra", "Cascada"),
    ORBIT("Lazy Susan", "Orbit", Marble.Cls.WONKY, "Mesa giratoria", "Órbita"),
    MAGIC("Beer Mugs", "Magic", Marble.Cls.HEAVY, "Tarros de cerveza", "Magia"),
    FINISH("Last Orders Bell", "Finish", null, "Campana de la última ronda", "Meta");

    public final String title, family, titleEs, familyEs;
    /** The class that does best here (null = nobody). */
    public final Marble.Cls best;

    Piece(String title, String family, Marble.Cls best, String titleEs, String familyEs) { this.title = title; this.family = family; this.best = best; this.titleEs = titleEs; this.familyEs = familyEs; }
    public String title(boolean es) { return es ? titleEs : title; }
    public String family(boolean es) { return es ? familyEs : family; }

    /** True for pieces that bring the pack back together (founder: the marbles keep getting closer at random times). */
    public boolean regroups() { return this == MOTOR || this == WATERFALL; }

    /** Either end can be the entrance (founder, Nov 16): whichever end is nearer the previous piece; the other is the exit. */
    public boolean twoWay() { return this == MOTOR || this == ORBIT || this == MAGIC || this == FINISH; }

    /** Marbles turn into beer mugs on this piece. */
    public boolean mugs() { return this == MAGIC; }

    /** The marbles' path through the piece, in the piece's own frame. */
    public List<float[]> path() {
        List<float[]> p = new ArrayList<>();
        switch (this) {
            case START: line(p, 0, 0.12f, -0.12f, 0, 0.06f, 0.20f, 10); break;
            case FINISH: line(p, 0, 0.05f, -0.22f, 0, 0.05f, 0.26f, 12); break;
            case MOTOR: {
                line(p, 0, 0.04f, -0.22f, 0, 0.05f, -0.12f, 4);
                // a corkscrew: one and a half turns round the pole, rising 0.45 m
                int n = 48; float r = 0.12f;
                for (int i = 0; i <= n; i++) {
                    float a = (float) (-Math.PI / 2 + 3 * Math.PI * i / n);
                    p.add(new float[]{r * (float) Math.cos(a), 0.05f + 0.45f * i / n, r * (float) Math.sin(a)});
                }
                p.add(new float[]{0, 0.52f, 0.20f});
                break;
            }
            case PORTAL_IN: line(p, 0, 0.05f, -0.22f, 0, 0.0f, 0, 8); break;
            case PORTAL_OUT: line(p, 0, 0.26f, 0, 0, 0.08f, 0.26f, 8); break;
            case LAUNCHER: {
                line(p, 0, 0.05f, -0.22f, 0, 0.12f, 0.04f, 8);
                p.add(new float[]{0, 0.18f, 0.16f});
                break;
            }
            case WATERFALL: {
                line(p, 0, 0.40f, -0.20f, 0, 0.42f, -0.02f, 5);
                for (int i = 1; i <= 10; i++) { float t = i / 10f; p.add(new float[]{0, 0.42f - 0.37f * t * t, -0.02f + 0.10f * t}); }
                line(p, 0, 0.05f, 0.10f, 0, 0.04f, 0.26f, 4);
                break;
            }
            case ORBIT: {
                // the Lazy Susan, inclined (founder, Nov 16): a tilted ring (28 degrees) that also drops 0.18 m over its
                // two and a half turns, so the marbles pick up speed round it
                p.add(new float[]{0, 0.30f, -0.32f});
                int n = 72; float r = 0.17f; double tilt = Math.toRadians(28);
                for (int i = 0; i <= n; i++) {
                    float a = (float) (-Math.PI / 2 + 5 * Math.PI * i / n);
                    float x = r * (float) Math.cos(a), z = r * (float) Math.sin(a);
                    p.add(new float[]{x, 0.27f - 0.18f * i / n + z * (float) Math.tan(tilt) * 0.5f, z});
                }
                p.add(new float[]{0, 0.08f, 0.34f});
                break;
            }
            case MAGIC: {
                int n = 20;
                for (int i = 0; i <= n; i++) { float t = i / (float) n; p.add(new float[]{0.05f * (float) Math.sin(t * 2 * Math.PI), 0.06f, -0.26f + 0.52f * t}); }
                break;
            }
        }
        return p;
    }

    private static void line(List<float[]> p, float x0, float y0, float z0, float x1, float y1, float z1, int n) {
        int start = p.isEmpty() ? 0 : 1;
        for (int i = start; i <= n; i++) { float t = i / (float) n; p.add(new float[]{x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, z0 + (z1 - z0) * t}); }
    }
}
