package at.spengergasse.transit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(SummaryController.class)
@Import({CommutePlanner.class, HomePlanner.class, SchoolCalendar.class})
class SummaryControllerTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    SummaryController controller;

    @MockitoBean
    LiveDepartures live;

    @MockitoBean
    WeekLeaderboard weekLeaderboard;

    @MockitoBean
    DisruptionClient disruptions;

    private static Departure dep(String line, int stopId, int countdown, int delay) {
        return new Departure(line, "towards", "stop", stopId, countdown, delay, OffsetDateTime.now());
    }

    @Test
    void summaryCombinesLiveDataAndLeaderboard() throws Exception {
        when(live.fetch()).thenReturn(List.of(
                dep("U6", 4605, 10, 0),
                dep("40", 146, 4, 0),              // no U6 at Währinger Str. after it, so no route B
                dep("6", 396, 21, 2),
                dep("59A", 1696, 26, 0),           // past the 25 min board window
                dep("12A", 3150, 6, 0),       // Spengergasse: near-school board only
                dep("U4", 4417, 5, 0),        // Pilgramgasse: only on the way home, not near school
                dep("S80", 0, 8, 1)));        // ÖBB train
        when(weekLeaderboard.get()).thenReturn(List.of(new LineStats("59A", 4.21, 12L, 9)));

        mvc.perform(get("/api/summary").header("Origin", "https://example.org"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "*"))
                .andExpect(jsonPath("$.recommendedRoute.recommended").value("Michelbeuern U6 → 6 → 59A (~35 min)"))
                .andExpect(jsonPath("$.recommendedRoute.directU6Minutes").value(35))
                .andExpect(jsonPath("$.recommendedRoute.via4041Minutes").doesNotExist())
                .andExpect(jsonPath("$.recommendedRoute.steps.length()").value(3))
                .andExpect(jsonPath("$.recommendedRoute.tram618Delay").value(2))
                .andExpect(jsonPath("$.worstLineOfWeek").value("59A (+4.2m avg)"))
                .andExpect(jsonPath("$.leaderboard[0].delayedTrips").value(12))
                .andExpect(jsonPath("$.departures.length()").value(3))
                .andExpect(jsonPath("$.departures[0].line").value("40"))
                .andExpect(jsonPath("$.nearSchool.length()").value(1))
                .andExpect(jsonPath("$.nearSchool[0].rows[0].line").value("S80"))
                .andExpect(jsonPath("$.nearSchool[0].rows[1].countdowns[0]").value(6))
                .andExpect(jsonPath("$.disruptions").isEmpty())
                .andExpect(jsonPath("$.disruptionLines[0]").value("U6"))
                .andExpect(jsonPath("$.liveDataAvailable").value(true));
    }

    @Test
    void unreachableDisruptionInfoIsNotAnAllClear() throws Exception {
        when(live.fetch()).thenReturn(List.of());
        when(disruptions.current()).thenThrow(new IllegalStateException("timeout"));
        when(weekLeaderboard.get()).thenReturn(List.of());

        mvc.perform(get("/api/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.disruptions").doesNotExist());
    }

    @Test
    void summaryDegradesGracefullyWhenApiIsDown() throws Exception {
        when(live.fetch()).thenThrow(new IllegalStateException("timeout"));
        when(weekLeaderboard.get()).thenReturn(List.of());

        mvc.perform(get("/api/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.liveDataAvailable").value(false))
                .andExpect(jsonPath("$.departures").isEmpty())
                .andExpect(jsonPath("$.nearSchool").isEmpty())
                .andExpect(jsonPath("$.worstLineOfWeek").value("No delays logged yet"))
                .andExpect(jsonPath("$.recommendedRoute.recommended").value("No connection in the live feed right now"));
    }

    @Test
    void departuresStillWorkWithoutTheDatabase() throws Exception {
        when(live.fetch()).thenReturn(List.of(dep("U6", 4605, 10, 0)));
        when(weekLeaderboard.get()).thenThrow(new IllegalStateException("no connection"));

        mvc.perform(get("/api/summary"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.departures[0].line").value("U6"))
                .andExpect(jsonPath("$.leaderboard").doesNotExist())
                .andExpect(jsonPath("$.worstLineOfWeek").value("not available right now"));
    }

    private static ZonedDateTime at(int year, int month, int day, int hour) {
        return ZonedDateTime.of(year, month, day, hour, 0, 0, 0, ZoneId.of("Europe/Vienna"));
    }

    @Test
    void schoolStatusCoversMorningsAfternoonsWeekendsAndHolidays() {
        assertThat(controller.school(at(2026, 12, 9, 7)))      // Wednesday morning
                .isEqualTo(new SummaryController.School(true, null, null, "06:00", "08:00", false, true, "2026-12-10"));
        assertThat(controller.school(at(2026, 12, 9, 2)).beforeCheck()).isTrue();    // the night before
        assertThat(controller.school(at(2026, 12, 9, 15)).beforeStart()).isFalse();
        assertThat(controller.school(at(2026, 12, 12, 10)))    // Saturday
                .isEqualTo(new SummaryController.School(false, "weekend", null, "06:00", "08:00", false, false, "2026-12-14"));
        assertThat(controller.school(at(2026, 12, 27, 10)))    // Sunday in the Christmas holidays
                .isEqualTo(new SummaryController.School(false, "holidays", "2027-01-06", "06:00", "08:00", false, false, "2027-01-07"));
    }
}
