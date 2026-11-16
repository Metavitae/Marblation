package com.metavitae.marblation.engine;

import java.util.ArrayList;
import java.util.List;

/**
 * A bar's route: the pieces in the order they were placed, joined by connectors.
 * Every bar is its own track (founder): the route comes from where the pieces were pointed at.
 * Connectors stretch and bend to any length but keep the designed WIDTH, and their kind comes from the room:
 * a rail across, an escalator up, a waterfall or parachutes down, a flight after a launcher.
 */
public class Route {
    /**
     * Designed widths (metres). Each connector has one, and it never changes along that connector (founder: no
     * bottleneck, and the marbles stay big enough to see); different widths let the marbles really race (founder, Nov 16).
     * SPRINT = 3-4 abreast, where overtakes happen (long flat runs, flights, parachutes); CLASSIC = 2 abreast (climbs,
     * short runs, waterfalls). Never single file anywhere (founder: "these are races after all"); SINGLE is only the
     * smallest a pinched-down piece may get.
     * The connectors set the size of the pieces between them (founder, Nov 16): a piece grows to the width of its widest
     * connector, so the run never narrows at a piece; the founder's pinch multiplies that.
     * Where one width meets another it changes gradually over at least half a metre, never in a sudden funnel.
     */
    public static final float SPRINT = 0.26f, CLASSIC = 0.16f, SINGLE = 0.08f;
    public static final float WIDTH = CLASSIC;
    /** The start line is wide enough for all ten side by side (founder, Nov 16: a line-up, all let out at once). */
    public static final float START_W = 0.52f;
    public static final float WIDTH_CHANGE = 0.5f;
    /** How far the run keeps out from a wall (founder: about half a metre). */
    public static final float WALL_GAP = 0.5f;
    /** Farther than this between two pieces and the app asks for a piece in between (Google AR holds things best within ~8 m of an anchor). */
    public static final float MAX_GAP = 6f;

    public enum Seg { PIECE, RAIL, LIFT, BUBBLE, FALLS, PARACHUTE, FLIGHT, TRANSIT }

    /** One placed piece: where its centre is, which way it faces, and whether it hangs on a wall. */
    public static class Placed {
        public final Piece piece;
        public float x, y, z, yaw;
        public final boolean onWall;
        /** Size (founder: pinch to size): the piece grows or shrinks evenly, keeping its shape; 0.25 to 4 (founder kept pinching to the old 2.5 top). */
        public float scale = 1f;
        /** Set by the route for a two-way piece: true when its far end is the entrance (the marbles run it backwards). */
        public boolean reversed = false;
        /** The marbles' path through this piece, in its own frame, in the direction they run. */
        public java.util.List<float[]> path() { java.util.List<float[]> l = piece.path(); if (reversed) java.util.Collections.reverse(l); return l; }
        /** Set by the route: how much bigger the piece must be to match its widest connector (1 = classic width). */
        public float auto = 1f;
        public float size() { return scale * auto; }
        public Placed(Piece piece, float x, float y, float z, float yaw, boolean onWall) {
            this.piece = piece; this.x = x; this.y = y; this.z = z; this.yaw = yaw; this.onWall = onWall;
        }
        public Placed(Piece piece, float x, float y, float z, float yaw, boolean onWall, float scale) {
            this(piece, x, y, z, yaw, onWall); this.scale = Math.max(MIN_SIZE, Math.min(4f, scale));
        }
        public float[] fwd() { return new float[]{(float) Math.sin(yaw), 0, (float) Math.cos(yaw)}; }
        public float[] right() { return new float[]{(float) Math.cos(yaw), 0, -(float) Math.sin(yaw)}; }
        /** A point of the piece's own frame, in the room. */
        public float[] world(float[] l) {
            float[] f = fwd(), r = right();
            float k = size(), a = l[0] * k, b = l[1] * k, c = l[2] * k;
            return new float[]{x + a * r[0] + c * f[0], y + b, z + a * r[2] + c * f[2]};
        }
    }

