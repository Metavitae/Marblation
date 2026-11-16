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
            for (float[] l : race.lanes) for (float v : l) worstLane = Math.max(worstLane, Math.abs(v));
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
        check("marbles stay inside the designed width", worstLane <= Route.WIDTH / 2, String.format("widest %.3f of %.3f m", worstLane, Route.WIDTH / 2));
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

        // 3. classes: at least 2 of each, every night
        boolean split = true;
        for (long sd = 0; sd < 300; sd++) { int[] n = new int[3]; for (Marble m : Marble.field(sd)) n[m.cls.ordinal()]++; split &= n[0] >= 2 && n[1] >= 2 && n[2] >= 2; }
        check("at least 2 of each class in every race", split, "300 nights");

        // 4. connectors come from the room
        check("going up is an escalator", Route.kindFor(Piece.MAGIC, new float[]{0, 0, 0}, new float[]{1, 0.5f, 0}) == Route.Seg.LIFT, "");
        check("a big drop is a parachute fall", Route.kindFor(Piece.MAGIC, new float[]{0, 2, 0}, new float[]{0.5f, 0.3f, 0}) == Route.Seg.PARACHUTE, "");
        check("a steep drop is a waterfall", Route.kindFor(Piece.MAGIC, new float[]{0, 1, 0}, new float[]{0.4f, 0.4f, 0}) == Route.Seg.FALLS, "");
        check("across is a rail", Route.kindFor(Piece.MAGIC, new float[]{0, 1, 0}, new float[]{2, 0.95f, 0}) == Route.Seg.RAIL, "");
        check("after the Sneeze the marbles fly", Route.kindFor(Piece.LAUNCHER, new float[]{0, 1, 0}, new float[]{2, 1, 0}) == Route.Seg.FLIGHT, "");
        boolean transit = false;
        for (Route.Connector c : rt.connectors) if (c.kind == Route.Seg.TRANSIT) transit = true;
        check("a portal pair hides the marble between the hatches", transit, "");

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
