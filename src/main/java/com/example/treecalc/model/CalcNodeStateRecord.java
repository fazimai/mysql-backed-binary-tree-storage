package com.example.treecalc.model;

import java.time.LocalDateTime;

public class CalcNodeStateRecord {
    private String taskId;
    private Long treeId;
    private Long nodeId;
    private Long parentId;
    private Long leftGain;
    private Long rightGain;
    private Long downSum;
    private int remainingChildren;
    private boolean processed;
    private LocalDateTime updatedAt;

    public String getTaskId() {
        return taskId;
    }

    public void setTaskId(String taskId) {
        this.taskId = taskId;
    }

    public Long getTreeId() {
        return treeId;
    }

    public void setTreeId(Long treeId) {
        this.treeId = treeId;
    }

    public Long getNodeId() {
        return nodeId;
    }

    public void setNodeId(Long nodeId) {
        this.nodeId = nodeId;
    }

    public Long getParentId() {
        return parentId;
    }

    public void setParentId(Long parentId) {
        this.parentId = parentId;
    }

    public Long getLeftGain() {
        return leftGain;
    }

    public void setLeftGain(Long leftGain) {
        this.leftGain = leftGain;
    }

    public Long getRightGain() {
        return rightGain;
    }

    public void setRightGain(Long rightGain) {
        this.rightGain = rightGain;
    }

    public Long getDownSum() {
        return downSum;
    }

    public void setDownSum(Long downSum) {
        this.downSum = downSum;
    }

    public int getRemainingChildren() {
        return remainingChildren;
    }

    public void setRemainingChildren(int remainingChildren) {
        this.remainingChildren = remainingChildren;
    }

    public boolean isProcessed() {
        return processed;
    }

    public void setProcessed(boolean processed) {
        this.processed = processed;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
