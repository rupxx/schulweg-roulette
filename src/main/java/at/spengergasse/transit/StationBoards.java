package at.spengergasse.transit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Groups departures like a station display: per stop, one row per line + direction with the next few countdowns. */
public final class StationBoards {

    static final int NEXT_PER_LINE = 3;
    static final int MAX_COUNTDOWN = 60;

    public record Row(String line, String towards, List<Integer> countdowns, int delayMinutes) {
    }

    public record Board(String stop, List<Row> rows) {
    }

    private record LineKey(String line, String towards) {
    }

    private static final Pattern LINE_PARTS = Pattern.compile("^([A-Z]*)(\\d*)(.*)$");

    private StationBoards() {
    }

    /**
     * Stops are grouped by name (one name often covers several platforms/RBLs) and ordered by the first
     * position any of their stop IDs has in {@code stopIdOrder}.
     */
    public static List<Board> build(List<Departure> departures, List<Integer> stopIdOrder) {
        Map<String, Map<LineKey, List<Departure>>> byStop = new LinkedHashMap<>();
        Map<String, Integer> position = new HashMap<>();

        departures.stream()
                .filter(d -> d.countdown() >= 0 && d.countdown() <= MAX_COUNTDOWN)
                .sorted(Comparator.comparingInt(Departure::countdown))
                .forEach(d -> {
                    int i = stopIdOrder.indexOf(d.stopId());
                    position.merge(d.stop(), i < 0 ? Integer.MAX_VALUE : i, Math::min);
                    byStop.computeIfAbsent(d.stop(), k -> new LinkedHashMap<>())
                            .computeIfAbsent(new LineKey(d.line(), d.towards()), k -> new ArrayList<>())
                            .add(d);
                });

        List<Board> boards = new ArrayList<>();
        byStop.forEach((stop, groups) -> {
            List<Row> rows = groups.values().stream()
                    .map(deps -> new Row(deps.getFirst().line(), deps.getFirst().towards(),
                            deps.stream().limit(NEXT_PER_LINE).map(Departure::countdown).toList(),
                            deps.getFirst().delayMinutes()))
                    .sorted(Comparator.comparing(Row::line, StationBoards::compareLines).thenComparing(Row::towards))
                    .toList();
            boards.add(new Board(stop, rows));
        });
        boards.sort(Comparator.comparingInt(b -> position.get(b.stop())));
        return boards;
    }

    /** U-Bahn, then S-Bahn, then other lettered lines (CJX, REX, WLB), then numbers: 1 < 6 < 12A < 14A < 62. */
    static int compareLines(String a, String b) {
        Matcher ma = LINE_PARTS.matcher(a);
        Matcher mb = LINE_PARTS.matcher(b);
        if (!ma.matches() || !mb.matches()) {
            return a.compareTo(b);
        }
        String pa = ma.group(1);
        String pb = mb.group(1);
        if (!pa.equals(pb)) {
            int byRank = Integer.compare(prefixRank(pa), prefixRank(pb));
            return byRank != 0 ? byRank : pa.compareTo(pb);
        }
        int na = ma.group(2).isEmpty() ? 0 : Integer.parseInt(ma.group(2));
        int nb = mb.group(2).isEmpty() ? 0 : Integer.parseInt(mb.group(2));
        return na != nb ? Integer.compare(na, nb) : ma.group(3).compareTo(mb.group(3));
    }

    private static int prefixRank(String prefix) {
        return switch (prefix) {
            case "U" -> 0;
            case "S" -> 1;
            case "" -> 3;
            default -> 2;
        };
    }
}
