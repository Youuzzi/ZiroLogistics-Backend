package com.zirocraft.zirologistics.wms.migration;

import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.MySQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.Statement;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers(disabledWithoutDocker = true)
class WmsV33PlatformOwnerPermissionPolicyMigrationIntegrationTest {
    @Container
    static final MySQLContainer<?> MYSQL = new MySQLContainer<>("mysql:8.4")
            .withDatabaseName("zirowms_v33_platform_owner_test")
            .withUsername("wms_v33_platform_owner_test")
            .withPassword("wms_v33_platform_owner_test");

    @Test
    void grantsInitialCatalogueOnlyToReservedPlatformOwnerRoleWithoutProvisioningAnOperator() throws Exception {
        Flyway.configure()
                .dataSource(MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword())
                .locations("classpath:db/wms-migration")
                .target(MigrationVersion.fromVersion("33"))
                .load()
                .migrate();

        try (Connection connection = DriverManager.getConnection(
                MYSQL.getJdbcUrl(), MYSQL.getUsername(), MYSQL.getPassword());
             Statement statement = connection.createStatement()) {
            assertEquals(16, scalar(statement, """
                    SELECT COUNT(*)
                      FROM platform_role_permissions rp
                      JOIN platform_roles r ON r.id = rp.role_id
                     WHERE r.role_code = 'PLATFORM_OWNER'
                    """));
            assertEquals(0, scalar(statement, "SELECT COUNT(*) FROM platform_operators"));
            assertEquals(0, scalar(statement, """
                    SELECT COUNT(*)
                      FROM platform_operator_roles assignment
                      JOIN platform_roles role ON role.id = assignment.role_id
                     WHERE role.role_code = 'PLATFORM_OWNER'
                    """));
            assertEquals(0, scalar(statement, """
                    SELECT COUNT(*)
                      FROM platform_role_permissions rp
                      JOIN platform_roles role ON role.id = rp.role_id
                     WHERE role.role_code <> 'PLATFORM_OWNER'
                    """));
            assertEquals(16, scalar(statement, """
                    SELECT COUNT(*) FROM platform_permissions
                     WHERE status = 'ACTIVE'
                    """));
        }
    }

    private static int scalar(Statement statement, String sql) throws Exception {
        try (var result = statement.executeQuery(sql)) {
            if (!result.next()) throw new IllegalStateException("Expected scalar query result");
            return result.getInt(1);
        }
    }
}
