package com.metavitae.marblation.engine;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * One race, worked out in full before it is shown (so it is fair, the result is unknown until it plays, and the
 * replay, the fan's phone and later the TV all show exactly the same race). Always ten racers, places 1 to 10.
 */
public class Race {
    public static final int N = 10;
    public static final float HZ = 30f;
    /** Most races last at most this long; very long routes run faster to fit. */
    public static final float MAX_SECONDS = 150f;

    public enum Ev { CLINK, LAP, START, LEAD_CHANGE, CLIMB, PORTAL_IN, PORTAL_OUT, LAUNCH, SPLASH, TIGHT_PACK, RUNAWAY, LAST_COMEBACK, WONKY_LINE, MUGS, LAST_STRETCH, PHOTO_FINISH, FINISH, QUIET }

    public static class Event {
        public final float t; public final Ev type; public final int a, b, c;
        Event(float t, Ev type, int a, int b, int c) { this.t = t; this.type = type; this.a = a; this.b = b; this.c = c; }
        @Override public String toString() { return String.format("%.1f %s %d %d %d", t, type, a, b, c); }
    }

    public final Route route;
    public final Marble[] marbles;
    public final long seed;
    /** frames[f][i] = distance along the path of marble i; lanes[f][i] = sideways position. */
    public final List<float[]> frames = new ArrayList<>(), lanes = new ArrayList<>();
    public final List<Event> events = new ArrayList<>();
    /** Finishing order: marble ids, first to tenth. */
    public final int[] order = new int[N];
    public final float[] finishTime = new float[N];
    public float duration;
    /** True when all ten crossed the line by themselves (no place had to be given). */
    public boolean allReached;
    private float pace;
    /** Slower than real marbles, so a bar can follow them (beauty and wonder first). */
    public static final float CALM = 0.8f;
    /** Gravity, slowed so a bar can follow it (marbles still speed up downhill and slow on the flat). */
    public static final float G = 9.81f * 0.3f;
    public static final float VMAX = 2.4f;
    /** The start gate lifts after this long; everyone leaves together. */
    public static final float GATE = 0.8f;

    public Race(Route route, Marble[] marbles, long seed) {
        this.route = route; this.marbles = marbles; this.seed = seed;
        float most = maxSeconds(route);
        float est = route.finishS / (0.6f * CALM);
        pace = est > most ? est / most : 1f;
        run();
        // slow pieces (many lifts) can still make it too long: run it again a little faster, the same race otherwise
        if (duration > most) { pace *= duration / most * 1.03f; frames.clear(); lanes.clear(); events.clear(); run(); }
    }

    /** A longest race allowed: 2.5 min, plus 45 s for each lap after the first. */
    public static float maxSeconds(Route r) { return MAX_SECONDS + 45f * (r.laps - 1); }

    private float targetSpeed(Marble m, float s, Random r, float wob) {
        int i = route.index(s);
        Route.Seg sg = route.seg[Math.min(i + 1, route.seg.length - 1)];
        Marble.Cls c = m.cls;
        float v;
        switch (sg) {
            case LIFT: v = 0.32f; break;
            case BUBBLE: v = c == Marble.Cls.LIGHT ? 0.39f : c == Marble.Cls.HEAVY ? 0.35f : 0.37f; break;
            case FALLS: v = c == Marble.Cls.HEAVY ? 1.08f : c == Marble.Cls.LIGHT ? 1.04f : 1.06f; break;
            case PARACHUTE: v = c == Marble.Cls.HEAVY ? 0.48f : c == Marble.Cls.LIGHT ? 0.36f : 0.42f; break;
            case FLIGHT: v = c == Marble.Cls.LIGHT ? 1.45f : c == Marble.Cls.HEAVY ? 1.2f : 1.3f; break;
            case TRANSIT: v = c == Marble.Cls.WONKY ? 0.86f : 0.8f; break;
            case PIECE: {
                Piece p = route.pieces.get(route.owner[Math.min(i + 1, route.owner.length - 1)]).piece;
                switch (p) {
                    case START: v = 0.5f; break;
                    case MOTOR: v = 0.3f; break;
                    case LAUNCHER: v = c == Marble.Cls.LIGHT ? 1.0f : 0.85f; break;
                    case WATERFALL: v = c == Marble.Cls.HEAVY ? 1.0f : 0.9f; break;
                    case ORBIT: v = c == Marble.Cls.WONKY ? 0.9f : 0.8f; break;
                    case MAGIC: v = c == Marble.Cls.HEAVY ? 0.53f : 0.5f; break;
                    case FINISH: v = 0.7f; break;
                    default: v = 0.6f;
                }
                break;
            }
            default: { // RAIL: gravity helps downhill
                float sl = route.slope(s);
                v = 0.55f - 2.2f * sl;
                if (c == Marble.Cls.HEAVY && sl < -0.05f) v *= 1.03f;
                if (c == Marble.Cls.LIGHT && sl >= -0.05f) v *= 1.12f;
                v = Math.max(0.3f, Math.min(1.5f, v));
            }
        }
        if (c == Marble.Cls.WONKY) v *= wob;
        return v * CALM;
    }

    private void run() {
        Random r = new Random(seed);
        float[] lastClink = new float[N]; java.util.Arrays.fill(lastClink, -9f);
        float[] s = new float[N], v = new float[N], lane = new float[N], laneGoal = new float[N], wob = new float[N], wobT = new float[N], laneT = new float[N];
        boolean[] done = new boolean[N];
        float half = Route.CLASSIC / 2;
        // the line-up (founder, Nov 16): all ten side by side just behind the start line, held by the gate, let out together
        float s0 = Math.max(0.01f, route.startLineS - 0.03f);
        float hw0 = route.halfWidth(s0);
        java.util.List<Integer> grid = new java.util.ArrayList<>(); for (int i = 0; i < N; i++) grid.add(i);
        java.util.Collections.shuffle(grid, r);
        for (int i = 0; i < N; i++) {
            float room0 = Math.max(0, hw0 - 0.027f);
            s[i] = s0;
            lane[i] = laneGoal[i] = -room0 + 2 * room0 * grid.get(i) / (N - 1f);
            wob[i] = 1f; v[i] = 0f;
        }
        Arrays.fill(finishTime, -1);
        int finishedCount = 0;
        float dt = 1f / 60f, t = 0, rec = 0;
        int[] prevOrder = place(s, done);
        int[] placeAt = new int[N]; for (int i = 0; i < N; i++) placeAt[i] = rank(prevOrder, i);
        float[][] hist = new float[N][];
        int lapNow = 1; float lastWonky = -99, lastPack = -99, lastRunaway = -99, lastQuiet = 0, lastEvent = 0; boolean stretch = false;
        int wasLast = prevOrder[N - 1];
        events.add(new Event(0, Ev.START, -1, -1, -1));
        float limit = maxSeconds(route) * 1.6f;
        while (t < limit) {
            for (int i = 0; i < N; i++) {
                if (done[i] && s[i] >= route.raceEnd - 0.01f) { v[i] = 0; continue; }
                if (t < GATE) { v[i] = 0; continue; }   // the gate is still down
                Marble m = marbles[i];
                wobT[i] -= dt;
                if (wobT[i] <= 0) { wob[i] = 0.85f + 0.3f * r.nextFloat(); wobT[i] = 0.4f + 0.4f * r.nextFloat(); }
                int idx = route.index(s[i]);
                Route.Seg sg = route.seg[Math.min(idx + 1, route.seg.length - 1)];
                Route.Placed onPiece = sg == Route.Seg.PIECE ? route.pieces.get(route.owner[Math.min(idx + 1, route.owner.length - 1)]) : null;
                boolean physical = physical(sg, onPiece);
                float goal = physical ? v[i] : targetSpeed(m, s[i], r, wob[i]) * (0.97f + 0.06f * r.nextFloat());
                if (physical) {
                    // mostly physics (founder, Nov 16): a rolling ball speeds up downhill, slows on the flat and uphill
                    float sl = route.slope(s[i]);
                    float mu = 0.02f, drag = m.cls == Marble.Cls.HEAVY ? 0.028f : m.cls == Marble.Cls.LIGHT ? 0.05f : 0.034f;
                    float a = -G * sl * (5f / 7f) - mu * G - drag * v[i] * v[i];
                    if (m.cls == Marble.Cls.WONKY) a *= wob[i];
                    if (sg == Route.Seg.FLIGHT) a = -G * sl;   // in the air: gravity only
                    v[i] = Math.max(0.08f, Math.min(VMAX, v[i] + a * dt));
                    goal = v[i];
                }
                boolean regroup = sg == Route.Seg.FALLS || sg == Route.Seg.LIFT || sg == Route.Seg.BUBBLE || (sg == Route.Seg.PIECE && route.pieces.get(route.owner[Math.min(idx + 1, route.owner.length - 1)]).piece.regroups());
                if (regroup && !done[i] && !physical) {
                    float lead = 0; for (int k = 0; k < N; k++) if (!done[k]) lead = Math.max(lead, s[k]);
                    float gap = lead - s[i];
                    goal *= gap < 0.02f ? 0.9f : 1f + 0.6f * Math.min(1f, gap / 1.0f);
                }
                // don't run through the marble in front: slow to its speed and slide sideways
                for (int k = 0; k < N; k++) {
                    // a marble already over the line never blocks one still racing (on a small track the short run-out
                    // filled up and the last ones never finished: 2026-11-16)
                    if (k == i || (done[k] && !done[i])) continue;
                    float ds = s[k] - s[i];
                    if (ds > 0 && ds < 0.05f && Math.abs(lane[k] - lane[i]) < 0.045f) {
                        // a knock: the one behind gives some speed to the one in front, with a clink (founder: the sound
                        // of marbles clashing)
                        float hit = v[i] - v[k];
                        if (hit > 0.04f && t - lastClink[i] > 0.25f) { events.add(new Event(t, Ev.CLINK, i, k, (int) Math.min(100, hit * 120))); lastClink[i] = t; if (physical) { v[k] = Math.min(VMAX, v[k] + hit * 0.6f); v[i] -= hit * 0.6f; } }
                        goal = Math.min(goal, v[k] * 0.98f);
                        float hw = route.halfWidth(s[i]);
                        laneGoal[i] = lane[k] > lane[i] ? -hw * 0.7f : hw * 0.7f;
                    }
                }
                laneT[i] -= dt;
                float hwNow = route.halfWidth(s[i]);
                float room = Math.max(0, hwNow - m.radius() * route.marbleScale() - 0.004f);
                if (laneT[i] <= 0) { laneGoal[i] = (r.nextFloat() * 2 - 1) * room; laneT[i] = 1f + r.nextFloat() * 1.2f; }
                laneGoal[i] = Math.max(-room, Math.min(room, laneGoal[i]));
                if (physical) v[i] = Math.min(v[i], goal); else v[i] += (goal - v[i]) * Math.min(1f, dt * 3f);
                lane[i] += (laneGoal[i] - lane[i]) * Math.min(1f, dt * 1.5f);
                lane[i] = Math.max(-room, Math.min(room, lane[i]));
                float before = s[i];
                s[i] = Math.min(route.raceEnd, s[i] + v[i] * dt * pace);
                // event triggers along the path
                Route.Seg was = segAt(before), now = segAt(s[i]);
                // launched out of each piece with the speed that covers the next connector's rise and length (founder)
                if (was != now && (now == Route.Seg.RAIL || now == Route.Seg.FLIGHT)) v[i] = Math.max(v[i], launch(s[i], now, m));
                if (was != Route.Seg.TRANSIT && now == Route.Seg.TRANSIT) { events.add(new Event(t, Ev.PORTAL_IN, i, -1, -1)); lastEvent = t; }
                if (was == Route.Seg.TRANSIT && now != Route.Seg.TRANSIT) events.add(new Event(t, Ev.PORTAL_OUT, i, -1, -1));
                if (was != Route.Seg.FLIGHT && now == Route.Seg.FLIGHT && rank(prevOrder, i) < 3) { events.add(new Event(t, Ev.LAUNCH, i, -1, -1)); lastEvent = t; }
                if (was != Route.Seg.FALLS && now == Route.Seg.FALLS && rank(prevOrder, i) == 0) { events.add(new Event(t, Ev.SPLASH, i, -1, -1)); lastEvent = t; }
                if (pieceAt(before) != Piece.MAGIC && pieceAt(s[i]) == Piece.MAGIC && rank(prevOrder, i) == 0) { events.add(new Event(t, Ev.MUGS, i, -1, -1)); lastEvent = t; }
                if (!done[i] && s[i] >= route.finishS) {
                    done[i] = true; finishTime[i] = t; order[finishedCount++] = i;
                    if (finishedCount == 2 && finishTime[order[1]] - finishTime[order[0]] < 0.05f) events.add(new Event(t, Ev.PHOTO_FINISH, order[0], order[1], -1));
                    if (finishedCount == 1) events.add(new Event(t, Ev.FINISH, i, -1, -1));
                }
            }
            t += dt; rec += dt;
            int[] ord = place(s, done);
            if (ord[0] != prevOrder[0] && t > 2f && finishedCount == 0) { events.add(new Event(t, Ev.LEAD_CHANGE, ord[0], prevOrder[0], -1)); lastEvent = t; }
            // climbers: three or more places gained since a few seconds ago
            for (int i = 0; i < N; i++) {
                int now = rank(ord, i);
                if (placeAt[i] - now >= 3 && t > 3f) { events.add(new Event(t, Ev.CLIMB, i, placeAt[i] + 1, now + 1)); placeAt[i] = now; lastEvent = t; }
                if (t - lastWonky > 6f && marbles[i].cls == Marble.Cls.WONKY && rank(prevOrder, i) - now >= 1 && segAt(s[i]) == Route.Seg.PIECE && pieceAt(s[i]) == Piece.ORBIT) { events.add(new Event(t, Ev.WONKY_LINE, i, -1, -1)); lastEvent = t; lastWonky = t; }
            }
            if (((int) (t * 60)) % 300 == 0) for (int i = 0; i < N; i++) placeAt[i] = rank(ord, i);
            if (rank(ord, wasLast) <= 6 && t > 4f && finishedCount == 0) { events.add(new Event(t, Ev.LAST_COMEBACK, wasLast, -1, -1)); wasLast = ord[N - 1]; lastEvent = t; }
            else if (((int) (t * 60)) % 300 == 0 && rank(ord, wasLast) >= 8) wasLast = ord[N - 1];
            if (t - lastPack > 12f && finishedCount == 0) {
                int best = 0;
                for (int i = 0; i < N; i++) { int c = 0; for (int k = 0; k < N; k++) if (Math.abs(s[k] - s[i]) < 0.3f) c++; best = Math.max(best, c); }
                if (best >= 5 && t > 5f) { events.add(new Event(t, Ev.TIGHT_PACK, best, -1, -1)); lastPack = t; lastEvent = t; }
            }
            if (t - lastRunaway > 20f && finishedCount == 0 && s[ord[0]] - s[ord[1]] > 1.0f) { events.add(new Event(t, Ev.RUNAWAY, ord[0], -1, -1)); lastRunaway = t; lastEvent = t; }
            // a new lap for the leader (loops only)
            if (route.loop && route.lapOf(s[ord[0]]) > lapNow && finishedCount == 0) { lapNow = route.lapOf(s[ord[0]]); events.add(new Event(t, Ev.LAP, ord[0], lapNow, route.laps)); lastEvent = t; }
            if (!stretch && s[ord[0]] > route.finishS - 0.15f * Math.min(route.length, route.finishS)) { stretch = true; events.add(new Event(t, Ev.LAST_STRETCH, ord[0], -1, -1)); }
            if (t - lastEvent > 7f && t - lastQuiet > 9f && finishedCount == 0) { events.add(new Event(t, Ev.QUIET, -1, -1, -1)); lastQuiet = t; }
            prevOrder = ord;
            if (rec >= 1f / HZ - 1e-4f) { rec = 0; frames.add(s.clone()); lanes.add(lane.clone()); }
            if (finishedCount == N) { boolean still = false; for (int i = 0; i < N; i++) if (s[i] < route.raceEnd - 0.01f) still = true; if (!still || t > finishTime[order[N - 1]] + 2f) break; }
        }
        // anyone who never reached the line still gets a place (always ten, places 1 to 10)
        allReached = finishedCount == N;
        if (finishedCount < N) {
            int[] ord = place(s, done);
            for (int i : ord) if (!done[i]) { order[finishedCount++] = i; finishTime[i] = t; done[i] = true; }
        }
        duration = frames.size() / HZ;
    }

    /** Pieces and connectors that follow physics; lifts, portals, parachutes, launch noses and magic keep their own rules. */
    private static boolean physical(Route.Seg sg, Route.Placed p) {
        switch (sg) {
            case RAIL: case FALLS: case FLIGHT: return true;
            case PIECE: return p != null && (p.piece == Piece.START || p.piece == Piece.ORBIT || p.piece == Piece.FINISH || p.piece == Piece.WATERFALL || (p.piece == Piece.MOTOR && p.reversed));
            default: return false;
        }
    }

    /** The speed a marble leaves with into this connector: enough for its rise and its length, a little spare. */
    private float launch(float s, Route.Seg kind, Marble m) {
        int i0 = route.index(s) + 1, i1 = i0;
        while (i1 + 1 < route.seg.length && route.seg[i1 + 1] == kind) i1++;
        float len = route.ps[i1] - route.ps[Math.min(i0, i1)];
        float rise = 0; for (int k = i0; k <= i1; k++) rise = Math.max(rise, route.py[k] - route.py[Math.max(0, i0 - 1)]);
        float mu = 0.02f;
        float need = (float) Math.sqrt(Math.max(0.04f, 2f * G * rise + 2f * mu * G * len * (7f / 5f) + (kind == Route.Seg.FLIGHT ? 0.4f : 0.1f)));
        return Math.min(VMAX, need * (m.cls == Marble.Cls.LIGHT ? 1.06f : 1.05f));
    }

    private Route.Seg segAt(float s) { int i = route.index(s); return route.seg[Math.min(i + 1, route.seg.length - 1)]; }
    private Piece pieceAt(float s) { int i = Math.min(route.index(s) + 1, route.seg.length - 1); return route.seg[i] == Route.Seg.PIECE ? route.pieces.get(route.owner[i]).piece : null; }

    /** Places right now: finished marbles first (they finished in order), then by distance. */
    private int[] place(float[] s, boolean[] done) {
        Integer[] ids = new Integer[N];
        for (int i = 0; i < N; i++) ids[i] = i;
        Arrays.sort(ids, (a, b) -> {
            if (done[a] && done[b]) return Float.compare(finishTime[a], finishTime[b]);
            if (done[a]) return -1;
            if (done[b]) return 1;
            return Float.compare(s[b], s[a]);
        });
        int[] o = new int[N];
        for (int i = 0; i < N; i++) o[i] = ids[i];
        return o;
    }
    private static int rank(int[] ord, int id) { for (int i = 0; i < ord.length; i++) if (ord[i] == id) return i; return -1; }

    /** Places (marble ids, first to tenth) at time t of the race. */
    public int[] placesAt(float t) {
        float[] s = frame(t);
        boolean[] done = new boolean[N];
        for (int i = 0; i < N; i++) done[i] = finishTime[i] >= 0 && finishTime[i] <= t;
        return place(s, done);
    }

    /** Distances along the path at time t (interpolated between recorded frames). */
    public float[] frame(float t) { return interp(frames, t); }
    public float[] laneAt(float t) { return interp(lanes, t); }
    private float[] interp(List<float[]> list, float t) {
        if (list.isEmpty()) return new float[N];
        float f = t * HZ;
        int a = Math.max(0, Math.min(list.size() - 1, (int) f));
        int b = Math.min(list.size() - 1, a + 1);
        float k = Math.max(0, Math.min(1, f - a));
        float[] fa = list.get(a), fb = list.get(b), o = new float[N];
        for (int i = 0; i < N; i++) o[i] = fa[i] + (fb[i] - fa[i]) * k;
        return o;
    }
}
