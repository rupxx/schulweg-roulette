package at.spengergasse.transit;

import java.time.Instant;

/** One delayed trip, just what the heatmap needs. */
public record DelayPoint(String line, Instant plannedTime, int delayMinutes) {
}
