package com.zirocraft.zirologistics.wms.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

@Testcontainers(disabledWithoutDocker = true)
class WmsV35PlatformMfaReplayWatermarkMigrationIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_v35_platform_mfa_test")
            .withUsername("wms_v35_test")
            .withPassword("wms_v35_test");

    @Test
    void addsMonotonicReplayWatermarkAndRequiresVerifiedEnrollment() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/wms-migration")
                .target(MigrationVersion.fromVersion("35"))
                .load();
        flyway.migrate();
        flyway.validate();

        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             Statement statement = connection.createStatement()) {
            statement.executeUpdate("""
                    INSERT INTO platform_operators (public_id, email, password_hash, full_name, status)
                    VALUES ('%s', 'mfa@example.test', '$argon2id$test-only', 'MFA Test', 'INVITED')
                    """.formatted(UUID.randomUUID()));
            long operatorId = scalar(statement,
                    "SELECT id FROM platform_operators WHERE email = 'mfa@example.test'");

            statement.executeUpdate("""
                    INSERT INTO platform_operator_mfa_credentials
                      (operator_id, secret_ciphertext, secret_nonce, encryption_key_version)
                    VALUES (%d, X'0102', X'000000000000000000000000', 1)
                    """.formatted(operatorId));
            assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    UPDATE platform_operator_mfa_credentials
                    SET last_accepted_time_step = 100
                    WHERE operator_id = %d
                    """.formatted(operatorId)));

            statement.executeUpdate("""
                    UPDATE platform_operator_mfa_credentials
                    SET enrolled_at = UTC_TIMESTAMP(6)
                    WHERE operator_id = %d
                    """.formatted(operatorId));
            assertEquals(1, advance(statement, operatorId, 100));
            assertEquals(0, advance(statement, operatorId, 100));
            assertEquals(0, advance(statement, operatorId, 99));
            assertEquals(1, advance(statement, operatorId, 101));
            assertEquals(101, scalar(statement, """
                    SELECT last_accepted_time_step FROM platform_operator_mfa_credentials
                    WHERE operator_id = %d
                    """.formatted(operatorId)));
        }
    }

    private static int advance(Statement statement, long operatorId, long step) throws SQLException {
        return statement.executeUpdate("""
                UPDATE platform_operator_mfa_credentials
                SET last_accepted_time_step = %d, last_used_at = UTC_TIMESTAMP(6)
                WHERE operator_id = %d AND enrolled_at IS NOT NULL
                  AND (last_accepted_time_step IS NULL OR last_accepted_time_step < %d)
                """.formatted(step, operatorId, step));
    }

    private static int scalar(Statement statement, String sql) throws SQLException {
        try (var result = statement.executeQuery(sql)) {
            if (!result.next()) throw new SQLException("Expected scalar query result");
            return result.getInt(1);
        }
    }
}
