package at.spengergasse.transit;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

public interface RouteSampleRepository extends JpaRepository<RouteSample, Long> {

    List<RouteSample> findBySampledAtGreaterThanEqualOrderBySampledAt(Instant since);

    @Transactional
    @Modifying
    @Query("delete from RouteSample s where s.sampledAt < :cutoff")
    int deleteOlderThan(Instant cutoff);
}
