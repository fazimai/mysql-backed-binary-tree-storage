package com.example.treecalc.dto;

import java.util.ArrayList;
import java.util.List;

public class ImportTreeRequest {
    private Long treeId;
    private Long rootId;
    private List<ImportNodeDTO> nodes = new ArrayList<>();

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

    public List<ImportNodeDTO> getNodes() {
        return nodes;
    }

    public void setNodes(List<ImportNodeDTO> nodes) {
        this.nodes = nodes;
    }
}
