package com.example.treecalc.calculator;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.Frame;
import com.example.treecalc.model.LongestPathResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.model.VisitState;
import com.example.treecalc.repository.TreeNodeRepository;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Map;

public class LongestPathCalculator {
    private final TreeNodeRepository repository;

    public LongestPathCalculator(TreeNodeRepository repository) {
        this.repository = repository;
    }

    public LongestPathResult calculate(Long treeId, Long rootId) {
        if (treeId == null) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "treeId is required");
        }
        if (rootId == null) {
            return new LongestPathResult(false, null, 0, false, false);
        }

        repository.findById(treeId, rootId)
                .orElseThrow(() -> new AppException(ErrorCode.ROOT_NOT_FOUND, "root node not found"));

        Deque<Frame> stack = new ArrayDeque<>();
        Map<Long, Integer> downLengthMap = new HashMap<>();
        Integer maxLeafToLeafLength = null;
        long processedNodes = 0;

        stack.push(new Frame(rootId, VisitState.ENTER));

        while (!stack.isEmpty()) {
            Frame frame = stack.pop();
            TreeNodeRecord current = repository.findById(treeId, frame.getNodeId())
                    .orElseThrow(() -> new AppException(ErrorCode.NODE_NOT_FOUND, "node not found: " + frame.getNodeId()));

            if (frame.getVisitState() == VisitState.ENTER) {
                stack.push(new Frame(current.getId(), VisitState.EXIT));
                if (current.getRightChildId() != null) {
                    ensureChildExists(treeId, current.getRightChildId());
                    stack.push(new Frame(current.getRightChildId(), VisitState.ENTER));
                }
                if (current.getLeftChildId() != null) {
                    ensureChildExists(treeId, current.getLeftChildId());
                    stack.push(new Frame(current.getLeftChildId(), VisitState.ENTER));
                }
                continue;
            }

            int downLength = computeDownLength(current, downLengthMap);
            if (current.getLeftChildId() != null && current.getRightChildId() != null) {
                int leftLength = requireDownLength(downLengthMap, current.getLeftChildId());
                int rightLength = requireDownLength(downLengthMap, current.getRightChildId());
                int candidate = leftLength + 1 + rightLength;
                if (maxLeafToLeafLength == null || candidate > maxLeafToLeafLength) {
                    maxLeafToLeafLength = candidate;
                }
            }
            downLengthMap.put(current.getId(), downLength);
            processedNodes++;
        }

        if (maxLeafToLeafLength == null) {
            return new LongestPathResult(false, null, processedNodes, false, false);
        }
        return new LongestPathResult(true, maxLeafToLeafLength, processedNodes, false, false);
    }

    private int computeDownLength(TreeNodeRecord current, Map<Long, Integer> downLengthMap) {
        boolean hasLeft = current.getLeftChildId() != null;
        boolean hasRight = current.getRightChildId() != null;
        if (!hasLeft && !hasRight) {
            return 1;
        }
        if (hasLeft && !hasRight) {
            return 1 + requireDownLength(downLengthMap, current.getLeftChildId());
        }
        if (!hasLeft) {
            return 1 + requireDownLength(downLengthMap, current.getRightChildId());
        }
        int leftLength = requireDownLength(downLengthMap, current.getLeftChildId());
        int rightLength = requireDownLength(downLengthMap, current.getRightChildId());
        return 1 + Math.max(leftLength, rightLength);
    }

    private void ensureChildExists(Long treeId, Long childId) {
        repository.findById(treeId, childId)
                .orElseThrow(() -> new AppException(ErrorCode.INVALID_CHILD_ID, "child node not found: " + childId));
    }

    private int requireDownLength(Map<Long, Integer> downLengthMap, Long nodeId) {
        Integer value = downLengthMap.get(nodeId);
        if (value == null) {
            throw new AppException(ErrorCode.NODE_NOT_FOUND, "child result not found: " + nodeId);
        }
        return value;
    }
}
