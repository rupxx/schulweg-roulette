package at.spengergasse.transit;

import at.spengergasse.transit.CommutePlanner.RouteRecommendation;
import at.spengergasse.transit.HomePlanner.WayHome;
import at.spengergasse.transit.StationBoards.Board;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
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
    private final HomePlanner homePlanner;
    private final WeekLeaderboard weekLeaderboard;
    private final List<Integer> commuteStops;
    private final List<Integer> schoolStops;
    private final List<Integer> homeStops;
    private final SchoolCalendar calendar;
    private final LocalTime checkFrom;
    private final LocalTime schoolStart;
    private final List<String> disruptionLines;

    public SummaryController(LiveDepartures live, DisruptionClient disruptions, CommutePlanner planner, HomePlanner homePlanner,
                             WeekLeaderboard weekLeaderboard,
                             SchoolCalendar calendar,
                             @Value("${transit.commute-stops}") List<Integer> commuteStops,
                             @Value("${transit.school-stops}") List<Integer> schoolStops,
                             @Value("${transit.home-stops}") List<Integer> homeStops,
                             @Value("${transit.ontime-check-from}") LocalTime checkFrom,
                             @Value("${transit.school-start}") LocalTime schoolStart,
                             @Value("${transit.disruption-lines}") List<String> disruptionLines) {
        this.live = live;
        this.disruptions = disruptions;
        this.planner = planner;
        this.homePlanner = homePlanner;
        this.weekLeaderboard = weekLeaderboard;
        this.commuteStops = commuteStops;
        this.schoolStops = schoolStops;
        this.homeStops = homeStops;
        this.calendar = calendar;
        this.checkFrom = checkFrom;
        this.schoolStart = schoolStart;
        this.disruptionLines = disruptionLines;
    }

    public record Summary(
            RouteRecommendation recommendedRoute,
            WayHome wayHome,
            String worstLineOfWeek,
            List<LineStats> leaderboard,
            List<Departure> departures,
            List<Board> nearSchool,
            List<Disruption> disruptions,
            List<String> disruptionLines,
            School school,
            boolean liveDataAvailable,
            Instant updatedAt) {
    }

    /**
     * What today is for the commute. {@code offReason} is "weekend" or "holidays" on days without school,
     * {@code holidaysUntil} the last day of the current holidays, dates as ISO strings. {@code beforeCheck}: a school day,
     * but too early for the on-time check, which starts at {@code checkFrom}.
     */
    public record School(boolean schoolDay, String offReason, String holidaysUntil,
                         String checkFrom, String schoolStart, boolean beforeCheck, boolean beforeStart, String nextSchoolDay) {
    }

    School school(ZonedDateTime now) {
        LocalDate today = now.toLocalDate();
        boolean schoolDay = calendar.isSchoolDay(today);
        String holidaysUntil = calendar.holidayEnd(today).map(LocalDate::toString).orElse(null);
        return new School(
                schoolDay,
                schoolDay ? null : holidaysUntil != null ? "holidays" : "weekend",
                holidaysUntil,
                checkFrom.toString(),
                schoolStart.toString(),
                schoolDay && now.toLocalTime().isBefore(checkFrom),
                now.toLocalTime().isBefore(schoolStart),
                calendar.nextSchoolDay(today).toString());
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
            notices = null; // unknown, not "no disruptions"
        }

        List<Departure> commute = all.stream().filter(d -> commuteStops.contains(d.stopId())).toList();
        // stops only on the way home (U6 Gumpendorfer Str., Pilgramgasse, ...) aren't near school
        List<Departure> school = all.stream()
                .filter(d -> !commuteStops.contains(d.stopId()))
                .filter(d -> schoolStops.contains(d.stopId()) || !homeStops.contains(d.stopId()))
                .toList();

        List<LineStats> leaderboard;
        try {
            leaderboard = weekLeaderboard.get();
        } catch (RuntimeException e) {
            log.warn("Database unavailable: {}", e.getMessage());
            leaderboard = null; // the departures don't need the database, so they still work
        }
        String worstLine = leaderboard == null ? "not available right now"
                : leaderboard.isEmpty() ? "No delays logged yet"
                : String.format(Locale.ROOT, "%s (+%.1fm avg)", leaderboard.getFirst().line(), leaderboard.getFirst().avgDelay());

        List<Departure> board = commute.stream()
                .filter(d -> d.countdown() >= 0 && d.countdown() <= BOARD_MINUTES)
                .sorted(Comparator.comparingInt(Departure::countdown).thenComparing(Departure::line))
                .toList();

        ZonedDateTime now = ZonedDateTime.now(VIENNA);
        return new Summary(
                planner.plan(now, commute),
                homePlanner.plan(now, all),
                worstLine,
                leaderboard,
                board,
                StationBoards.build(school, schoolStops),
                notices,
                disruptionLines,
                school(now),
                liveOk,
                Instant.now());
    }

    /** Cheap endpoint for keep-alive pings; doesn't touch the upstream APIs. */
    @GetMapping("/api/health")
    public Map<String, String> health() {
        return Map.of("status", "ok");
    }
}
