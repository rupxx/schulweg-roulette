package at.spengergasse.transit;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class DisruptionClientTest {

    @Test
    void keepsOnlyDisruptionsThatAreStillGoingOn() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/traffic-info-sample.json")) {
            List<Disruption> current = DisruptionClient.parse(new ObjectMapper().readTree(in),
                    OffsetDateTime.parse("2026-12-09T07:30:00+01:00"));

            assertThat(current).extracting(Disruption::title).containsExactly("U6: Polizeieinsatz");
            assertThat(current.getFirst().lines()).containsExactly("U6");
            assertThat(current.getFirst().since()).isEqualTo(OffsetDateTime.parse("2026-12-09T07:02:00+01:00"));
        }
    }
}
