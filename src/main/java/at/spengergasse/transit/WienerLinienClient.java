package at.spengergasse.transit;

import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

@Component
public class WienerLinienClient {

    // WL sends offsets without a colon ("+0100"), which ISO_OFFSET_DATE_TIME rejects.
    private static final DateTimeFormatter WL_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ");
    private static final Duration CACHE_TTL = Duration.ofSeconds(20);

    private final RestClient http;
    private final List<Integer> stopIds;

    private List<Departure> cached = List.of();
    private Instant cachedAt = Instant.EPOCH;

    public WienerLinienClient(RestClient.Builder builder,
                              @Value("${transit.api-base-url}") String baseUrl,
                              @Value("${transit.commute-stops}") List<Integer> commuteStops,
                              @Value("${transit.school-stops}") List<Integer> schoolStops,
                              @Value("${transit.home-stops}") List<Integer> homeStops) {
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.http = builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.stopIds = Stream.of(commuteStops, schoolStops, homeStops).flatMap(List::stream).distinct().toList();
    }

    /** Live departures for all tracked stops, cached briefly so dashboard refreshes don't hammer the API. */
    public synchronized List<Departure> departures() {
        if (Instant.now().isBefore(cachedAt.plus(CACHE_TTL))) {
            return cached;
        }
        JsonNode body = http.get()
                .uri(uri -> uri.path("/ogd_realtime/monitor").queryParam("stopId", stopIds.toArray()).build())
                .retrieve()
                .body(JsonNode.class);

        int code = body == null ? -1 : body.path("message").path("messageCode").asInt(-1);
        if (code != 1) {
            String msg = body == null ? "empty response" : body.path("message").path("value").asText();
            throw new IllegalStateException("Wiener Linien API error " + code + ": " + msg);
        }
        cached = parse(body);
        cachedAt = Instant.now();
        return cached;
    }

    static List<Departure> parse(JsonNode root) {
        List<Departure> result = new ArrayList<>();
        for (JsonNode monitor : root.path("data").path("monitors")) {
            JsonNode stopProps = monitor.path("locationStop").path("properties");
            String stop = stopProps.path("title").asText().trim();
            int stopId = stopProps.path("attributes").path("rbl").asInt();

            for (JsonNode line : monitor.path("lines")) {
                for (JsonNode dep : line.path("departures").path("departure")) {
                    JsonNode time = dep.path("departureTime");
                    if (!time.has("countdown")) {
                        continue; // disruption placeholders carry no time at all
                    }
                    // Combined monitors (several lines on one platform) put the real line on the vehicle.
                    JsonNode vehicle = dep.path("vehicle");
                    String lineName = vehicle.path("name").asText(line.path("name").asText()).trim();
                    String towards = vehicle.path("towards").asText(line.path("towards").asText()).trim();

                    OffsetDateTime planned = parseTime(time.path("timePlanned"));
                    OffsetDateTime real = parseTime(time.path("timeReal"));

                    result.add(new Departure(lineName, towards, stop, stopId,
                            time.path("countdown").asInt(), delayMinutes(planned, real), planned));
                }
            }
        }
        return result;
    }

    static int delayMinutes(OffsetDateTime planned, OffsetDateTime real) {
        if (planned == null || real == null) {
            return 0;
        }
        return (int) Math.max(0, Duration.between(planned, real).toMinutes());
    }

    private static OffsetDateTime parseTime(JsonNode node) {
        return node.isTextual() ? OffsetDateTime.parse(node.asText(), WL_TIME) : null;
    }
}
