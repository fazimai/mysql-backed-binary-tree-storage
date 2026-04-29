package com.example.treecalc.model;

public class Frame {
    private Long nodeId;
    private VisitState visitState;

    public Frame() {
    }

    public Frame(Long nodeId, VisitState visitState) {
        this.nodeId = nodeId;
        this.visitState = visitState;
    }

    public Long getNodeId() {
        return nodeId;
    }

    public void setNodeId(Long nodeId) {
        this.nodeId = nodeId;
    }

    public VisitState getVisitState() {
        return visitState;
    }

    public void setVisitState(VisitState visitState) {
        this.visitState = visitState;
    }
}
