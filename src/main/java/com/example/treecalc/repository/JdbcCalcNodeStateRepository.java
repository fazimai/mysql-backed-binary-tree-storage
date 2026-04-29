package com.example.treecalc.repository;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.CalcNodeStateRecord;
import com.example.treecalc.util.DbUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

public class JdbcCalcNodeStateRepository implements CalcNodeStateRepository {
    private final DbUtil dbUtil;

    public JdbcCalcNodeStateRepository(DbUtil dbUtil) {
        this.dbUtil = dbUtil;
    }

    @Override
    public void initializeNodeStates(Connection connection, String taskId, Long treeId) {
        String sql = """
                insert into tree_calc_node_state (
                    task_id, tree_id, node_id, parent_id, left_gain, right_gain, down_sum,
                    remaining_children, processed, updated_at
                )
                select ?, tree_id, id, parent_id, null, null, null,
                       (case when left_child_id is not null then 1 else 0 end)
                       + (case when right_child_id is not null then 1 else 0 end),
                       false, ?
                from tree_node
                where tree_id = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, taskId);
            statement.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            statement.setLong(3, treeId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to initialize node states", e);
        }
    }

    @Override
    public List<CalcNodeStateRecord> findReadyNodes(String taskId, int limit) {
        String sql = """
                select task_id, tree_id, node_id, parent_id, left_gain, right_gain, down_sum,
                       remaining_children, processed, updated_at
                from tree_calc_node_state
                where task_id = ? and processed = false and remaining_children = 0
                order by node_id
                limit ?
                """;
        try (Connection connection = dbUtil.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, taskId);
            statement.setInt(2, limit);
            try (ResultSet rs = statement.executeQuery()) {
                List<CalcNodeStateRecord> result = new ArrayList<>();
                while (rs.next()) {
                    result.add(mapRow(rs));
                }
                return result;
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to query ready nodes", e);
        }
    }

    @Override
    public Optional<CalcNodeStateRecord> findState(Connection connection, String taskId, Long treeId, Long nodeId) {
        String sql = """
                select task_id, tree_id, node_id, parent_id, left_gain, right_gain, down_sum,
                       remaining_children, processed, updated_at
                from tree_calc_node_state
                where task_id = ? and tree_id = ? and node_id = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, taskId);
            statement.setLong(2, treeId);
            statement.setLong(3, nodeId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to query node state", e);
        }
    }

    @Override
    public boolean markProcessed(Connection connection, String taskId, Long treeId, Long nodeId, Long downSum) {
        String sql = """
                update tree_calc_node_state
                set down_sum = ?,
                    processed = true,
                    updated_at = ?
                where task_id = ? and tree_id = ? and node_id = ? and processed = false
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, downSum);
            statement.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            statement.setString(3, taskId);
            statement.setLong(4, treeId);
            statement.setLong(5, nodeId);
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to mark node processed", e);
        }
    }

    @Override
    public boolean updateParentGainAndDecreaseRemaining(Connection connection, String taskId, Long treeId, Long parentId,
                                                        boolean leftChild, Long gain) {
        String gainColumn = leftChild ? "left_gain" : "right_gain";
        String sql = """
                update tree_calc_node_state
                set %s = ?,
                    remaining_children = remaining_children - 1,
                    updated_at = ?
                where task_id = ? and tree_id = ? and node_id = ?
                  and processed = false
                  and remaining_children > 0
                  and %s is null
                """.formatted(gainColumn, gainColumn);
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, gain);
            statement.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            statement.setString(3, taskId);
            statement.setLong(4, treeId);
            statement.setLong(5, parentId);
            return statement.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to update parent gain", e);
        }
    }

    @Override
    public boolean isProcessed(String taskId, Long treeId, Long nodeId) {
        String sql = """
                select processed
                from tree_calc_node_state
                where task_id = ? and tree_id = ? and node_id = ?
                """;
        try (Connection connection = dbUtil.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, taskId);
            statement.setLong(2, treeId);
            statement.setLong(3, nodeId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() && rs.getBoolean("processed");
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to check node processed", e);
        }
    }

    @Override
    public void cleanupTaskState(String taskId) {
        String sql = "delete from tree_calc_node_state where task_id = ?";
        try (Connection connection = dbUtil.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setString(1, taskId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to cleanup task state", e);
        }
    }

    private CalcNodeStateRecord mapRow(ResultSet rs) throws SQLException {
        CalcNodeStateRecord record = new CalcNodeStateRecord();
        record.setTaskId(rs.getString("task_id"));
        record.setTreeId(rs.getLong("tree_id"));
        record.setNodeId(rs.getLong("node_id"));
        record.setParentId(nullableLong(rs, "parent_id"));
        record.setLeftGain(nullableLong(rs, "left_gain"));
        record.setRightGain(nullableLong(rs, "right_gain"));
        record.setDownSum(nullableLong(rs, "down_sum"));
        record.setRemainingChildren(rs.getInt("remaining_children"));
        record.setProcessed(rs.getBoolean("processed"));
        record.setUpdatedAt(toLocalDateTime(rs.getTimestamp("updated_at")));
        return record;
    }

    private Long nullableLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : value;
    }

    private LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}
