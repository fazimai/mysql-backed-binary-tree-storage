package com.example.treecalc.model;

public class InsertNodeResult {
    private Long treeId;
    private Long nodeId;
    private Long parentId;
    private String side;
    private boolean inserted;

    public InsertNodeResult(Long treeId, Long nodeId, Long parentId, String side, boolean inserted) {
        this.treeId = treeId;
        this.nodeId = nodeId;
        this.parentId = parentId;
        this.side = side;
        this.inserted = inserted;
    }

    public Long getTreeId() {
        return treeId;
    }

    public Long getNodeId() {
        return nodeId;
    }

    public Long getParentId() {
        return parentId;
    }

    public String getSide() {
        return side;
    }

    public boolean isInserted() {
        return inserted;
    }
}