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
class WmsV34PlatformOwnerBootstrapEnrollmentMigrationIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_v34_owner_bootstrap_test")
            .withUsername("wms_v34_test")
            .withPassword("wms_v34_test");

    @Test
    void createsOneUnstartedBootstrapAndEncryptedOutboxWithoutCreatingAnOperator() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/wms-migration")
                .target(MigrationVersion.fromVersion("34"))
                .load();
        flyway.migrate();
        flyway.validate();

        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             Statement statement = connection.createStatement()) {
            assertEquals(0, scalar(statement, "SELECT COUNT(*) FROM platform_operators"));
            assertEquals(1, scalar(statement, "SELECT COUNT(*) FROM platform_owner_bootstrap_state"));
            assertEquals(0, scalar(statement, "SELECT COUNT(*) FROM platform_identity_email_outbox"));
            assertEquals(1, scalar(statement, """
                    SELECT COUNT(*) FROM platform_owner_bootstrap_state
                    WHERE id = 1 AND status = 'NOT_STARTED' AND token_digest IS NULL
                    """));

            assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    INSERT INTO platform_owner_bootstrap_state
                      (id, status, created_at, updated_at)
                    VALUES (2, 'NOT_STARTED', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
                    """));
            assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    UPDATE platform_owner_bootstrap_state
                    SET status = 'ENROLLMENT_PENDING'
                    WHERE id = 1
                    """));

            statement.executeUpdate("""
                    INSERT INTO platform_operators (public_id, email, password_hash, full_name, status)
                    VALUES ('%s', 'owner@example.test', '$argon2id$test-only', 'Platform Owner', 'INVITED')
                    """.formatted(UUID.randomUUID()));
            long operatorId = scalar(statement,
                    "SELECT id FROM platform_operators WHERE email = 'owner@example.test'");
            statement.executeUpdate("""
                    UPDATE platform_owner_bootstrap_state
                    SET status = 'COMPLETED',
                        enrollment_email = 'owner@example.test',
                        enrollment_full_name = 'Platform Owner',
                        enrollment_started_at = UTC_TIMESTAMP(6),
                        completed_at = UTC_TIMESTAMP(6),
                        completed_operator_id = %d,
                        version = version + 1
                    WHERE id = 1
                    """.formatted(operatorId));
            assertEquals(1, scalar(statement, """
                    SELECT COUNT(*) FROM platform_owner_bootstrap_state
                    WHERE status = 'COMPLETED' AND token_digest IS NULL
                      AND token_expires_at IS NULL AND completed_operator_id = %d
                    """.formatted(operatorId)));

            assertThrows(SQLException.class, () -> statement.executeUpdate("""
                    INSERT INTO platform_identity_email_outbox
                      (public_id, message_type, recipient_email, payload_ciphertext, payload_nonce,
                       encryption_key_version, status, available_at, created_at, updated_at)
                    VALUES ('%s', 'OWNER_ENROLLMENT', 'owner@example.test', X'0102',
                            X'0102', 1, 'PENDING', UTC_TIMESTAMP(6), UTC_TIMESTAMP(6), UTC_TIMESTAMP(6))
                    """.formatted(UUID.randomUUID())));
        }
    }

    private static int scalar(Statement statement, String sql) throws SQLException {
        try (var result = statement.executeQuery(sql)) {
            if (!result.next()) throw new SQLException("Expected scalar query result");
            return result.getInt(1);
        }
    }
}
