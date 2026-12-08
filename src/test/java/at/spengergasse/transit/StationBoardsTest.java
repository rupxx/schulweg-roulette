package at.spengergasse.transit;

import at.spengergasse.transit.StationBoards.Board;
import at.spengergasse.transit.StationBoards.Row;
import org.junit.jupiter.api.Test;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class StationBoardsTest {

    private static Departure dep(String stop, int stopId, String line, String towards, int countdown, int delay) {
        return new Departure(line, towards, stop, stopId, countdown, delay, OffsetDateTime.now());
    }

    @Test
    void groupsByStopAndLineInConfiguredOrder() {
        List<Board> boards = StationBoards.build(List.of(
                dep("Matzleinsdorfer Platz S", 0, "S80", "Wr.Neustadt Hbf", 4, 3),     // ÖBB, no RBL
                dep("Matzleinsdorfer Platz S", 400, "62", "Lainz", 2, 0),
                dep("Fendigasse", 769, "14A", "Neubaugasse U", 12, 0),
                dep("Fendigasse", 755, "14A", "Reumannplatz U", 5, 0),
                dep("Fendigasse", 755, "12A", "Eichenstraße", 9, 1),
                dep("Fendigasse", 755, "12A", "Eichenstraße", 1, 2),
                dep("Fendigasse", 755, "12A", "Eichenstraße", 19, 0),
                dep("Fendigasse", 755, "12A", "Eichenstraße", 29, 0),
                dep("Fendigasse", 755, "12A", "Eichenstraße", 75, 0)),                   // beyond the hour
                List.of(755, 769, 400));

        assertThat(boards).extracting(Board::stop).containsExactly("Fendigasse", "Matzleinsdorfer Platz S");

        List<Row> fendigasse = boards.getFirst().rows();
        assertThat(fendigasse).extracting(Row::line).containsExactly("12A", "14A", "14A");
        assertThat(fendigasse.getFirst().countdowns()).containsExactly(1, 9, 19);
        assertThat(fendigasse.getFirst().delayMinutes()).isEqualTo(2);
        assertThat(boards.get(1).rows()).extracting(Row::line).containsExactly("S80", "62");
    }

    @Test
    void naturalLineOrder() {
        List<String> lines = new java.util.ArrayList<>(List.of("62", "14A", "WLB", "6", "S80", "12A", "1", "S1", "CJX9"));
        lines.sort(StationBoards::compareLines);
        assertThat(lines).containsExactly("S1", "S80", "CJX9", "WLB", "1", "6", "12A", "14A", "62");
    }
}
