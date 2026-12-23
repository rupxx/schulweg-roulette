package at.spengergasse.transit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.ArgumentCaptor.forClass;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(StatsController.class)
class StatsControllerTest {

    @Autowired
    MockMvc mvc;

    @MockitoBean
    DelayRecordRepository repository;

    @Test
    void leaderboardForTheLastMonth() throws Exception {
        when(repository.leaderboard(any())).thenReturn(List.of(new LineStats("59A", 3.94, 40L, 12)));

        mvc.perform(get("/api/stats").param("days", "30"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days").value(30))
                .andExpect(jsonPath("$.leaderboard[0].line").value("59A"))
                .andExpect(jsonPath("$.leaderboard[0].avgDelay").value(3.9));

        var since = forClass(Instant.class);
        verify(repository).leaderboard(since.capture());
        assertThat(Duration.between(since.getValue(), Instant.now()).toDays()).isEqualTo(30);
    }

    @Test
    void heatmapForAllMyLinesOrJustOne() throws Exception {
        Instant mondayMorning = LocalDateTime.parse("2026-12-07T07:20").atZone(ZoneId.of("Europe/Vienna")).toInstant();
        when(repository.leaderboard(any())).thenReturn(List.of());
        when(repository.delaysSince(any(), any())).thenReturn(List.of(new DelayPoint("59A", mondayMorning, 4)));

        mvc.perform(get("/api/stats"))
                .andExpect(jsonPath("$.myLines[0]").value("U6"))
                .andExpect(jsonPath("$.heatmapLine").doesNotExist())
                .andExpect(jsonPath("$.heatmap[0].weekday").value(1))
                .andExpect(jsonPath("$.heatmap[0].hour").value(7))
                .andExpect(jsonPath("$.heatmap[0].avgDelay").value(4.0))
                .andExpect(jsonPath("$.heatmap[0].delayedTrips").value(1));
        mvc.perform(get("/api/stats").param("line", "59A"))
                .andExpect(jsonPath("$.heatmapLine").value("59A"));

        var lines = forClass(Collection.class);
        verify(repository, times(2)).delaysSince(any(), lines.capture());
        assertThat(lines.getAllValues().get(0)).contains("U6", "59A", "40");
        assertThat(lines.getAllValues().get(1)).containsExactly("59A");
    }

    @Test
    void periodDefaultsToAWeekAndStaysWithinTheStoredMonth() throws Exception {
        when(repository.leaderboard(any())).thenReturn(List.of());

        mvc.perform(get("/api/stats")).andExpect(jsonPath("$.days").value(7));
        mvc.perform(get("/api/stats").param("days", "365")).andExpect(jsonPath("$.days").value(30));
        mvc.perform(get("/api/stats").param("days", "0")).andExpect(jsonPath("$.days").value(1));
    }
}
