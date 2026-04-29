package com.example.treecalc.repository;

import com.example.treecalc.model.TreeNodeRecord;

import java.sql.Connection;
import java.util.Optional;

public interface TreeNodeRepository {
    Optional<TreeNodeRecord> findById(Long treeId, Long nodeId);

    default Optional<TreeNodeRecord> findById(Connection connection, Long treeId, Long nodeId) {
        return findById(treeId, nodeId);
    }

    default boolean exists(Long treeId, Long nodeId) {
        return findById(treeId, nodeId).isPresent();
    }

    void deleteByTreeId(Connection connection, Long treeId);

    void insert(Connection connection, TreeNodeRecord record);

    default void insertNode(Connection connection, TreeNodeRecord node) {
        insert(connection, node);
    }

    int attachLeftChildIfEmpty(Connection connection, Long treeId, Long parentId, Long childId);

    int attachRightChildIfEmpty(Connection connection, Long treeId, Long parentId, Long childId);
}