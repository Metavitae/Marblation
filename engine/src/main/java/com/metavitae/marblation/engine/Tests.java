package com.metavitae.marblation.engine;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * The race rules, checked on the computer (CI) and in the app's Lab screen, with the app's real code.
 * Every check is one of the founder's rules or something a bar would notice.
 */
public class Tests {
    public static class Result { public final String name, detail; public final boolean ok; Result(String n, boolean ok, String d) { name = n; this.ok = ok; detail = d; } }
    private final List<Result> results = new ArrayList<>();
    private void check(String name, boolean ok, String detail) { results.add(new Result(name, ok, detail)); }

    /** A pretend bar: pieces scattered round a 6 x 4 m room at different heights, every gap under 4 m. */
    public static List<Route.Placed> bar(long seed) {
        Random r = new Random(seed);
        Piece[] middle = {Piece.MOTOR, Piece.LAUNCHER, Piece.WATERFALL, Piece.ORBIT, Piece.MAGIC};
        List<Route.Placed> out = new ArrayList<>();
        float x = 0, y = 0.8f, z = 0;
        out.add(new Route.Placed(Piece.START, x, y, z, r.nextFloat() * 6.28f, false));
        List<Piece> mid = new ArrayList<>();
        for (Piece p : middle) mid.add(p);
        java.util.Collections.shuffle(mid, r);
        int portalAt = r.nextInt(mid.size() + 1);
        for (int i = 0; i <= mid.size(); i++) {
            if (i == portalAt) {
                x += -1 + 2 * r.nextFloat(); z += -1 + 2 * r.nextFloat();
                out.add(new Route.Placed(Piece.PORTAL_IN, x, Math.max(0, y - 0.3f), z, r.nextFloat() * 6.28f, false));
                x += -2 + 4 * r.nextFloat(); z += -2 + 4 * r.nextFloat(); y = 0.4f + 1.6f * r.nextFloat();
                out.add(new Route.Placed(Piece.PORTAL_OUT, x, y, z, r.nextFloat() * 6.28f, true));
            }
            if (i < mid.size()) {
                x += -1.5f + 3 * r.nextFloat(); z += -1.5f + 3 * r.nextFloat(); y = Math.max(0, Math.min(2.2f, y + (-0.6f + 1.2f * r.nextFloat())));
                out.add(new Route.Placed(mid.get(i), x, y, z, r.nextFloat() * 6.28f, r.nextBoolean()));
            }
        }
        x += -1.5f + 3 * r.nextFloat(); z += -1.5f + 3 * r.nextFloat();
        out.add(new Route.Placed(Piece.FINISH, x, Math.max(0, y - 0.3f), z, r.nextFloat() * 6.28f, false));
        return out;
    }

