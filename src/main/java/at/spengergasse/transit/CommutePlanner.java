package at.spengergasse.transit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Währing → HTL Spengergasse, planned on live departures leg by leg: every transfer takes the first
 * departure you can actually still reach, so a missed connection shows up in the total.
 *
 * Route A: walk → U6 Michelbeuern → Gumpendorfer Str. → 6/18/1 → 59A at Arbeitergasse (or stay on to Matzleinsdorfer Platz)
 * Route B: walk → 40/41 Martinstraße → U6 Währinger Str. → then the same as A from Gumpendorfer Str.
 */
@Component
public class CommutePlanner {

    // Stop IDs (RBL), each in the direction we ride
    static final int MICHELBEUERN_U6 = 4605;
    static final int MARTINSTRASSE_TRAM = 146;
    static final int WAEHRINGER_STRASSE_U6 = 4604;
    static final int GUMPENDORFER_STRASSE_TRAM = 396;
    static final int ARBEITERGASSE_59A = 1696;

    // Scheduled ride times, measured from the Wiener Linien timetable and rounded up
    static final int U6_MICHELBEUERN_TO_GUMPENDORFER = 9;
    static final int U6_WAEHRINGER_TO_GUMPENDORFER = 11;
    static final int TRAM_MARTINSTRASSE_TO_WAEHRINGER = 3;
    static final int TRAM_GUMPENDORFER_TO_ARBEITERGASSE = 4;
    static final int TRAM_GUMPENDORFER_TO_MATZLEINSDORF = 8;
    static final int BUS_ARBEITERGASSE_TO_REINPRECHTSDORFER = 3;

    // Getting from one platform to the next
    static final int CHANGE_AT_GUMPENDORFER = 2;
    static final int CHANGE_AT_WAEHRINGER = 3;
    static final int CHANGE_AT_ARBEITERGASSE = 1;

    static final int WARN_FROM_MINUTES = 2;
    // how far ahead we look for a later connection that still makes it to school in time
    static final int LATEST_LEAVE_SEARCH_MINUTES = 60;

    private static final Set<String> U6 = Set.of("U6");
    private static final Set<String> TRAMS_40_41 = Set.of("40", "41");
    private static final Set<String> TRAMS_ON_GUERTEL = Set.of("6", "18", "1");
    private static final Set<String> BUS_59A = Set.of("59A");
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    public record Step(String line, String towards, String stop, int departsIn, String time, int delayMinutes) {
    }

    public record RouteRecommendation(
            String recommended,
            Integer directU6Minutes,
            Integer via4041Minutes,
            String directU6Route,
            String via4041Route,
            int tram618Delay,
            Integer leaveInMinutes,
            String arrivalTime,
            List<Step> steps,
            List<String> warnings,
            OnTime onTime) {
    }

    /** Only filled on school mornings: will the recommended connection make it, and how long can I still wait? */
    public record OnTime(String schoolStart, boolean makesIt, int spareMinutes, Integer latestLeaveInMinutes, String latestLeaveTime) {
    }

    private record Plan(String start, List<Departure> legs, int walkToFirstStop, boolean viaMatzleinsdorf, int total) {

        String route() {
            String lines = legs.stream().map(Departure::line).collect(Collectors.joining(" → "));
            return viaMatzleinsdorf ? lines + " to Matzleinsdorfer Pl." : lines;
        }
    }

    private final int walkToMichelbeuern;
    private final int walkToMartinstrasse;
    private final int walkFromReinprechtsdorfer;
    private final int walkFromMatzleinsdorf;
    private final LocalTime checkFrom;
    private final LocalTime schoolStart;
    private final SchoolCalendar calendar;

    public CommutePlanner(@Value("${transit.walk.home-to-michelbeuern}") int walkToMichelbeuern,
                          @Value("${transit.walk.home-to-martinstrasse}") int walkToMartinstrasse,
                          @Value("${transit.walk.reinprechtsdorfer-to-school}") int walkFromReinprechtsdorfer,
                          @Value("${transit.walk.matzleinsdorf-to-school}") int walkFromMatzleinsdorf,
                          @Value("${transit.ontime-check-from}") LocalTime checkFrom,
                          @Value("${transit.school-start}") LocalTime schoolStart,
                          SchoolCalendar calendar) {
        this.walkToMichelbeuern = walkToMichelbeuern;
        this.walkToMartinstrasse = walkToMartinstrasse;
        this.walkFromReinprechtsdorfer = walkFromReinprechtsdorfer;
        this.walkFromMatzleinsdorf = walkFromMatzleinsdorf;
        this.checkFrom = checkFrom;
        this.schoolStart = schoolStart;
        this.calendar = calendar;
    }

