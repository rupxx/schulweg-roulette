package at.spengergasse.transit;

import java.time.DayOfWeek;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** When my lines are late: delayed trips grouped by weekday and hour of the planned departure, in Vienna time. */
public final class DelayHeatmap {

    // the collector runs Mon-Fri 06:00-18:57
    static final int FIRST_HOUR = 6;
    static final int LAST_HOUR = 18;

    /** {@code weekday}: 1 = Monday to 5 = Friday. {@code hour}: departures from hour:00 to hour:59. */
    public record Cell(int weekday, int hour, double avgDelay, int delayedTrips) {
    }

    private DelayHeatmap() {
    }

    /** One cell per weekday and hour that has delayed trips, in weekday and hour order. */
    public static List<Cell> build(List<DelayPoint> delays, ZoneId zone) {
        Map<Integer, int[]> sums = new TreeMap<>(); // weekday * 100 + hour -> {sum of delays, trips}
        for (DelayPoint d : delays) {
            ZonedDateTime planned = d.plannedTime().atZone(zone);
            int weekday = planned.getDayOfWeek().getValue();
            int hour = planned.getHour();
            if (weekday > DayOfWeek.FRIDAY.getValue() || hour < FIRST_HOUR || hour > LAST_HOUR) {
                continue;
            }
            int[] sum = sums.computeIfAbsent(weekday * 100 + hour, k -> new int[2]);
            sum[0] += d.delayMinutes();
            sum[1]++;
        }
        return sums.entrySet().stream()
                .map(e -> new Cell(e.getKey() / 100, e.getKey() % 100,
                        Math.round(10.0 * e.getValue()[0] / e.getValue()[1]) / 10.0, e.getValue()[1]))
                .toList();
    }
}
