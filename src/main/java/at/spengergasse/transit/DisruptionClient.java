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

/** Wiener Linien service notices ("Störungen") for the lines I actually ride. */
@Component
public class DisruptionClient {

    private static final DateTimeFormatter WL_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSZ");
    private static final Duration CACHE_TTL = Duration.ofMinutes(1);

    private final RestClient http;
    private final List<String> lines;

    private List<Disruption> cached = List.of();
    private Instant cachedAt = Instant.EPOCH;

    public DisruptionClient(RestClient.Builder builder,
                            @Value("${transit.api-base-url}") String baseUrl,
                            @Value("${transit.disruption-lines}") List<String> lines) {
        var requestFactory = new JdkClientHttpRequestFactory(
                HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build());
        requestFactory.setReadTimeout(Duration.ofSeconds(10));
        this.http = builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.lines = lines;
    }

    public synchronized List<Disruption> current() {
        if (Instant.now().isBefore(cachedAt.plus(CACHE_TTL))) {
            return cached;
        }
        JsonNode body = http.get()
                .uri(uri -> uri.path("/ogd_realtime/trafficInfoList")
                        .queryParam("relatedLine", lines.toArray())
                        .queryParam("name", "stoerunglang") // "stoerungkurz" are short per-stop texts, duplicates of these
                        .build())
                .retrieve()
                .body(JsonNode.class);
        if (body == null || body.path("message").path("messageCode").asInt(-1) != 1) {
            throw new IllegalStateException("Wiener Linien traffic info unavailable");
        }
        cached = parse(body, OffsetDateTime.now());
        cachedAt = Instant.now();
        return cached;
    }

    static List<Disruption> parse(JsonNode root, OffsetDateTime now) {
        List<Disruption> result = new ArrayList<>();
        for (JsonNode info : root.path("data").path("trafficInfos")) {
            JsonNode time = info.path("time");
            // once the line runs normally again WL sets "resume", but keeps the notice in the list for a while
            OffsetDateTime resume = parseTime(time.path("resume"));
            OffsetDateTime end = parseTime(time.path("end"));
            if (resume != null && resume.isBefore(now) || end != null && end.isBefore(now)) {
                continue;
            }
            List<String> related = new ArrayList<>();
            info.path("relatedLines").forEach(l -> related.add(l.asText()));
            result.add(new Disruption(
                    info.path("title").asText().trim(),
                    info.path("description").asText().trim(),
                    related,
                    parseTime(time.path("start"))));
        }
        return result;
    }

    private static OffsetDateTime parseTime(JsonNode node) {
        return node.isTextual() ? OffsetDateTime.parse(node.asText(), WL_TIME) : null;
    }
}