    /** One connector between two pieces. */
    public static class Connector {
        public final Seg kind; public final int from, to; public final float length, width;
        Connector(Seg kind, int from, int to, float length, float width) { this.kind = kind; this.from = from; this.to = to; this.length = length; this.width = width; }
    }

    public final List<Placed> pieces;
    public final List<Connector> connectors = new ArrayList<>();
    public final List<String> problems = new ArrayList<>();
    // the path, point by point
    public float[] px = new float[0], py = new float[0], pz = new float[0], ps = new float[0];
    public Seg[] seg = new Seg[0];
    /** The width of the run at each point (metres). */
    public float[] wd = new float[0];
    /** Which piece (for PIECE points) or connector (otherwise) a point belongs to. */
    public int[] owner = new int[0];
    public float finishS, length;
    /**
     * A loop (founder, Nov 16): the start line is set first, and "Connect to start" joins the last piece back to it,
     * so the race can run several laps. The start line is then also the finish line; no bell is needed.
     */
    public final boolean loop;
    public final int laps;
    /** Where the start line is along the path, and where the race ends (finish + a short run-out). */
    public float startLineS, raceEnd;

    public Route(List<Placed> placed) { this(placed, false, 1); }

    public Route(List<Placed> placed, boolean loop, int laps) {
        this.loop = loop; this.laps = loop ? Math.max(1, Math.min(5, laps)) : 1;
        this.pieces = order(placed);
        // one size for the whole track, set by the start (founder, Nov 16: "keep the sizes equal, the start defines the
        // rest"): every piece takes the start's size, and every connector the start's width
        float g = 1f;
        for (Placed p : pieces) if (p.piece == Piece.START) { g = Math.max(MIN_SIZE, Math.min(4f, p.scale)); break; }
        size = g;
        for (Placed p : pieces) p.auto = g / p.scale;
        build();
    }
    /** The whole track's size (the start's). */
    public float size = 1f;
    /** Smallest track (founder 2026-11-16 kept pinching at the old 0.5 floor on a table track). */
    public static final float MIN_SIZE = 0.25f;
    /** Marbles keep their size down to half size, then shrink with the track so they still fit the rails. */
    public float marbleScale() { return Math.min(1f, size / 0.5f); }

    /** The start barrel first and the finish bell last; everything else in the order placed. */
    private static List<Placed> order(List<Placed> in) {
        List<Placed> out = new ArrayList<>();
        for (Placed p : in) if (p.piece == Piece.START) { out.add(p); break; }
        for (Placed p : in) if (p.piece != Piece.START && p.piece != Piece.FINISH) out.add(p);
        for (Placed p : in) if (p.piece == Piece.FINISH) { out.add(p); break; }
        return out;
    }

    public boolean ready() { return problems.isEmpty() && !pieces.isEmpty() && pieces.get(0).piece == Piece.START && (loop || pieces.get(pieces.size() - 1).piece == Piece.FINISH); }

    private final List<float[]> pts = new ArrayList<>();
    private final List<Seg> segs = new ArrayList<>();
    private final List<Integer> owners = new ArrayList<>();
    private final List<Float> widths = new ArrayList<>();

    private void add(float[] p, Seg s, int owner) { add(p, s, owner, CLASSIC); }
    private void add(float[] p, Seg s, int owner, float width) { pts.add(p); segs.add(s); owners.add(owner); widths.add(width); }

