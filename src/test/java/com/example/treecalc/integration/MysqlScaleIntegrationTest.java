package com.example.treecalc.integration;

import com.example.treecalc.calculator.MaxDepthCalculator;
import com.example.treecalc.calculator.MaxPathSumDbBackedCalculator;
import com.example.treecalc.model.DepthResult;
import com.example.treecalc.model.MaxPathSumResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.JdbcCalcNodeStateRepository;
import com.example.treecalc.repository.JdbcCalcTaskRepository;
import com.example.treecalc.repository.JdbcTreeNodeRepository;
import com.example.treecalc.service.SchemaService;
import com.example.treecalc.util.DbUtil;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class MysqlScaleIntegrationTest {
    private static final long TREE_ID = 98_001L;

    @Test
    void mysqlChainScaleCalculation() throws Exception {
        assumeTrue(scaleTestEnabled(), "RUN_DB_SCALE_TESTS=true is required to run MySQL scale integration test");
        assumeTrue(dbConfigured(), "DB_URL/DB_USER/DB_PASSWORD not configured, skip MySQL scale integration test");

        int nodeCount = scaleNodeCount();
        DbUtil dbUtil = new DbUtil();
        JdbcTreeNodeRepository repository = new JdbcTreeNodeRepository(dbUtil);
        new SchemaService(dbUtil).initSchema();

        long insertStart = System.currentTimeMillis();
        insertChain(repository, dbUtil, nodeCount);
        long insertMillis = System.currentTimeMillis() - insertStart;

        long depthStart = System.currentTimeMillis();
        assertDoesNotThrow(() -> {
            DepthResult depthResult = new MaxDepthCalculator(repository).calculate(TREE_ID, 1L);
            assertEquals(nodeCount, depthResult.getMaxDepth());
            assertEquals(nodeCount, depthResult.getProcessedNodes());
        });
        long depthMillis = System.currentTimeMillis() - depthStart;

        long sumStart = System.currentTimeMillis();
        assertDoesNotThrow(() -> {
            MaxPathSumResult sumResult = new MaxPathSumDbBackedCalculator(
                    repository,
                    new JdbcCalcTaskRepository(dbUtil),
                    new JdbcCalcNodeStateRepository(dbUtil),
                    dbUtil
            ).calculate(TREE_ID, 1L);
            assertFalse(sumResult.isHasPath());
            assertEquals(nodeCount, sumResult.getProcessedNodes());
        });
        long sumMillis = System.currentTimeMillis() - sumStart;

        System.out.printf(
                "MySQL scale test: nodes=%d, insertMs=%d, depthMs=%d, maxSumMs=%d%n",
                nodeCount,
                insertMillis,
                depthMillis,
                sumMillis
        );
    }

    private void insertChain(JdbcTreeNodeRepository repository, DbUtil dbUtil, int nodeCount) throws Exception {
        try (Connection connection = dbUtil.getConnection()) {
            repository.deleteByTreeId(connection, TREE_ID);
            LocalDateTime now = LocalDateTime.now();
            for (long id = 1; id <= nodeCount; id++) {
                Long parentId = id == 1 ? null : id - 1;
                Long leftChildId = id == nodeCount ? null : id + 1;
                repository.insert(connection, new TreeNodeRecord(
                        TREE_ID,
                        id,
                        parentId,
                        leftChildId,
                        null,
                        1L,
                        now,
                        now
                ));
            }
        }
    }

    private boolean scaleTestEnabled() {
        return "true".equalsIgnoreCase(System.getenv("RUN_DB_SCALE_TESTS"));
    }

    private int scaleNodeCount() {
        String value = System.getenv("SCALE_NODE_COUNT");
        if (value == null || value.isBlank()) {
            return 5_000;
        }
        int parsed = Integer.parseInt(value);
        if (parsed <= 0) {
            throw new IllegalArgumentException("SCALE_NODE_COUNT must be positive");
        }
        return parsed;
    }

    private boolean dbConfigured() {
        return configured("DB_URL") && configured("DB_USER") && configured("DB_PASSWORD");
    }

    private boolean configured(String envName) {
        String value = System.getenv(envName);
        return value != null && !value.isBlank();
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