    public RouteRecommendation plan(ZonedDateTime now, List<Departure> live) {
        Optional<Plan> routeA = routeA(live, 0);
        Optional<Plan> routeB = routeB(live, 0);
        Optional<Plan> best = faster(routeA, routeB);

        int tramDelay = live.stream()
                .filter(d -> d.stopId() == GUMPENDORFER_STRASSE_TRAM && TRAMS_ON_GUERTEL.contains(d.line()))
                .mapToInt(Departure::delayMinutes)
                .max().orElse(0);

        List<String> warnings = new ArrayList<>();
        if (routeA.isEmpty()) {
            warnings.add("No connection via U6 Michelbeuern in the live feed");
        }
        if (routeB.isEmpty()) {
            warnings.add("No connection via 40/41 Martinstraße in the live feed");
        }
        best.ifPresent(p -> p.legs().stream()
                .filter(d -> d.delayMinutes() >= WARN_FROM_MINUTES)
                .forEach(d -> warnings.add(d.line() + " at " + d.stop() + " +" + d.delayMinutes() + " min late")));

        return new RouteRecommendation(
                best.map(p -> p.start() + " " + p.route() + " (~" + p.total() + " min)").orElse("No connection in the live feed right now"),
                routeA.map(Plan::total).orElse(null),
                routeB.map(Plan::total).orElse(null),
                routeA.map(Plan::route).orElse(null),
                routeB.map(Plan::route).orElse(null),
                tramDelay,
                best.map(p -> p.legs().getFirst().countdown() - p.walkToFirstStop()).orElse(null),
                best.map(p -> now.plusMinutes(p.total()).format(HH_MM)).orElse(null),
                best.map(p -> p.legs().stream()
                        .map(d -> new Step(d.line(), d.towards(), d.stop(), d.countdown(),
                                now.plusMinutes(d.countdown()).format(HH_MM), d.delayMinutes()))
                        .toList()).orElse(List.of()),
                warnings,
                best.map(p -> onTime(now, live, p)).orElse(null));
    }

    /** {@code wait}: leave home at least this many minutes later than possible. */
    private Optional<Plan> routeA(List<Departure> live, int wait) {
        return next(live, MICHELBEUERN_U6, U6, walkToMichelbeuern + wait)
                .flatMap(u6 -> onFromGumpendorfer(live, "Michelbeuern", walkToMichelbeuern, List.of(u6),
                        u6.countdown() + U6_MICHELBEUERN_TO_GUMPENDORFER + CHANGE_AT_GUMPENDORFER));
    }

    private Optional<Plan> routeB(List<Departure> live, int wait) {
        return next(live, MARTINSTRASSE_TRAM, TRAMS_40_41, walkToMartinstrasse + wait)
                .flatMap(tram -> next(live, WAEHRINGER_STRASSE_U6, U6,
                        tram.countdown() + TRAM_MARTINSTRASSE_TO_WAEHRINGER + CHANGE_AT_WAEHRINGER)
                        .flatMap(u6 -> onFromGumpendorfer(live, "Martinstraße", walkToMartinstrasse, List.of(tram, u6),
                                u6.countdown() + U6_WAEHRINGER_TO_GUMPENDORFER + CHANGE_AT_GUMPENDORFER)));
    }

    private static Optional<Plan> faster(Optional<Plan> a, Optional<Plan> b) {
        return a.isPresent() && (b.isEmpty() || a.get().total() <= b.get().total()) ? a : b;
    }

    private OnTime onTime(ZonedDateTime now, List<Departure> live, Plan best) {
        LocalTime time = now.toLocalTime();
        if (!calendar.isSchoolDay(now.toLocalDate()) || time.isBefore(checkFrom) || !time.isBefore(schoolStart)) {
            return null;
        }
        int minutesLeft = (int) Duration.between(now.toLocalTime(), schoolStart).toMinutes();

        // try leaving later and later, keep the last one that still arrives in time
        Integer latestLeave = null;
        for (int wait = 0; wait <= LATEST_LEAVE_SEARCH_MINUTES; wait++) {
            Optional<Plan> later = faster(routeA(live, wait), routeB(live, wait));
            if (later.isPresent() && later.get().total() <= minutesLeft) {
                latestLeave = later.get().legs().getFirst().countdown() - later.get().walkToFirstStop();
            }
        }
        return new OnTime(
                schoolStart.format(HH_MM),
                best.total() <= minutesLeft,
                minutesLeft - best.total(),
                latestLeave,
                latestLeave == null ? null : now.plusMinutes(latestLeave).format(HH_MM));
    }

    /** From Gumpendorfer Str.: next 6/18/1, then either the 59A at Arbeitergasse or ride on to Matzleinsdorfer Platz. */
    private Optional<Plan> onFromGumpendorfer(List<Departure> live, String start, int walk, List<Departure> legs, int readyAt) {
        return next(live, GUMPENDORFER_STRASSE_TRAM, TRAMS_ON_GUERTEL, readyAt).map(tram -> {
            List<Departure> withTram = append(legs, tram);
            Plan viaMatzleinsdorf = new Plan(start, withTram, walk, true,
                    tram.countdown() + TRAM_GUMPENDORFER_TO_MATZLEINSDORF + walkFromMatzleinsdorf);

            return next(live, ARBEITERGASSE_59A, BUS_59A,
                    tram.countdown() + TRAM_GUMPENDORFER_TO_ARBEITERGASSE + CHANGE_AT_ARBEITERGASSE)
                    .map(bus -> new Plan(start, append(withTram, bus), walk, false,
                            bus.countdown() + BUS_ARBEITERGASSE_TO_REINPRECHTSDORFER + walkFromReinprechtsdorfer))
                    .filter(viaBus -> viaBus.total() <= viaMatzleinsdorf.total())
                    .orElse(viaMatzleinsdorf);
        });
    }

    /** First departure at a stop that leaves no earlier than {@code readyAt} minutes from now. */
    private static Optional<Departure> next(List<Departure> live, int stopId, Set<String> lines, int readyAt) {
        return live.stream()
                .filter(d -> d.stopId() == stopId && lines.contains(d.line()) && d.countdown() >= readyAt)
                .min(Comparator.comparingInt(Departure::countdown));
    }

    private static List<Departure> append(List<Departure> legs, Departure next) {
        List<Departure> copy = new ArrayList<>(legs);
        copy.add(next);
        return List.copyOf(copy);
    }
}
