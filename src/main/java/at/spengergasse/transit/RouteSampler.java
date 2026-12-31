package at.spengergasse.transit;

import at.spengergasse.transit.CommutePlanner.RouteRecommendation;
import at.spengergasse.transit.HomePlanner.RouteOption;
import at.spengergasse.transit.HomePlanner.WayHome;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Notes how long each of my routes would take, every time the delay collector runs: the routes to school
 * before school starts, the routes home after that. Over time this shows which route really is the fastest.
 */
@Component
public class RouteSampler {

    private static final Logger log = LoggerFactory.getLogger(RouteSampler.class);
    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");
    private static final Duration RETENTION = Duration.ofDays(30);

    private final LiveDepartures live;
    private final CommutePlanner commutePlanner;
    private final HomePlanner homePlanner;
    private final RouteSampleRepository repository;
    private final SchoolCalendar calendar;

    public RouteSampler(LiveDepartures live, CommutePlanner commutePlanner, HomePlanner homePlanner,
                        RouteSampleRepository repository, SchoolCalendar calendar) {
        this.live = live;
        this.commutePlanner = commutePlanner;
        this.homePlanner = homePlanner;
        this.repository = repository;
        this.calendar = calendar;
    }

    // same schedule as the delay collector; the live data is cached, so this costs no extra request
    @Scheduled(cron = "${transit.collector.cron}", zone = "Europe/Vienna")
    public void sample() {
        ZonedDateTime now = ZonedDateTime.now(VIENNA);
        if (!calendar.isSchoolDay(now.toLocalDate())) {
            return;
        }
        List<Departure> departures;
        try {
            departures = live.fetch();
        } catch (RuntimeException e) {
            log.warn("Route sample skipped, live data unavailable: {}", e.getMessage());
            return;
        }
        sampleAt(now, departures).ifPresent(repository::save);
    }

    // kept as long as the delay records, deleted right after the delay purge
    @Scheduled(cron = "45 0 6 * * MON-FRI", zone = "Europe/Vienna")
    public void purgeOldSamples() {
        int deleted = repository.deleteOlderThan(Instant.now().minus(RETENTION));
        log.info("Purged {} route samples older than {} days", deleted, RETENTION.toDays());
    }

    /** Empty when none of the routes has a connection in the live feed. */
    Optional<RouteSample> sampleAt(ZonedDateTime now, List<Departure> departures) {
        WayHome home = homePlanner.plan(now, departures);
        RouteSample sample;
        if (home != null) {
            List<RouteOption> routes = home.routes();
            sample = new RouteSample(now.toInstant(), RouteSample.HOME,
                    routes.get(0).minutes(), routes.get(1).minutes(), routes.get(2).minutes(), routes.get(3).minutes());
        } else {
            RouteRecommendation school = commutePlanner.plan(now, departures);
            sample = new RouteSample(now.toInstant(), RouteSample.TO_SCHOOL,
                    school.directU6Minutes(), school.via4041Minutes(), null, null);
        }
        boolean anyRoute = sample.getRouteA() != null || sample.getRouteB() != null
                || sample.getRouteC() != null || sample.getRouteD() != null;
        return anyRoute ? Optional.of(sample) : Optional.empty();
    }
}
