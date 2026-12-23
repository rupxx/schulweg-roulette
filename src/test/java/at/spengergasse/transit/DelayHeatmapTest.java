package at.spengergasse.transit;

import at.spengergasse.transit.DelayHeatmap.Cell;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DelayHeatmapTest {

    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");

    private static DelayPoint delay(String viennaTime, int minutes) {
        return new DelayPoint("59A", LocalDateTime.parse(viennaTime).atZone(VIENNA).toInstant(), minutes);
    }

    @Test
    void groupsByWeekdayAndHourInViennaTime() {
        List<Cell> cells = DelayHeatmap.build(List.of(
                delay("2026-12-07T07:05", 2),     // Monday 7:xx
                delay("2026-12-07T07:55", 5),
                delay("2026-12-14T07:30", 3),     // the next Monday, same hour
                delay("2026-12-09T06:59", 4),     // Wednesday 6:xx
                delay("2026-12-09T18:40", 1)),    // Wednesday 18:xx, the last hour
                VIENNA);

        assertThat(cells).containsExactly(
                new Cell(1, 7, 3.3, 3),
                new Cell(3, 6, 4.0, 1),
                new Cell(3, 18, 1.0, 1));
    }

    @Test
    void leavesOutWeekendsAndTheNight() {
        assertThat(DelayHeatmap.build(List.of(
                delay("2026-12-12T10:00", 6),     // Saturday
                delay("2026-12-10T05:58", 2),     // before the collector starts
                delay("2026-12-10T19:02", 2)),    // after it stops
                VIENNA)).isEmpty();
    }

    @Test
    void usesViennaTimeNotUtc() {
        // 06:30 UTC is 07:30 in Vienna in winter
        assertThat(DelayHeatmap.build(List.of(new DelayPoint("U6", Instant.parse("2026-12-08T06:30:00Z"), 2)), VIENNA))
                .containsExactly(new Cell(2, 7, 2.0, 1));
    }
}
