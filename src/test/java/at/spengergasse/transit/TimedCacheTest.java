package at.spengergasse.transit;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TimedCacheTest {

    private static final Instant NOW = Instant.parse("2026-12-26T12:00:00Z");

    private final TimedCache<String> cache = new TimedCache<>(Duration.ofSeconds(20), Duration.ofSeconds(60));
    private final AtomicInteger requests = new AtomicInteger();

    private String answer() {
        return "answer " + requests.incrementAndGet();
    }

    private String fail() {
        requests.incrementAndGet();
        throw new IllegalStateException("timeout");
    }

    @Test
    void keepsAnAnswerForAWhile() {
        assertThat(cache.get(this::answer, NOW)).isEqualTo("answer 1");
        assertThat(cache.get(this::answer, NOW.plusSeconds(19))).isEqualTo("answer 1");
        assertThat(cache.get(this::answer, NOW.plusSeconds(20))).isEqualTo("answer 2");
    }

    @Test
    void doesNotAskAServiceAgainRightAfterItFailed() {
        assertThatThrownBy(() -> cache.get(this::fail, NOW)).hasMessage("timeout");
        assertThatThrownBy(() -> cache.get(this::answer, NOW.plusSeconds(59))).hasMessage("timeout");
        assertThat(requests).hasValue(1);

        assertThat(cache.get(this::answer, NOW.plusSeconds(60))).isEqualTo("answer 2");
    }

    @Test
    void aFailureReplacesTheOldAnswer() {
        cache.get(this::answer, NOW);
        assertThatThrownBy(() -> cache.get(this::fail, NOW.plusSeconds(20))).hasMessage("timeout");
    }
}
