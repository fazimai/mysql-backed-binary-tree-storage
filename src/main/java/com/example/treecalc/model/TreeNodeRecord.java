package com.example.treecalc.model;

import java.time.LocalDateTime;

public class TreeNodeRecord {
    private Long treeId;
    private Long id;
    private Long parentId;
    private Long leftChildId;
    private Long rightChildId;
    private long value;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public TreeNodeRecord() {
    }

    public TreeNodeRecord(Long treeId, Long id, Long parentId, Long leftChildId, Long rightChildId,
                          long value, LocalDateTime createdAt, LocalDateTime updatedAt) {
        this.treeId = treeId;
        this.id = id;
        this.parentId = parentId;
        this.leftChildId = leftChildId;
        this.rightChildId = rightChildId;
        this.value = value;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
    }

    public Long getTreeId() {
        return treeId;
    }

    public void setTreeId(Long treeId) {
        this.treeId = treeId;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public Long getLeftChildId() {
        return leftChildId;
    }

    public void setLeftChildId(Long leftChildId) {
        this.leftChildId = leftChildId;
    }

    public Long getRightChildId() {
        return rightChildId;
    }

    public void setRightChildId(Long rightChildId) {
        this.rightChildId = rightChildId;
    }

    public long getValue() {
        return value;
    }

    public void setValue(long value) {
        this.value = value;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
