package at.spengergasse.transit;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.util.HtmlUtils;

import java.net.http.HttpClient;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * S-Bahn and regional trains from the ÖBB (Scotty) station board. Wiener Linien's feed doesn't carry them.
 * This is the endpoint behind ÖBB's own departure monitors; it is public but undocumented.
 */
@Component
public class OebbClient {

    private static final ZoneId VIENNA = ZoneId.of("Europe/Vienna");
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy");
    private static final Duration CACHE_TTL = Duration.ofSeconds(20);
    private static final String TRAINS_ONLY = "0000110000000000"; // regional + S-Bahn; trams/buses come from WL
    private static final ObjectMapper JSON = new ObjectMapper();

    private final RestClient http;
    private final String stationId;
    private final String stopName;

    private List<Departure> cached = List.of();
    private Instant cachedAt = Instant.EPOCH;

    public OebbClient(RestClient.Builder builder,
                      @Value("${transit.oebb-base-url}") String baseUrl,
                      @Value("${transit.oebb-station:}") String stationId,
                      @Value("${transit.oebb-stop-name}") String stopName) {
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.http = builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.stationId = stationId.trim();
        this.stopName = stopName;
    }

    public synchronized List<Departure> departures() {
        if (stationId.isEmpty()) {
            return List.of();
        }
        if (Instant.now().isBefore(cachedAt.plus(CACHE_TTL))) {
            return cached;
        }
        String body = http.get()
                .uri(uri -> uri.path("/bin/stboard.exe/dn")
                        .queryParam("L", "vs_scotty.vs_liveticker")
                        .queryParam("evaId", stationId)
                        .queryParam("boardType", "dep")
                        .queryParam("productsFilter", TRAINS_ONLY)
                        .queryParam("start", "yes")
                        .queryParam("showJourneys", 30)
                        .queryParam("additionalTime", 0)
                        .queryParam("outputMode", "tickerDataOnly")
                        .build())
                .retrieve()
                .body(String.class);
        cached = parse(body, stopName, ZonedDateTime.now(VIENNA));
        cachedAt = Instant.now();
        return cached;
    }

    /** The body is JavaScript ({@code journeysObj = {...}}); the object literal itself is valid JSON. */
    static List<Departure> parse(String body, String stopName, ZonedDateTime now) {
        int start = body == null ? -1 : body.indexOf('{');
        int end = body == null ? -1 : body.lastIndexOf('}');
        if (start < 0 || end < start) {
            throw new IllegalStateException("Unexpected ÖBB response");
        }
        JsonNode root;
        try {
            root = JSON.readTree(body.substring(start, end + 1));
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unparseable ÖBB response", e);
        }

        List<Departure> result = new ArrayList<>();
        for (JsonNode j : root.path("journey")) {
            JsonNode rt = j.path("rt");
            if (rt.isObject() && "Ausfall".equalsIgnoreCase(rt.path("status").asText())) {
                continue; // cancelled
            }
            OffsetDateTime planned = viennaTime(j.path("da").asText(), j.path("ti").asText());
            OffsetDateTime real = rt.isObject() && rt.hasNonNull("dlt")
                    ? viennaTime(rt.path("dld").asText(j.path("da").asText()), rt.path("dlt").asText())
                    : planned;
            int countdown = (int) Duration.between(now, real).toMinutes();
            if (countdown < 0) {
                continue;
            }
            String line = j.path("pr").asText().replace(" ", "");       // "S 80" -> "S80"
            String towards = HtmlUtils.htmlUnescape(j.path("st").asText().replaceAll("<[^>]+>", "")).trim();
            result.add(new Departure(line, towards, stopName, 0, countdown,
                    WienerLinienClient.delayMinutes(planned, real), planned));
        }
        return result;
    }

    private static OffsetDateTime viennaTime(String date, String time) {
        return LocalDateTime.of(LocalDate.parse(date, DATE), LocalTime.parse(time)).atZone(VIENNA).toOffsetDateTime();
    }
}