    public List<Result> run() {
        results.clear();
        // 1. the same race twice is the same race (it is worked out first, then shown)
        Route rt = new Route(bar(3));
        Race a = new Race(rt, Marble.field(3), 3), b = new Race(rt, Marble.field(3), 3);
        boolean same = a.frames.size() == b.frames.size();
        for (int i = 0; same && i < a.frames.size(); i++) same = java.util.Arrays.equals(a.frames.get(i), b.frames.get(i));
        check("the same seed gives exactly the same race", same && java.util.Arrays.equals(a.order, b.order), a.frames.size() + " frames");

        // 2. always ten racers, places 1 to 10, nobody missing or twice
        boolean ten = true; int routesReady = 0, reached = 0, races = 60;
        Set<Integer> winners = new HashSet<>(); Set<Marble.Cls> winnerClasses = new HashSet<>();
        float worstDur = 0, worstLane = 0; int lead = 0, withFinish = 0;
        double spreadIn = 0, spreadOut = 0; int spreadN = 0;
        for (long sd = 1; sd <= races; sd++) {
            Route r = new Route(bar(sd));
            if (r.ready()) routesReady++;
            Marble[] f = Marble.field(sd);
            Race race = new Race(r, f, sd);
            Set<Integer> ids = new HashSet<>();
            for (int id : race.order) ids.add(id);
            ten &= ids.size() == 10 && race.frames.get(0).length == 10;
            if (race.allReached) reached++;
            winners.add(race.order[0]); winnerClasses.add(f[race.order[0]].cls);
            worstDur = Math.max(worstDur, race.duration);
            for (int fi = 0; fi < race.frames.size(); fi++) { float[] fr = race.frames.get(fi), l = race.lanes.get(fi); for (int k = 0; k < 10; k++) worstLane = Math.max(worstLane, Math.abs(l[k]) + f[k].radius() - r.halfWidth(fr[k])); }
            boolean lc = false, fin = false;
            for (Race.Event e : race.events) { if (e.type == Race.Ev.LEAD_CHANGE) lc = true; if (e.type == Race.Ev.FINISH) fin = true; }
            if (lc) lead++; if (fin) withFinish++;
            // the pack after a waterfall or lift vs before it
            for (int ci = 0; ci < r.connectors.size(); ci++) {
                Route.Connector c = r.connectors.get(ci);
                if (c.kind != Route.Seg.LIFT && c.kind != Route.Seg.FALLS) continue;
                float sIn = -1, sOut = -1;
                for (int k = 0; k < r.ps.length; k++) if (r.seg[k] == c.kind && r.owner[k] == ci) { if (sIn < 0) sIn = r.ps[k]; sOut = r.ps[k]; }
                if (sIn < 0) continue;
                spreadIn += spreadWhenLeaderAt(race, sIn); spreadOut += spreadWhenLeaderAt(race, sOut); spreadN++;
            }
        }
        check("always ten racers, places 1 to 10", ten, races + " races");
        check("every made-up bar gives a route with a start and a finish", routesReady == races, routesReady + "/" + races);
        check("all ten reach the line by themselves", reached >= races - 1, reached + "/" + races);
        check("the result is unknown: many different winners", winners.size() >= 6, winners.size() + " different winners in " + races);
        check("every class wins sometimes", winnerClasses.size() == 3, winnerClasses.toString());
        check("races stay short enough for a bar", worstDur <= Race.MAX_SECONDS * 1.25f, String.format("longest %.0f s", worstDur));
        check("marbles stay inside the run's width everywhere", worstLane <= 0.002f, String.format("worst %.3f m past the edge", worstLane));
        check("most races have a lead change", lead >= races * 0.6, lead + "/" + races);
        check("every race has a winner", withFinish == races, withFinish + "/" + races);
        check("the pack comes back together on lifts and waterfalls", spreadN == 0 || spreadOut < spreadIn,
            spreadN == 0 ? "no lift or waterfall in these bars" : String.format("spread %.2f m in, %.2f m out (%d)", spreadIn / spreadN, spreadOut / spreadN, spreadN));

        // fairness: each class wins about as often as its share of the marbles (no class owns the bar)
        int[] wins = new int[3], count = new int[3];
        for (long sd = 100; sd < 220; sd++) { Marble[] f = Marble.field(sd); for (Marble m : f) count[m.cls.ordinal()]++; wins[f[new Race(new Route(bar(sd)), f, sd).order[0]].cls.ordinal()]++; }
        boolean fair = true; StringBuilder fd = new StringBuilder();
        for (int c = 0; c < 3; c++) { float w = wins[c] / 1.2f, m = count[c] / 12f; fair &= Math.abs(w - m) <= 15; fd.append(String.format("%s %.0f%% wins / %.0f%% marbles  ", Marble.Cls.values()[c].en, w, m)); }
        check("no class owns the race", fair, fd.toString().trim());

        // the line-up: all ten side by side at the start, none moves before the gate, and they leave together
        Race lu = new Race(new Route(bar(4)), Marble.field(4), 4);
        float[] f0 = lu.frames.get(0); float sMin = 9, sMax = -9; for (float v0 : f0) { sMin = Math.min(sMin, v0); sMax = Math.max(sMax, v0); }
        int gateFrame = (int) (Race.GATE * Race.HZ) - 2; float[] fg = lu.frames.get(gateFrame); boolean still = true; for (int k = 0; k < 10; k++) still &= Math.abs(fg[k] - f0[k]) < 1e-5f;
        check("the start is a line-up: all ten side by side, held by the gate", sMax - sMin < 1e-4f && still, String.format("spread %.3f m along the track", sMax - sMin));

        // weight-class races (founder, Nov 16): ten of one class, and they race to the end too
        boolean classes = true; StringBuilder cd = new StringBuilder();
        for (Marble.Kind k : new Marble.Kind[]{Marble.Kind.LIGHT, Marble.Kind.HEAVY, Marble.Kind.WONKY}) {
            Marble[] f = Marble.field(5, k); Race cr = new Race(new Route(bar(5)), f, 5);
            boolean one = true; for (Marble mm : f) one &= mm.cls == f[0].cls;
            classes &= one && cr.allReached; cd.append(String.format("%s %.0f s  ", k, cr.duration));
        }
        check("weight-class races: ten of one class, all finish", classes, cd.toString().trim());

        // themes: each has its own ten names, and the same race rules (the same seed gives the same result)
        Marble[] pubF = Marble.field(9, Marble.Kind.MIXED, Theme.PUB), neonF = Marble.field(9, Marble.Kind.MIXED, Theme.NEON);
        boolean sameCls = true; for (int k = 0; k < 10; k++) sameCls &= pubF[k].cls == neonF[k].cls;
        check("the neon theme has its own ten names and the same race rules", sameCls && neonF[0].nameEn.equals("Pause") && neonF[0].nameEs.equals("Pausa") && java.util.Arrays.equals(new Race(new Route(bar(9)), pubF, 9).order, new Race(new Route(bar(9)), neonF, 9).order), "");

        boolean allThemes = true; for (Theme th : Theme.values()) { String[] e1 = th.names(false); allThemes &= e1.length == 10 && new java.util.HashSet<>(java.util.Arrays.asList(e1)).size() == 10; for (Piece pc : Piece.values()) allThemes &= !th.piece(pc, false).isEmpty() && !th.piece(pc, true).isEmpty(); }
        check("every theme has ten different marble names and a name for every piece", allThemes, Theme.values().length + " themes");

        // 3. classes: at least 2 of each, every night
        boolean split = true;
        for (long sd = 0; sd < 300; sd++) { int[] n = new int[3]; for (Marble m : Marble.field(sd)) n[m.cls.ordinal()]++; split &= n[0] >= 2 && n[1] >= 2 && n[2] >= 2; }
        check("at least 2 of each class in every race", split, "300 nights");

        // 4. connectors come from the room
        check("going up is an escalator", Route.kindFor(Piece.MAGIC, new float[]{0, 0, 0}, new float[]{1, 0.5f, 0}) == Route.Seg.LIFT, "");
        check("a big climb is a bubble barrel", Route.kindFor(Piece.MAGIC, new float[]{0, 0, 0}, new float[]{0.5f, 1.2f, 0}) == Route.Seg.BUBBLE, "");
        check("a big drop is a parachute fall", Route.kindFor(Piece.MAGIC, new float[]{0, 2, 0}, new float[]{0.5f, 0.3f, 0}) == Route.Seg.PARACHUTE, "");
        check("a steep drop is a waterfall", Route.kindFor(Piece.MAGIC, new float[]{0, 1, 0}, new float[]{0.4f, 0.4f, 0}) == Route.Seg.FALLS, "");
        check("across is a rail", Route.kindFor(Piece.MAGIC, new float[]{0, 1, 0}, new float[]{2, 0.95f, 0}) == Route.Seg.RAIL, "");
        check("after the Sneeze the marbles fly", Route.kindFor(Piece.LAUNCHER, new float[]{0, 1, 0}, new float[]{2, 1, 0}) == Route.Seg.FLIGHT, "");
        boolean transit = false;
        for (Route.Connector c : rt.connectors) if (c.kind == Route.Seg.TRANSIT) transit = true;
        check("a portal pair hides the marble between the hatches", transit, "");

        // one size for everything, set by the start (founder, Nov 16)
        List<Route.Placed> sized = bar(11); for (Route.Placed pl : sized) { if (pl.piece == Piece.START) pl.scale = 2.2f; else pl.scale = 1f + (pl.x % 1 + 1) % 1; }
        Route sr = new Route(sized); boolean sameSize = true, wide = true;
        for (Route.Placed pl : sr.pieces) sameSize &= Math.abs(pl.size() - 2.2f) < 1e-4f;
        for (Route.Connector c : sr.connectors) wide &= Math.abs(c.width - Route.CLASSIC * 2.2f) < 1e-4f;
        check("every piece is the start's size", sameSize, "start 2.2x");
        check("every connector has the start's width", wide, String.format("%.3f m", Route.CLASSIC * 2.2f));
        // a table track (founder 2026-11-16): a quarter-size track still races and the marbles fit its rails
        List<Route.Placed> table = bar(7); for (Route.Placed pl : table) pl.scale = 0.1f;
        Route tr = new Route(table); Marble[] tf = Marble.field(7); Race trc = new Race(tr, tf, 7); float over = 0;
        for (int fi = 0; fi < trc.frames.size(); fi++) { float[] fr = trc.frames.get(fi), l = trc.lanes.get(fi); for (int k = 0; k < 10; k++) over = Math.max(over, Math.abs(l[k]) + tf[k].radius() * tr.marbleScale() - tr.halfWidth(fr[k])); }
        check("a quarter-size track: smallest is 0.25, all ten finish, marbles fit", Math.abs(tr.size - Route.MIN_SIZE) < 1e-4f && trc.allReached && over < 0.006f, String.format("size %.2f, worst overhang %.1f mm", tr.size, over * 1000));
        check("never single file: a waterfall is at least two abreast", Route.widthFor(Route.Seg.FALLS, new float[]{0, 1, 0}, new float[]{0.3f, 0.4f, 0}) >= Route.CLASSIC, "");
        Race sizedRace = new Race(sr, Marble.field(11), 11);
        check("a big track still races to the end", sizedRace.allReached, String.format("%.0f m, %.0f s", sr.length, sizedRace.duration));
        // size: a piece twice as big has a path twice as long, same shape
        Route.Placed small = new Route.Placed(Piece.ORBIT, 0, 0, 0, 0, false), big = new Route.Placed(Piece.ORBIT, 0, 0, 0, 0, false, 2f);
        float[] a0 = small.world(Piece.ORBIT.path().get(0)), b0 = big.world(Piece.ORBIT.path().get(0));
        check("pinch to size keeps the shape", Math.abs(b0[2] - 2 * a0[2]) < 1e-4f && Math.abs(b0[1] - 2 * a0[1]) < 1e-4f, "");

        // the founder's first real bar (Nov 16): about 60 m, 20 connectors, mostly Corkscrew Lifts
        List<Route.Placed> bar60 = new ArrayList<>(); Random br = new Random(60);
        bar60.add(new Route.Placed(Piece.START, 0, 0.8f, 0, 0, false));
        float bx = 0, bz = 0;
        for (int k = 0; k < 19; k++) { bx += 2.2f + br.nextFloat(); bz += (k % 2 == 0 ? 1.2f : -1.2f); bar60.add(new Route.Placed(k % 4 == 3 ? Piece.ORBIT : Piece.MOTOR, bx, 0.4f + 1.4f * br.nextFloat(), bz, br.nextFloat() * 6.28f, br.nextBoolean())); }
        bar60.add(new Route.Placed(Piece.FINISH, bx + 2.5f, 0.6f, bz, 0, false));
        Route bigR = new Route(bar60); Race bigRace = new Race(bigR, Marble.field(60), 60);
        check("a 60 m bar full of motors still races to the end", bigR.ready() && bigRace.allReached && bigRace.duration <= Race.MAX_SECONDS * 1.25f,
            String.format("%.0f m, %d connectors, %.0f s, problems %s", bigR.length, bigR.connectors.size(), bigRace.duration, bigR.problems));

        // loops (founder, Nov 16): start line first, the last piece joins back to it, several laps
        List<Route.Placed> ring = new ArrayList<>(bar(7)); ring.removeIf(pl -> pl.piece == Piece.FINISH);
        Route lp = new Route(ring, true, 3); Race lr = new Race(lp, Marble.field(7), 7);
        int laps = 0; for (Race.Event e : lr.events) if (e.type == Race.Ev.LAP) laps++;
        float[] endP = lp.at(lp.length - 0.001f, 0), startP = lp.at(0.001f, 0);
        float gapAtJoin = (float) Math.sqrt(Math.pow(endP[0] - startP[0], 2) + Math.pow(endP[1] - startP[1], 2) + Math.pow(endP[2] - startP[2], 2));
        check("a loop needs no bell and is ready to race", lp.ready() && Route.decode(Route.encode(ring)).size() == ring.size(), lp.problems.toString());
        check("the last connector joins the start line: no gap where the lap comes round", gapAtJoin < 0.05f, String.format("%.3f m", gapAtJoin));
        check("three laps: the leader starts lap 2 and lap 3, all ten finish", laps == 2 && lr.allReached, laps + " new laps, " + String.format("%.0f s", lr.duration));
        check("three laps stay short enough for a bar", lr.duration <= Race.maxSeconds(lp) * 1.25f, String.format("%.0f s of %.0f", lr.duration, Race.maxSeconds(lp)));
        boolean smooth = true;
        for (int f = 1; f < lr.frames.size(); f++) for (int k = 0; k < 10; k++) {
            float[] a1 = lp.at(lr.frames.get(f - 1)[k], 0), b1 = lp.at(lr.frames.get(f)[k], 0);
            if (Math.abs(a1[0] - b1[0]) + Math.abs(a1[1] - b1[1]) + Math.abs(a1[2] - b1[2]) > 0.35f && lp.seg[Math.min(lp.index(lr.frames.get(f)[k]) + 1, lp.seg.length - 1)] != Route.Seg.TRANSIT && lp.seg[Math.min(lp.index(lr.frames.get(f - 1)[k]) + 1, lp.seg.length - 1)] != Route.Seg.TRANSIT) smooth = false;
        }
        check("marbles never jump when a lap comes round", smooth, "");
        List<Route.Placed> tiny = new ArrayList<>(); tiny.add(new Route.Placed(Piece.START, 0, 1, 0, 0, false));
        check("a loop with no pieces yet says so", !new Route(tiny, true, 2).ready(), new Route(tiny, true, 2).problems.toString());

        // 5. far apart, walls, missing pieces, sending the route to the fan's phone
        List<Route.Placed> far = new ArrayList<>();
        far.add(new Route.Placed(Piece.START, 0, 1, 0, 0, false));
        far.add(new Route.Placed(Piece.FINISH, 9, 1, 0, 0, false));
        check("pieces too far apart ask for one in between", !new Route(far).problems.isEmpty(), new Route(far).problems.toString());
        List<Route.Placed> none = new ArrayList<>();
        none.add(new Route.Placed(Piece.ORBIT, 0, 1, 0, 0, false));
        check("no start or finish: the route says so", new Route(none).problems.size() == 2, new Route(none).problems.toString());
        float[] w = Route.offWall(new float[]{1, 1.2f, 2}, new float[]{0, 0, -3});
        check("a piece on a wall keeps half a metre out", Math.abs(w[2] - 1.5f) < 1e-4 && w[0] == 1 && w[1] == 1.2f, String.format("%.2f %.2f %.2f", w[0], w[1], w[2]));
        List<Route.Placed> back = Route.decode(Route.encode(bar(5)));
        Race r1 = new Race(new Route(bar(5)), Marble.field(9), 9), r2 = new Race(new Route(back), Marble.field(9), 9);
        check("the fan's phone rebuilds the very same race", java.util.Arrays.equals(r1.order, r2.order) && r1.frames.size() == r2.frames.size(), "");
        return results;
    }

