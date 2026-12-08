package at.spengergasse.transit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

@Component
public class DelayCollector {

    private static final Logger log = LoggerFactory.getLogger(DelayCollector.class);
    private static final Duration RETENTION = Duration.ofDays(30);
    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");

    private final LiveDepartures live;
    private final DelayRecordRepository repository;
    private final TransactionTemplate tx;
    private final SchoolCalendar calendar;

    public DelayCollector(LiveDepartures live, DelayRecordRepository repository, TransactionTemplate tx, SchoolCalendar calendar) {
        this.live = live;
        this.repository = repository;
        this.tx = tx;
        this.calendar = calendar;
    }

    // Only on school days: outside that window nobody commutes, and Neon's free compute can scale to zero
    @Scheduled(cron = "${transit.collector.cron}", zone = "Europe/Vienna")
    public void collect() {
        if (!calendar.isSchoolDay(LocalDate.now(VIENNA))) {
            return; // the cron only knows weekdays, not the holidays
        }
        List<Departure> departures;
        try {
            departures = live.fetch();
        } catch (RuntimeException e) {
            log.warn("Delay collection skipped, live data unavailable: {}", e.getMessage());
            return;
        }
        int changed = record(departures);
        log.info("Collected {} departures, {} delay records inserted or raised", departures.size(), changed);
    }

    int record(List<Departure> departures) {
        Instant now = Instant.now();
        Integer changed = tx.execute(status -> {
            int count = 0;
            for (Departure d : departures) {
                if (d.delayMinutes() < 1 || d.plannedTime() == null) {
                    continue;
                }
                Instant planned = d.plannedTime().toInstant();
                var existing = repository.findByLineNameAndDirectionAndPlannedTime(d.line(), d.towards(), planned);
                if (existing.isPresent()) {
                    if (existing.get().raiseDelay(d.delayMinutes(), now)) {
                        count++;
                    }
                } else {
                    repository.save(new DelayRecord(d.line(), d.towards(), planned, d.delayMinutes(), now));
                    count++;
                }
            }
            return count;
        });
        return changed == null ? 0 : changed;
    }

    // Right after the first collection of the day, so it doesn't wake the database on its own
    @Scheduled(cron = "30 0 6 * * MON-FRI", zone = "Europe/Vienna")
    public void purgeOldRecords() {
        int deleted = repository.deleteOlderThan(Instant.now().minus(RETENTION));
        log.info("Purged {} delay records older than {} days", deleted, RETENTION.toDays());
    }
}
