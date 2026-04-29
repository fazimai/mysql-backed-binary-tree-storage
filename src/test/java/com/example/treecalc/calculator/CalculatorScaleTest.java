package com.example.treecalc.calculator;

import com.example.treecalc.model.DepthResult;
import com.example.treecalc.model.LongestPathResult;
import com.example.treecalc.model.MaxPathSumResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.InMemoryTreeNodeRepository;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CalculatorScaleTest {
    @Test
    void deepChainWithTenThousandNodesDoesNotUseRecursiveCallStack() {
        // This proves the calculators do not rely on Java recursion. It does not mean
        // infinite-depth trees are supported; explicit stacks and maps still use JVM heap.
        int depth = 10_000;
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        for (long id = 1; id <= depth; id++) {
            Long parentId = id == 1 ? null : id - 1;
            Long leftChildId = id == depth ? null : id + 1;
            repository.add(node(1L, id, parentId, leftChildId, null, 1));
        }

        assertDoesNotThrow(() -> {
            DepthResult depthResult = new MaxDepthCalculator(repository).calculate(1L, 1L);
            assertEquals(depth, depthResult.getMaxDepth());
            assertEquals(depth, depthResult.getProcessedNodes());

            LongestPathResult longestPathResult = new LongestPathCalculator(repository).calculate(1L, 1L);
            assertFalse(longestPathResult.isHasPath());
            assertEquals(depth, longestPathResult.getProcessedNodes());

            MaxPathSumResult maxPathSumResult = new MaxPathSumCalculator(repository).calculate(1L, 1L);
            assertFalse(maxPathSumResult.isHasPath());
            assertEquals(depth, maxPathSumResult.getProcessedNodes());
        });
    }

    @Test
    void fullBinaryTreeWith8191NodesCompletesAllCalculations() {
        int nodeCount = 8_191;
        int expectedDepth = 13;
        int expectedLeafToLeafNodes = 25;
        InMemoryTreeNodeRepository repository = new InMemoryTreeNodeRepository();
        for (long id = 1; id <= nodeCount; id++) {
            Long parentId = id == 1 ? null : id / 2;
            Long leftChildId = id * 2 <= nodeCount ? id * 2 : null;
            Long rightChildId = id * 2 + 1 <= nodeCount ? id * 2 + 1 : null;
            repository.add(node(1L, id, parentId, leftChildId, rightChildId, 1));
        }

        DepthResult depthResult = new MaxDepthCalculator(repository).calculate(1L, 1L);
        assertEquals(expectedDepth, depthResult.getMaxDepth());
        assertEquals(nodeCount, depthResult.getProcessedNodes());

        LongestPathResult longestPathResult = new LongestPathCalculator(repository).calculate(1L, 1L);
        assertTrue(longestPathResult.isHasPath());
        assertEquals(expectedLeafToLeafNodes, longestPathResult.getMaxLeafToLeafLength());
        assertEquals(nodeCount, longestPathResult.getProcessedNodes());

        MaxPathSumResult maxPathSumResult = new MaxPathSumCalculator(repository).calculate(1L, 1L);
        assertTrue(maxPathSumResult.isHasPath());
        assertEquals((long) expectedLeafToLeafNodes, maxPathSumResult.getMaxLeafToLeafSum());
        assertEquals(nodeCount, maxPathSumResult.getProcessedNodes());
    }

    private TreeNodeRecord node(Long treeId, Long id, Long parentId, Long leftChildId, Long rightChildId, long value) {
        LocalDateTime now = LocalDateTime.now();
        return new TreeNodeRecord(treeId, id, parentId, leftChildId, rightChildId, value, now, now);
    }
}
