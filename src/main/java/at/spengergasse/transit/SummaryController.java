package at.spengergasse.transit;

import at.spengergasse.transit.CommutePlanner.RouteRecommendation;
import at.spengergasse.transit.StationBoards.Board;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@CrossOrigin("*")
public class SummaryController {

    private static final Logger log = LoggerFactory.getLogger(SummaryController.class);
    private static final int BOARD_MINUTES = 25;
    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");

    private final LiveDepartures live;
    private final DisruptionClient disruptions;
    private final CommutePlanner planner;
    private final DelayRecordRepository repository;
    private final List<Integer> commuteStops;
    private final List<Integer> schoolStops;

    public SummaryController(LiveDepartures live, DisruptionClient disruptions, CommutePlanner planner, DelayRecordRepository repository,
                             @Value("${transit.commute-stops}") List<Integer> commuteStops,
                             @Value("${transit.school-stops}") List<Integer> schoolStops) {
        this.live = live;
        this.disruptions = disruptions;
        this.planner = planner;
        this.repository = repository;
        this.commuteStops = commuteStops;
        this.schoolStops = schoolStops;
    }

    public record Summary(
            RouteRecommendation recommendedRoute,
            String worstLineOfWeek,
            List<LineStats> leaderboard,
            List<Departure> departures,
            List<Board> nearSchool,
            List<Disruption> disruptions,
            boolean liveDataAvailable,
            Instant updatedAt) {
    }

    @GetMapping("/api/summary")
    public Summary summary() {
        List<Departure> all;
        boolean liveOk = true;
        try {
            all = live.fetch();
        } catch (RuntimeException e) {
            log.warn("Live departures unavailable: {}", e.getMessage());
            all = List.of();
            liveOk = false;
        }

        List<Disruption> notices;
        try {
            notices = disruptions.current();
        } catch (RuntimeException e) {
            log.warn("Disruptions unavailable: {}", e.getMessage());
            notices = List.of();
        }

        List<Departure> commute = all.stream().filter(d -> commuteStops.contains(d.stopId())).toList();
        List<Departure> school = all.stream().filter(d -> !commuteStops.contains(d.stopId())).toList();

        List<LineStats> leaderboard = repository.leaderboard(Instant.now().minus(Duration.ofDays(7)));
        String worstLine = leaderboard.isEmpty()
                ? "No delays logged yet"
                : String.format(Locale.ROOT, "%s (+%.1fm avg)", leaderboard.getFirst().line(), leaderboard.getFirst().avgDelay());

        List<Departure> board = commute.stream()
                .filter(d -> d.countdown() >= 0 && d.countdown() <= BOARD_MINUTES)
                .sorted(Comparator.comparingInt(Departure::countdown).thenComparing(Departure::line))
                .toList();

        return new Summary(
                planner.plan(ZonedDateTime.now(VIENNA), commute),
                worstLine,
                leaderboard,
                board,
                StationBoards.build(school, schoolStops),
                notices,
                liveOk,
                Instant.now());
    }

    /** Cheap endpoint for keep-alive pings; doesn't touch the upstream APIs. */
    @GetMapping("/api/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }
}
