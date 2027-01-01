package at.spengergasse.transit;

import at.spengergasse.transit.HomePlanner.Connection;
import at.spengergasse.transit.HomePlanner.WayHome;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static at.spengergasse.transit.HomePlanner.ARBEITERGASSE_TRAM;
import static at.spengergasse.transit.HomePlanner.GUMPENDORFER_STRASSE_U6;
import static at.spengergasse.transit.HomePlanner.MATZLEINSDORF_TRAM_1;
import static at.spengergasse.transit.HomePlanner.MATZLEINSDORF_TRAM_18;
import static at.spengergasse.transit.HomePlanner.MATZLEINSDORF_TRAM_6;
import static at.spengergasse.transit.HomePlanner.PILGRAMGASSE_U4;
import static at.spengergasse.transit.HomePlanner.REINPRECHTSDORFER_59A;
import static at.spengergasse.transit.HomePlanner.SCHOTTENTOR_TRAM;
import static at.spengergasse.transit.HomePlanner.SPITTELAU_U6;
import static at.spengergasse.transit.HomePlanner.WAEHRINGER_STRASSE_TRAM_40_41;
import static at.spengergasse.transit.HomePlanner.WAEHRINGER_STRASSE_TRAM_42;
import static org.assertj.core.api.Assertions.assertThat;

class HomePlannerTest {

    // walks: 6 min to the 59A, 10 to Matzleinsdorfer Platz, 10 to Pilgramgasse, 10 from Michelbeuern, 5 from Martinstraße, 5 from Johann-Nepomuk-Vogl-Platz
    private final HomePlanner planner = new HomePlanner(6, 10, 10, 10, 5, 5, LocalTime.of(8, 0), LocalTime.of(20, 0));

    private static final ZonedDateTime AFTER_SCHOOL = ZonedDateTime.of(2026, 12, 9, 15, 0, 0, 0, ZoneId.of("Europe/Vienna"));

    private static Departure dep(String line, int stopId, int countdown) {
        return dep(line, stopId, countdown, 0);
    }

    private static Departure dep(String line, int stopId, int countdown, int delay) {
        return new Departure(line, "towards", "stop " + stopId, stopId, countdown, delay, OffsetDateTime.now());
    }

    @Test
    void wayHomeOnlyBetweenSchoolStartAndEightInTheEvening() {
        assertThat(planner.isHomeTime(LocalTime.of(7, 59))).isFalse();
        assertThat(planner.isHomeTime(LocalTime.of(8, 0))).isTrue();
        assertThat(planner.isHomeTime(LocalTime.of(19, 59))).isTrue();
        assertThat(planner.isHomeTime(LocalTime.of(20, 0))).isFalse();
        assertThat(planner.isHomeTime(LocalTime.of(2, 0))).isFalse();

        assertThat(planner.plan(AFTER_SCHOOL.withHour(7), List.of())).isNull();
        assertThat(planner.plan(AFTER_SCHOOL, List.of()).recommended()).isEqualTo("No connection home in the live feed right now");
    }

    @Test
    void routeATakesTheBusTramAndU6ToMichelbeuern() {
        WayHome home = planner.plan(AFTER_SCHOOL, List.of(
                dep("59A", REINPRECHTSDORFER_59A, 5),        // can't make it, 6 min walk
                dep("59A", REINPRECHTSDORFER_59A, 7),
                dep("6", ARBEITERGASSE_TRAM, 12),            // bus arrives at 11, change takes 2
                dep("18", ARBEITERGASSE_TRAM, 13),
                dep("U6", GUMPENDORFER_STRASSE_U6, 20)));    // tram arrives at 17, change takes 2

        assertThat(home.recommended()).isEqualTo("59A → 18 → U6 to Michelbeuern (~39 min)");
        assertThat(home.leaveInMinutes()).isEqualTo(1);
        assertThat(home.leaveTime()).isEqualTo("15:01");
        assertThat(home.arrivalTime()).isEqualTo("15:39");
        assertThat(home.minutes()).isEqualTo(39);
        assertThat(home.travelMinutes()).isEqualTo(38);
        assertThat(home.steps()).extracting(CommutePlanner.Step::time).containsExactly("15:07", "15:13", "15:20");
        assertThat(home.routes()).extracting(HomePlanner.RouteOption::minutes).containsExactly(39, null, null, null);
        assertThat(home.untilTime()).isEqualTo("20:00");
    }

    @Test
    void walkingToMatzleinsdorferPlatzWinsWhenTheBusIsFarOff() {
        WayHome home = planner.plan(AFTER_SCHOOL, List.of(
                dep("59A", REINPRECHTSDORFER_59A, 15),
                dep("6", ARBEITERGASSE_TRAM, 22),
                dep("18", MATZLEINSDORF_TRAM_18, 11),        // at Gumpendorfer Str. at 19, U6 platform at 21
                dep("U6", GUMPENDORFER_STRASSE_U6, 22),
                dep("U6", GUMPENDORFER_STRASSE_U6, 30)));

        assertThat(home.recommended()).isEqualTo("18 → U6 to Michelbeuern (~41 min)");
        assertThat(home.leaveInMinutes()).isEqualTo(1);
    }

