package at.spengergasse.transit;

import at.spengergasse.transit.DelayHeatmap.Cell;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;

/** Statistics over the delay log for a chosen period, for the dashboard's statistics card. */
@RestController
@CrossOrigin("*")
public class StatsController {

    // delay records are kept for 30 days
    static final int MAX_DAYS = 30;
    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");

    private final DelayRecordRepository repository;
    private final List<String> myLines;

    public StatsController(DelayRecordRepository repository,
                           @Value("${transit.disruption-lines}") List<String> myLines) {
        this.repository = repository;
        this.myLines = myLines;
    }

    /**
     * {@code heatmap}: when {@code heatmapLine} is late, or all of {@code myLines} when it's {@code null}.
     */
    public record Stats(int days, List<LineStats> leaderboard, List<String> myLines, String heatmapLine, List<Cell> heatmap) {
    }

    /** {@code days}: the last 1 to 30 days, 7 by default. {@code line}: one line for the heatmap instead of all of mine. */
    @GetMapping("/api/stats")
    public Stats stats(@RequestParam(defaultValue = "7") int days, @RequestParam(required = false) String line) {
        int period = Math.clamp(days, 1, MAX_DAYS);
        Instant since = Instant.now().minus(Duration.ofDays(period));
        String heatmapLine = line == null || line.isBlank() ? null : line.trim();
        List<String> lines = heatmapLine == null ? myLines : List.of(heatmapLine);
        return new Stats(period, repository.leaderboard(since), myLines, heatmapLine,
                DelayHeatmap.build(repository.delaysSince(since, lines), VIENNA));
    }
}