    private void build() {
        boolean hasStart = false, hasFinish = false;
        for (Placed p : pieces) { if (p.piece == Piece.START) hasStart = true; if (p.piece == Piece.FINISH) hasFinish = true; }
        if (!hasStart) problems.add("Place the start line");
        if (!hasFinish && !loop) problems.add("Place the Last Orders Bell, or connect the last piece to the start");
        if (loop && pieces.size() < 3) problems.add("Place at least two pieces before connecting back to the start");
        for (int i = 0; i < pieces.size(); i++) {
            Placed pc = pieces.get(i);
            if (i > 0 && !pts.isEmpty()) orient(last(), pc); else pc.reversed = false;
            List<float[]> local = pc.path();
            if (i > 0) {
                Placed prev = pieces.get(i - 1);
                float[] e = last(), eDir = lastDir();
                float[] s0 = pc.world(local.get(0)), s1 = pc.world(local.get(1));
                float[] sDir = norm(sub(s1, s0));
                if (prev.piece == Piece.PORTAL_IN && pc.piece == Piece.PORTAL_OUT) connect(Seg.TRANSIT, i - 1, i, e, eDir, s0, sDir);
                else {
                    float d = dist(e, s0);
                    if (d > MAX_GAP) problems.add(String.format("%s and %s are %.1f m apart: put a piece in between", prev.piece.title, pc.piece.title, d));
                    connect(kindFor(prev.piece, e, s0), i - 1, i, e, eDir, s0, sDir);
                }
            }
            float pw = (pc.piece == Piece.START ? START_W : CLASSIC) * pc.size();
            for (int k = (i > 0 ? 1 : 0); k < local.size(); k++) add(pc.world(local.get(k)), Seg.PIECE, i, pw);
            if (pc.piece == Piece.FINISH) {
                // the finish line is the middle of the bell's piece
                finishMarker = pts.size() - local.size() / 2 - 1;
            }
        }
        // the loop: one more connector, from the last piece back to the start line's barrel
        if (loop && hasStart && pieces.size() >= 2) {
            Placed st = pieces.get(0), prev = pieces.get(pieces.size() - 1);
            List<float[]> sl = st.path();
            float[] e = last(), eDir = lastDir();
            float[] s0 = st.world(sl.get(0)), sDir = norm(sub(st.world(sl.get(1)), s0));
            float d = dist(e, s0);
            if (d > MAX_GAP) problems.add(String.format("%s and the start are %.1f m apart: put a piece in between", prev.piece.title, d));
            connect(kindFor(prev.piece, e, s0), pieces.size() - 1, 0, e, eDir, s0, sDir);
            add(s0, kindFor(prev.piece, e, s0), connectors.size() - 1, connectors.isEmpty() ? CLASSIC : connectors.get(connectors.size() - 1).width);
        }
        int n = pts.size();
        px = new float[n]; py = new float[n]; pz = new float[n]; ps = new float[n]; seg = new Seg[n]; owner = new int[n]; wd = new float[n];
        float s = 0;
        for (int i = 0; i < n; i++) {
            float[] p = pts.get(i);
            if (i > 0) s += segs.get(i) == Seg.TRANSIT ? TRANSIT_LEN / transitPoints : dist(pts.get(i - 1), p);
            px[i] = p[0]; py[i] = p[1]; pz[i] = p[2]; ps[i] = s; seg[i] = segs.get(i); owner[i] = owners.get(i); wd[i] = widths.get(i);
        }
        // widths change gradually: a narrow stretch starts narrowing early, a wide one widens after it begins
        float rate = (SPRINT - SINGLE) / WIDTH_CHANGE;
        for (int i = 1; i < n; i++) wd[i] = Math.min(wd[i], wd[i - 1] + rate * (ps[i] - ps[i - 1]));
        for (int i = n - 2; i >= 0; i--) wd[i] = Math.min(wd[i], wd[i + 1] + rate * (ps[i + 1] - ps[i]));
        length = s;
        // the start line: where the barrel's run begins to slope out (3/8 along the start piece)
        int startPts = 0; while (startPts < n && seg[startPts] == Seg.PIECE && owner[startPts] == 0) startPts++;
        startLineS = startPts > 1 ? 0.375f * ps[startPts - 1] : 0;
        if (loop) { finishS = startLineS + laps * length; raceEnd = finishS + 1.0f; }
        else { finishS = finishMarker >= 0 && finishMarker < n ? ps[finishMarker] : s; raceEnd = length; }
    }

    /** A two-way piece takes the end nearer the previous piece's exit as its entrance (founder, Nov 16). */
    public static void orient(float[] prevExit, Placed p) {
        p.reversed = false;
        if (!p.piece.twoWay()) return;
        List<float[]> l = p.piece.path();
        p.reversed = dist(prevExit, p.world(l.get(l.size() - 1))) < dist(prevExit, p.world(l.get(0)));
    }
    /** The exit of a placed piece, in the room. */
    public static float[] exitOf(Placed p) { List<float[]> l = p.path(); return p.world(l.get(l.size() - 1)); }

