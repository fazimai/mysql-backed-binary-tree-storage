package com.example.treecalc.dto;

public class ImportNodeDTO {
    private Long id;
    private Long parentId;
    private Long leftChildId;
    private Long rightChildId;
    private long value;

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
}
