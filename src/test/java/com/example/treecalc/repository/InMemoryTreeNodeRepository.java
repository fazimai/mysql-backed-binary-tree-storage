package com.example.treecalc.repository;

import com.example.treecalc.model.TreeNodeRecord;

import java.sql.Connection;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

public class InMemoryTreeNodeRepository implements TreeNodeRepository {
    private final Map<String, TreeNodeRecord> nodes = new HashMap<>();

    public void add(TreeNodeRecord record) {
        nodes.put(key(record.getTreeId(), record.getId()), record);
    }

    @Override
    public Optional<TreeNodeRecord> findById(Long treeId, Long nodeId) {
        return Optional.ofNullable(nodes.get(key(treeId, nodeId)));
    }

    @Override
    public boolean exists(Long treeId, Long nodeId) {
        return nodes.containsKey(key(treeId, nodeId));
    }

    @Override
    public void deleteByTreeId(Connection connection, Long treeId) {
        nodes.entrySet().removeIf(entry -> entry.getKey().startsWith(treeId + ":"));
    }

    @Override
    public void insert(Connection connection, TreeNodeRecord record) {
        add(record);
    }

    @Override
    public void insertNode(Connection connection, TreeNodeRecord node) {
        add(node);
    }

    @Override
    public int attachLeftChildIfEmpty(Connection connection, Long treeId, Long parentId, Long childId) {
        TreeNodeRecord parent = nodes.get(key(treeId, parentId));
        if (parent == null || parent.getLeftChildId() != null) {
            return 0;
        }
        parent.setLeftChildId(childId);
        parent.setUpdatedAt(LocalDateTime.now());
        return 1;
    }

    @Override
    public int attachRightChildIfEmpty(Connection connection, Long treeId, Long parentId, Long childId) {
        TreeNodeRecord parent = nodes.get(key(treeId, parentId));
        if (parent == null || parent.getRightChildId() != null) {
            return 0;
        }
        parent.setRightChildId(childId);
        parent.setUpdatedAt(LocalDateTime.now());
        return 1;
    }

    private String key(Long treeId, Long nodeId) {
        return treeId + ":" + nodeId;
    }
}