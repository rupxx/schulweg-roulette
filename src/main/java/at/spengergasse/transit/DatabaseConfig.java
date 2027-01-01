package at.spengergasse.transit;

import com.zaxxer.hikari.HikariDataSource;
import org.springframework.boot.autoconfigure.jdbc.DataSourceProperties;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Collectors;

/**
 * Lets DATABASE_URL be either a JDBC URL or the postgresql://user:password@host/db form
 * that Neon, Render and most hosts hand out.
 */
@Configuration
class DatabaseConfig {

    @Bean
    @ConfigurationProperties("spring.datasource.hikari")
    HikariDataSource dataSource(DataSourceProperties properties) {
        String url = clean(properties.getUrl());
        if (url.startsWith("postgres://") || url.startsWith("postgresql://")) {
            URI uri = parse(url);
            String[] credentials = uri.getRawUserInfo().split(":", 2);
            properties.setUrl(toJdbcUrl(uri));
            properties.setUsername(decode(credentials[0]));
            properties.setPassword(credentials.length > 1 ? decode(credentials[1]) : "");
        } else if (url.startsWith("jdbc:")) {
            properties.setUrl(url);
        } else {
            // Never log the whole value, it may contain the password
            String start = url.length() > 8 ? url.substring(0, 8) + "..." : url;
            throw new IllegalStateException("DATABASE_URL must start with postgresql:// or jdbc:, but it starts with \""
                    + start + "\". Paste only the connection string, without quotes or a psql command.");
        }
        return properties.initializeDataSourceBuilder().type(HikariDataSource.class).build();
    }

    /** The message of URI.create() contains the whole URL with the password, so it must not end up in the log. */
    private static URI parse(String url) {
        URI uri = null;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            // explained below, without the value
        }
        if (uri == null || uri.getHost() == null || uri.getRawUserInfo() == null) {
            throw new IllegalStateException("DATABASE_URL must look like postgresql://user:password@host/db. "
                    + "Special characters in the password have to be encoded, e.g. @ as %40.");
        }
        return uri;
    }

    static String toJdbcUrl(URI uri) {
        String port = uri.getPort() == -1 ? "" : ":" + uri.getPort();
        // pgjdbc doesn't know libpq's channel_binding parameter
        String query = uri.getRawQuery() == null ? "" : Arrays.stream(uri.getRawQuery().split("&"))
                .filter(p -> !p.startsWith("channel_binding="))
                .collect(Collectors.joining("&"));
        return "jdbc:postgresql://" + uri.getHost() + port + uri.getRawPath() + (query.isEmpty() ? "" : "?" + query);
    }

    /** Forgives what gets pasted along: spaces, quotes (the Neon CLI quotes .env values) and Neon's "psql '...'" form. */
    static String clean(String value) {
        String url = value.strip();
        if (url.startsWith("psql ")) {
            url = url.substring(5).strip();
        }
        if (url.length() > 1 && (url.startsWith("\"") && url.endsWith("\"") || url.startsWith("'") && url.endsWith("'"))) {
            url = url.substring(1, url.length() - 1).strip();
        }
        return url;
    }

    private static String decode(String value) {
        return URLDecoder.decode(value, StandardCharsets.UTF_8);
    }
}
