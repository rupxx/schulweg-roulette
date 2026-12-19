package at.spengergasse.transit;

import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** Statistics over the delay log for a chosen period, for the dashboard's statistics card. */
@RestController
@CrossOrigin("*")
public class StatsController {

    // delay records are kept for 30 days
    static final int MAX_DAYS = 30;

    private final DelayRecordRepository repository;

    public StatsController(DelayRecordRepository repository) {
        this.repository = repository;
    }

    public record Stats(int days, List<LineStats> leaderboard) {
    }

    /** {@code days}: the last 1 to 30 days, 7 by default. */
    @GetMapping("/api/stats")
    public Stats stats(@RequestParam(defaultValue = "7") int days) {
        int period = Math.clamp(days, 1, MAX_DAYS);
        Instant since = Instant.now().minus(Duration.ofDays(period));
        return new Stats(period, repository.leaderboard(since));
    }
}
