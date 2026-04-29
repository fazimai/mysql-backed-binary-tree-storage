package com.example.treecalc.repository;

import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.service.SchemaService;
import com.example.treecalc.util.DbUtil;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class JdbcTreeNodeRepositoryTest {
    @Test
    void insertFindAndDeleteNode() throws Exception {
        assumeTrue(dbConfigured(), "DB_URL/DB_USER/DB_PASSWORD not configured, skip MySQL integration test");

        DbUtil dbUtil = new DbUtil();
        JdbcTreeNodeRepository repository = new JdbcTreeNodeRepository(dbUtil);
        new SchemaService(dbUtil).initSchema();

        try (Connection connection = dbUtil.getConnection()) {
            repository.deleteByTreeId(connection, 9001L);
            LocalDateTime now = LocalDateTime.now();
            repository.insert(connection, new TreeNodeRecord(9001L, 1L, null, null, null, 7L, now, now));
        }

        assertTrue(repository.findById(9001L, 1L).isPresent());
        assertEquals(7L, repository.findById(9001L, 1L).orElseThrow().getValue());

        try (Connection connection = dbUtil.getConnection()) {
            repository.deleteByTreeId(connection, 9001L);
        }
        assertTrue(repository.findById(9001L, 1L).isEmpty());
    }

    private boolean dbConfigured() {
        return configured("DB_URL", "db.url") && configured("DB_USER", "db.user");
    }

    private boolean configured(String envName, String propertyName) {
        String env = System.getenv(envName);
        String property = System.getProperty(propertyName);
        return (env != null && !env.isBlank()) || (property != null && !property.isBlank());
    }

    @AfterAll
    static void cleanupDbResources() {
        DbUtil.shutdown();
        try {
            com.mysql.cj.jdbc.AbandonedConnectionCleanupThread.checkedShutdown();
        } catch (Throwable ignored) {
            // Test cleanup must not mask test results.
        }
    }
}
