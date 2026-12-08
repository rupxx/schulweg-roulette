package at.spengergasse.transit;

public record LineStats(String line, Double avgDelay, Long delayedTrips, Integer worstSingleDelay) {

    public LineStats {
        avgDelay = Math.round(avgDelay * 10) / 10.0;
    }
}
