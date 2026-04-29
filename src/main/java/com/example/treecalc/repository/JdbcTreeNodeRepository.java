package com.example.treecalc.repository;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.util.DbUtil;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.Optional;

public class JdbcTreeNodeRepository implements TreeNodeRepository {
    private final DbUtil dbUtil;

    public JdbcTreeNodeRepository(DbUtil dbUtil) {
        this.dbUtil = dbUtil;
    }

    @Override
    public Optional<TreeNodeRecord> findById(Long treeId, Long nodeId) {
        String sql = """
                select tree_id, id, parent_id, left_child_id, right_child_id, value, created_at, updated_at
                from tree_node
                where tree_id = ? and id = ?
                """;
        try (Connection connection = dbUtil.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, treeId);
            statement.setLong(2, nodeId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to query node", e);
        }
    }

    @Override
    public Optional<TreeNodeRecord> findById(Connection connection, Long treeId, Long nodeId) {
        String sql = """
                select tree_id, id, parent_id, left_child_id, right_child_id, value, created_at, updated_at
                from tree_node
                where tree_id = ? and id = ?
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, treeId);
            statement.setLong(2, nodeId);
            try (ResultSet rs = statement.executeQuery()) {
                if (!rs.next()) {
                    return Optional.empty();
                }
                return Optional.of(mapRow(rs));
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to query node", e);
        }
    }

    @Override
    public void deleteByTreeId(Connection connection, Long treeId) {
        try (PreparedStatement statement = connection.prepareStatement("delete from tree_node where tree_id = ?")) {
            statement.setLong(1, treeId);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to delete tree nodes", e);
        }
    }

    @Override
    public void insert(Connection connection, TreeNodeRecord record) {
        String sql = """
                insert into tree_node (
                    tree_id, id, parent_id, left_child_id, right_child_id, value, created_at, updated_at
                ) values (?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, record.getTreeId());
            statement.setLong(2, record.getId());
            setNullableLong(statement, 3, record.getParentId());
            setNullableLong(statement, 4, record.getLeftChildId());
            setNullableLong(statement, 5, record.getRightChildId());
            statement.setLong(6, record.getValue());
            statement.setTimestamp(7, Timestamp.valueOf(record.getCreatedAt()));
            statement.setTimestamp(8, Timestamp.valueOf(record.getUpdatedAt()));
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to insert tree node", e);
        }
    }


    @Override
    public boolean exists(Long treeId, Long nodeId) {
        String sql = "select 1 from tree_node where tree_id = ? and id = ?";
        try (Connection connection = dbUtil.getConnection();
             PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, treeId);
            statement.setLong(2, nodeId);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next();
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to check node existence", e);
        }
    }

    @Override
    public void insertNode(Connection connection, TreeNodeRecord node) {
        insert(connection, node);
    }

    @Override
    public int attachLeftChildIfEmpty(Connection connection, Long treeId, Long parentId, Long childId) {
        String sql = """
                update tree_node
                set left_child_id = ?, updated_at = ?
                where tree_id = ? and id = ? and left_child_id is null
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, childId);
            statement.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            statement.setLong(3, treeId);
            statement.setLong(4, parentId);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to attach left child", e);
        }
    }

    @Override
    public int attachRightChildIfEmpty(Connection connection, Long treeId, Long parentId, Long childId) {
        String sql = """
                update tree_node
                set right_child_id = ?, updated_at = ?
                where tree_id = ? and id = ? and right_child_id is null
                """;
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, childId);
            statement.setTimestamp(2, Timestamp.valueOf(LocalDateTime.now()));
            statement.setLong(3, treeId);
            statement.setLong(4, parentId);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to attach right child", e);
        }
    }
    private TreeNodeRecord mapRow(ResultSet rs) throws SQLException {
        return new TreeNodeRecord(
                rs.getLong("tree_id"),
                rs.getLong("id"),
                nullableLong(rs, "parent_id"),
                nullableLong(rs, "left_child_id"),
                nullableLong(rs, "right_child_id"),
                rs.getLong("value"),
                toLocalDateTime(rs.getTimestamp("created_at")),
                toLocalDateTime(rs.getTimestamp("updated_at"))
        );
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
}
