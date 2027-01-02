package com.socialhub.content.config;

import java.sql.Connection;
import java.sql.SQLException;
import java.util.Locale;
import javax.sql.DataSource;
import org.springframework.stereotype.Component;

/** Detects the backing database product once at startup so queries can be chosen without exception-driven fallbacks. */
@Component
public class DatabasePlatform {

    private final boolean postgres;

    public DatabasePlatform(DataSource dataSource) {
        try (Connection connection = dataSource.getConnection()) {
            String productName = connection.getMetaData().getDatabaseProductName();
            this.postgres = productName != null && productName.toLowerCase(Locale.ROOT).contains("postgres");
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to detect database platform", ex);
        }
    }

    public boolean isPostgres() {
        return postgres;
    }
}