    @Test
    void routeBChangesToTheTramAtWaehringerStrasse() {
        WayHome home = planner.plan(AFTER_SCHOOL, List.of(
                dep("59A", REINPRECHTSDORFER_59A, 7),
                dep("6", ARBEITERGASSE_TRAM, 13),
                dep("U6", GUMPENDORFER_STRASSE_U6, 20),      // Michelbeuern 29 + 10 walk = 39
                dep("41", WAEHRINGER_STRASSE_TRAM_40_41, 33), // too early, U6 is there at 31 + 3 to change
                dep("42", WAEHRINGER_STRASSE_TRAM_42, 34)));  // Johann-Nepomuk-Vogl-Platz 38 + 5 walk = 43

        assertThat(home.routes()).extracting(HomePlanner.RouteOption::via)
                .containsExactly("59A → 6 → U6 to Michelbeuern", "59A → 6 → U6 → 42", null, null);
        assertThat(home.routes()).extracting(HomePlanner.RouteOption::minutes).containsExactly(39, 43, null, null);
        assertThat(home.recommended()).startsWith("59A → 6 → U6 to Michelbeuern");
    }

    @Test
    void routeCWithFriendsGoesViaSpittelauAndTakesTheTramWhenThatIsFaster() {
        WayHome home = planner.plan(AFTER_SCHOOL, List.of(
                dep("U4", PILGRAMGASSE_U4, 11),              // Spittelau at 24, U6 platform at 27
                dep("U6", SPITTELAU_U6, 28),                 // Michelbeuern 33 + 10 walk = 43
                dep("40", WAEHRINGER_STRASSE_TRAM_40_41, 34))); // Martinstraße 37 + 5 walk = 42

        assertThat(home.recommended()).isEqualTo("U4 → U6 → 40 (~42 min)");
        assertThat(home.routes().get(2).name()).isEqualTo("U4 Spittelau");
        assertThat(home.leaveInMinutes()).isEqualTo(1);

        WayHome noTram = planner.plan(AFTER_SCHOOL, List.of(
                dep("U4", PILGRAMGASSE_U4, 11),
                dep("U6", SPITTELAU_U6, 28),
                dep("40", WAEHRINGER_STRASSE_TRAM_40_41, 40)));
        assertThat(noTram.recommended()).isEqualTo("U4 → U6 to Michelbeuern (~43 min)");
    }

    @Test
    void nextConnectionsLeaveLaterAndSkipTheOnesThatArriveNoEarlier() {
        WayHome home = planner.plan(AFTER_SCHOOL, List.of(
                dep("59A", REINPRECHTSDORFER_59A, 7),
                dep("59A", REINPRECHTSDORFER_59A, 9),        // same tram and U6 as the bus at 7: shown instead of it
                dep("59A", REINPRECHTSDORFER_59A, 19),
                dep("6", ARBEITERGASSE_TRAM, 16),
                dep("6", ARBEITERGASSE_TRAM, 26),
                dep("U6", GUMPENDORFER_STRASSE_U6, 23),
                dep("U6", GUMPENDORFER_STRASSE_U6, 33)));

        assertThat(home.nextConnections()).extracting(Connection::leaveInMinutes).containsExactly(3, 13);
        Connection first = home.nextConnections().getFirst();
        assertThat(first.leaveTime()).isEqualTo("15:03");
        assertThat(first.arrivalTime()).isEqualTo("15:42");
        assertThat(first.minutes()).isEqualTo(39);
        assertThat(first.lines()).containsExactly("59A", "6", "U6");
        assertThat(first.route()).isEqualTo("U6 Michelbeuern");
        assertThat(home.nextConnections().get(1).arrivalTime()).isEqualTo("15:52");
    }

    @Test
    void routeDTakesTheOneToSchottentorAndTheTramFromThere() {
        WayHome home = planner.plan(AFTER_SCHOOL, List.of(
                dep("1", MATZLEINSDORF_TRAM_1, 12),          // Schottentor at 33, tram platform at 36
                dep("40", SCHOTTENTOR_TRAM, 35),             // too early
                dep("42", SCHOTTENTOR_TRAM, 37)));           // Johann-Nepomuk-Vogl-Platz 48 + 5 walk = 53

        assertThat(home.recommended()).isEqualTo("1 → 42 (~53 min)");
        assertThat(home.routes().get(3).name()).isEqualTo("1 → 40/41/42");
        assertThat(home.leaveInMinutes()).isEqualTo(2);

        WayHome with41 = planner.plan(AFTER_SCHOOL, List.of(
                dep("1", MATZLEINSDORF_TRAM_6, 12),          // the 1 also stops where the 6 does
                dep("41", SCHOTTENTOR_TRAM, 36)));           // Martinstraße 46 + 5 walk = 51
        assertThat(with41.recommended()).isEqualTo("1 → 41 (~51 min)");
    }

    @Test
    void warnsAboutDelaysOnTheWayHome() {
        WayHome home = planner.plan(AFTER_SCHOOL, List.of(
                dep("59A", REINPRECHTSDORFER_59A, 7, 3),
                dep("6", ARBEITERGASSE_TRAM, 13),
                dep("U6", GUMPENDORFER_STRASSE_U6, 20, 1)));

        assertThat(home.warnings()).containsExactly("59A at stop 1687 +3 min late");
    }
}
