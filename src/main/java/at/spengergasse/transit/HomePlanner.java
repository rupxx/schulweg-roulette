package at.spengergasse.transit;

import at.spengergasse.transit.CommutePlanner.Step;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalTime;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * HTL Spengergasse → Währing after school, planned leg by leg on the live departures like the way there.
 * From school start until 20:00 the dashboard shows this instead of the on-time check.
 *
 * Route A: 59A Reinprechtsdorfer Str. → 6/18 at Arbeitergasse (or walk to Matzleinsdorfer Platz) → U6 Gumpendorfer Str. → Michelbeuern → walk
 * Route B: the same up to the U6, on to Währinger Str. → 40/41 to Martinstraße or 42 to Johann-Nepomuk-Vogl-Platz → walk
 * Route C: walk to Pilgramgasse → U4 → Spittelau → U6 → Michelbeuern, or Währinger Str. and the tram like B
 * Route D: walk to Matzleinsdorfer Platz → 1 all the way to Schottentor → 40/41/42 like B
 */
@Component
public class HomePlanner {

    // Stop IDs (RBL), each in the direction home
    static final int REINPRECHTSDORFER_59A = 1687;
    static final int ARBEITERGASSE_TRAM = 428;
    static final int MATZLEINSDORF_TRAM_6 = 426;
    static final int MATZLEINSDORF_TRAM_18 = 851;
    static final int GUMPENDORFER_STRASSE_U6 = 4618;
    static final int WAEHRINGER_STRASSE_TRAM_40_41 = 189;
    static final int WAEHRINGER_STRASSE_TRAM_42 = 1336;
    static final int PILGRAMGASSE_U4 = 4417;
    static final int SPITTELAU_U6 = 4651;
    static final int MATZLEINSDORF_TRAM_1 = 400;   // the 1 also stops at 426 with the 6
    static final int SCHOTTENTOR_TRAM = 1212;      // 40/41/42 towards Währing

    // Scheduled ride times, measured from the Wiener Linien timetable (GTFS) and rounded up
    static final int BUS_REINPRECHTSDORFER_TO_ARBEITERGASSE = 4;
    static final int TRAM_ARBEITERGASSE_TO_GUMPENDORFER = 4;
    static final int TRAM_MATZLEINSDORF_TO_GUMPENDORFER = 8;
    static final int U6_GUMPENDORFER_TO_MICHELBEUERN = 9;
    static final int U6_GUMPENDORFER_TO_WAEHRINGER = 11;
    static final int TRAM_WAEHRINGER_TO_MARTINSTRASSE = 3;
    static final int TRAM_WAEHRINGER_TO_VOGL_PLATZ = 4;     // the 42 ends there, not at Martinstraße
    static final int U4_PILGRAMGASSE_TO_SPITTELAU = 13;
    static final int U6_SPITTELAU_TO_WAEHRINGER = 3;
    static final int U6_SPITTELAU_TO_MICHELBEUERN = 5;
    static final int TRAM_1_MATZLEINSDORF_TO_SCHOTTENTOR = 21;
    static final int TRAM_SCHOTTENTOR_TO_MARTINSTRASSE = 10;
    static final int TRAM_SCHOTTENTOR_TO_VOGL_PLATZ = 11;

    // Getting from one platform to the next
    static final int CHANGE_AT_ARBEITERGASSE = 2;   // across the Gürtel
    static final int CHANGE_AT_GUMPENDORFER = 2;
    static final int CHANGE_AT_WAEHRINGER = 3;
    static final int CHANGE_AT_SPITTELAU = 3;
    static final int CHANGE_AT_SCHOTTENTOR = 3;    // from the Ring to Währinger Str.

    static final int WARN_FROM_MINUTES = 2;
    static final int NEXT_CONNECTIONS = 5;
    // how far ahead we look for later connections
    static final int CONNECTION_SEARCH_MINUTES = 40;

    private static final Set<String> BUS_59A = Set.of("59A");
    private static final Set<String> TRAMS_ON_GUERTEL = Set.of("6", "18");
    private static final Set<String> U6 = Set.of("U6");
    private static final Set<String> U4 = Set.of("U4");
    private static final Set<String> TRAM_1 = Set.of("1");
    private static final Set<String> TRAMS_HOME = Set.of("40", "41", "42");
    private static final Set<Integer> MATZLEINSDORF = Set.of(MATZLEINSDORF_TRAM_6, MATZLEINSDORF_TRAM_18);
    private static final Set<Integer> MATZLEINSDORF_1 = Set.of(MATZLEINSDORF_TRAM_1, MATZLEINSDORF_TRAM_6);
    private static final Set<Integer> WAEHRINGER_STRASSE_TRAMS = Set.of(WAEHRINGER_STRASSE_TRAM_40_41, WAEHRINGER_STRASSE_TRAM_42);
    private static final DateTimeFormatter HH_MM = DateTimeFormatter.ofPattern("HH:mm");

