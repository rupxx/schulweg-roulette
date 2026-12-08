package at.spengergasse.transit;

import java.time.OffsetDateTime;

public record Departure(
        String line,
        String towards,
        String stop,
        int stopId,
        int countdown,
        int delayMinutes,
        OffsetDateTime plannedTime) {
}
