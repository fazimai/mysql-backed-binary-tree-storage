package com.example.treecalc.repository;

import com.example.treecalc.model.CalcNodeStateRecord;

import java.sql.Connection;
import java.util.List;
import java.util.Optional;

public interface CalcNodeStateRepository {
    void initializeNodeStates(Connection connection, String taskId, Long treeId);

    List<CalcNodeStateRecord> findReadyNodes(String taskId, int limit);

    Optional<CalcNodeStateRecord> findState(Connection connection, String taskId, Long treeId, Long nodeId);

    boolean markProcessed(Connection connection, String taskId, Long treeId, Long nodeId, Long downSum);

    boolean updateParentGainAndDecreaseRemaining(Connection connection, String taskId, Long treeId, Long parentId,
                                                 boolean leftChild, Long gain);

    boolean isProcessed(String taskId, Long treeId, Long nodeId);

    void cleanupTaskState(String taskId);
}
