package com.example.treecalc.service;

import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.InsertNodeResult;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.TreeNodeRepository;
import com.example.treecalc.util.DbUtil;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Optional;

public class TreeNodeMutationService {
    private final TreeNodeRepository repository;
    private final DbUtil dbUtil;

    public TreeNodeMutationService(TreeNodeRepository repository, DbUtil dbUtil) {
        this.repository = repository;
        this.dbUtil = dbUtil;
    }

    public InsertNodeResult insertNode(Long treeId, Long nodeId, Long value, Long parentId, String side) {
        String normalizedSide = normalizeSide(side);
        validateArguments(treeId, nodeId, value, parentId, normalizedSide);

        if (repository.exists(treeId, nodeId)) {
            throw new AppException(ErrorCode.NODE_ALREADY_EXISTS, "node already exists");
        }

        TreeNodeRecord parent = null;
        if (parentId != null) {
            Optional<TreeNodeRecord> parentOptional = repository.findById(treeId, parentId);
            if (parentOptional.isEmpty()) {
                throw new AppException(ErrorCode.PARENT_NOT_FOUND, "parent node not found");
            }
            parent = parentOptional.get();
            validateParentSlot(parent, normalizedSide);
        }

        try (Connection connection = dbUtil.getConnection()) {
            boolean originalAutoCommit = connection.getAutoCommit();
            try {
                connection.setAutoCommit(false);
                LocalDateTime now = LocalDateTime.now();
                TreeNodeRecord node = new TreeNodeRecord(
                        treeId,
                        nodeId,
                        parentId,
                        null,
                        null,
                        value,
                        now,
                        now
                );
                repository.insertNode(connection, node);

                if (parentId != null) {
                    int affected = "left".equals(normalizedSide)
                            ? repository.attachLeftChildIfEmpty(connection, treeId, parentId, nodeId)
                            : repository.attachRightChildIfEmpty(connection, treeId, parentId, nodeId);
                    if (affected == 0) {
                        throw new AppException(
                                ErrorCode.CHILD_SLOT_OCCUPIED,
                                "parent " + normalizedSide + " child is already occupied"
                        );
                    }
                }

                connection.commit();
                return new InsertNodeResult(treeId, nodeId, parentId, normalizedSide, true);
            } catch (RuntimeException e) {
                rollback(connection);
                throw e;
            } catch (SQLException e) {
                rollback(connection);
                throw new AppException(ErrorCode.DB_ERROR, "failed to insert node", e);
            } finally {
                restoreAutoCommit(connection, originalAutoCommit);
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to close database connection", e);
        }
    }

    private void validateArguments(Long treeId, Long nodeId, Long value, Long parentId, String side) {
        if (treeId == null) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "--tree-id is required");
        }
        if (nodeId == null) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "--node-id is required");
        }
        if (value == null) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "--value is required");
        }
        if (parentId != null && nodeId.equals(parentId)) {
            throw new AppException(ErrorCode.SELF_REFERENCE, "nodeId cannot equal parentId");
        }
        if (parentId != null && side == null) {
            throw new AppException(ErrorCode.INVALID_CHILD_SIDE, "--side is required when --parent-id is provided");
        }
        if (parentId == null && side != null) {
            throw new AppException(ErrorCode.INVALID_CHILD_SIDE, "--side cannot be provided without --parent-id");
        }
        if (side != null && !"left".equals(side) && !"right".equals(side)) {
            throw new AppException(ErrorCode.INVALID_CHILD_SIDE, "--side must be left or right");
        }
    }

    private String normalizeSide(String side) {
        if (side == null || side.isBlank()) {
            return null;
        }
        return side.trim().toLowerCase(Locale.ROOT);
    }

    private void validateParentSlot(TreeNodeRecord parent, String side) {
        if ("left".equals(side) && parent.getLeftChildId() != null) {
            throw new AppException(ErrorCode.CHILD_SLOT_OCCUPIED, "parent left child is already occupied");
        }
        if ("right".equals(side) && parent.getRightChildId() != null) {
            throw new AppException(ErrorCode.CHILD_SLOT_OCCUPIED, "parent right child is already occupied");
        }
    }

    private void rollback(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException ignored) {
            // Preserve the original exception.
        }
    }

    private void restoreAutoCommit(Connection connection, boolean originalAutoCommit) {
        try {
            connection.setAutoCommit(originalAutoCommit);
        } catch (SQLException ignored) {
            // Connection close returns it to the pool; do not mask command result.
        }
    }
}