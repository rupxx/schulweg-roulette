package at.spengergasse.transit;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.PropertiesLoaderUtils;

import java.io.IOException;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class SchoolCalendarTest {

    private final SchoolCalendar calendar = new SchoolCalendar(List.of("2026-12-24..2027-01-06", "2027-05-17"));

    @Test
    void weekdaysAreSchoolDays() {
        assertThat(calendar.isSchoolDay(LocalDate.of(2026, 12, 9))).isTrue();    // Wednesday
        assertThat(calendar.isSchoolDay(LocalDate.of(2026, 12, 12))).isFalse();  // Saturday
    }

    @Test
    void holidaysIncludeBothEnds() {
        assertThat(calendar.isSchoolDay(LocalDate.of(2026, 12, 23))).isTrue();
        assertThat(calendar.isSchoolDay(LocalDate.of(2026, 12, 24))).isFalse();
        assertThat(calendar.isSchoolDay(LocalDate.of(2027, 1, 6))).isFalse();
        assertThat(calendar.isSchoolDay(LocalDate.of(2027, 1, 7))).isTrue();
        assertThat(calendar.isSchoolDay(LocalDate.of(2027, 5, 17))).isFalse();   // single day
    }

    @Test
    void knowsWhenTheHolidaysEndAndSchoolStartsAgain() {
        assertThat(calendar.holidayEnd(LocalDate.of(2026, 12, 28))).contains(LocalDate.of(2027, 1, 6));
        assertThat(calendar.holidayEnd(LocalDate.of(2026, 12, 9))).isEmpty();
        assertThat(calendar.nextSchoolDay(LocalDate.of(2026, 12, 28))).isEqualTo(LocalDate.of(2027, 1, 7));
        assertThat(calendar.nextSchoolDay(LocalDate.of(2026, 12, 11))).isEqualTo(LocalDate.of(2026, 12, 14));  // Friday -> Monday
    }

    @Test
    void theConfiguredHolidaysIncludeThePublicHolidaysInMay() throws IOException {
        String configured = PropertiesLoaderUtils.loadProperties(new ClassPathResource("application.properties"))
                .getProperty("transit.school-holidays");
        SchoolCalendar viennese = new SchoolCalendar(List.of(configured.split(",")));

        assertThat(viennese.isSchoolDay(LocalDate.of(2027, 5, 6))).isFalse();    // Ascension Day
        assertThat(viennese.isSchoolDay(LocalDate.of(2027, 5, 27))).isFalse();   // Corpus Christi
        assertThat(viennese.isSchoolDay(LocalDate.of(2027, 5, 28))).isTrue();
    }
}
