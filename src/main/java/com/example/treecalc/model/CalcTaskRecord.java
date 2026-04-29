package com.example.treecalc.model;

import java.time.LocalDateTime;

public class CalcTaskRecord {
    private String taskId;
    private Long treeId;
    private Long rootId;
    private String status;
    private Boolean hasPath;
    private Long maxLeafToLeafSum;
    private long processedNodes;
    private String errorCode;
    private String errorMessage;
    private LocalDateTime createdAt;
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

    public Long getRootId() {
        return rootId;
    }

    public void setRootId(Long rootId) {
        this.rootId = rootId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public Boolean getHasPath() {
        return hasPath;
    }

    public void setHasPath(Boolean hasPath) {
        this.hasPath = hasPath;
    }

    public Long getMaxLeafToLeafSum() {
        return maxLeafToLeafSum;
    }

    public void setMaxLeafToLeafSum(Long maxLeafToLeafSum) {
        this.maxLeafToLeafSum = maxLeafToLeafSum;
    }

    public long getProcessedNodes() {
        return processedNodes;
    }

    public void setProcessedNodes(long processedNodes) {
        this.processedNodes = processedNodes;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public void setErrorCode(String errorCode) {
        this.errorCode = errorCode;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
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
