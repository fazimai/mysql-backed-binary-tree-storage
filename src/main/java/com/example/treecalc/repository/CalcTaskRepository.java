package com.example.treecalc.repository;

import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.CalcTaskRecord;

import java.sql.Connection;
import java.util.Optional;

public interface CalcTaskRepository {
    void insertTask(Connection connection, CalcTaskRecord task);

    Optional<CalcTaskRecord> findById(String taskId);

    Optional<CalcTaskRecord> findById(Connection connection, String taskId);

    void updateMaxResultIfGreater(Connection connection, String taskId, Long candidate);

    void incrementProcessedNodes(Connection connection, String taskId);

    void markSuccess(Connection connection, String taskId, boolean hasPath, Long maxSum, long processedNodes);

    void markFailed(Connection connection, String taskId, ErrorCode errorCode, String message);

    Optional<Long> findCurrentMaxSum(Connection connection, String taskId);
}