    /** On a loop, a distance past the end comes round again from the start. */
    public float wrap(float s) { return loop && length > 0 && s >= length ? s % length : s; }
    /** Which lap a distance is on (1 = the first). */
    public int lapOf(float s) { return loop && length > 0 ? Math.min(laps, (int) Math.floor(Math.max(0, s - startLineS) / length) + 1) : 1; }
    private int finishMarker = -1;
    /** A portal's trip inside the walls counts as this many metres of travel (the marble is hidden meanwhile). */
    public static final float TRANSIT_LEN = 0.7f;
    private int transitPoints = 10;

    /**
     * A piece pointed at on a wall: its run keeps half a metre out into the room (founder), along the wall's
     * horizontal normal. hit = the point on the wall, normal = the wall's normal (any length, pointing into the room).
     */
    public static float[] offWall(float[] hit, float[] normal) {
        float l = (float) Math.hypot(normal[0], normal[2]);
        if (l < 1e-5f) return hit.clone();
        return new float[]{hit[0] + normal[0] / l * WALL_GAP, hit[1], hit[2] + normal[2] / l * WALL_GAP};
    }

    /** The connector's kind comes from the room: what the marbles must do to get from here to there. */
    public static Seg kindFor(Piece prev, float[] e, float[] s) {
        if (prev == Piece.LAUNCHER) return Seg.FLIGHT;
        float dy = s[1] - e[1];
        float h = (float) Math.hypot(s[0] - e[0], s[2] - e[2]);
        // a big climb: the marbles drop into a beer barrel and float up in bubbles (founder, Nov 16); a small one: escalator
        if (dy > 0.6f) return Seg.BUBBLE;
        if (dy > 0.06f) return Seg.LIFT;
        if (dy < -0.8f) return Seg.PARACHUTE;
        if (dy < -0.25f && -dy > 0.6f * h) return Seg.FALLS;
        return Seg.RAIL;
    }

    private void connect(Seg kind, int from, int to, float[] e, float[] eDir, float[] s, float[] sDir) {
        float d = dist(e, s);
        int ci = connectors.size();
        if (kind == Seg.TRANSIT) {
            for (int k = 1; k <= transitPoints; k++) { float t = k / (float) transitPoints; add(lerp(e, s, t), Seg.TRANSIT, ci); }
            connectors.add(new Connector(kind, from, to, TRANSIT_LEN, CLASSIC * size));
            return;
        }
        float width = widthFor(kind, e, s) * size;
        int n = Math.max(8, (int) (d / 0.02f));
        float before = pathLen();
        if (kind == Seg.FLIGHT) {
            float hMax = 0.25f + 0.15f * d;
            for (int k = 1; k < n; k++) { float t = k / (float) n; float[] p = lerp(e, s, t); p[1] += 4 * hMax * t * (1 - t); add(p, kind, ci, width); }
        } else {
            // a smooth curve leaving along the last piece's exit and arriving along the next piece's entry
            float m = 0.6f * d;
            for (int k = 1; k < n; k++) {
                float t = k / (float) n, t2 = t * t, t3 = t2 * t;
                float h00 = 2 * t3 - 3 * t2 + 1, h10 = t3 - 2 * t2 + t, h01 = -2 * t3 + 3 * t2, h11 = t3 - t2;
                float[] p = new float[3];
                for (int a = 0; a < 3; a++) p[a] = h00 * e[a] + h10 * m * eDir[a] + h01 * s[a] + h11 * m * sDir[a];
                add(p, kind, ci, width);
            }
        }
        connectors.add(new Connector(kind, from, to, pathLen() - before + dist(pts.get(pts.size() - 1), s), width));
    }

    /** The room decides the width (founder's pick, Nov 16): long flat runs are sprint lanes, climbs classic, steep drops single file. */
    public static float widthFor(Seg kind, float[] e, float[] s) {
        // equal sizes everywhere (founder, Nov 16): every connector has the pieces' width; the start's size scales it all
        return CLASSIC;
    }

