package com.example.treecalc.model;

public class DepthResult {
    private int maxDepth;
    private long processedNodes;
    private boolean recursive;
    private boolean loadWholeTree;

    public DepthResult() {
    }

    public DepthResult(int maxDepth, long processedNodes, boolean recursive, boolean loadWholeTree) {
        this.maxDepth = maxDepth;
        this.processedNodes = processedNodes;
        this.recursive = recursive;
        this.loadWholeTree = loadWholeTree;
    }

    public int getMaxDepth() {
        return maxDepth;
    }

    public void setMaxDepth(int maxDepth) {
        this.maxDepth = maxDepth;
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
