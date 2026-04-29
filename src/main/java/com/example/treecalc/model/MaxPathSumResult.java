package com.example.treecalc.model;

public class MaxPathSumResult {
    private boolean hasPath;
    private Long maxLeafToLeafSum;
    private long processedNodes;
    private boolean recursive;
    private boolean loadWholeTree;

    public MaxPathSumResult() {
    }

    public MaxPathSumResult(boolean hasPath, Long maxLeafToLeafSum, long processedNodes,
                            boolean recursive, boolean loadWholeTree) {
        this.hasPath = hasPath;
        this.maxLeafToLeafSum = maxLeafToLeafSum;
        this.processedNodes = processedNodes;
        this.recursive = recursive;
        this.loadWholeTree = loadWholeTree;
    }

    public boolean isHasPath() {
        return hasPath;
    }

    public void setHasPath(boolean hasPath) {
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

    public boolean isRecursive() {
        return recursive;
    }

    public void setRecursive(boolean recursive) {
        this.recursive = recursive;
    }

    public boolean isLoadWholeTree() {
        return loadWholeTree;
    }

    public void setLoadWholeTree(boolean loadWholeTree) {
        this.loadWholeTree = loadWholeTree;
    }
}
