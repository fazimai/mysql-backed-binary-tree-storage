package com.example.treecalc.calculator;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.DepthResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.InMemoryTreeNodeRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MaxDepthCalculatorTest {
    @Test
    void threeNodeTreeDepthIsTwo() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, 3L, 1));
        repository.add(node(1, 2, 1L, null, null, 2));
        repository.add(node(1, 3, 1L, null, null, 3));

        DepthResult result = new MaxDepthCalculator(repository).calculate(1L, 1L);

        assertEquals(2, result.getMaxDepth());
        assertEquals(3L, result.getProcessedNodes());
        assertFalse(result.isRecursive());
        assertFalse(result.isLoadWholeTree());
    }

    @Test
    void singleNodeDepthIsOne() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, null, null, 1));

        DepthResult result = new MaxDepthCalculator(repository).calculate(1L, 1L);

        assertEquals(1, result.getMaxDepth());
        assertEquals(1L, result.getProcessedNodes());
    }

    @Test
    void chainDepthEqualsChainLength() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, null, 1));
        repository.add(node(1, 2, 1L, 3L, null, 1));
        repository.add(node(1, 3, 2L, 4L, null, 1));
        repository.add(node(1, 4, 3L, null, null, 1));

        DepthResult result = new MaxDepthCalculator(repository).calculate(1L, 1L);

        assertEquals(4, result.getMaxDepth());
        assertEquals(4L, result.getProcessedNodes());
    }

    @Test
    void nullRootMeansEmptyTree() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();

        DepthResult result = new MaxDepthCalculator(repository).calculate(1L, null);

        assertEquals(0, result.getMaxDepth());
        assertEquals(0L, result.getProcessedNodes());
    }

    @Test
    void rootNotFoundThrowsRootNotFound() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();

        AppException exception = assertThrows(
                AppException.class,
                () -> new MaxDepthCalculator(repository).calculate(1L, 99L)
        );

        assertEquals(ErrorCode.ROOT_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void childNotFoundThrowsInvalidChildId() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, null, 1));

        AppException exception = assertThrows(
                AppException.class,
                () -> new MaxDepthCalculator(repository).calculate(1L, 1L)
        );

        assertEquals(ErrorCode.INVALID_CHILD_ID, exception.getErrorCode());
    }

    @Test
    void deepChainDoesNotUseRecursiveCallStack() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        int depth = 20_000;
        for (long i = 1; i <= depth; i++) {
            Long parent = i == 1 ? null : i - 1;
            Long left = i == depth ? null : i + 1;
            repository.add(node(1, i, parent, left, null, 1));
        }

        assertDoesNotThrow(() -> {
            DepthResult result = new MaxDepthCalculator(repository).calculate(1L, 1L);
            assertEquals(depth, result.getMaxDepth());
            assertEquals(depth, result.getProcessedNodes());
        });
    }

    private TreeNodeRecord node(long treeId, long id, Long parentId, Long leftChildId, Long rightChildId, long value) {
        LocalDateTime now = LocalDateTime.now();
        return new TreeNodeRecord(treeId, id, parentId, leftChildId, rightChildId, value, now, now);
    }
}
