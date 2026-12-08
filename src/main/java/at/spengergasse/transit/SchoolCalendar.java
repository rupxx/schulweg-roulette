package at.spengergasse.transit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;

/** Weekdays minus the Viennese school holidays (configured as "from..to" ranges). */
@Component
public class SchoolCalendar {

    private record Range(LocalDate from, LocalDate to) {
    }

    private final List<Range> holidays;

    public SchoolCalendar(@Value("${transit.school-holidays}") List<String> holidays) {
        this.holidays = holidays.stream().map(SchoolCalendar::range).toList();
    }

    public boolean isSchoolDay(LocalDate day) {
        if (day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY) {
            return false;
        }
        return holidays.stream().noneMatch(h -> !day.isBefore(h.from()) && !day.isAfter(h.to()));
    }

    private static Range range(String text) {
        String[] parts = text.trim().split("\\.\\.");
        LocalDate from = LocalDate.parse(parts[0].trim());
        return new Range(from, parts.length > 1 ? LocalDate.parse(parts[1].trim()) : from);
    }
}