    /** Half the run's width at distance s. */
    public float halfWidth(float s) {
        s = wrap(s);
        int i = index(s), j = Math.min(i + 1, ps.length - 1);
        float span = ps[j] - ps[i], t = span > 1e-6f ? (s - ps[i]) / span : 0;
        return (wd[i] + (wd[j] - wd[i]) * t) / 2;
    }

    private float pathLen() { float l = 0; for (int i = 1; i < pts.size(); i++) l += dist(pts.get(i - 1), pts.get(i)); return l; }
    private float[] last() { return pts.get(pts.size() - 1); }
    private float[] lastDir() { int n = pts.size(); return n < 2 ? new float[]{0, 0, 1} : norm(sub(pts.get(n - 1), pts.get(n - 2))); }

    /** Where a marble is at distance s along the path, shifted sideways by lane (metres from the middle). */
    public float[] at(float s, float lane) {
        s = wrap(s);
        int i = index(s);
        int j = Math.min(i + 1, ps.length - 1);
        float span = ps[j] - ps[i];
        float t = span > 1e-6f ? (s - ps[i]) / span : 0;
        float x = px[i] + (px[j] - px[i]) * t, y = py[i] + (py[j] - py[i]) * t, z = pz[i] + (pz[j] - pz[i]) * t;
        float dx = px[j] - px[i], dz = pz[j] - pz[i];
        float l = (float) Math.hypot(dx, dz);
        if (l > 1e-5f) { x += -dz / l * lane; z += dx / l * lane; }
        return new float[]{x, y, z};
    }

    /** The path point at or just before s (binary search). */
    public int index(float s) {
        if (ps.length == 0) return 0;
        s = wrap(s);
        int lo = 0, hi = ps.length - 1;
        if (s <= 0) return 0;
        if (s >= ps[hi]) return hi;
        while (hi - lo > 1) { int mid = (lo + hi) >>> 1; if (ps[mid] <= s) lo = mid; else hi = mid; }
        return lo;
    }

    /** Slope (rise per metre of path) at s. */
    public float slope(float s) {
        s = wrap(s);
        int i = index(s), j = Math.min(i + 1, ps.length - 1);
        float span = ps[j] - ps[i];
        return span > 1e-6f && seg[j] != Seg.TRANSIT ? (py[j] - py[i]) / span : 0;
    }

    static float[] sub(float[] a, float[] b) { return new float[]{a[0] - b[0], a[1] - b[1], a[2] - b[2]}; }
    static float dist(float[] a, float[] b) { float dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2]; return (float) Math.sqrt(dx * dx + dy * dy + dz * dz); }
    static float[] norm(float[] a) { float l = (float) Math.sqrt(a[0] * a[0] + a[1] * a[1] + a[2] * a[2]); return l < 1e-9f ? new float[]{0, 0, 1} : new float[]{a[0] / l, a[1] / l, a[2] / l}; }
    static float[] lerp(float[] a, float[] b, float t) { return new float[]{a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t, a[2] + (b[2] - a[2]) * t}; }

    /** A short text form of the placed pieces, so the fan's phone can rebuild exactly the same route. */
    public static String encode(List<Placed> in) {
        StringBuilder b = new StringBuilder();
        for (Placed p : in) b.append(p.piece.name()).append(',').append(p.x).append(',').append(p.y).append(',').append(p.z).append(',').append(p.yaw).append(',').append(p.onWall ? 1 : 0).append(',').append(p.scale).append(';');
        return b.toString();
    }
    public static List<Placed> decode(String s) {
        List<Placed> out = new ArrayList<>();
        for (String part : s.split(";")) {
            if (part.isEmpty()) continue;
            String[] f = part.split(",");
            out.add(new Placed(Piece.valueOf(f[0]), Float.parseFloat(f[1]), Float.parseFloat(f[2]), Float.parseFloat(f[3]), Float.parseFloat(f[4]), f[5].equals("1"), f.length > 6 ? Float.parseFloat(f[6]) : 1f));
        }
        return out;
    }
}
