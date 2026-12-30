package at.spengergasse.transit;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;

import java.net.URI;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class DatabaseConfigTest {

    @Test
    void convertsHostStyleUrlsToJdbc() {
        assertThat(DatabaseConfig.toJdbcUrl(URI.create(
                "postgresql://app:secret@ep-example-pooler.eu-central-1.aws.neon.tech/neondb?channel_binding=require&sslmode=require")))
                .isEqualTo("jdbc:postgresql://ep-example-pooler.eu-central-1.aws.neon.tech/neondb?sslmode=require");
        assertThat(DatabaseConfig.toJdbcUrl(URI.create("postgres://u:p@localhost:5433/transit")))
                .isEqualTo("jdbc:postgresql://localhost:5433/transit");
    }

    @Test
    void takesCredentialsFromTheUrl() {
        DataSourceProperties properties = new DataSourceProperties();
        properties.setUrl("\"postgresql://app:p%40ss@localhost/transit?sslmode=disable\"");

        try (var ds = new DatabaseConfig().dataSource(properties)) {
            assertThat(ds.getJdbcUrl()).isEqualTo("jdbc:postgresql://localhost/transit?sslmode=disable");
            assertThat(ds.getUsername()).isEqualTo("app");
            assertThat(ds.getPassword()).isEqualTo("p@ss");
        }
    }

    @Test
    void forgivesWhatGetsPastedAlong() {
        String url = "postgresql://app:secret@host/db?sslmode=require";
        assertThat(DatabaseConfig.clean("  " + url + "\n")).isEqualTo(url);
        assertThat(DatabaseConfig.clean("\"" + url + "\"")).isEqualTo(url);
        assertThat(DatabaseConfig.clean("psql '" + url + "'")).isEqualTo(url);
    }

    @Test
    void explainsAWrongValueWithoutLeakingIt() {
        DataSourceProperties properties = new DataSourceProperties();
        properties.setUrl("c340ee26cce8b4bc3a8aea4a05b21a8c");

        assertThatThrownBy(() -> new DatabaseConfig().dataSource(properties))
                .hasMessageContaining("DATABASE_URL must start with postgresql:// or jdbc:")
                .hasMessageContaining("\"c340ee26...\"")
                .hasMessageNotContaining("cce8b4bc");
    }

    @Test
    void neverPutsThePasswordInTheErrorMessage() {
        for (String url : List.of("postgresql://app:hush^hush@host/db", "postgresql://app:hush@hush@host/db", "postgresql://host/db")) {
            DataSourceProperties properties = new DataSourceProperties();
            properties.setUrl(url);

            assertThatThrownBy(() -> new DatabaseConfig().dataSource(properties))
                    .hasMessageContaining("must look like postgresql://user:password@host/db")
                    .hasNoCause()
                    .hasMessageNotContaining("hush");
        }
    }

    @Test
    void leavesJdbcUrlsAlone() {
        DataSourceProperties properties = new DataSourceProperties();
        properties.setUrl("jdbc:h2:mem:test");
        properties.setUsername("sa");

        try (var ds = new DatabaseConfig().dataSource(properties)) {
            assertThat(ds.getJdbcUrl()).isEqualTo("jdbc:h2:mem:test");
            assertThat(ds.getUsername()).isEqualTo("sa");
        }
    }
}
