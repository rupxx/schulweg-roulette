package at.spengergasse.transit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.Instant;

@Entity
@Table(name = "delay_record",
        uniqueConstraints = @UniqueConstraint(columnNames = {"line_name", "direction", "planned_time"}))
public class DelayRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 16)
    private String lineName;

    @Column(nullable = false, length = 128)
    private String direction;

    @Column(nullable = false)
    private Instant plannedTime;

    @Column(nullable = false)
    private int maxDelayMinutes;

    @Column(nullable = false)
    private Instant recordedAt;

    protected DelayRecord() {
    }

    public DelayRecord(String lineName, String direction, Instant plannedTime, int maxDelayMinutes, Instant recordedAt) {
        this.lineName = lineName;
        this.direction = direction;
        this.plannedTime = plannedTime;
        this.maxDelayMinutes = maxDelayMinutes;
        this.recordedAt = recordedAt;
    }

    /** Returns true if the stored delay was raised. */
    public boolean raiseDelay(int delayMinutes, Instant now) {
        if (delayMinutes <= maxDelayMinutes) {
            return false;
        }
        maxDelayMinutes = delayMinutes;
        recordedAt = now;
        return true;
    }

    public Long getId() {
        return id;
    }

    public String getLineName() {
        return lineName;
    }

    public String getDirection() {
        return direction;
    }

    public Instant getPlannedTime() {
        return plannedTime;
    }

    public int getMaxDelayMinutes() {
        return maxDelayMinutes;
    }

    public Instant getRecordedAt() {
        return recordedAt;
    }
}
