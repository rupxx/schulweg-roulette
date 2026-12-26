package at.spengergasse.transit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.Instant;

/**
 * How long each route would have taken at one moment, in minutes from then. {@code null} when a route had no
 * connection in the live feed. Routes C and D only exist on the way home.
 */
@Entity
@Table(name = "route_sample", indexes = @Index(columnList = "sampled_at"))
public class RouteSample {

    public static final String TO_SCHOOL = "school";
    public static final String HOME = "home";

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Instant sampledAt;

    @Column(nullable = false, length = 8)
    private String direction;

    @Column(name = "route_a")
    private Integer routeA;

    @Column(name = "route_b")
    private Integer routeB;

    @Column(name = "route_c")
    private Integer routeC;

    @Column(name = "route_d")
    private Integer routeD;

    protected RouteSample() {
    }

    public RouteSample(Instant sampledAt, String direction, Integer routeA, Integer routeB, Integer routeC, Integer routeD) {
        this.sampledAt = sampledAt;
        this.direction = direction;
        this.routeA = routeA;
        this.routeB = routeB;
        this.routeC = routeC;
        this.routeD = routeD;
    }

    public Long getId() {
        return id;
    }

    public Instant getSampledAt() {
        return sampledAt;
    }

    public String getDirection() {
        return direction;
    }

    public Integer getRouteA() {
        return routeA;
    }

    public Integer getRouteB() {
        return routeB;
    }

    public Integer getRouteC() {
        return routeC;
    }

    public Integer getRouteD() {
        return routeD;
    }
}
