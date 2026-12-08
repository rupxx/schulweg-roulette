package at.spengergasse.transit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DelayRecordRepository extends JpaRepository<DelayRecord, Long> {

    Optional<DelayRecord> findByLineNameAndDirectionAndPlannedTime(String lineName, String direction, Instant plannedTime);

    @Query("""
            select new at.spengergasse.transit.LineStats(
                d.lineName, avg(d.maxDelayMinutes), count(d), max(d.maxDelayMinutes))
            from DelayRecord d
            where d.plannedTime >= :since
            group by d.lineName
            order by avg(d.maxDelayMinutes) desc, count(d) desc
            """)
    List<LineStats> leaderboard(Instant since);

    @Transactional
    @Modifying
    @Query("delete from DelayRecord d where d.plannedTime < :cutoff")
    int deleteOlderThan(Instant cutoff);
}
