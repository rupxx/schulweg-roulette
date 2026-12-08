package at.spengergasse.transit;

import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class OebbClientTest {

    private static final ZonedDateTime NOW = ZonedDateTime.of(2026, 12, 8, 20, 4, 30, 0, ZoneId.of("Europe/Vienna"));

    private static List<Departure> parseSample() throws Exception {
        try (InputStream in = OebbClientTest.class.getResourceAsStream("/oebb-sample.txt")) {
            return OebbClient.parse(new String(in.readAllBytes(), StandardCharsets.ISO_8859_1), "Matzleinsdorfer Platz S", NOW);
        }
    }

    @Test
    void parsesTrainsWithRealtimeDelaysAndSkipsCancellations() throws Exception {
        List<Departure> deps = parseSample();

        assertThat(deps).extracting(Departure::line).containsExactly("S80", "S1", "S80", "CJX9");

        Departure s80 = deps.getFirst();
        assertThat(s80.towards()).isEqualTo("Wr.Neustadt Hbf");
        assertThat(s80.stop()).isEqualTo("Matzleinsdorfer Platz S");
        assertThat(s80.delayMinutes()).isEqualTo(3);
        assertThat(s80.countdown()).isEqualTo(3);          // real 20:08, now 20:04:30
        assertThat(deps.get(1).delayMinutes()).isZero();    // no realtime info
    }

    @Test
    void cleansDestinationMarkupAndHandlesDelaysPastMidnight() throws Exception {
        List<Departure> deps = parseSample();

        assertThat(deps.get(2).towards()).isEqualTo("Mödling");
        assertThat(deps.get(3).delayMinutes()).isEqualTo(4);  // 23:58 -> 00:02 next day
    }

    @Test
    void rejectsGarbage() {
        assertThatThrownBy(() -> OebbClient.parse("<html>maintenance</html>", "x", NOW))
                .isInstanceOf(IllegalStateException.class);
    }
}
