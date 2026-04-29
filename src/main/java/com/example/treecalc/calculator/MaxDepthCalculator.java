package com.example.treecalc.calculator;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.DepthResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.TreeNodeRepository;

import java.util.ArrayDeque;
import java.util.Deque;

public class MaxDepthCalculator {
    private final TreeNodeRepository repository;

    public MaxDepthCalculator(TreeNodeRepository repository) {
        this.repository = repository;
    }

    public DepthResult calculate(Long treeId, Long rootId) {
        if (treeId == null) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "treeId is required");
        }
        if (rootId == null) {
            return new DepthResult(0, 0, false, false);
        }

        repository.findById(treeId, rootId)
                .orElseThrow(() -> new AppException(ErrorCode.ROOT_NOT_FOUND, "root node not found"));

        Deque<DepthFrame> stack = new ArrayDeque<>();
        stack.push(new DepthFrame(rootId, 1));
        int maxDepth = 0;
        long processedNodes = 0;

        while (!stack.isEmpty()) {
            DepthFrame frame = stack.pop();
            TreeNodeRecord current = repository.findById(treeId, frame.nodeId())
                    .orElseThrow(() -> new AppException(ErrorCode.NODE_NOT_FOUND, "node not found: " + frame.nodeId()));
            processedNodes++;
            maxDepth = Math.max(maxDepth, frame.depth());

            if (current.getRightChildId() != null) {
                ensureChildExists(treeId, current.getRightChildId());
                stack.push(new DepthFrame(current.getRightChildId(), frame.depth() + 1));
            }
            if (current.getLeftChildId() != null) {
                ensureChildExists(treeId, current.getLeftChildId());
                stack.push(new DepthFrame(current.getLeftChildId(), frame.depth() + 1));
            }
        }

        return new DepthResult(maxDepth, processedNodes, false, false);
    }

    private void ensureChildExists(Long treeId, Long childId) {
        repository.findById(treeId, childId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_CHILD_ID, "child node not found: " + childId));
    }

    private record DepthFrame(Long nodeId, int depth) {
    }
}