    /**
     * {@code minutes}: from now until I'm home, waiting at school included. {@code travelMinutes}: from leaving school.
     * {@code untilTime}: when the dashboard goes back to the way to school.
     */
    public record WayHome(
            String recommended,
            Integer leaveInMinutes,
            String leaveTime,
            String arrivalTime,
            Integer minutes,
            Integer travelMinutes,
            List<Step> steps,
            List<RouteOption> routes,
            List<Connection> nextConnections,
            List<String> warnings,
            String untilTime) {
    }

    /** One of my routes home with its first connection; {@code minutes} from now. */
    public record RouteOption(String name, String via, Integer minutes, String arrivalTime) {
    }

    /** A connection I could take, {@code minutes} from leaving school until I'm home. */
    public record Connection(String route, String via, List<String> lines, int leaveInMinutes, String leaveTime,
                             String arrivalTime, int minutes) {
    }

    private record Partial(List<Departure> legs, int walkToFirstStop, int readyAt) {
    }

    private record Plan(String route, List<Departure> legs, int walkToFirstStop, boolean toMichelbeuern, int total) {

        String via() {
            String lines = legs.stream().map(Departure::line).collect(Collectors.joining(" → "));
            return toMichelbeuern ? lines + " to Michelbeuern" : lines;
        }

        int leaveIn() {
            return legs.getFirst().countdown() - walkToFirstStop;
        }
    }

    private final int walkTo59A;
    private final int walkToMatzleinsdorf;
    private final int walkToPilgramgasse;
    private final int walkFromMichelbeuern;
    private final int walkFromMartinstrasse;
    private final int walkFromVoglPlatz;
    private final LocalTime schoolStart;
    private final LocalTime homeUntil;

    public HomePlanner(@Value("${transit.walk.reinprechtsdorfer-to-school}") int walkTo59A,
                       @Value("${transit.walk.matzleinsdorf-to-school}") int walkToMatzleinsdorf,
                       @Value("${transit.walk.school-to-pilgramgasse}") int walkToPilgramgasse,
                       @Value("${transit.walk.home-to-michelbeuern}") int walkFromMichelbeuern,
                       @Value("${transit.walk.home-to-martinstrasse}") int walkFromMartinstrasse,
                       @Value("${transit.walk.home-to-vogl-platz}") int walkFromVoglPlatz,
                       @Value("${transit.school-start}") LocalTime schoolStart,
                       @Value("${transit.home-mode-until}") LocalTime homeUntil) {
        this.walkTo59A = walkTo59A;
        this.walkToMatzleinsdorf = walkToMatzleinsdorf;
        this.walkToPilgramgasse = walkToPilgramgasse;
        this.walkFromMichelbeuern = walkFromMichelbeuern;
        this.walkFromMartinstrasse = walkFromMartinstrasse;
        this.walkFromVoglPlatz = walkFromVoglPlatz;
        this.schoolStart = schoolStart;
        this.homeUntil = homeUntil;
    }

    /** From school start until {@code transit.home-mode-until} (20:00, when I'm usually home) it's about getting home. */
    public boolean isHomeTime(LocalTime time) {
        return !time.isBefore(schoolStart) && time.isBefore(homeUntil);
    }

    /** {@code null} in the evening, at night and in the morning, when the dashboard is about getting to school. */
    public WayHome plan(ZonedDateTime now, List<Departure> live) {
        if (!isHomeTime(now.toLocalTime())) {
            return null;
        }
        Optional<Plan> routeA = routeA(live, 0);
        Optional<Plan> routeB = routeB(live, 0);
        Optional<Plan> routeC = routeC(live, 0);
        Optional<Plan> routeD = routeD(live, 0);
        Optional<Plan> best = fastest(routeA, routeB, routeC, routeD);

        List<String> warnings = new ArrayList<>();
        if (best.isEmpty()) {
            warnings.add("No connection home in the live feed");
        }
        best.ifPresent(p -> p.legs().stream()
                .filter(d -> d.delayMinutes() >= WARN_FROM_MINUTES)
                .forEach(d -> warnings.add(d.line() + " at " + d.stop() + " +" + d.delayMinutes() + " min late")));

        return new WayHome(
                best.map(p -> p.via() + " (~" + p.total() + " min)").orElse("No connection home in the live feed right now"),
                best.map(Plan::leaveIn).orElse(null),
                best.map(p -> clock(now, p.leaveIn())).orElse(null),
                best.map(p -> clock(now, p.total())).orElse(null),
                best.map(Plan::total).orElse(null),
                best.map(p -> p.total() - p.leaveIn()).orElse(null),
                best.map(p -> p.legs().stream()
                        .map(d -> new Step(d.line(), d.towards(), d.stop(), d.countdown(), clock(now, d.countdown()), d.delayMinutes()))
                        .toList()).orElse(List.of()),
                List.of(option("U6 Michelbeuern", now, routeA),
                        option("U6 → 40/41/42", now, routeB),
                        option("U4 Spittelau", now, routeC),
                        option("1 → 40/41/42", now, routeD)),
                nextConnections(now, live),
                warnings,
                homeUntil.format(HH_MM));
    }

