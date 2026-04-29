package com.example.treecalc.service;

import com.example.treecalc.calculator.MaxPathSumDbBackedCalculator;
import com.example.treecalc.model.MaxPathSumResult;
import com.example.treecalc.repository.JdbcCalcNodeStateRepository;
import com.example.treecalc.repository.JdbcCalcTaskRepository;
import com.example.treecalc.repository.JdbcTreeNodeRepository;
import com.example.treecalc.util.DbUtil;
import com.example.treecalc.util.JsonUtil;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class ImportAndCalculateIntegrationTest {
    @Test
    void importSampleTreeAndCalculateMaxPathSum() {
        assumeTrue(dbConfigured(), "DB_URL/DB_USER/DB_PASSWORD not configured, skip MySQL integration test");

        DbUtil dbUtil = new DbUtil();
        JdbcTreeNodeRepository repository = new JdbcTreeNodeRepository(dbUtil);
        JsonUtil jsonUtil = new JsonUtil();

        new SchemaService(dbUtil).initSchema();
        new ImportService(repository, dbUtil, jsonUtil).importFromFile(Path.of("examples/sample-tree.json"));

        MaxPathSumResult result = new MaxPathSumDbBackedCalculator(
                repository,
                new JdbcCalcTaskRepository(dbUtil),
                new JdbcCalcNodeStateRepository(dbUtil),
                dbUtil
        ).calculate(1L, 1L);

        assertTrue(result.isHasPath());
        assertEquals(0L, result.getMaxLeafToLeafSum());
        assertEquals(3L, result.getProcessedNodes());
        assertFalse(result.isRecursive());
        assertFalse(result.isLoadWholeTree());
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
