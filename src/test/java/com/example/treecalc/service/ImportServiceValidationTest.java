package com.example.treecalc.service;

import com.example.treecalc.dto.ImportNodeDTO;
import com.example.treecalc.dto.ImportTreeRequest;
import com.example.treecalc.exception.AppException;
import com.example.treecalc.exception.ErrorCode;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ImportServiceValidationTest {
    private final ImportService importService = new ImportService(null, null, null);

    @Test
    void duplicateNodeIdFails() {
        ImportTreeRequest request = request(node(1, null, null, null, 1), node(1, null, null, null, 2));

        AppException exception = assertThrows(AppException.class, () -> importService.validate(request));

        assertEquals(ErrorCode.DUPLICATE_NODE_ID, exception.getErrorCode());
    }

    @Test
    void childIdNotFoundFails() {
        ImportTreeRequest request = request(node(1, null, 2L, null, 1));

        AppException exception = assertThrows(AppException.class, () -> importService.validate(request));

        assertEquals(ErrorCode.INVALID_CHILD_ID, exception.getErrorCode());
    }

    @Test
    void selfReferenceFails() {
        ImportTreeRequest request = request(node(1, null, 1L, null, 1));

        AppException exception = assertThrows(AppException.class, () -> importService.validate(request));

        assertEquals(ErrorCode.SELF_REFERENCE, exception.getErrorCode());
    }

    @Test
    void sameLeftAndRightChildFails() {
        ImportTreeRequest request = request(
                node(1, null, 2L, 2L, 1),
                node(2, 1L, null, null, 2)
        );

        AppException exception = assertThrows(AppException.class, () -> importService.validate(request));

        assertEquals(ErrorCode.SAME_LEFT_RIGHT_CHILD, exception.getErrorCode());
    }

    @Test
    void parentChildMismatchFails() {
        ImportTreeRequest request = request(
                node(1, null, 2L, null, 1),
                node(2, 99L, null, null, 2)
        );

        AppException exception = assertThrows(AppException.class, () -> importService.validate(request));

        assertEquals(ErrorCode.PARENT_CHILD_NOT_MATCH, exception.getErrorCode());
    }

    private ImportTreeRequest request(ImportNodeDTO... nodes) {
        ImportTreeRequest request = new ImportTreeRequest();
        request.setTreeId(1L);
        request.setRootId(1L);
        request.setNodes(List.of(nodes));
        return request;
    }

    private ImportNodeDTO node(long id, Long parentId, Long leftChildId, Long rightChildId, long value) {
        ImportNodeDTO node = new ImportNodeDTO();
        node.setId(id);
        node.setParentId(parentId);
        node.setLeftChildId(leftChildId);
        node.setRightChildId(rightChildId);
        node.setValue(value);
        return node;
    }
}