    /** The next few connections, each leaving later than the one before and getting me home later too. */
    private List<Connection> nextConnections(ZonedDateTime now, List<Departure> live) {
        List<Plan> found = new ArrayList<>();
        int wait = 0;
        while (wait <= CONNECTION_SEARCH_MINUTES) {
            Optional<Plan> next = fastest(routeA(live, wait), routeB(live, wait), routeC(live, wait), routeD(live, wait));
            if (next.isEmpty()) {
                break;
            }
            Plan plan = next.get();
            if (!found.isEmpty() && found.getLast().total() >= plan.total()) {
                found.removeLast(); // leaving later gets me home just as early
            } else if (found.size() == NEXT_CONNECTIONS) {
                break;
            }
            found.add(plan);
            wait = plan.leaveIn() + 1;
        }
        return found.stream()
                .map(p -> new Connection(p.route(), p.via(), p.legs().stream().map(Departure::line).toList(),
                        p.leaveIn(), clock(now, p.leaveIn()), clock(now, p.total()), p.total() - p.leaveIn()))
                .toList();
    }

    private static RouteOption option(String name, ZonedDateTime now, Optional<Plan> plan) {
        return new RouteOption(name, plan.map(Plan::via).orElse(null), plan.map(Plan::total).orElse(null),
                plan.map(p -> clock(now, p.total())).orElse(null));
    }

    /** {@code wait}: leave school at least this many minutes from now. */
    private Optional<Plan> routeA(List<Departure> live, int wait) {
        return toGumpendorfer(live, wait).flatMap(p -> next(live, Set.of(GUMPENDORFER_STRASSE_U6), U6, p.readyAt())
                .map(u6 -> new Plan("U6 Michelbeuern", append(p.legs(), u6), p.walkToFirstStop(), true,
                        u6.countdown() + U6_GUMPENDORFER_TO_MICHELBEUERN + walkFromMichelbeuern)));
    }

    private Optional<Plan> routeB(List<Departure> live, int wait) {
        return toGumpendorfer(live, wait).flatMap(p -> next(live, Set.of(GUMPENDORFER_STRASSE_U6), U6, p.readyAt())
                .flatMap(u6 -> next(live, WAEHRINGER_STRASSE_TRAMS, TRAMS_HOME,
                        u6.countdown() + U6_GUMPENDORFER_TO_WAEHRINGER + CHANGE_AT_WAEHRINGER)
                        .map(tram -> new Plan("U6 → 40/41/42", append(append(p.legs(), u6), tram), p.walkToFirstStop(), false,
                                tram.countdown() + homeFromWaehringer(tram)))));
    }

    /** U4 to Spittelau, U6 back south: off at Michelbeuern, or at Währinger Str. for the tram if that's faster. */
    private Optional<Plan> routeC(List<Departure> live, int wait) {
        return next(live, Set.of(PILGRAMGASSE_U4), U4, walkToPilgramgasse + wait)
                .flatMap(u4 -> next(live, Set.of(SPITTELAU_U6), U6, u4.countdown() + U4_PILGRAMGASSE_TO_SPITTELAU + CHANGE_AT_SPITTELAU)
                        .map(u6 -> {
                            Plan viaMichelbeuern = new Plan("U4 Spittelau", List.of(u4, u6), walkToPilgramgasse, true,
                                    u6.countdown() + U6_SPITTELAU_TO_MICHELBEUERN + walkFromMichelbeuern);
                            return next(live, WAEHRINGER_STRASSE_TRAMS, TRAMS_HOME,
                                    u6.countdown() + U6_SPITTELAU_TO_WAEHRINGER + CHANGE_AT_WAEHRINGER)
                                    .map(tram -> new Plan("U4 Spittelau", List.of(u4, u6, tram), walkToPilgramgasse, false,
                                            tram.countdown() + homeFromWaehringer(tram)))
                                    .filter(viaTram -> viaTram.total() < viaMichelbeuern.total())
                                    .orElse(viaMichelbeuern);
                        }));
    }

