package at.spengergasse.transit;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
class RouteSampleRepositoryTest {

    @Autowired
    RouteSampleRepository repository;

    @Test
    void findsTheSamplesOfThePeriodInTimeOrder() {
        Instant now = Instant.now();
        repository.saveAll(List.of(
                new RouteSample(now.minus(Duration.ofHours(1)), RouteSample.HOME, 38, 41, null, 50),
                new RouteSample(now.minus(Duration.ofHours(3)), RouteSample.TO_SCHOOL, 35, 38, null, null),
                new RouteSample(now.minus(Duration.ofDays(8)), RouteSample.TO_SCHOOL, 30, 31, null, null)));

        assertThat(repository.findBySampledAtGreaterThanEqualOrderBySampledAt(now.minus(Duration.ofDays(7))))
                .extracting(RouteSample::getDirection, RouteSample::getRouteA, RouteSample::getRouteD)
                .containsExactly(tuple("school", 35, null), tuple("home", 38, 50));
    }

    @Test
    void deletesOldSamples() {
        Instant now = Instant.now();
        repository.saveAll(List.of(
                new RouteSample(now.minus(Duration.ofDays(31)), RouteSample.HOME, 38, 41, 44, 49),
                new RouteSample(now.minus(Duration.ofDays(1)), RouteSample.HOME, 38, 41, 44, 49)));

        assertThat(repository.deleteOlderThan(now.minus(Duration.ofDays(30)))).isEqualTo(1);
        assertThat(repository.count()).isEqualTo(1);
    }
}
