package at.spengergasse.transit;

import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/** The worst lines of the last 7 days, read at most every 3 minutes: the collector doesn't add delays more often. */
@Component
public class WeekLeaderboard {

    private final DelayRecordRepository repository;
    private final TimedCache<List<LineStats>> cache = new TimedCache<>(Duration.ofMinutes(3), Duration.ofMinutes(1));

    public WeekLeaderboard(DelayRecordRepository repository) {
        this.repository = repository;
    }

    /** Throws when the database can't be reached. */
    public List<LineStats> get() {
        return cache.get(() -> repository.leaderboard(Instant.now().minus(Duration.ofDays(7))));
    }
}
