package at.spengergasse.transit;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** Weekdays minus the Viennese school holidays (configured as "from..to" ranges). */
@Component
public class SchoolCalendar {

    private record Range(LocalDate from, LocalDate to) {

        boolean contains(LocalDate day) {
            return !day.isBefore(from) && !day.isAfter(to);
        }
    }

    private final List<Range> holidays;

    public SchoolCalendar(@Value("${transit.school-holidays}") List<String> holidays) {
        this.holidays = holidays.stream().map(SchoolCalendar::range).toList();
    }

    public boolean isSchoolDay(LocalDate day) {
        return !isWeekend(day) && holidayEnd(day).isEmpty();
    }

    private static boolean isWeekend(LocalDate day) {
        return day.getDayOfWeek() == DayOfWeek.SATURDAY || day.getDayOfWeek() == DayOfWeek.SUNDAY;
    }

    /** Last day of the holidays {@code day} falls into, if any. */
    public Optional<LocalDate> holidayEnd(LocalDate day) {
        return holidays.stream().filter(h -> h.contains(day)).map(Range::to).findFirst();
    }

    /** First school day after {@code day}. */
    public LocalDate nextSchoolDay(LocalDate day) {
        LocalDate next = day.plusDays(1);
        while (!isSchoolDay(next)) {
            next = next.plusDays(1);
        }
        return next;
    }

    private static Range range(String text) {
        String[] parts = text.trim().split("\\.\\.");
        LocalDate from = LocalDate.parse(parts[0].trim());
        return new Range(from, parts.length > 1 ? LocalDate.parse(parts[1].trim()) : from);
    }
}
