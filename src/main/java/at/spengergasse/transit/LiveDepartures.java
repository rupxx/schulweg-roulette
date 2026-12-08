package at.spengergasse.transit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/** Wiener Linien departures plus ÖBB trains. Wiener Linien is required; ÖBB is best-effort. */
@Component
public class LiveDepartures {

    private static final Logger log = LoggerFactory.getLogger(LiveDepartures.class);

    private final WienerLinienClient wienerLinien;
    private final OebbClient oebb;

    public LiveDepartures(WienerLinienClient wienerLinien, OebbClient oebb) {
        this.wienerLinien = wienerLinien;
        this.oebb = oebb;
    }

    public List<Departure> fetch() {
        List<Departure> all = new ArrayList<>(wienerLinien.departures());
        try {
            all.addAll(oebb.departures());
        } catch (RuntimeException e) {
            log.warn("ÖBB trains unavailable: {}", e.getMessage());
        }
        return all;
    }
}
