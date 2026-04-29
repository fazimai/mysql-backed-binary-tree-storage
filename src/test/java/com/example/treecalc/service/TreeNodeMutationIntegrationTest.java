package com.example.treecalc.service;

import com.example.treecalc.calculator.MaxPathSumDbBackedCalculator;
import com.example.treecalc.model.MaxPathSumResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.JdbcCalcNodeStateRepository;
import com.example.treecalc.repository.JdbcCalcTaskRepository;
import com.example.treecalc.repository.JdbcTreeNodeRepository;
import com.example.treecalc.util.DbUtil;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import java.sql.Connection;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class TreeNodeMutationIntegrationTest {
    @Test
    void insertNodesAndRecalculateMaxPathSum() throws Exception {
        assumeTrue(dbConfigured(), "DB_URL/DB_USER/DB_PASSWORD not configured, skip MySQL integration test");

        DbUtil dbUtil = new DbUtil();
        JdbcTreeNodeRepository repository = new JdbcTreeNodeRepository(dbUtil);
        new SchemaService(dbUtil).initSchema();

        Long treeId = 99002L;
        try (Connection connection = dbUtil.getConnection()) {
            repository.deleteByTreeId(connection, treeId);
        }

        TreeNodeMutationService service = new TreeNodeMutationService(repository, dbUtil);
        service.insertNode(treeId, 1L, 1L, null, null);
        service.insertNode(treeId, 2L, 2L, 1L, "left");
        service.insertNode(treeId, 3L, 3L, 1L, "right");

        TreeNodeRecord left = repository.findById(treeId, 2L).orElseThrow();
        TreeNodeRecord parent = repository.findById(treeId, 1L).orElseThrow();
        assertEquals(1L, left.getParentId());
        assertEquals(2L, parent.getLeftChildId());
        assertEquals(3L, parent.getRightChildId());

        MaxPathSumResult result = new MaxPathSumDbBackedCalculator(
                repository,
                new JdbcCalcTaskRepository(dbUtil),
                new JdbcCalcNodeStateRepository(dbUtil),
                dbUtil
        ).calculate(treeId, 1L);

        assertTrue(result.isHasPath());
        assertEquals(6L, result.getMaxLeafToLeafSum());
        assertEquals(3L, result.getProcessedNodes());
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