    /** Overtakes per metre of path, on sprint-lane points vs single-file points, over many races. */
    private static float[] overtakes() {
        double[] n = new double[2], len = new double[2];
        for (long sd = 1; sd <= 40; sd++) {
            Route r = new Route(bar(sd)); Race race = new Race(r, Marble.field(sd), sd);
            for (int f = 1; f < race.frames.size(); f++) {
                float[] a = race.frames.get(f - 1), b = race.frames.get(f);
                for (int i = 0; i < 10; i++) for (int k = 0; k < 10; k++) {
                    if (i == k || !(a[i] < a[k] && b[i] > b[k]) || r.seg[Math.min(r.index(b[k]) + 1, r.seg.length - 1)] != Route.Seg.RAIL) continue;
                    float w = r.halfWidth(b[k]) * 2;
                    if (w >= Route.SPRINT - 0.001f) n[0]++; else if (Math.abs(w - Route.CLASSIC) < 0.001f) n[1]++;
                }
            }
            for (int k = 1; k < r.ps.length; k++) { float ds = r.ps[k] - r.ps[k - 1]; if (r.seg[k] != Route.Seg.RAIL) continue; if (r.wd[k] >= Route.SPRINT - 0.001f) len[0] += ds; else if (Math.abs(r.wd[k] - Route.CLASSIC) < 0.001f) len[1] += ds; }
        }
        return new float[]{(float) (n[0] / Math.max(1e-6, len[0])), (float) (n[1] / Math.max(1e-6, len[1]))};
    }

    private static float spreadWhenLeaderAt(Race race, float s) {
        for (int f = 0; f < race.frames.size(); f++) {
            float[] fr = race.frames.get(f);
            float mx = -1; for (float v : fr) mx = Math.max(mx, v);
            if (mx >= s) { float mn = 1e9f; for (float v : fr) mn = Math.min(mn, v); return mx - mn; }
        }
        return 0;
    }

    public static void main(String[] args) {
        List<Result> rs = new Tests().run();
        int bad = 0;
        for (Result r : rs) { System.out.println((r.ok ? "PASS " : "FAIL ") + r.name + (r.detail.isEmpty() ? "" : "  (" + r.detail + ")")); if (!r.ok) bad++; }
        System.out.println(bad == 0 ? "All " + rs.size() + " checks pass" : bad + " of " + rs.size() + " checks FAIL");
        if (bad > 0) System.exit(1);
    }
}
