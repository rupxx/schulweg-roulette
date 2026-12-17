package at.spengergasse.transit;

import at.spengergasse.transit.CommutePlanner.RouteRecommendation;
import at.spengergasse.transit.CommutePlanner.Step;
import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static at.spengergasse.transit.CommutePlanner.ARBEITERGASSE_59A;
import static at.spengergasse.transit.CommutePlanner.GUMPENDORFER_STRASSE_TRAM;
import static at.spengergasse.transit.CommutePlanner.MARTINSTRASSE_TRAM;
import static at.spengergasse.transit.CommutePlanner.MICHELBEUERN_U6;
import static at.spengergasse.transit.CommutePlanner.WAEHRINGER_STRASSE_U6;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class CommutePlannerTest {

    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 12, 9, 7, 20, 0, 0, ZoneId.of("Europe/Vienna"));

    // walk 9 to Michelbeuern, 3 to Martinstraße, 4 from Reinprechtsdorfer Str., 8 from Matzleinsdorfer Platz
    private final CommutePlanner planner = new CommutePlanner(9, 3, 4, 8, LocalTime.of(6, 0), LocalTime.of(8, 0), new SchoolCalendar(List.of("2026-12-24..2027-01-06")));

    private static Departure dep(String line, int stopId, int countdown) {
        return dep(line, stopId, countdown, 0);
    }

    private static Departure dep(String line, int stopId, int countdown, int delay) {
        return new Departure(line, "towards", "stop " + stopId, stopId, countdown, delay, OffsetDateTime.now());
    }

    @Test
    void chainsU6TramAndBusTakingTheFirstReachableDepartureAtEachStop() {
        RouteRecommendation r = planner.plan(NOW, List.of(
                dep("U6", MICHELBEUERN_U6, 7),                 // can't reach it: 9 min walk
                dep("U6", MICHELBEUERN_U6, 10),                // at Gumpendorfer Str. tram stop after 10+9+2 = 21
                dep("6", GUMPENDORFER_STRASSE_TRAM, 20),       // leaves before we get there
                dep("18", GUMPENDORFER_STRASSE_TRAM, 22),      // at the 59A stop after 22+4+1 = 27
                dep("59A", ARBEITERGASSE_59A, 28)));           // school at 28+3+4 = 35

        assertThat(r.directU6Minutes()).isEqualTo(35);
        assertThat(r.directU6Route()).isEqualTo("U6 → 18 → 59A");
        assertThat(r.recommended()).isEqualTo("Michelbeuern U6 → 18 → 59A (~35 min)");
        assertThat(r.leaveInMinutes()).isEqualTo(1);
        assertThat(r.arrivalTime()).isEqualTo("07:55");
        assertThat(r.steps()).extracting(Step::line, Step::time)
                .containsExactly(tuple("U6", "07:30"), tuple("18", "07:42"), tuple("59A", "07:48"));
    }

    @Test
    void tellsWhetherIMakeItByEightAndHowLongICanStillWait() {
        RouteRecommendation r = planner.plan(NOW, List.of(
                dep("U6", MICHELBEUERN_U6, 10),                // school at 07:55
                dep("U6", MICHELBEUERN_U6, 14),                // school at 08:01, too late
                dep("18", GUMPENDORFER_STRASSE_TRAM, 22),
                dep("18", GUMPENDORFER_STRASSE_TRAM, 26),
                dep("59A", ARBEITERGASSE_59A, 28),
                dep("59A", ARBEITERGASSE_59A, 34)));

        assertThat(r.onTime().makesIt()).isTrue();
        assertThat(r.onTime().spareMinutes()).isEqualTo(5);
        assertThat(r.onTime().latestLeaveInMinutes()).isEqualTo(1);
        assertThat(r.onTime().latestLeaveTime()).isEqualTo("07:21");
    }

    @Test
    void noOnTimeCheckAfterSchoolStarted() {
        RouteRecommendation r = planner.plan(NOW.withHour(9), List.of(
                dep("U6", MICHELBEUERN_U6, 10),
                dep("18", GUMPENDORFER_STRASSE_TRAM, 22)));

        assertThat(r.recommended()).isNotBlank();
        assertThat(r.onTime()).isNull();
    }

    @Test
    void noOnTimeCheckAtNight() {
        RouteRecommendation r = planner.plan(NOW.withHour(5).withMinute(59), List.of(
                dep("U6", MICHELBEUERN_U6, 10),
                dep("18", GUMPENDORFER_STRASSE_TRAM, 22)));

        assertThat(r.recommended()).isNotBlank();
        assertThat(r.onTime()).isNull();
    }

    @Test
    void noOnTimeCheckInTheHolidays() {
        RouteRecommendation r = planner.plan(NOW.withDayOfMonth(28), List.of(   // Monday in the Christmas holidays
                dep("U6", MICHELBEUERN_U6, 10),
                dep("18", GUMPENDORFER_STRASSE_TRAM, 22)));

        assertThat(r.recommended()).isNotBlank();
        assertThat(r.onTime()).isNull();
    }

    @Test
    void ridesOnToMatzleinsdorferPlatzWhenThe59AIsTooLate() {
        RouteRecommendation r = planner.plan(NOW, List.of(
                dep("U6", MICHELBEUERN_U6, 10),
                dep("6", GUMPENDORFER_STRASSE_TRAM, 21),
                dep("59A", ARBEITERGASSE_59A, 40)));          // bus: 40+3+4 = 47; staying on: 21+8+8 = 37

        assertThat(r.directU6Minutes()).isEqualTo(37);
        assertThat(r.directU6Route()).isEqualTo("U6 → 6 to Matzleinsdorfer Pl.");
    }

    @Test
    void picksThe4041RouteWhenItCatchesAnEarlierConnection() {
        RouteRecommendation r = planner.plan(NOW, List.of(
                dep("U6", MICHELBEUERN_U6, 14),                // A: Gumpendorfer ready at 25
                dep("41", MARTINSTRASSE_TRAM, 3),              // B: at the U6 platform after 3+3+3 = 9
                dep("U6", WAEHRINGER_STRASSE_U6, 9),           // B: Gumpendorfer ready at 9+11+2 = 22
                dep("18", GUMPENDORFER_STRASSE_TRAM, 22),      // only B makes this one
                dep("6", GUMPENDORFER_STRASSE_TRAM, 32),       // A has to wait for this
                dep("59A", ARBEITERGASSE_59A, 27),
                dep("59A", ARBEITERGASSE_59A, 37, 2)));

        assertThat(r.via4041Minutes()).isEqualTo(27 + 3 + 4);
        assertThat(r.directU6Minutes()).isEqualTo(37 + 3 + 4);
        assertThat(r.recommended()).isEqualTo("Martinstraße 41 → U6 → 18 → 59A (~34 min)");
        assertThat(r.leaveInMinutes()).isZero();
        assertThat(r.warnings()).isEmpty();                   // the late 59A is on route A, not the recommended one
    }

    @Test
    void warnsAboutDelaysOnTheRecommendedConnection() {
        RouteRecommendation r = planner.plan(NOW, List.of(
                dep("U6", MICHELBEUERN_U6, 10, 3),
                dep("18", GUMPENDORFER_STRASSE_TRAM, 22, 4)));

        assertThat(r.tram618Delay()).isEqualTo(4);
        assertThat(r.warnings()).containsExactly(
                "No connection via 40/41 Martinstraße in the live feed",
                "U6 at stop 4605 +3 min late",
                "18 at stop 396 +4 min late");
    }

    @Test
    void handlesMissingLiveData() {
        RouteRecommendation r = planner.plan(NOW, List.of(dep("U6", MICHELBEUERN_U6, 10)));   // no tram after it

        assertThat(r.recommended()).isEqualTo("No connection in the live feed right now");
        assertThat(r.directU6Minutes()).isNull();
        assertThat(r.via4041Minutes()).isNull();
        assertThat(r.leaveInMinutes()).isNull();
        assertThat(r.steps()).isEmpty();
        assertThat(r.warnings()).hasSize(2);
    }

    @Test
    void tieGoesToTheDirectRoute() {
        RouteRecommendation r = planner.plan(NOW, List.of(
                dep("U6", MICHELBEUERN_U6, 9),
                dep("40", MARTINSTRASSE_TRAM, 3),
                dep("U6", WAEHRINGER_STRASSE_U6, 9),
                dep("6", GUMPENDORFER_STRASSE_TRAM, 22)));

        assertThat(r.directU6Minutes()).isEqualTo(r.via4041Minutes());
        assertThat(r.recommended()).startsWith("Michelbeuern U6");
    }
}
