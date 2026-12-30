package at.spengergasse.transit;

import org.junit.jupiter.api.Test;

import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RouteSamplerTest {

    private static final ZonedDateTime WEDNESDAY = ZonedDateTime.of(2026, 12, 9, 7, 0, 0, 0, ZoneId.of("Europe/Vienna"));

    private final SchoolCalendar calendar = new SchoolCalendar(List.of());
    private final RouteSampler sampler = new RouteSampler(null,
            new CommutePlanner(10, 5, 6, 10, LocalTime.of(6, 0), LocalTime.of(8, 0), calendar),
            new HomePlanner(6, 10, 10, 10, 5, 5, LocalTime.of(8, 0), LocalTime.of(20, 0)),
            null, calendar);

    private static Departure dep(String line, int stopId, int countdown) {
        return new Departure(line, "towards", "stop", stopId, countdown, 0, OffsetDateTime.now());
    }

    @Test
    void beforeSchoolItNotesTheRoutesToSchool() {
        RouteSample sample = sampler.sampleAt(WEDNESDAY, List.of(
                dep("U6", 4605, 10), dep("6", 396, 21), dep("59A", 1696, 26))).orElseThrow();

        assertThat(sample.getDirection()).isEqualTo(RouteSample.TO_SCHOOL);
        assertThat(sample.getSampledAt()).isEqualTo(WEDNESDAY.toInstant());
        assertThat(sample.getRouteA()).isEqualTo(35);
        assertThat(sample.getRouteB()).isNull();
        assertThat(sample.getRouteC()).isNull();
        assertThat(sample.getRouteD()).isNull();
    }

    @Test
    void afterSchoolStartsItNotesTheRoutesHome() {
        RouteSample sample = sampler.sampleAt(WEDNESDAY.withHour(15), List.of(
                dep("59A", HomePlanner.REINPRECHTSDORFER_59A, 7),
                dep("6", HomePlanner.ARBEITERGASSE_TRAM, 13),
                dep("U6", HomePlanner.GUMPENDORFER_STRASSE_U6, 20))).orElseThrow();

        assertThat(sample.getDirection()).isEqualTo(RouteSample.HOME);
        assertThat(sample.getRouteA()).isEqualTo(39);
        assertThat(sample.getRouteB()).isNull();
    }

    @Test
    void nothingToNoteWithoutAnyConnection() {
        assertThat(sampler.sampleAt(WEDNESDAY, List.of())).isEmpty();
        assertThat(sampler.sampleAt(WEDNESDAY.withHour(15), List.of())).isEmpty();
    }
}
