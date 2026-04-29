package com.example.treecalc.calculator;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.MaxPathSumResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.InMemoryTreeNodeRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MaxPathSumCalculatorTest {
    @Test
    void calculateThreeNodeTree() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, 3L, -1));
        repository.add(node(1, 2, 1L, null, null, 2));
        repository.add(node(1, 3, 1L, null, null, -1));

        MaxPathSumResult result = new MaxPathSumCalculator(repository).calculate(1L, 1L);

        assertTrue(result.isHasPath());
        assertEquals(0L, result.getMaxLeafToLeafSum());
        assertEquals(3L, result.getProcessedNodes());
        assertFalse(result.isRecursive());
        assertFalse(result.isLoadWholeTree());
    }

    @Test
    void singleNodeHasNoLeafToLeafPath() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, null, null, 10));

        MaxPathSumResult result = new MaxPathSumCalculator(repository).calculate(1L, 1L);

        assertFalse(result.isHasPath());
        assertNull(result.getMaxLeafToLeafSum());
        assertEquals(1L, result.getProcessedNodes());
    }

    @Test
    void singleChainHasNoLeafToLeafPath() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, null, 1));
        repository.add(node(1, 2, 1L, 3L, null, 2));
        repository.add(node(1, 3, 2L, null, null, 3));

        MaxPathSumResult result = new MaxPathSumCalculator(repository).calculate(1L, 1L);

        assertFalse(result.isHasPath());
        assertNull(result.getMaxLeafToLeafSum());
        assertEquals(3L, result.getProcessedNodes());
    }

    @Test
    void allNegativeTreeReturnsRealNegativeSum() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, 3L, -1));
        repository.add(node(1, 2, 1L, null, null, -2));
        repository.add(node(1, 3, 1L, null, null, -3));

        MaxPathSumResult result = new MaxPathSumCalculator(repository).calculate(1L, 1L);

        assertTrue(result.isHasPath());
        assertEquals(-6L, result.getMaxLeafToLeafSum());
    }

    @Test
    void oneSideChildDoesNotUpdateLeafToLeafCandidate() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, null, -1));
        repository.add(node(1, 2, 1L, null, null, 2));

        MaxPathSumResult result = new MaxPathSumCalculator(repository).calculate(1L, 1L);

        assertFalse(result.isHasPath());
        assertNull(result.getMaxLeafToLeafSum());
        assertEquals(2L, result.getProcessedNodes());
    }

    @Test
    void rootNotFoundThrowsRootNotFound() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();

        AppException exception = assertThrows(
                AppException.class,
                () -> new MaxPathSumCalculator(repository).calculate(1L, 99L)
        );

        assertEquals(ErrorCode.ROOT_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void childNotFoundThrowsInvalidChildId() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, null, 1));

        AppException exception = assertThrows(
                AppException.class,
                () -> new MaxPathSumCalculator(repository).calculate(1L, 1L)
        );

        assertEquals(ErrorCode.INVALID_CHILD_ID, exception.getErrorCode());
    }

    @Test
    void deepChainDoesNotUseRecursiveCallStack() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        int depth = 20_000;
        for (long i = 1; i <= depth; i++) {
            Long left = i == depth ? null : i + 1;
            Long parent = i == 1 ? null : i - 1;
            repository.add(node(1, i, parent, left, null, 1));
        }

        assertDoesNotThrow(() -> {
            MaxPathSumResult result = new MaxPathSumCalculator(repository).calculate(1L, 1L);
            assertFalse(result.isHasPath());
            assertEquals(depth, result.getProcessedNodes());
        });
    }

    private TreeNodeRecord node(long treeId, long id, Long parentId, Long leftChildId, Long rightChildId, long value) {
        LocalDateTime now = LocalDateTime.now();
        return new TreeNodeRecord(treeId, id, parentId, leftChildId, rightChildId, value, now, now);
    }
}
