package at.spengergasse.transit;

import java.time.OffsetDateTime;
import java.util.List;

public record Disruption(String title, String description, List<String> lines, OffsetDateTime since) {
}
