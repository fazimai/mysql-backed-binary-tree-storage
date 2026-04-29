package com.example.treecalc.calculator;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.CalcTaskRecord;
import com.example.treecalc.model.MaxPathSumResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.JdbcCalcNodeStateRepository;
import com.example.treecalc.repository.JdbcCalcTaskRepository;
import com.example.treecalc.repository.JdbcTreeNodeRepository;
import com.example.treecalc.service.SchemaService;
import com.example.treecalc.util.DbUtil;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class MaxPathSumDbBackedCalculatorIntegrationTest {
    private static final long TREE_ID = 77_001L;
    private final DbUtil dbUtil = new DbUtil();
    private final JdbcTreeNodeRepository treeRepository = new JdbcTreeNodeRepository(dbUtil);
    private final JdbcCalcTaskRepository taskRepository = new JdbcCalcTaskRepository(dbUtil);
    private final JdbcCalcNodeStateRepository stateRepository = new JdbcCalcNodeStateRepository(dbUtil);

    @BeforeEach
    void setUp() throws Exception {
        assumeTrue(dbConfigured(), "DB_URL/DB_USER/DB_PASSWORD not configured, skip MySQL integration test");
        new SchemaService(dbUtil).initSchema();
        try (Connection connection = dbUtil.getConnection()) {
            treeRepository.deleteByTreeId(connection, TREE_ID);
        }
    }

    @Test
    void threeNodeTreeReturnsZero() throws Exception {
        insertNodes(List.of(
                node(1L, null, 2L, 3L, -1),
                node(2L, 1L, null, null, 2),
                node(3L, 1L, null, null, -1)
        ));

        MaxPathSumResult result = calculator().calculate(TREE_ID, 1L);

        assertTrue(result.isHasPath());
        assertEquals(0L, result.getMaxLeafToLeafSum());
        assertEquals(3L, result.getProcessedNodes());
    }

    @Test
    void singleNodeHasNoPath() throws Exception {
        insertNodes(List.of(node(1L, null, null, null, 5)));

        MaxPathSumResult result = calculator().calculate(TREE_ID, 1L);

        assertFalse(result.isHasPath());
        assertEquals(null, result.getMaxLeafToLeafSum());
        assertEquals(1L, result.getProcessedNodes());
    }

    @Test
    void singleChainHasNoPath() throws Exception {
        insertNodes(List.of(
                node(1L, null, 2L, null, 1),
                node(2L, 1L, 3L, null, 2),
                node(3L, 2L, null, null, 3)
        ));

        MaxPathSumResult result = calculator().calculate(TREE_ID, 1L);

        assertFalse(result.isHasPath());
        assertEquals(null, result.getMaxLeafToLeafSum());
        assertEquals(3L, result.getProcessedNodes());
    }

    @Test
    void allNegativeTreeReturnsRealNegativeSum() throws Exception {
        insertNodes(List.of(
                node(1L, null, 2L, 3L, -1),
                node(2L, 1L, null, null, -2),
                node(3L, 1L, null, null, -3)
        ));

        MaxPathSumResult result = calculator().calculate(TREE_ID, 1L);

        assertTrue(result.isHasPath());
        assertEquals(-6L, result.getMaxLeafToLeafSum());
    }

    @Test
    void rootNotFoundThrowsRootNotFound() {
        AppException exception = assertThrows(AppException.class, () -> calculator().calculate(TREE_ID, 999L));

        assertEquals(ErrorCode.ROOT_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void dbBackedResultMatchesDequeReference() throws Exception {
        insertNodes(List.of(
                node(1L, null, 2L, 3L, 4),
                node(2L, 1L, 4L, null, -5),
                node(3L, 1L, null, 5L, 6),
                node(4L, 2L, null, null, 7),
                node(5L, 3L, null, null, -2)
        ));

        MaxPathSumResult dbBacked = calculator().calculate(TREE_ID, 1L);
        MaxPathSumResult reference = new MaxPathSumCalculator(treeRepository).calculate(TREE_ID, 1L);

        assertEquals(reference.isHasPath(), dbBacked.isHasPath());
        assertEquals(reference.getMaxLeafToLeafSum(), dbBacked.getMaxLeafToLeafSum());
        assertEquals(reference.getProcessedNodes(), dbBacked.getProcessedNodes());
    }

    @Test
    void duplicateParentGainUpdateReturnsFalse() throws Exception {
        insertNodes(List.of(
                node(1L, null, 2L, null, 1),
                node(2L, 1L, null, null, 2)
        ));
        String taskId = "state-conflict-test-" + System.nanoTime();
        try (Connection connection = dbUtil.getConnection()) {
            CalcTaskRecord task = task(taskId);
            taskRepository.insertTask(connection, task);
            stateRepository.initializeNodeStates(connection, taskId, TREE_ID);

            assertTrue(stateRepository.updateParentGainAndDecreaseRemaining(connection, taskId, TREE_ID, 1L, true, 2L));
            assertFalse(stateRepository.updateParentGainAndDecreaseRemaining(connection, taskId, TREE_ID, 1L, true, 2L));
        }
    }

    private MaxPathSumDbBackedCalculator calculator() {
        return new MaxPathSumDbBackedCalculator(treeRepository, taskRepository, stateRepository, dbUtil);
    }

    private void insertNodes(List<TreeNodeRecord> nodes) throws Exception {
        try (Connection connection = dbUtil.getConnection()) {
            treeRepository.deleteByTreeId(connection, TREE_ID);
            for (TreeNodeRecord node : nodes) {
                treeRepository.insert(connection, node);
            }
        }
    }

    private TreeNodeRecord node(Long id, Long parentId, Long leftChildId, Long rightChildId, long value) {
        LocalDateTime now = LocalDateTime.now();
        return new TreeNodeRecord(TREE_ID, id, parentId, leftChildId, rightChildId, value, now, now);
    }

    private CalcTaskRecord task(String taskId) {
        LocalDateTime now = LocalDateTime.now();
        CalcTaskRecord task = new CalcTaskRecord();
        task.setTaskId(taskId);
        task.setTreeId(TREE_ID);
        task.setRootId(1L);
        task.setStatus("RUNNING");
        task.setProcessedNodes(0);
        task.setCreatedAt(now);
        task.setUpdatedAt(now);
        return task;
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
