package at.spengergasse.transit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class WienerLinienClientTest {

    private List<Departure> parseSample() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/monitor-sample.json")) {
            return WienerLinienClient.parse(new ObjectMapper().readTree(in));
        }
    }

    @Test
    void parsesDeparturesAndSkipsEntriesWithoutCountdown() throws Exception {
        List<Departure> deps = parseSample();

        assertThat(deps).hasSize(4);
        assertThat(deps.getFirst()).isEqualTo(new Departure("U6", "Siebenhirten", "Michelbeuern - AKH", 4605, 2, 2,
                OffsetDateTime.of(2026, 12, 8, 15, 35, 30, 0, ZoneOffset.ofHours(1))));
    }

    @Test
    void earlyAndMissingRealtimeMeanNoDelay() throws Exception {
        List<Departure> deps = parseSample();

        assertThat(deps.get(1).delayMinutes()).isZero();          // 30s early
        assertThat(deps.get(2).delayMinutes()).isZero();          // no timeReal
        assertThat(deps.get(2).stop()).isEqualTo("Reinprechtsdorfer Straße / Arbeitergasse");
    }

    @Test
    void vehicleOverridesLineName() throws Exception {
        Departure tram = parseSample().get(3);

        assertThat(tram.line()).isEqualTo("41");
        assertThat(tram.delayMinutes()).isEqualTo(5);             // 5m10s truncates to 5
    }
}
