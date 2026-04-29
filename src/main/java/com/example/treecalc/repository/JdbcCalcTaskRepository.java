package com.example.treecalc.repository;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.CalcTaskRecord;
import com.example.treecalc.util.DbUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;

public class JdbcCalcTaskRepository implements CalcTaskRepository {
    private final DbUtil dbUtil;

    public JdbcCalcTaskRepository(DbUtil dbUtil) {
        this.dbUtil = dbUtil;
    }

    @Override
    public void insertTask(Connection connection, CalcTaskRecord task) {
        String sql = """
                insert into tree_calc_task (
                    task_id, tree_id, root_id, status, has_path, max_leaf_to_leaf_sum,
                    processed_nodes, error_code, error_message, created_at, updated_at
                ) values (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, task.getTaskId());
            statement.setLong(2, task.getTreeId());
            setNullableLong(statement, 3, task.getRootId());
            statement.setString(4, task.getStatus());
            statement.setObject(5, task.getHasPath());
            setNullableLong(statement, 6, task.getMaxLeafToLeafSum());
            statement.setLong(7, task.getProcessedNodes());
            statement.setString(8, task.getErrorCode());
            statement.setString(9, task.getErrorMessage());
            statement.setTimestamp(10, Timestamp.valueOf(task.getCreatedAt()));
            statement.setTimestamp(11, Timestamp.valueOf(task.getUpdatedAt()));
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to insert calc task", e);
        }
    }

    @Override
    public Optional<CalcTaskRecord> findById(String taskId) {
        try (Connection connection = dbUtil.getConnection()) {
            return findById(connection, taskId);
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to query calc task", e);
        }
    }

    @Override
    public Optional<CalcTaskRecord> findById(Connection connection, String taskId) {
        String sql = """
                select task_id, tree_id, root_id, status, has_path, max_leaf_to_leaf_sum,
                       processed_nodes, error_code, error_message, created_at, updated_at
                from tree_calc_task
                where task_id = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, taskId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to query calc task", e);
        }
    }

    @Override
    public void updateMaxResultIfGreater(Connection connection, String taskId, Long candidate) {
        String sql = """
                update tree_calc_task
                set max_leaf_to_leaf_sum =
                    case
                        when max_leaf_to_leaf_sum is null or ? > max_leaf_to_leaf_sum then ?
                        else max_leaf_to_leaf_sum
                    end,
                    updated_at = ?
                where task_id = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, candidate);
            statement.setLong(2, candidate);
            statement.setTimestamp(3, Timestamp.valueOf(LocalDateTime.now()));
            statement.setString(4, taskId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to update max result", e);
        }
    }

    @Override
    public void incrementProcessedNodes(Connection connection, String taskId) {
        String sql = """
                update tree_calc_task
                set processed_nodes = processed_nodes + 1,
                    updated_at = ?
                where task_id = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setTimestamp(1, Timestamp.valueOf(LocalDateTime.now()));
            statement.setString(2, taskId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to increment processed nodes", e);
        }
    }

    @Override
    public void markSuccess(Connection connection, String taskId, boolean hasPath, Long maxSum, long processedNodes) {
        String sql = """
                update tree_calc_task
                set status = 'SUCCESS',
                    has_path = ?,
                    max_leaf_to_leaf_sum = ?,
                    processed_nodes = ?,
                    error_code = null,
                    error_message = null,
                    updated_at = ?
                where task_id = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setBoolean(1, hasPath);
            setNullableLong(statement, 2, maxSum);
            statement.setLong(3, processedNodes);
            statement.setTimestamp(4, Timestamp.valueOf(LocalDateTime.now()));
            statement.setString(5, taskId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to mark calc task success", e);
        }
    }

    @Override
    public void markFailed(Connection connection, String taskId, ErrorCode errorCode, String message) {
        String sql = """
                update tree_calc_task
                set status = 'FAILED',
                    error_code = ?,
                    error_message = ?,
                    updated_at = ?
                where task_id = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, errorCode.name());
            statement.setString(2, truncate(message, 512));
            statement.setTimestamp(3, Timestamp.valueOf(LocalDateTime.now()));
            statement.setString(4, taskId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to mark calc task failed", e);
        }
    }

    @Override
    public Optional<Long> findCurrentMaxSum(Connection connection, String taskId) {
        String sql = "select max_leaf_to_leaf_sum from tree_calc_task where task_id = ?";
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, taskId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                long value = rs.getLong("max_leaf_to_leaf_sum");
                return rs.wasNull() ? Optional.empty() : Optional.of(value);
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to query max result", e);
        }
    }

    private CalcTaskRecord mapRow(ResultSet rs) throws SQLException {
        CalcTaskRecord record = new CalcTaskRecord();
        record.setTaskId(rs.getString("task_id"));
        record.setTreeId(rs.getLong("tree_id"));
        record.setRootId(nullableLong(rs, "root_id"));
        record.setStatus(rs.getString("status"));
        Object hasPath = rs.getObject("has_path");
        record.setHasPath(hasPath == null ? null : rs.getBoolean("has_path"));
        record.setMaxLeafToLeafSum(nullableLong(rs, "max_leaf_to_leaf_sum"));
        record.setProcessedNodes(rs.getLong("processed_nodes"));
        record.setErrorCode(rs.getString("error_code"));
        record.setErrorMessage(rs.getString("error_message"));
        record.setCreatedAt(toLocalDateTime(rs.getTimestamp("created_at")));
        record.setUpdatedAt(toLocalDateTime(rs.getTimestamp("updated_at")));
        return record;
    }

    private Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private void setNullableLong(PreparedStatement statement, int index, Long value) throws SQLException {
        if (value == null) {
            statement.setObject(index, null);
        } else {
            statement.setLong(index, value);
        }
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private String truncate(String value, int maxLength) {
        if (value == null || value.length() <= maxLength) {
            return value;
        }
        return value.substring(0, maxLength);
    }
}
