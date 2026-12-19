package at.spengergasse.transit;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@DataJpaTest
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class DelayCollectorTest {

    @Autowired
    DelayRecordRepository repository;

    @Autowired
    PlatformTransactionManager txManager;

    DelayCollector collector;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
        collector = new DelayCollector(null, repository, new TransactionTemplate(txManager), new SchoolCalendar(List.of()));
    }

    private static Departure dep(String line, OffsetDateTime planned, int delay) {
        return new Departure(line, "Schottentor U", "Martinstraße", 146, 5, delay, planned);
    }

    @Test
    void storesOnlyDelayedTripsAndKeepsTheMaximum() {
        OffsetDateTime planned = OffsetDateTime.now(ZoneOffset.ofHours(1)).withNano(0);

        assertThat(collector.record(List.of(dep("40", planned, 2), dep("41", planned, 0)))).isEqualTo(1);
        assertThat(collector.record(List.of(dep("40", planned, 5)))).isEqualTo(1);
        assertThat(collector.record(List.of(dep("40", planned, 3)))).isZero();

        List<DelayRecord> all = repository.findAll();
        assertThat(all).hasSize(1);
        assertThat(all.getFirst().getLineName()).isEqualTo("40");
        assertThat(all.getFirst().getMaxDelayMinutes()).isEqualTo(5);
    }

    @Test
    void leaderboardRanksByAverageDelayOverTheLastWeek() {
        Instant now = Instant.now();
        repository.saveAll(List.of(
                new DelayRecord("59A", "Oper", now.minus(Duration.ofHours(1)), 6, now),
                new DelayRecord("59A", "Oper", now.minus(Duration.ofHours(2)), 3, now),
                new DelayRecord("U6", "Siebenhirten", now.minus(Duration.ofHours(1)), 2, now),
                new DelayRecord("U6", "Siebenhirten", now.minus(Duration.ofDays(9)), 30, now)));

        List<LineStats> board = repository.leaderboard(now.minus(Duration.ofDays(7)));

        assertThat(board).containsExactly(
                new LineStats("59A", 4.5, 2L, 6),
                new LineStats("U6", 2.0, 1L, 2));
    }

    @Test
    void delaysForTheHeatmapOnlyCoverTheChosenLinesAndPeriod() {
        Instant now = Instant.now();
        repository.saveAll(List.of(
                new DelayRecord("59A", "Oper", now.minus(Duration.ofHours(1)), 6, now),
                new DelayRecord("12A", "Eichenstraße", now.minus(Duration.ofHours(1)), 3, now),
                new DelayRecord("U6", "Siebenhirten", now.minus(Duration.ofDays(9)), 30, now)));

        assertThat(repository.delaysSince(now.minus(Duration.ofDays(7)), List.of("59A", "U6")))
                .extracting(DelayPoint::line, DelayPoint::delayMinutes)
                .containsExactly(tuple("59A", 6));
    }

    @Test
    void purgeRemovesOldRecords() {
        Instant now = Instant.now();
        repository.saveAll(List.of(
                new DelayRecord("18", "Stadion U", now.minus(Duration.ofDays(40)), 4, now),
                new DelayRecord("18", "Stadion U", now.minus(Duration.ofDays(1)), 4, now)));

        collector.purgeOldRecords();

        assertThat(repository.count()).isEqualTo(1);
    }
}
