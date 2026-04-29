package com.example.treecalc.calculator;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.LongestPathResult;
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

class LongestPathCalculatorTest {
    @Test
    void threeNodeTreeLongestPathLengthIsThree() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, 3L, 1));
        repository.add(node(1, 2, 1L, null, null, 2));
        repository.add(node(1, 3, 1L, null, null, 3));

        LongestPathResult result = new LongestPathCalculator(repository).calculate(1L, 1L);

        assertTrue(result.isHasPath());
        assertEquals(3, result.getMaxLeafToLeafLength());
        assertEquals(3L, result.getProcessedNodes());
        assertFalse(result.isRecursive());
        assertFalse(result.isLoadWholeTree());
    }

    @Test
    void singleNodeHasNoLeafToLeafPath() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, null, null, 1));

        LongestPathResult result = new LongestPathCalculator(repository).calculate(1L, 1L);

        assertFalse(result.isHasPath());
        assertNull(result.getMaxLeafToLeafLength());
        assertEquals(1L, result.getProcessedNodes());
    }

    @Test
    void singleChainHasNoLeafToLeafPath() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, null, 1));
        repository.add(node(1, 2, 1L, 3L, null, 1));
        repository.add(node(1, 3, 2L, null, null, 1));

        LongestPathResult result = new LongestPathCalculator(repository).calculate(1L, 1L);

        assertFalse(result.isHasPath());
        assertNull(result.getMaxLeafToLeafLength());
        assertEquals(3L, result.getProcessedNodes());
    }

    @Test
    void complexTreeUsesNodeCountForLongestPath() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, 3L, 1));
        repository.add(node(1, 2, 1L, 4L, null, 1));
        repository.add(node(1, 3, 1L, null, 5L, 1));
        repository.add(node(1, 4, 2L, 6L, null, 1));
        repository.add(node(1, 5, 3L, null, 7L, 1));
        repository.add(node(1, 6, 4L, null, null, 1));
        repository.add(node(1, 7, 5L, null, null, 1));

        LongestPathResult result = new LongestPathCalculator(repository).calculate(1L, 1L);

        assertTrue(result.isHasPath());
        assertEquals(7, result.getMaxLeafToLeafLength());
    }

    @Test
    void oneSideChildDoesNotUpdateLeafToLeafCandidate() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, null, 1));
        repository.add(node(1, 2, 1L, null, null, 1));

        LongestPathResult result = new LongestPathCalculator(repository).calculate(1L, 1L);

        assertFalse(result.isHasPath());
        assertNull(result.getMaxLeafToLeafLength());
        assertEquals(2L, result.getProcessedNodes());
    }

    @Test
    void rootNotFoundThrowsRootNotFound() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();

        AppException exception = assertThrows(
                AppException.class,
                () -> new LongestPathCalculator(repository).calculate(1L, 99L)
        );

        assertEquals(ErrorCode.ROOT_NOT_FOUND, exception.getErrorCode());
    }

    @Test
    void childNotFoundThrowsInvalidChildId() {
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        repository.add(node(1, 1, null, 2L, null, 1));

        AppException exception = assertThrows(
                AppException.class,
                () -> new LongestPathCalculator(repository).calculate(1L, 1L)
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
            LongestPathResult result = new LongestPathCalculator(repository).calculate(1L, 1L);
            assertFalse(result.isHasPath());
            assertEquals(depth, result.getProcessedNodes());
        });
    }

    private TreeNodeRecord node(long treeId, long id, Long parentId, Long leftChildId, Long rightChildId, long value) {
        LocalDateTime now = LocalDateTime.now();
        return new TreeNodeRecord(treeId, id, parentId, leftChildId, rightChildId, value, now, now);
    }
}
