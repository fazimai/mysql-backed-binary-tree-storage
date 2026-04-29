package com.example.treecalc.calculator;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.CalcNodeStateRecord;
import com.example.treecalc.model.CalcTaskRecord;
import com.example.treecalc.model.MaxPathSumResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.CalcNodeStateRepository;
import com.example.treecalc.repository.CalcTaskRepository;
import com.example.treecalc.repository.TreeNodeRepository;
import com.example.treecalc.util.DbUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public class MaxPathSumDbBackedCalculator {
    private static final int READY_LIMIT = 100;

    private final TreeNodeRepository treeNodeRepository;
    private final CalcTaskRepository taskRepository;
    private final CalcNodeStateRepository stateRepository;
    private final DbUtil dbUtil;

    public MaxPathSumDbBackedCalculator(TreeNodeRepository treeNodeRepository,
                                        CalcTaskRepository taskRepository,
                                        CalcNodeStateRepository stateRepository,
                                        DbUtil dbUtil) {
        this.treeNodeRepository = treeNodeRepository;
        this.taskRepository = taskRepository;
        this.stateRepository = stateRepository;
        this.dbUtil = dbUtil;
    }

    public MaxPathSumResult calculate(Long treeId, Long rootId) {
        if (treeId == null) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "treeId is required");
        }
        if (rootId == null) {
            return new MaxPathSumResult(false, null, 0, false, false);
        }

        treeNodeRepository.findById(treeId, rootId)
                .orElseThrow(() -> new AppException(ErrorCode.ROOT_NOT_FOUND, "root node not found"));

        String taskId = UUID.randomUUID().toString();
        try {
            initializeTask(taskId, treeId, rootId);
            runTask(taskId, treeId, rootId);
            return finishTask(taskId);
        } catch (AppException e) {
            markTaskFailedQuietly(taskId, e.getErrorCode(), e.getMessage());
            throw e;
        } catch (RuntimeException e) {
            markTaskFailedQuietly(taskId, ErrorCode.TASK_FAILED, e.getMessage());
            throw e;
        }
    }

    private void initializeTask(String taskId, Long treeId, Long rootId) {
        try (Connection connection = dbUtil.getConnection()) {
            boolean oldAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                LocalDateTime now = LocalDateTime.now();
                CalcTaskRecord task = new CalcTaskRecord();
                task.setTaskId(taskId);
                task.setTreeId(treeId);
                task.setRootId(rootId);
                task.setStatus("RUNNING");
                task.setProcessedNodes(0);
                task.setCreatedAt(now);
                task.setUpdatedAt(now);
                taskRepository.insertTask(connection, task);
                stateRepository.initializeNodeStates(connection, taskId, treeId);
                connection.commit();
                connection.setAutoCommit(oldAutoCommit);
            } catch (RuntimeException e) {
                rollback(connection);
                throw e;
            } finally {
                connection.setAutoCommit(oldAutoCommit);
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to initialize calc task", e);
        }
    }

    private void runTask(String taskId, Long treeId, Long rootId) {
        while (true) {
            List<CalcNodeStateRecord> readyNodes = stateRepository.findReadyNodes(taskId, READY_LIMIT);
            if (readyNodes.isEmpty()) {
                if (stateRepository.isProcessed(taskId, treeId, rootId)) {
                    return;
                }
                throw new AppException(ErrorCode.TREE_STATE_STUCK, "no ready node but root is not processed");
            }
            for (CalcNodeStateRecord readyNode : readyNodes) {
                processReadyNode(taskId, treeId, readyNode);
                if (readyNode.getNodeId().equals(rootId) && stateRepository.isProcessed(taskId, treeId, rootId)) {
                    return;
                }
            }
        }
    }

    private void processReadyNode(String taskId, Long treeId, CalcNodeStateRecord readyNode) {
        try (Connection connection = dbUtil.getConnection()) {
            boolean oldAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                TreeNodeRecord current = treeNodeRepository.findById(connection, treeId, readyNode.getNodeId())
                        .orElseThrow(() -> new AppException(ErrorCode.NODE_NOT_FOUND, "node not found: " + readyNode.getNodeId()));
                CalcNodeStateRecord state = stateRepository.findState(connection, taskId, treeId, readyNode.getNodeId())
                        .orElseThrow(() -> new AppException(ErrorCode.NODE_NOT_FOUND, "node state not found: " + readyNode.getNodeId()));

                long downSum = computeDownSumAndUpdateTaskMax(connection, taskId, current, state);
                if (!stateRepository.markProcessed(connection, taskId, treeId, current.getId(), downSum)) {
                    throw new AppException(ErrorCode.TREE_STATE_STUCK, "node already processed: " + current.getId());
                }
                taskRepository.incrementProcessedNodes(connection, taskId);
                updateParentIfNeeded(connection, taskId, treeId, current, downSum);

                connection.commit();
                connection.setAutoCommit(oldAutoCommit);
            } catch (RuntimeException e) {
                rollback(connection);
                throw e;
            } finally {
                connection.setAutoCommit(oldAutoCommit);
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to process ready node", e);
        }
    }

    private long computeDownSumAndUpdateTaskMax(Connection connection, String taskId,
                                                TreeNodeRecord current, CalcNodeStateRecord state) {
        boolean hasLeft = current.getLeftChildId() != null;
        boolean hasRight = current.getRightChildId() != null;
        if (!hasLeft && !hasRight) {
            return current.getValue();
        }
        if (hasLeft && !hasRight) {
            return current.getValue() + requireGain(state.getLeftGain(), current.getLeftChildId());
        }
        if (!hasLeft) {
            return current.getValue() + requireGain(state.getRightGain(), current.getRightChildId());
        }

        long leftGain = requireGain(state.getLeftGain(), current.getLeftChildId());
        long rightGain = requireGain(state.getRightGain(), current.getRightChildId());
        long candidate = leftGain + current.getValue() + rightGain;
        taskRepository.updateMaxResultIfGreater(connection, taskId, candidate);
        return current.getValue() + Math.max(leftGain, rightGain);
    }

    private void updateParentIfNeeded(Connection connection, String taskId, Long treeId,
                                      TreeNodeRecord current, long downSum) {
        if (current.getParentId() == null) {
            return;
        }
        TreeNodeRecord parent = treeNodeRepository.findById(connection, treeId, current.getParentId())
                .orElseThrow(() -> new AppException(ErrorCode.NODE_NOT_FOUND, "parent node not found: " + current.getParentId()));
        boolean leftChild;
        if (current.getId().equals(parent.getLeftChildId())) {
            leftChild = true;
        } else if (current.getId().equals(parent.getRightChildId())) {
            leftChild = false;
        } else {
            throw new AppException(ErrorCode.TREE_STATE_STUCK, "parent does not reference child: " + current.getId());
        }

        boolean updated = stateRepository.updateParentGainAndDecreaseRemaining(
                connection,
                taskId,
                treeId,
                parent.getId(),
                leftChild,
                downSum
        );
        if (!updated) {
            throw new AppException(ErrorCode.TREE_STATE_STUCK, "parent gain already consumed: " + parent.getId());
        }
    }

    private MaxPathSumResult finishTask(String taskId) {
        try (Connection connection = dbUtil.getConnection()) {
            Optional<CalcTaskRecord> taskOptional = taskRepository.findById(connection, taskId);
            CalcTaskRecord task = taskOptional.orElseThrow(
                    () -> new AppException(ErrorCode.TASK_NOT_FOUND, "task not found: " + taskId)
            );
            Long maxSum = taskRepository.findCurrentMaxSum(connection, taskId).orElse(null);
            boolean hasPath = maxSum != null;
            taskRepository.markSuccess(connection, taskId, hasPath, maxSum, task.getProcessedNodes());
            return new MaxPathSumResult(hasPath, maxSum, task.getProcessedNodes(), false, false);
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to finish calc task", e);
        }
    }

    private long requireGain(Long gain, Long childId) {
        if (gain == null) {
            throw new AppException(ErrorCode.TREE_STATE_STUCK, "child gain not ready: " + childId);
        }
        return gain;
    }

    private void markTaskFailedQuietly(String taskId, ErrorCode errorCode, String message) {
        try (Connection connection = dbUtil.getConnection()) {
            taskRepository.markFailed(connection, taskId, errorCode, message);
        } catch (RuntimeException | SQLException ignored) {
            // Failure marking must not hide the original calculation error.
        }
    }

    private void rollback(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to rollback transaction", e);
        }
    }
}
