package com.example.treecalc.service;

import com.example.treecalc.dto.ImportNodeDTO;
import com.example.treecalc.dto.ImportTreeRequest;
import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import com.example.treecalc.model.TreeNodeRecord;
import com.example.treecalc.repository.TreeNodeRepository;
import com.example.treecalc.util.DbUtil;
import com.example.treecalc.util.JsonUtil;

import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class ImportService {
    private final TreeNodeRepository repository;
    private final DbUtil dbUtil;
    private final JsonUtil jsonUtil;

    public ImportService(TreeNodeRepository repository, DbUtil dbUtil, JsonUtil jsonUtil) {
        this.repository = repository;
        this.dbUtil = dbUtil;
        this.jsonUtil = jsonUtil;
    }

    public Map<String, Object> importFromFile(Path file) {
        ImportTreeRequest request = jsonUtil.read(file, ImportTreeRequest.class);
        validate(request);
        try (Connection connection = dbUtil.getConnection()) {
            boolean oldAutoCommit = connection.getAutoCommit();
            connection.setAutoCommit(false);
            try {
                repository.deleteByTreeId(connection, request.getTreeId());
                LocalDateTime now = LocalDateTime.now();
                for (ImportNodeDTO node : request.getNodes()) {
                    repository.insert(connection, toRecord(request.getTreeId(), node, now));
                }
                connection.commit();
                connection.setAutoCommit(oldAutoCommit);
                Map<String, Object> result = new LinkedHashMap<>();
                result.put("treeId", request.getTreeId());
                result.put("rootId", request.getRootId());
                result.put("importedNodes", request.getNodes().size());
                return result;
            } catch (RuntimeException e) {
                rollback(connection);
                throw e;
            } finally {
                connection.setAutoCommit(oldAutoCommit);
            }
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to import tree", e);
        }
    }

    public void validate(ImportTreeRequest request) {
        if (request == null) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "import request is required");
        }
        if (request.getTreeId() == null) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "treeId is required");
        }
        List<ImportNodeDTO> nodes = request.getNodes();
        if (nodes == null) {
            throw new AppException(ErrorCode.INVALID_ARGUMENT, "nodes is required");
        }

        Map<Long, ImportNodeDTO> nodeById = new HashMap<>();
        Set<Long> ids = new HashSet<>();
        for (ImportNodeDTO node : nodes) {
            if (node.getId() == null) {
                throw new AppException(ErrorCode.INVALID_ARGUMENT, "node id is required");
            }
            if (!ids.add(node.getId())) {
                throw new AppException(ErrorCode.DUPLICATE_NODE_ID, "duplicate node id: " + node.getId());
            }
            nodeById.put(node.getId(), node);
        }

        if (request.getRootId() != null && !nodeById.containsKey(request.getRootId())) {
            throw new AppException(ErrorCode.ROOT_NOT_FOUND, "root node not found in json: " + request.getRootId());
        }

        for (ImportNodeDTO node : nodes) {
            validateNodeReferences(node, nodeById);
        }
        validateParentLinks(nodes, nodeById);
    }

    private void validateNodeReferences(ImportNodeDTO node, Map<Long, ImportNodeDTO> nodeById) {
        Long left = node.getLeftChildId();
        Long right = node.getRightChildId();
        if (left != null && right != null && left.equals(right)) {
            throw new AppException(ErrorCode.SAME_LEFT_RIGHT_CHILD, "leftChildId and rightChildId are same: " + left);
        }
        if ((left != null && left.equals(node.getId())) || (right != null && right.equals(node.getId()))) {
            throw new AppException(ErrorCode.SELF_REFERENCE, "node references itself: " + node.getId());
        }
        if (left != null && !nodeById.containsKey(left)) {
            throw new AppException(ErrorCode.INVALID_CHILD_ID, "left child not found: " + left);
        }
        if (right != null && !nodeById.containsKey(right)) {
            throw new AppException(ErrorCode.INVALID_CHILD_ID, "right child not found: " + right);
        }
    }

    private void validateParentLinks(List<ImportNodeDTO> nodes, Map<Long, ImportNodeDTO> nodeById) {
        for (ImportNodeDTO parent : nodes) {
            validateChildParent(parent, parent.getLeftChildId(), nodeById);
            validateChildParent(parent, parent.getRightChildId(), nodeById);
        }
        for (ImportNodeDTO node : nodes) {
            Long parentId = node.getParentId();
            if (parentId == null) {
                continue;
            }
            ImportNodeDTO parent = nodeById.get(parentId);
            if (parent == null) {
                throw new AppException(ErrorCode.PARENT_CHILD_NOT_MATCH, "parent not found: " + parentId);
            }
            boolean parentPointsToChild = node.getId().equals(parent.getLeftChildId())
                    || node.getId().equals(parent.getRightChildId());
            if (!parentPointsToChild) {
                throw new AppException(
                        ErrorCode.PARENT_CHILD_NOT_MATCH,
                        "parent does not reference child: parentId=" + parentId + ", childId=" + node.getId()
                );
            }
        }
    }

    private void validateChildParent(ImportNodeDTO parent, Long childId, Map<Long, ImportNodeDTO> nodeById) {
        if (childId == null) {
            return;
        }
        ImportNodeDTO child = nodeById.get(childId);
        if (child == null || !parent.getId().equals(child.getParentId())) {
            throw new AppException(
                    ErrorCode.PARENT_CHILD_NOT_MATCH,
                    "child parentId does not match: parentId=" + parent.getId() + ", childId=" + childId
            );
        }
    }

    private TreeNodeRecord toRecord(Long treeId, ImportNodeDTO node, LocalDateTime now) {
        return new TreeNodeRecord(
                treeId,
                node.getId(),
                node.getParentId(),
                node.getLeftChildId(),
                node.getRightChildId(),
                node.getValue(),
                now,
                now
        );
    }

    private void rollback(Connection connection) {
        try {
            connection.rollback();
        } catch (SQLException e) {
            throw new AppException(ErrorCode.DB_ERROR, "failed to rollback import transaction", e);
        }
    }
}
