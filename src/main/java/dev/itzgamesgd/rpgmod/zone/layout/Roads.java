package dev.itzgamesgd.rpgmod.zone.layout;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.PriorityQueue;

/**
 * All trails of a layout as one net, to lead somebody along them instead of straight through the woods (decision 0104). Where two
 * of them come near each other one can change from one to the other. Plain Java.
 */
public final class Roads {
    /** A step off the road counts as so many on it. */
    private static final double OFF_ROAD = 2.5;
    /** Two roads this near each other meet. */
    private static final double MEET = 16;
    /** This near, nobody needs a road any more. */
    private static final double THERE = 48;
    /** So far ahead of whoever walks on it the road is shown, and this near to it they do. */
    private static final double AHEAD = 24;
    private static final double ON_IT = 12;
    /** Places that move are as good as the same for this many blocks. */
    private static final int ALIKE = 8;
    private static final int REMEMBERED = 32;

    /** @param rest how far it still is from there, along the roads */
    public record Next(RegionLayout.Point at, int rest) {
    }

    private record Link(int to, double length) {
    }

    /** From every spot of the net: what the way there costs, how long it is, and the next spot on it, or -1 if it leaves the net. */
    private record Field(double[] cost, double[] length, int[] next) {
    }

    private record Goal(long x, long z) {
    }

    private final List<RegionLayout.Point> spots = new ArrayList<>();
    private final List<List<Link>> links = new ArrayList<>();
    private final Map<Goal, Field> fields = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Goal, Field> eldest) {
            return size() > REMEMBERED;
        }
    };

    public Roads(List<Trail> trails) {
        for (Trail trail : trails) {
            int first = spots.size();
            for (RegionLayout.Point at : trail.way()) {
                spots.add(at);
                links.add(new ArrayList<>());
                int here = spots.size() - 1;
                if (here > first) link(here - 1, here);
                // Those of the trails before it.
                for (int other = 0; other < first; other++) if (apart(at, spots.get(other)) < MEET) link(here, other);
            }
        }
    }

    private void link(int a, int b) {
        double length = apart(spots.get(a), spots.get(b));
        links.get(a).add(new Link(b, length));
        links.get(b).add(new Link(a, length));
    }

    private static double apart(RegionLayout.Point a, RegionLayout.Point b) {
        return Math.hypot(a.x() - b.x(), a.z() - b.z());
    }

    /** Where to go next, or empty if the straight way is as good. */
    public synchronized Optional<Next> next(RegionLayout.Point from, RegionLayout.Point to) {
        if (spots.isEmpty() || apart(from, to) < THERE) return Optional.empty();
        Field field = fields.computeIfAbsent(new Goal(Math.floorDiv(Math.round(to.x()), ALIKE), Math.floorDiv(Math.round(to.z()), ALIKE)), goal -> field(to));
        int best = -1;
        double least = OFF_ROAD * apart(from, to);
        for (int i = 0; i < spots.size(); i++) {
            double cost = OFF_ROAD * apart(from, spots.get(i)) + field.cost[i];
            if (cost >= least) continue;
            least = cost;
            best = i;
        }
        if (best < 0) return Optional.empty();
        if (apart(from, spots.get(best)) < ON_IT) {
            double gone = 0;
            while (gone < AHEAD && field.next[best] >= 0) {
                gone += apart(spots.get(best), spots.get(field.next[best]));
                best = field.next[best];
            }
            // Here it leaves the road.
            if (gone < AHEAD) return Optional.empty();
        }
        return Optional.of(new Next(spots.get(best), (int) Math.round(field.length[best])));
    }

    private Field field(RegionLayout.Point to) {
        double[] cost = new double[spots.size()];
        double[] length = new double[spots.size()];
        int[] next = new int[spots.size()];
        Arrays.fill(next, -1);
        PriorityQueue<double[]> open = new PriorityQueue<>(Comparator.comparingDouble(one -> one[1]));
        for (int i = 0; i < cost.length; i++) {
            length[i] = apart(spots.get(i), to);
            cost[i] = OFF_ROAD * length[i];
            open.add(new double[] {i, cost[i]});
        }
        while (!open.isEmpty()) {
            double[] one = open.poll();
            int here = (int) one[0];
            if (one[1] > cost[here]) continue;
            for (Link link : links.get(here)) {
                double through = cost[here] + link.length;
                if (through >= cost[link.to]) continue;
                cost[link.to] = through;
                length[link.to] = length[here] + link.length;
                next[link.to] = here;
                open.add(new double[] {link.to, through});
            }
        }
        return new Field(cost, length, next);
    }
}
