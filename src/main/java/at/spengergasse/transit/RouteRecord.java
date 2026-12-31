package at.spengergasse.transit;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;

/** Which of my routes really was the fastest, counted over the route samples of a period. */
public final class RouteRecord {

    public static final List<String> SCHOOL_ROUTES = List.of("U6 Michelbeuern", "40/41 Martinstraße");
    public static final List<String> HOME_ROUTES = List.of("U6 Michelbeuern", "U6 → 40/41/42", "U4 Spittelau", "1 → 40/41/42");

    /**
     * {@code fastest}: samples where this route alone was the fastest. {@code avgMinutes} and {@code worstMinutes}
     * over every sample where it had a connection.
     */
    public record Score(String route, int fastest, Double avgMinutes, Integer worstMinutes) {
    }

    /** {@code comparisons}: samples where at least two routes had a connection, {@code ties} of those had no single winner. */
    public record Record(String direction, int comparisons, int ties, List<Score> routes) {
    }

    private RouteRecord() {
    }

    public static Record build(String direction, List<String> routes, List<RouteSample> samples) {
        int n = routes.size();
        int[] fastest = new int[n];
        int[] count = new int[n];
        long[] sum = new long[n];
        int[] worst = new int[n];
        int comparisons = 0;
        int ties = 0;
        for (RouteSample s : samples) {
            if (!s.getDirection().equals(direction)) {
                continue;
            }
            Integer[] minutes = Arrays.copyOf(new Integer[]{s.getRouteA(), s.getRouteB(), s.getRouteC(), s.getRouteD()}, n);
            for (int i = 0; i < n; i++) {
                if (minutes[i] != null) {
                    count[i]++;
                    sum[i] += minutes[i];
                    worst[i] = Math.max(worst[i], minutes[i]);
                }
            }
            List<Integer> present = Arrays.stream(minutes).filter(Objects::nonNull).toList();
            if (present.size() < 2) {
                continue;
            }
            comparisons++;
            int best = present.stream().min(Integer::compare).orElseThrow();
            List<Integer> winners = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                if (minutes[i] != null && minutes[i] == best) {
                    winners.add(i);
                }
            }
            if (winners.size() == 1) {
                fastest[winners.getFirst()]++;
            } else {
                ties++;
            }
        }
        List<Score> scores = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            scores.add(new Score(routes.get(i), fastest[i],
                    count[i] == 0 ? null : Math.round(10.0 * sum[i] / count[i]) / 10.0,
                    count[i] == 0 ? null : worst[i]));
        }
        return new Record(direction, comparisons, ties, scores);
    }
}