    /** Walk to Matzleinsdorfer Platz, the 1 all the way to Schottentor, then 40/41/42 like route B. */
    private Optional<Plan> routeD(List<Departure> live, int wait) {
        return next(live, MATZLEINSDORF_1, TRAM_1, walkToMatzleinsdorf + wait)
                .flatMap(one -> next(live, Set.of(SCHOTTENTOR_TRAM), TRAMS_HOME,
                        one.countdown() + TRAM_1_MATZLEINSDORF_TO_SCHOTTENTOR + CHANGE_AT_SCHOTTENTOR)
                        .map(tram -> new Plan("1 → 40/41/42", List.of(one, tram), walkToMatzleinsdorf, false,
                                tram.countdown() + homeFromSchottentor(tram))));
    }

    /** From the tram at Schottentor until I'm home: 40/41 to Martinstraße, the 42 to Johann-Nepomuk-Vogl-Platz. */
    private int homeFromSchottentor(Departure tram) {
        return "42".equals(tram.line())
                ? walkFromVoglPlatz + TRAM_SCHOTTENTOR_TO_VOGL_PLATZ
                : walkFromMartinstrasse + TRAM_SCHOTTENTOR_TO_MARTINSTRASSE;
    }

    /** From the tram at Währinger Str. until I'm home: 40/41 to Martinstraße, the 42 to Johann-Nepomuk-Vogl-Platz. */
    private int homeFromWaehringer(Departure tram) {
        return "42".equals(tram.line())
                ? walkFromVoglPlatz + TRAM_WAEHRINGER_TO_VOGL_PLATZ
                : walkFromMartinstrasse + TRAM_WAEHRINGER_TO_MARTINSTRASSE;
    }

    /** School → U6 platform at Gumpendorfer Str.: 59A and a tram from Arbeitergasse, or walk to Matzleinsdorfer Platz for the tram. */
    private Optional<Partial> toGumpendorfer(List<Departure> live, int wait) {
        Optional<Partial> viaBus = next(live, Set.of(REINPRECHTSDORFER_59A), BUS_59A, walkTo59A + wait)
                .flatMap(bus -> next(live, Set.of(ARBEITERGASSE_TRAM), TRAMS_ON_GUERTEL,
                        bus.countdown() + BUS_REINPRECHTSDORFER_TO_ARBEITERGASSE + CHANGE_AT_ARBEITERGASSE)
                        .map(tram -> new Partial(List.of(bus, tram), walkTo59A,
                                tram.countdown() + TRAM_ARBEITERGASSE_TO_GUMPENDORFER + CHANGE_AT_GUMPENDORFER)));
        Optional<Partial> viaMatzleinsdorf = next(live, MATZLEINSDORF, TRAMS_ON_GUERTEL, walkToMatzleinsdorf + wait)
                .map(tram -> new Partial(List.of(tram), walkToMatzleinsdorf,
                        tram.countdown() + TRAM_MATZLEINSDORF_TO_GUMPENDORFER + CHANGE_AT_GUMPENDORFER));
        // on a tie the 59A wins, like on the way to school
        return viaBus.isPresent() && (viaMatzleinsdorf.isEmpty() || viaBus.get().readyAt() <= viaMatzleinsdorf.get().readyAt())
                ? viaBus : viaMatzleinsdorf;
    }

    /** Fastest plan; on a tie the earlier route in the list wins. */
    @SafeVarargs
    private static Optional<Plan> fastest(Optional<Plan>... plans) {
        return Arrays.stream(plans).flatMap(Optional::stream).min(Comparator.comparingInt(Plan::total));
    }

    /** First departure at one of the stops that leaves no earlier than {@code readyAt} minutes from now. */
    private static Optional<Departure> next(List<Departure> live, Set<Integer> stopIds, Set<String> lines, int readyAt) {
        return live.stream()
                .filter(d -> stopIds.contains(d.stopId()) && lines.contains(d.line()) && d.countdown() >= readyAt)
                .min(Comparator.comparingInt(Departure::countdown));
    }

    private static List<Departure> append(List<Departure> legs, Departure next) {
        List<Departure> copy = new ArrayList<>(legs);
        copy.add(next);
        return List.copyOf(copy);
    }

    private static String clock(ZonedDateTime now, int minutes) {
        return now.plusMinutes(minutes).format(HH_MM);
    }
}
