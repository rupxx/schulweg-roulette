package at.spengergasse.transit;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;
import org.springframework.scheduling.support.CronExpression;

import java.io.IOException;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class CollectorScheduleTest {

    private static CronExpression schedule() throws IOException {
        var properties = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"));
        return CronExpression.parse(properties.getProperty("transit.collector.cron"));
    }

    @Test
    void runsEveryThreeMinutesDuringTheSchoolDay() throws IOException {
        // Tuesday 2026-12-08
        assertThat(schedule().next(LocalDateTime.of(2026, 12, 8, 7, 31))).isEqualTo(LocalDateTime.of(2026, 12, 8, 7, 33));
        assertThat(schedule().next(LocalDateTime.of(2026, 12, 8, 5, 0))).isEqualTo(LocalDateTime.of(2026, 12, 8, 6, 0));
    }

    @Test
    void sleepsAtNightAndOverTheWeekend() throws IOException {
        // Tuesday evening -> Wednesday morning
        assertThat(schedule().next(LocalDateTime.of(2026, 12, 8, 18, 57))).isEqualTo(LocalDateTime.of(2026, 12, 9, 6, 0));
        // Friday evening -> Monday morning
        assertThat(schedule().next(LocalDateTime.of(2026, 12, 11, 19, 0))).isEqualTo(LocalDateTime.of(2026, 12, 14, 6, 0));
    }
}
