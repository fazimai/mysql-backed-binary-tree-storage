package com.example.treecalc.model;

public class LongestPathResult {
    private boolean hasPath;
    private Integer maxLeafToLeafLength;
    private long processedNodes;
    private boolean recursive;
    private boolean loadWholeTree;

    public LongestPathResult() {
    }

    public LongestPathResult(boolean hasPath, Integer maxLeafToLeafLength, long processedNodes,
                             boolean recursive, boolean loadWholeTree) {
        this.hasPath = hasPath;
        this.maxLeafToLeafLength = maxLeafToLeafLength;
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

    public Integer getMaxLeafToLeafLength() {
        return maxLeafToLeafLength;
    }

    public void setMaxLeafToLeafLength(Integer maxLeafToLeafLength) {
        this.maxLeafToLeafLength = maxLeafToLeafLength;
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
